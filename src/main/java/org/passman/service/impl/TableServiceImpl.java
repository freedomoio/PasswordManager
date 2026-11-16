package org.passman.service.impl;

import org.apache.ibatis.io.Resources;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.passman.Config;
import org.passman.dao.TableDao;
import org.passman.dto.InputEntry;
import org.passman.entity.MetaData;
import org.passman.model.DerivedKeyExpiredException;
import org.passman.entity.Entry;
import org.passman.model.crypto.bean.KeyImpl;
import org.passman.service.CryptoService;
import org.passman.service.KeyProvider;
import org.passman.service.TableService;
import org.passman.util.AESSupplier;
import org.passman.util.TimeManager;
import org.passman.vo.EntryView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import java.util.Date;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * <h1>Profile</h1>
 * Although the class name is {@code Table} but in fact, a {@code Table} class is equivalent to a file.<br>
 * In Sqlite, a file is equivalent to the database in MySQL.<br>
 * And there can be a lot of table in a file.<br>
 * But I decide to make a file to be a table.<br>
 * <h1>Crypto</h1>
 * "Verification block" + "derived secret key divide".<br>
 * <p>When creating the vault file:</p>
 * * Master password + salt -> derived secret key {@code K}<br>
 * * use {@code K} to encrypt a fixed MAGIC NUMBER: {@code "PASSMAN\x01"} then get the "verification block".<br>
 * * insert the salt and the verification block into {@code metadata} table.<br>
 * <p>When unlocking the vault file:</p>
 * * read the salt and the verification block from the {@code metadata} table.<br>
 * * Master password + salt -> derived secret key {@code K}<br>
 * * use the derived key {@code K} to decrypt the verification block.<br>
 * * verify the result of decrypting and the fixed MAGIC NUMBER{@code "PASSMAN\x01"} if they are equal.<br>
 */
