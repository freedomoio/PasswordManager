package org.passman.model;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import org.passman.Main;
import org.passman.model.bean.Entry;
import org.passman.model.crypto.CryptoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sqlite.JDBC;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.text.ParseException;
import java.util.*;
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
    /**
     * verification block. It is used to verify the master password.<br>
     * if {@code vb} is null, it represents the table is not encrypted.
     */
    private byte[] vb;
    //private boolean encrypt;
    //public boolean isEncrypt(){ return this.encrypt; }

    //private final CryptoService.AESSupplier aes = new CryptoService.AESSupplier();
    /**
     * Only need to pass a lambda expr to handle this AESSupplier.
     */
    private final Function<Consumer<CryptoService.AESSupplier>, Boolean> func;

    private static final byte[] MAGIC_NUMBER = "PASSMAN\\x01".getBytes(StandardCharsets.UTF_8);
    public Table(String path) throws SQLException, IOException {
        CryptoService.AESSupplier aes = new CryptoService.AESSupplier();
        // closure
        func = operation->{
            while(true){
                Alert choose = new Alert(Alert.AlertType.WARNING, "The password is wrong. Do you want to try again?", ButtonType.YES, ButtonType.NO);
                byte[] temp = Main.getInstance().getPwd();
                if(temp == null){
                    choose.showAndWait();
                    if(choose.getResult() == ButtonType.YES) continue;
                    else break;
                }
                if(verifyVBFail(temp)){
                    choose.showAndWait();
                    if(choose.getResult() != ButtonType.YES) {
                        Arrays.fill(temp, (byte)0);
                        break;
                    }
                }else{
                    aes.unlock(temp, this.salt);
                    Arrays.fill(temp, (byte)0);
                    break;
                }
            }
            if(aes.notExistsKey()) return false;
            operation.accept(aes);
            return true;
        };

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
        boolean salt = false, vb = false;
        if(set.getRow() > 1){// bad data
            LOGGER.error("The vault file can only have one salt data.");
            return;
        }
        byte[] saltTemp = null, vbTemp = null;
        if(set.next()){
            saltTemp = set.getBytes("salt");
            vbTemp = set.getBytes("vb");
            if(saltTemp.length == 16) salt = true;
            if(vbTemp != null) vb = true;
        }
        if(!salt){// length problem or lack
            if(set.getRow() == 1){// bad salt data. It needs to be removed.
                PreparedStatement remove = conn.prepareStatement("delete from metadata");
                remove.execute();
                remove.close();
            }
            CryptoService.generateSalt(this.salt);// after generate the salt
            if(!vb) this.encrypt(Main.getInstance().getPwd());// then encrypt

            PreparedStatement saltOut = conn.prepareStatement("insert into metadata(salt, vb) values(?, ?)");
            saltOut.setBytes(1, this.salt);
            saltOut.setBytes(2, this.vb);
            saltOut.execute();
            saltOut.close();
        }else{
            System.arraycopy(saltTemp, 0, this.salt, 0, this.salt.length);// no generated salt, then copy the data.
            this.vb = vbTemp;
        }
        ps.close();
        if(this.vb == null) return;
        // verify the password
        retrievePassword();
        boolean res = func.apply(t->{});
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
                boolean res = this.func.apply(aes->{
                    try{
                        ps.setBytes(4, CryptoService.encryptByDerivedKey(aes.getKey(), data.username().getBytes(StandardCharsets.UTF_8), salt).getData());
                        ps.setBytes(5, CryptoService.encryptByDerivedKey(aes.getKey(), data.password().getBytes(StandardCharsets.UTF_8), salt).getData());
                    }catch(SQLException e){
                        throw new RuntimeException(e);
                    }
                });
                // password wrong.
                if(!res) return false;
            }else{
                ps.setBytes(4, data.username().getBytes(StandardCharsets.UTF_8));
                ps.setBytes(5, data.password().getBytes(StandardCharsets.UTF_8));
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
        return false;
    }

    @Override
    public boolean update(Entry old, Entry oth) {
        return false;
    }

    @Override
    public Entry queryByName(String name) {
        return null;
    }

    @Override
    public Entry queryByUrl(String url) {
        return null;
    }

    @Override
    public List<Entry> queryAll() throws DerivedKeyExpiredException{
        List<Entry> ret = new ArrayList<>();
        String sql = "select uuid, name, url, createTime, updateTime from " + tableName;
        try(PreparedStatement ps = conn.prepareStatement(sql)){
            ResultSet set = ps.executeQuery();
            while(set.next()){
                UUID uuid = UUID.fromString(set.getString("uuid"));
                String name = set.getString("name");
                String url = set.getString("url");
                java.util.Date createTime, updateTime;
                try{
                    createTime = Main.getInstance().getTime(set.getString("createTime"));
                    updateTime = Main.getInstance().getTime(set.getString("updateTime"));
                } catch (ParseException e) {
                    LOGGER.error("Table's data is error.", e);
                    throw new RuntimeException(e);
                }
                Entry entry = new Entry(uuid, name, url, null, null, createTime, updateTime);
                ret.add(entry);
            }
            return ret;
        }catch(SQLException e){
            LOGGER.error("SQLException", e);
            return null;
        }
    }

    /**
     * TODO: deprecate this method.
     * generate the verification block(vb) and store it.<br>
     * but if the {@code vb} exists, then the method will return immediately.
     * @param masterPassword if null then return
     */
    @Override
    public void encrypt(byte[] masterPassword){
        if(this.vb != null) return;
        if(masterPassword == null || masterPassword.length == 0) return;
        var data = CryptoService.encryptByPassword(masterPassword, Table.MAGIC_NUMBER, this.salt);
        String sql = "update metadata set vb = ?";
        try(PreparedStatement ps = conn.prepareStatement(sql)){
            ps.setBytes(1, data.getData());
            ps.execute();
        }catch(SQLException e){
            LOGGER.error("SQLException", e);
            return;
        }

        this.vb = data.getData();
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
    private void retrievePassword(){

    }
}
