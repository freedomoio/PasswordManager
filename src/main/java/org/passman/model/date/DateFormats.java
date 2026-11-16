package org.passman.model.date;

import java.text.SimpleDateFormat;
import java.util.*;

import static org.passman.model.date.DateFormat.*;

public class DateFormats {
    private static final Map<DateFormat, SimpleDateFormat> FORMATS = new HashMap<>();// key = index
    static{
        addFormat(SIMPLE);
        addFormat(COMP);
    }
    private static void addFormat(DateFormat format){
        FORMATS.put(format, new SimpleDateFormat(format.pattern));
    }
    public static SimpleDateFormat getFirst(){
        return FORMATS.get(1);
    }
    public static SimpleDateFormat get(DateFormat format){
        return FORMATS.get(format);
    }
    public static Collection<SimpleDateFormat> getAll(){
        return FORMATS.values();
    }
}
