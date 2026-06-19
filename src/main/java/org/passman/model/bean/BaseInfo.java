package org.passman.model.bean;

import java.util.Date;
import java.util.UUID;

public record BaseInfo(UUID uuid, String name, String url, Date createTime, Date updateTime) {
    @Override
    public String toString(){
        return this.name;
    }
}
