package org.passman.vo;

public record EntryView(String name, String url, byte[] user, byte[] password, String createTime, String updateTime) {

}
