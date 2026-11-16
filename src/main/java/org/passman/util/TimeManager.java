package org.passman.util;

import org.passman.model.date.DateFormat;
import org.passman.model.date.DateFormats;

import java.text.SimpleDateFormat;
import java.util.Date;

public class TimeManager {
    private static SimpleDateFormat timeFormat = DateFormats.get(DateFormat.SIMPLE);
    public static void setFormat(DateFormat format){
        timeFormat = DateFormats.get(format);
    }
    public static String getStringDate(Date date){
        return timeFormat.format(date);
    }
}
