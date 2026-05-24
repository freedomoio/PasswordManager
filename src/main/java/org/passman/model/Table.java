package org.passman.model;

import java.io.File;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class Table implements TableService{
    private final Connection conn;
    private final String tableName;
    public Table(final String path) throws SQLException, IOException {
        File file = new File(path);
        if(!file.exists()){
            boolean res = file.createNewFile();
            if(!res) throw new RuntimeException("创建文件失败");
        }
        try{
            Class.forName("org.sqlite.JDBC");
        }catch(ClassNotFoundException e){
            e.printStackTrace();
            throw new RuntimeException(e);
        }
        conn = DriverManager.getConnection("jdbc:sqlite:" + path);
        tableName = file.getName().split("\\.")[0];
    }
    public String getTableName(){
        return this.tableName;
    }

    @Override
    public boolean add(Entry data) {
        return false;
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
}
