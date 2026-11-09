package org.passman.model;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import org.passman.Main;
import org.passman.model.bean.Entry;
import org.passman.model.crypto.CryptoService;
import org.passman.model.crypto.bean.KeyImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sqlite.JDBC;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.text.ParseException;
import java.util.*;
import java.util.Date;
import java.util.function.Consumer;
import java.util.function.Function;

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
public class Table implements TableService{
    private final Connection conn;
    private final String tableName;
    private final Logger LOGGER = LoggerFactory.getLogger("Table");
    private final byte[] salt = new byte[16];
    private Boolean creating = false;
    /**
     * verification block. It is used to verify the master password.<br>
     * if {@code vb} is null, it represents the table is not encrypted.
     */
    private byte[] vb;
    //private boolean encrypt;
    //public boolean isEncrypt(){ return this.encrypt; }

    //private final CryptoService.AESSupplier aes = new CryptoService.AESSupplier();
    /**
     * Only need to pass a lambda expr to handle this AESSupplier.<br>
     * This closure can get password from the window consistently until the user exit.
     * But exit means the table won't have password if in constructing state,
     *      or connecting to the table is failed if the table is encrypted.
     */
    private final Function<Consumer<CryptoService.AESSupplier>, Boolean> GET_AND_VERIFY;
    private final Function<Void, Boolean> VERIFY;
    private final Runnable CLOSE;
    // initialization code block
    {
        CryptoService.AESSupplier aes = new CryptoService.AESSupplier();
        // closure
        GET_AND_VERIFY = operation->{
            while(true){
                try{
                    if (aes.existsKey() && !verifyVBFail(aes.getKey())) break;
                }catch(DerivedKeyExpiredException ignored){}

                Alert choose = new Alert(Alert.AlertType.WARNING, "The password is wrong. Do you want to try again?", ButtonType.YES, ButtonType.NO);
                byte[] temp = Main.getInstance().getPwd(!creating);
                if(temp == null){
                    choose.showAndWait();
                    if(choose.getResult() == ButtonType.YES) continue;
                    else break;
                }
                if(vb == null){
                    vb = CryptoService.encryptByPassword(temp, MAGIC_NUMBER, salt).getData();
                }
                aes.unlock(temp, this.salt);
                if(verifyVBFail(aes.getKey())){
                    choose.showAndWait();
                    if(choose.getResult() != ButtonType.YES) {
                        Arrays.fill(temp, (byte)0);
                        break;
                    }
                }else{
                    Arrays.fill(temp, (byte)0);
                    break;
                }
            }
            if(!aes.existsKey()) return false;
            operation.accept(aes);
            return true;
        };
        VERIFY = operation->{
            try(CryptoService.AESSupplier tempAES = new CryptoService.AESSupplier()){
                while (true) {
                    Alert choose = new Alert(Alert.AlertType.WARNING, "The password is wrong. Do you want to try again?", ButtonType.YES, ButtonType.NO);
                    byte[] temp = Main.getInstance().getPwd(false);
                    if (temp == null) {
                        choose.showAndWait();
                        if (choose.getResult() == ButtonType.YES) continue;
                        else break;
                    }
                    tempAES.unlock(temp, salt);
                    if (verifyVBFail(tempAES.getKey())) {
                        choose.showAndWait();
                        if (choose.getResult() != ButtonType.YES) {
                            Arrays.fill(temp, (byte) 0);
                            break;
                        }
                    } else {
                        Arrays.fill(temp, (byte) 0);
                        break;
                    }
                }
                return tempAES.existsKey();
            }
        };
        CLOSE = aes::close;
    }

