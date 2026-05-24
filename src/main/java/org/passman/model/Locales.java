package org.passman.model;

import java.util.ResourceBundle;

public enum Locales {
    ZH_CN("lang_zh_CN"), EN_US("lang_en_US");
    Locales(String res){
        bundle = ResourceBundle.getBundle(BASE+res);
    }
    private static final String BASE = "org/passman/i18n/";
    private final ResourceBundle bundle;
    public ResourceBundle getBundle(){
        return this.bundle;
    }
}
