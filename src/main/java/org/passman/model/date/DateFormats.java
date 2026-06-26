package org.passman.model.date;

import java.text.SimpleDateFormat;
import java.util.*;

public class DateFormats {
    private static final Map<Integer, SimpleDateFormat> FORMATS = new HashMap<>();// key = index
    private static int index = 1;
    static{
        addFormat("yyyy-MM-dd HH:mm:ss");
        addFormat("yyyy-MM-dd");
    }
    private static void addFormat(String format) throws IllegalArgumentException{
        FORMATS.put(index++, new SimpleDateFormat(format));
    }
    public static SimpleDateFormat getFirst(){
        return FORMATS.get(1);
    }
    public static Collection<SimpleDateFormat> getAll(){
        return FORMATS.values();
    }
}