    private static final byte[] MAGIC_NUMBER = "PASSMAN\\x01".getBytes(StandardCharsets.UTF_8);
    public Table(String path) throws SQLException, IOException {
        File file = new File(path);
        if(!file.exists()){
            boolean res = file.createNewFile();
            if(!res) throw new RuntimeException("File creation failed.");
        }
        try{
            Class.forName("org.sqlite.JDBC");
        }catch(ClassNotFoundException e){
            LOGGER.error("No JDBC class found.", e);
            throw new RuntimeException(e);
        }
        conn = DriverManager.getConnection(JDBC.PREFIX + path);
        tableName = file.getName().split("\\.")[0];

        // create main table.
        PreparedStatement ps = conn.prepareStatement("create table if not exists " + tableName + '(' +
                "uuid TEXT not null unique," +
                "name TEXT not null," +
                "url TEXT," +
                "user BLOB not null," +
                "password BLOB," +
                "createTime TEXT," +
                "updateTime TEXT)");
        ps.execute();
        ps.close();

        // add index on name
        ps = conn.prepareStatement("create index if not exists name_idx on " + tableName + "(name)");
        ps.execute();
        ps.close();

        // create metadata table.
        ps = conn.prepareStatement("create table if not exists metadata(" +
                "id INTEGER primary key AUTOINCREMENT," +
                "salt BLOB not null," +
                "vb BLOB" +
                ")");
        ps.execute();
        ps.close();

        // search whether exists salt and vb(verification block)
        ps = conn.prepareStatement("select salt, vb from metadata");
        ResultSet set = ps.executeQuery();
        boolean saltState = false;
        if(set.getRow() > 1){// bad data
            LOGGER.error("The vault file can only have one salt data.");
            return;
        }
        byte[] saltTemp = null, vbTemp = null;
        if(set.next()){// the metadata table can only have one record.
            saltTemp = set.getBytes("salt");
            vbTemp = set.getBytes("vb");
            if(saltTemp.length == 16) saltState = true;
            else{
                LOGGER.debug("The salt read from the table 'metadata' is modified by other program. It is not 16 length.");
            }
        }
        if(!saltState){// length problem or lack
            if(set.getRow() == 1){// bad salt data. The record needs to be removed.
                PreparedStatement remove = conn.prepareStatement("delete from metadata");
                remove.execute();
                remove.close();
            }
            CryptoService.generateSalt(this.salt);

            GET_AND_VERIFY.apply(a->{
                try{
                    PreparedStatement saltOut = conn.prepareStatement("insert into metadata(salt, vb) values(?, ?)");
                    saltOut.setBytes(1, this.salt);
                    saltOut.setBytes(2, CryptoService.encryptByDerivedKey(a.getKey(), MAGIC_NUMBER).getData());
                    saltOut.execute();
                    saltOut.close();
                }catch(SQLException e){
                    throw new RuntimeException(e);
                }
            });
        }else{
            System.arraycopy(saltTemp, 0, this.salt, 0, this.salt.length);// no generated salt, then copy the data.
            this.vb = vbTemp;
        }
        ps.close();
        this.creating = true;
        if(this.vb == null) return;
        // verify the password
        boolean res = GET_AND_VERIFY.apply(t->{});
        if(!res) throw new RuntimeException("Table construction is interrupted");
    }
    public String getTableName(){
        return this.tableName;
    }

    @Override
    public boolean add(Entry data) {
        String sql = "insert into " + tableName + "(uuid, name, url, user, password, createTime, updateTime) values(?, ?, ?, ?, ?, ?, ?)";
        try(PreparedStatement ps = conn.prepareStatement(sql)){
            ps.setString(1, UUID.randomUUID().toString());
            ps.setString(2, data.name());
            ps.setString(3, data.url());

            if(vb != null){
                boolean res = this.GET_AND_VERIFY.apply(aes->{
                    try{
                        ps.setBytes(4, CryptoService.encryptByDerivedKey(aes.getKey(), data.username()).getData());
                        ps.setBytes(5, CryptoService.encryptByDerivedKey(aes.getKey(), data.password()).getData());
                    }catch(SQLException e){
                        throw new RuntimeException(e);
                    }
                });
                // password wrong.
                if(!res) return false;
            }else{
                ps.setBytes(4, data.username());
                ps.setBytes(5, data.password());
            }
            ps.setString(6, Main.getTimeNow());
            ps.setString(7, Main.getTimeNow());
            ps.execute();
        }catch(SQLException e){
            LOGGER.error("Sql Problem.", e);
            throw new RuntimeException(e);
        }
        return true;
    }

    @Override
    public boolean delete(Entry data) {
        String sql = "delete from " + tableName + " where uuid = ?";
        try(PreparedStatement del = conn.prepareStatement(sql)){
            del.setString(1, data.uuid().toString());
            int res = del.executeUpdate();
            if(res == 1){
                return true;
            }else if(res == 0){
                return false;// remove failed.
            }else{
                LOGGER.error("UUID is unique for the table. Why the delete operation will affect more than one record?");
                return false;
            }
        }catch(SQLException e){
            LOGGER.error("SQLException occurred", e);
            return false;
        }
    }