public class TableServiceImpl implements TableService {
    private final SqlSessionFactory FACTORY;
    private final SqlSessionFactory BACKUP;
    private final String tableName;
    private final Logger LOGGER = LoggerFactory.getLogger("Table");
    private final CryptoService cryptoService = new CryptoServiceImpl();
    /*
     * verification block. It is used to verify the master password.<br>
     * if vb is null, it represents the table is not encrypted.
     */
    /**
     * Only need to pass a lambda expr to handle this AESSupplier.<br>
     * This closure can get password from the specific {@code KeyProvider} or null.
     * But null means the table won't have password if in constructing state,
     *      or connecting to the table is failed if the table is encrypted.
     */
    private final Function<Consumer<AESSupplier>, Boolean> GET_AND_VERIFY;
    private final Supplier<Boolean> VERIFY;
    private final Runnable CLOSE;
    /**
     * Pass a lambda expr to use the {@code SqlSession} supplied by the closure.<br>
     * You don't need manage the {@code SqlSession}.<br>
     * Please check the
     */
    private final Function<Consumer<SqlSession>, Boolean> SES_SUP;
    private final Function<Consumer<SqlSession>, Boolean> BACKUP_SUP;
    public TableServiceImpl(String path, KeyProvider keyProvider) throws IOException {
        if(keyProvider == null){
            throw new RuntimeException("The key provider is null!");
        }

        AESSupplier aes = new AESSupplier();
        // closure
        GET_AND_VERIFY = operation->{
            boolean pass = false;
            while(true){
                try{
                    if (aes.existsKey() && verify(aes.getKey())) {
                        pass = true;
                        break;
                    }
                }catch(DerivedKeyExpiredException ignored){}
                byte[] temp = keyProvider.getPassword();
                // There is no password indicating that the user cancel the input.
                if(temp == null) break;
                MetaData data = this.getMetadata();
                byte[] salt = data.salt();
                aes.unlock(temp, salt);
                Arrays.fill(temp, (byte)0);
                if(this.verify(aes.getKey())) {
                    Arrays.fill(temp, (byte)0);
                    pass = true;
                    break;
                }
            }
            if(!pass) return false;
            operation.accept(aes);
            return true;
        };
        VERIFY = ()->{
            try(AESSupplier tempAES = new AESSupplier()){
                while (true) {
                    byte[] temp = keyProvider.getPassword();
                    if (temp == null) {
                        break;
                    }
                    MetaData data = this.getMetadata();
                    tempAES.unlock(temp, data.salt());
                    if (this.verify(tempAES.getKey())) {
                        Arrays.fill(temp, (byte) 0);
                        return true;
                    }
                }
                return false;
            }
        };
        CLOSE = aes::close;

        File file = new File(path);
        if(!file.exists()){
            boolean res = file.createNewFile();
            if(!res) throw new RuntimeException("File creation failed.");
        }
        SqlSessionFactoryBuilder builder = new SqlSessionFactoryBuilder();
        Properties props = new Properties();
        props.put("jdbc.url", "jdbc:sqlite:" + path);
        Properties backup = new Properties();
        backup.put("jdbc.url", "jdbc:sqlite:" + path + ".bak");
        FACTORY = builder.build(Resources.getResourceAsStream("mybatis-config.xml"), props);
        BACKUP = builder.build(Resources.getResourceAsStream("mybatis-config.xml"), backup);

        SES_SUP = operation->{
            SqlSession session = FACTORY.openSession(false);
            try{
                operation.accept(session);
                session.commit();
            }catch(Throwable e){
                LOGGER.error(e.getMessage(), e);
                session.rollback();
                return false;
            }finally{
                session.close();
            }
            return true;
        };
        BACKUP_SUP = operation->{
            SqlSession session = BACKUP.openSession(false);
            try{
                operation.accept(session);
                session.commit();
            }catch(Throwable e){
                LOGGER.error(e.getMessage(), e);
                session.rollback();
                return false;
            }finally{
                session.close();
            }
            return true;
        };

        // get the prefix name as tableName
        tableName = file.getName().split("\\.")[0];

        // create main table and metadata table
        SES_SUP.apply(session-> {
            TableDao dao = session.getMapper(TableDao.class);
            dao.createMainTable();

            // add index on name
            dao.createNameIndex();

            // create metadata table.
            dao.createMetaTable();
        });
        // create the metadata table's backup
        BACKUP_SUP.apply(session->{
            TableDao dao = session.getMapper(TableDao.class);
            dao.createMetaTable();
        });

        boolean res = SES_SUP.apply(session->{
            TableDao dao = session.getMapper(TableDao.class);
            // search whether exists salt and vb(verification block)
            MetaData result = dao.queryMetaData();
            boolean passVerify = result == null;
            if (passVerify) {// length problem or lack
                byte[] salt = new byte[cryptoService.getSaltLength()];
                cryptoService.generateSalt(salt);

                MetaData insertedData = new MetaData(salt, cryptoService.encryptByPassword(keyProvider.getPassword(), Config.getMagicNumber(), salt).getData());
                int cnt = dao.insertMetaData(insertedData);
                if (cnt != 1) {
                    throw new RuntimeException("无法插入元数据。");
                }
                BACKUP_SUP.apply(backupSession->{
                    TableDao backupDao = backupSession.getMapper(TableDao.class);
                    // delete the old data although it may not have.
                    backupDao.deleteMetaData();
                    // backup the metadata
                    int count = backupDao.insertMetaData(insertedData);
                    if (count != 1) {
                        throw new RuntimeException("无法插入元数据。");
                    }
                });

                result = dao.queryMetaData();
            }
            if (result.vb() == null) return;
            // verify the password
            if(!passVerify){
                boolean suc = GET_AND_VERIFY.apply(t -> {});
                if(!suc) throw new RuntimeException();
            }
        });
        if (!res) throw new RuntimeException("Table construction is interrupted");
    }
    public String getTableName(){
        return this.tableName;
    }

    @Override
    public boolean addEntry(InputEntry data) {
        if(data == null || data.name().trim().isEmpty() || data.user().trim().isEmpty() || data.password().trim().isEmpty()) {
            LOGGER.warn("The input entry is illegal.");
            return false;
        }
        return SES_SUP.apply(session->{
            TableDao dao = session.getMapper(TableDao.class);
            this.GET_AND_VERIFY.apply(aes -> {
                byte[] username = cryptoService.encryptByDerivedKey(aes.getKey(), data.user().getBytes(StandardCharsets.UTF_8)).getData();
                byte[] password = cryptoService.encryptByDerivedKey(aes.getKey(), data.password().getBytes(StandardCharsets.UTF_8)).getData();
                String now = TimeManager.getStringDate(new Date());
                Entry entry = new Entry(UUID.randomUUID(), data.name(), data.url(), username, password, now, now);
                int count = dao.insertEntry(entry);
                if(count != 1){
                    throw new RuntimeException("Insertion failed.");
                }
            });
        });
    }

    @Override
    public List<EntryView> getAllEntries() {
        List<EntryView> entries = new ArrayList<>();
        SES_SUP.apply(session->{
            List<Entry> result = session.getMapper(TableDao.class).queryAll();
            entries.addAll(result.stream().map(entry -> new EntryView(entry.name(), entry.url(), entry.user(), entry.password(), entry.createTime(), entry.updateTime())).toList());
        });
        return entries;
    }

