package org.passman.model;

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
    private byte[] vb;
    private boolean encrypt;
    public boolean isEncrypt(){ return this.encrypt; }

    private final CryptoService.AESSupplier aes = new CryptoService.AESSupplier();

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

        // create metadata table.
        ps = conn.prepareStatement("create table if not exists metadata(" +
                "salt BLOB not null" +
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
        if(set.next()){
            byte[] saltTemp = set.getBytes("salt");
            byte[] vbTemp = set.getBytes("vb");
            if(saltTemp.length == 16) salt = true;
            if(vbTemp != null) vb = true;
        }
        if(!salt){
            if(set.getRow() == 1){// bad salt data. It needs to be removed.
                PreparedStatement remove = conn.prepareStatement("delete from metadata");
                remove.execute();
                remove.close();
            }
            CryptoService.generateSalt(this.salt);
            PreparedStatement saltOut = conn.prepareStatement("insert into metadata(salt) values(?)");
            saltOut.setBytes(1, this.salt);
            saltOut.execute();
            saltOut.close();
        }
        ps.close();
    }
    public String getTableName(){
        return this.tableName;
    }

    /**
     * @param data already encrypt.
     */
    @Override
    public boolean add(Entry data) {
        try{
            PreparedStatement ps = conn.prepareStatement("insert into " + tableName + "(uuid, name, url, user, password, createTime, updateTime) values(?, ?, ?, ?, ?, ?, ?)");
            ps.setString(1, UUID.randomUUID().toString());
            ps.setString(2, data.name());
            ps.setString(3, data.url());
            // TODO:加密，另外还需要研究CryptoService.java来生成更多类型的秘钥

            ps.setBytes(4, data.username().getBytes());
            ps.setBytes(5, data.password().getBytes());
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
    public List<Entry> queryAll(){
        List<Entry> ret = new ArrayList<>();
        try{
            PreparedStatement ps = conn.prepareStatement("select uuid, name, url, user, password, createTime, updateTime from " + tableName);
            ResultSet set = ps.executeQuery();
            while(set.next()){
                UUID uuid = UUID.fromString(set.getString("uuid"));
                String name = set.getString("name");
                String url = set.getString("url");
                String username = Arrays.toString(set.getBytes("user"));
                String password = Arrays.toString(set.getBytes("password"));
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

    @Override
    public void encrypt(byte[] masterPassword){
        var data = CryptoService.encrypt(masterPassword, Table.MAGIC_NUMBER, this.salt);
        String sql = "update " + tableName + " set vb = ?";
        try(PreparedStatement ps = conn.prepareStatement(sql)){
            ps.setBytes(1, data.getData());
            ps.execute();
        }catch(SQLException e){
            LOGGER.error("SQLException", e);
            return;
        }
        this.encrypt = true;
    }
}