    /**
     * Update the entry by the uuid.<br>
     * If the input is null then keep the old data.
     * @return whether update successfully.
     */
    @Override
    public boolean update(Entry old, Entry oth) {
        if(old == null || oth == null || old.uuid() == null) return false;
        String sql = "update " + tableName + " set uuid = ?, name = ?, url = ?, user = ?, password = ?, updateTime = ? where uuid = ?";
        try{
            return GET_AND_VERIFY.apply(aes -> {
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setString(1, Objects.requireNonNullElse(oth.uuid().toString(), UUID.randomUUID().toString()));
                    ps.setString(2, oth.name().isEmpty() ? old.name() : oth.name());
                    ps.setString(3, oth.url().isEmpty() ? old.url() : oth.url());

                    if(oth.username().length == 0){
                        ps.setBytes(4, old.username());
                    }else{
                        ps.setBytes(4, CryptoService.encryptByDerivedKey(aes.getKey(), oth.username()).getData());
                    }

                    if(oth.password().length == 0){
                        ps.setBytes(5, old.password());
                    }else{
                        ps.setBytes(5, CryptoService.encryptByDerivedKey(aes.getKey(), oth.password()).getData());
                    }
                    ps.setString(6, Main.getInstance().DEFAULT_TIME.format(new Date()));
                    ps.setString(7, old.uuid().toString());
                    int res = ps.executeUpdate();
                    if(res != 1){
                        throw new IllegalStateException("SQL Problem.");
                    }
                } catch (SQLException e) {
                    LOGGER.error("SQLException occurred.", e);
                }
            });
        }catch(IllegalStateException e){
            return false;
        }
    }

    /**
     * @param name The name in table.
     * @return nullable entry.
     */
    @Override
    public Entry queryByName(String name) {
        String sql = "select uuid, name, url, user, password, createTime, updateTime from " + tableName + " where name = ?";
        Entry entry = null;
        try(PreparedStatement ps = conn.prepareStatement(sql)){
            ps.setString(1, name);
            ResultSet set = ps.executeQuery();
            if(set.next()){
                entry = new Entry(
                        UUID.fromString(set.getString("uuid")),
                        set.getString("name"),
                        set.getString("url"),
                        set.getBytes("user"),
                        set.getBytes("password"),
                        Main.getInstance().DEFAULT_TIME.parse(set.getString("createTime")),
                        Main.getInstance().DEFAULT_TIME.parse(set.getString("updateTime"))
                );
            }
        }catch(SQLException e){
            LOGGER.error("SQLException occurred.", e);
        } catch (ParseException e) {
            LOGGER.error("The date in table is illegal.", e);
        }
        return entry;
    }

    @Override
    public List<Entry> queryByPrefix(String prefix) {
        List<Entry> list = new ArrayList<>();
        String sql = "select uuid, name, url, user, password, createTime, updateTime from " + tableName + " where name like ? || '%'";
        try(PreparedStatement ps = conn.prepareStatement(sql)){
            ps.setString(1, prefix);
            ResultSet set = ps.executeQuery();
            while(set.next()){
                Entry entry = new Entry(
                        UUID.fromString(set.getString("uuid")),
                        set.getString("name"),
                        set.getString("url"),
                        set.getBytes("user"),
                        set.getBytes("password"),
                        Main.getInstance().DEFAULT_TIME.parse(set.getString("createTime")),
                        Main.getInstance().DEFAULT_TIME.parse(set.getString("updateTime"))
                );
                list.add(entry);
            }
        }catch(SQLException e){
            LOGGER.error("SQLException occurred.", e);
        }catch(ParseException e){
            LOGGER.error("The date in table is illegal.", e);
        }
        return list;
    }

    /**
     * query all the records in the table.
     * @return List which stores the records. Null if some SQLException occurred.
     */
    @Override
    public List<Entry> queryAll(){
        List<Entry> ret = new ArrayList<>();
        String sql = "select uuid, name, url, user, password, createTime, updateTime from " + tableName;
        try(PreparedStatement ps = conn.prepareStatement(sql)){
            ResultSet set = ps.executeQuery();
            while(set.next()){
                UUID uuid = UUID.fromString(set.getString("uuid"));
                String name = set.getString("name");
                String url = set.getString("url");
                byte[] username = set.getBytes("user");
                byte[] password = set.getBytes("password");
                java.util.Date createTime, updateTime;
                try{
                    createTime = Main.getInstance().getTime(set.getString("createTime"));
                    updateTime = Main.getInstance().getTime(set.getString("updateTime"));
                } catch (ParseException e) {
                    LOGGER.error("Table's data is error.", e);
                    throw new RuntimeException(e);
                }
                Entry entry = new Entry(uuid, name, url, username, password, createTime, updateTime);
                ret.add(entry);
            }
            return ret;
        }catch(SQLException e){
            LOGGER.error("SQLException", e);
            return null;
        }
    }
    private boolean verifyVBFail(byte[] derivedKey) throws NullPointerException, DerivedKeyExpiredException{
        if(this.vb == null) throw new NullPointerException("No vb.");
        return !Arrays.equals(MAGIC_NUMBER, resolveCipher(derivedKey, this.vb));
    }
    private byte[] resolveCipher(byte[] key, byte[] ivPlusCipher){
        byte[] iv = new byte[CryptoService.IV_LEN];
        byte[] cipherText = new byte[ivPlusCipher.length-CryptoService.IV_LEN];
        System.arraycopy(ivPlusCipher, 0, iv, 0, iv.length);
        System.arraycopy(ivPlusCipher, CryptoService.IV_LEN, cipherText, 0, cipherText.length);
        return CryptoService.decrypt(key, iv, cipherText);
    }
    public byte[] decrypt(byte[] msg){
        KeyImpl key = new KeyImpl();
        GET_AND_VERIFY.apply(aes->{
            byte[] res = resolveCipher(aes.getKey(), msg);
            key.setKey(res);
            Arrays.fill(res, (byte)0);
        });
        byte[] res = key.getKey();
        key.close();
        return res;
    }
    public void close(){
        CLOSE.run();
    }
    public boolean verify(){
        return VERIFY.apply(Void.TYPE.cast(null));
    }
}
