package org.passman.model.bean;

import java.util.Date;
import java.util.UUID;

public record Entry(UUID uuid, String name, String url, byte[] username, byte[] password, Date createTime, Date updateTime) {
    public static Entry createEntry(String name, String url, byte[] username, byte[] password){
        UUID uuid = UUID.randomUUID();
        Date createTime = new Date();
        return new Entry(uuid, name, url, username, password, createTime, createTime);
    }
    @Override
    public String toString(){
        return this.name+'/'+this.url;
    }
    @Override
    public boolean equals(Object oth){
        if(oth == this) return true;
        if(oth != null && oth.getClass() == Entry.class) {
            Entry other = (Entry) oth;
            return this.uuid.equals(other.uuid);
        }
        return false;
    }

    @Override
    public int hashCode() {
        return this.uuid.hashCode();
    }
}
