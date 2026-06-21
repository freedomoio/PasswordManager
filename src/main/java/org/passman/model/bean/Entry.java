package org.passman.model.bean;

import java.util.Date;
import java.util.UUID;

public record Entry(UUID uuid, String name, String url, String username, String password, Date createTime, Date updateTime) {
    public static Entry createEntry(String name, String url, String username, String password){
        UUID uuid = UUID.randomUUID();
        Date createTime = new Date();
        return new Entry(uuid, name, url, username, password, createTime, createTime);
    }
    @Override
    public String toString(){
        return this.name+'/'+this.url;
    }
}
