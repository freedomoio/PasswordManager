package org.passman.model;

import org.passman.Main;
import org.passman.model.bean.BaseInfo;
import org.passman.model.bean.Entry;
import org.passman.model.bean.UserInput;
import org.passman.model.crypto.CryptoService;
import org.passman.model.crypto.EncryptedData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sqlite.JDBC;

import java.io.File;
import java.io.IOException;
import java.sql.*;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Although the class name is {@code Table} but in fact, a {@code Table} class is equivalent to a file.<br>
 * In Sqlite, a file is equivalent to the database in MySQL.<br>
 * And there can be a lot of table in a file.<br>
 * But I decide to make a file to be a table.
 */
public class Table implements TableService{
    private final Connection conn;
    private final String tableName;
    private final Logger LOGGER = LoggerFactory.getLogger("Table");
    private final byte[] salt;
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
        PreparedStatement ps = conn.prepareStatement("create table if not exists " + tableName + '(' +
                "uuid TEXT not null unique," +
                "name TEXT not null," +
                "url TEXT," +
                "user BLOB not null," +
                "password BLOB," +
                "createTime TEXT," +
                "updateTime TEXT)");
        try{
            ps.execute();
        }catch(SQLException e){
            LOGGER.error("create table failed.", e);
            throw new RuntimeException(e);
        }
        ps.close();
        ps = conn.prepareStatement("create table if not exists metadata(" +
                "salt BLOB not null" +
                ")");
        try{
            ps.execute();
        }catch(SQLException e){
            LOGGER.error("create table failed.", e);
            throw new RuntimeException(e);
        }
        ps.close();
        ps = conn.prepareStatement("select salt from metadata");
        ResultSet set = ps.executeQuery();
        byte[] salt = null;
        while(set.next()){
            byte[] temp = set.getBytes(1);
            if(temp.length != 16) continue;
            salt = temp;
            break;
        }
        if(salt == null){
            salt = CryptoService.generateSalt();
            PreparedStatement saltOut = conn.prepareStatement("insert into metadata(salt) values(?)");
            saltOut.setBytes(1, salt);
            try{
                saltOut.execute();
            }catch(SQLException e){
                LOGGER.error("Can't insert salt metadata into table.", e);
                throw new RuntimeException(e);
            }
            saltOut.close();
        }
        this.salt = salt;
        ps.close();
    }
    public String getTableName(){
        return this.tableName;
    }

    /**
     * @param data already encrypt.
     */
    @Override
    public boolean add(UserInput data) {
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
    public List<BaseInfo> queryAll(){
        List<BaseInfo> ret = new ArrayList<>();
        try{
            PreparedStatement ps = conn.prepareStatement("select uuid, name, url, createTime, updateTime from " + tableName);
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
                BaseInfo info = new BaseInfo(uuid, name, url, createTime, updateTime);
                ret.add(info);
            }
            return ret;
        }catch(SQLException e){
            LOGGER.error("SQLException", e);
            return null;
        }
    }
}
