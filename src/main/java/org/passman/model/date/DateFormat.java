package org.passman.model.date;

public enum DateFormat {
    SIMPLE("yyyy-MM-dd"), COMP("yyyy-MM-dd HH:mm:ss");
    public final String pattern;
    DateFormat(String pattern){
        this.pattern = pattern;
    }
}
