package com.rentgo.app.utils;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.widget.DatePicker;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public final class DateUtils {
    public static final String API_FORMAT = "yyyy-MM-dd";
    private static final String DISPLAY_FORMAT = "dd/MM/yyyy";

    public interface DateCallback {
        void onSelected(Date date);
    }

    private DateUtils() {
    }

    public static String format(Date date) {
        return new SimpleDateFormat(API_FORMAT, Locale.US).format(date);
    }

    public static Date parse(String iso) throws ParseException {
        return new SimpleDateFormat(API_FORMAT, Locale.US).parse(iso);
    }

    public static String today() {
        return format(new Date());
    }

    public static String toFrench(String iso) {
        if (iso == null || iso.isEmpty()) return "—";
        try {
            return new SimpleDateFormat(DISPLAY_FORMAT, Locale.FRANCE).format(parse(iso));
        } catch (ParseException e) {
            return iso;
        }
    }

    public static int daysBetween(String startIso, String endIso) throws ParseException {
        long diff = parse(endIso).getTime() - parse(startIso).getTime();
        return (int) (diff / (24L * 60 * 60 * 1000));
    }

    public static void pickDate(Activity activity, String currentIso, DateCallback callback) {
        Calendar calendar = Calendar.getInstance();
        try {
            if (currentIso != null && !currentIso.isEmpty()) {
                calendar.setTime(parse(currentIso));
            }
        } catch (ParseException ignored) {
            // Keep today's date as fallback.
        }
        new DatePickerDialog(
                activity,
                (DatePicker view, int year, int month, int day) -> {
                    Calendar selected = Calendar.getInstance();
                    selected.set(year, month, day);
                    callback.onSelected(selected.getTime());
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
        ).show();
    }
}
