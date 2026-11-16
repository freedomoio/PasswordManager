package org.passman.util;

import org.passman.model.Locales;

import java.util.ResourceBundle;

public class TranslationManager {
    private static Locales locales = Locales.ZH_CN;

    public static void setLocales(Locales l){
        locales = l;
    }

    /**
     * Translating the key into the localized string by the {@code locale}
     * @param key international key
     * @return localized string
     * @throws IllegalArgumentException if the {@code key} is null or doesn't exist.
     */
    public static String translate(String key, Object... args) throws IllegalArgumentException{
        ResourceBundle bundle = locales.getBundle();
        if(key == null || !bundle.containsKey(key)) throw new IllegalArgumentException("The key doesn't exist.");
        return String.format(bundle.getString(key), args);
    }
}