    @Override
    public String decrypt(byte[] cipherText) {
        KeyImpl key = new KeyImpl();
        boolean get = GET_AND_VERIFY.apply(aes->{
            byte[] res = resolveCipher(aes.getKey(), cipherText);
            key.setKey(res);
            Arrays.fill(res, (byte)0);
        });
        if(!get) return null;
        byte[] res = key.getKey();
        key.close();
        return res == null ? null : new String(res, StandardCharsets.UTF_8);
    }

    @Override
    public boolean deleteEntry(UUID uuid) {
        return SES_SUP.apply(session->{
            TableDao dao = session.getMapper(TableDao.class);
            int count = dao.delete(uuid);
            // throw exception then log the message and return false.
            if(count != 1) throw new RuntimeException("Deletion failed.");
        });
    }

    @Override
    public boolean updateEntry(UUID uuid, InputEntry entry) {
        if(uuid == null || entry == null) return false;
        return SES_SUP.apply(session->{
            TableDao dao = session.getMapper(TableDao.class);
            Entry old = dao.queryById(uuid);
            if(old == null) throw new RuntimeException("Entry not found.");
            String name = getOrElse(entry.name(), old.name());
            String url = getOrElse(entry.url(), old.url());
            this.GET_AND_VERIFY.apply(aes->{
                byte[] user, password;
                if(entry.user() == null || entry.user().trim().isEmpty()){
                    user = old.user();
                }else{
                    user = cryptoService.encryptByDerivedKey(aes.getKey(), entry.user().getBytes(StandardCharsets.UTF_8)).getData();
                }
                if(entry.password() == null || entry.password().trim().isEmpty()){
                    password = old.password();
                }else{
                    password = cryptoService.encryptByDerivedKey(aes.getKey(), entry.password().getBytes(StandardCharsets.UTF_8)).getData();
                }
                Date now = new Date();
                Entry oth = new Entry(uuid, name, url, user, password, old.createTime(), TimeManager.getStringDate(now));
                int count = dao.update(oth);
                if(count != 1) throw new RuntimeException("Update failed.");
            });
        });
    }
    private static String getOrElse(String val, String def){
        return (val == null || val.trim().isEmpty()) ? def : val;
    }

    @Override
    public List<Entry> getByPrefix(String prefix) {
        List<Entry> entries = new ArrayList<>();
        SES_SUP.apply(session->{
            TableDao dao = session.getMapper(TableDao.class);
            entries.addAll(dao.queryByPrefix(prefix));
        });
        return entries;
    }

    @Override
    public List<Entry> queryAll() {
        List<Entry> entries = new ArrayList<>();
        SES_SUP.apply(session->{
            entries.addAll(session.getMapper(TableDao.class).queryAll());
        });
        return entries;
    }

    private boolean verify(byte[] derivedKey) throws DerivedKeyExpiredException{
        MetaData data = this.getMetadata();
        try{
            return Arrays.equals(Config.getMagicNumber(), resolveCipher(derivedKey, data.vb()));
        }catch(Exception e){
            return false;
        }
    }
    private byte[] resolveCipher(byte[] key, byte[] ivPlusCipher){
        byte[] iv = new byte[CryptoServiceImpl.IV_LEN];
        byte[] cipherText = new byte[ivPlusCipher.length- CryptoServiceImpl.IV_LEN];
        System.arraycopy(ivPlusCipher, 0, iv, 0, iv.length);
        System.arraycopy(ivPlusCipher, CryptoServiceImpl.IV_LEN, cipherText, 0, cipherText.length);
        return cryptoService.decrypt(key, iv, cipherText);
    }
    public void closeTable(){
        CLOSE.run();
    }
    public boolean verifyFail(){
        return !VERIFY.get();
    }
    private MetaData getMetadata(){
        final MetaData[] data = new MetaData[1];
        SES_SUP.apply(session->{
            TableDao dao = session.getMapper(TableDao.class);
            data[0] = dao.queryMetaData();
        });
        if(data[0] == null || data[0].salt().length != cryptoService.getSaltLength()){// 盐值损坏，启用备用方案
            BACKUP_SUP.apply(session->{
                TableDao dao = session.getMapper(TableDao.class);
                MetaData bak = dao.queryMetaData();
                data[0] = bak;
            });
        }
        if (data[0] == null || data[0].salt().length != cryptoService.getSaltLength())
            throw new RuntimeException("All the salt(including backup) was damaged.");
        return data[0];
    }
}
