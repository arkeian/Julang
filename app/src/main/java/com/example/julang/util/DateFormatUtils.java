package com.example.julang.util;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Format tanggal/jam sederhana untuk UI Bahasa Indonesia. */
public final class DateFormatUtils {

    private static final Locale ID = new Locale("id", "ID");

    private DateFormatUtils() {
    }

    public static String hour(String iso) {
        if (iso == null || iso.length() < 13) {
            return "--";
        }
        try {
            int hour = Integer.parseInt(iso.substring(11, 13));
            return String.format(Locale.US, "%02d.00", hour);
        } catch (Exception e) {
            return "--";
        }
    }

    public static String dayShort(String isoDate) {
        if (isoDate == null || isoDate.length() < 10) {
            return "--";
        }
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            Date date = in.parse(isoDate.substring(0, 10));
            SimpleDateFormat out = new SimpleDateFormat("EEE, d MMM", ID);
            return out.format(date);
        } catch (Exception e) {
            return isoDate;
        }
    }

    public static String dayLong(String isoDate) {
        if (isoDate == null || isoDate.length() < 10) {
            return "--";
        }
        try {
            SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            Date date = in.parse(isoDate.substring(0, 10));
            SimpleDateFormat out = new SimpleDateFormat("EEEE, d MMMM yyyy", ID);
            return out.format(date);
        } catch (Exception e) {
            return isoDate;
        }
    }

    public static String clock(String iso) {
        if (iso == null || iso.length() < 16) {
            return "--:--";
        }
        return iso.substring(11, 16);
    }

    public static String messageTime(long timestamp) {
        if (timestamp <= 0) {
            return "";
        }
        Calendar now = Calendar.getInstance();
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(timestamp);
        SimpleDateFormat time = new SimpleDateFormat("HH.mm", ID);
        if (sameDay(now, then)) {
            return time.format(then.getTime());
        }
        Calendar yesterday = Calendar.getInstance();
        yesterday.add(Calendar.DAY_OF_YEAR, -1);
        if (sameDay(yesterday, then)) {
            return "Kemarin " + time.format(then.getTime());
        }
        SimpleDateFormat date = new SimpleDateFormat("d MMM HH.mm", ID);
        return date.format(then.getTime());
    }

    public static String cacheTime(long timestamp) {
        if (timestamp <= 0) {
            return "";
        }
        SimpleDateFormat out = new SimpleDateFormat("d MMM, HH.mm", ID);
        return out.format(new Date(timestamp));
    }

    private static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }
}
