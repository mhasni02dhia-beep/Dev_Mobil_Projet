package com.rentgo.app.utils;

import android.content.Context;

import androidx.core.content.ContextCompat;

import com.rentgo.app.R;
import com.rentgo.app.models.CalendarDay;
import com.rentgo.app.models.Reservation;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Calendar grid helpers. Periods are [start_date, end_date): the return day is free. */
public final class CalendarUtils {
    private static final SimpleDateFormat ISO = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    private CalendarUtils() {
    }

    public static Calendar calendar() {
        return Calendar.getInstance(Locale.FRENCH);
    }

    public static Calendar fromIso(String iso) {
        Calendar result = calendar();
        try {
            result.setTime(ISO.parse(iso));
        } catch (Exception ignored) {
            // Keep today as a safe fallback.
        }
        return result;
    }

    public static String iso(Calendar calendar) {
        return ISO.format(calendar.getTime());
    }

    public static String monthTitle(Calendar calendar) {
        SimpleDateFormat format = new SimpleDateFormat("MMMM yyyy", Locale.FRENCH);
        String title = format.format(calendar.getTime());
        return title.substring(0, 1).toUpperCase(Locale.FRENCH) + title.substring(1);
    }

    public static String weekdayLabel(Calendar calendar) {
        SimpleDateFormat format = new SimpleDateFormat("EEEE d MMMM yyyy", Locale.FRENCH);
        String label = format.format(calendar.getTime());
        return label.substring(0, 1).toUpperCase(Locale.FRENCH) + label.substring(1);
    }

    public static Calendar startOfWeek(Calendar source) {
        Calendar result = calendar();
        result.setTime(source.getTime());
        int index = (result.get(Calendar.DAY_OF_WEEK) + 5) % 7; // Monday = 0
        result.add(Calendar.DAY_OF_MONTH, -index);
        return result;
    }

    public static boolean covers(Reservation reservation, String dayIso) {
        if (reservation == null || reservation.start_date == null
                || reservation.end_date == null || dayIso == null) return false;
        return reservation.start_date.compareTo(dayIso) <= 0
                && dayIso.compareTo(reservation.end_date) < 0;
    }

    public static List<CalendarDay> monthDays(Calendar month, List<Reservation> reservations,
                                              String selectedIso) {
        Calendar first = calendar();
        first.set(month.get(Calendar.YEAR), month.get(Calendar.MONTH), 1);
        int offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        int length = first.getActualMaximum(Calendar.DAY_OF_MONTH);
        return buildDays(first, offset, length, reservations, selectedIso, true);
    }

    public static List<CalendarDay> weekDays(Calendar anchor, List<Reservation> reservations,
                                             String selectedIso) {
        Calendar first = startOfWeek(anchor);
        return buildDays(first, 0, 7, reservations, selectedIso, true);
    }

    private static List<CalendarDay> buildDays(Calendar first, int offset, int length,
                                               List<Reservation> reservations,
                                               String selectedIso, boolean inMonth) {
        List<CalendarDay> days = new ArrayList<>();
        String todayIso = DateUtils.today();
        for (int i = 0; i < offset; i++) days.add(blankDay());
        for (int i = 0; i < length; i++) {
            Calendar current = calendar();
            current.setTime(first.getTime());
            current.add(Calendar.DAY_OF_MONTH, i);
            String iso = iso(current);
            int count = 0;
            List<String> statuses = new ArrayList<>();
            for (Reservation reservation : reservations == null
                    ? new ArrayList<Reservation>() : reservations) {
                if (!covers(reservation, iso)) continue;
                count++;
                if (!statuses.contains(reservation.status)) statuses.add(reservation.status);
            }
            days.add(new CalendarDay(iso, current.get(Calendar.DAY_OF_MONTH), inMonth,
                    iso.equals(todayIso), iso.equals(selectedIso), count, statuses));
        }
        while (days.size() % 7 != 0) days.add(blankDay());
        return days;
    }

    private static CalendarDay blankDay() {
        return new CalendarDay("", 0, false, false, false, 0, new ArrayList<>());
    }

    public static int statusColor(Context context, String status) {
        int color;
        if (Constants.STATUS_PENDING.equals(status)) color = R.color.status_pending;
        else if (Constants.STATUS_CONFIRMED.equals(status)) color = R.color.status_confirmed;
        else if (Constants.STATUS_IN_PROGRESS.equals(status)
                || Constants.STATUS_ACTIVE.equals(status)) color = R.color.status_active;
        else if (Constants.STATUS_COMPLETED.equals(status)) color = R.color.status_completed;
        else if (Constants.STATUS_REJECTED.equals(status)) color = R.color.status_unavailable;
        else color = R.color.text_secondary;
        return ContextCompat.getColor(context, color);
    }

    /** "08:00:00" -> "08:00"; null -> empty string (caller shows the fallback). */
    public static String shortTime(String raw) {
        if (raw == null || raw.length() < 5) return "";
        return raw.substring(0, 5);
    }

    public static List<Reservation> forDay(List<Reservation> reservations, String dayIso) {
        List<Reservation> result = new ArrayList<>();
        if (reservations == null || dayIso == null) return result;
        for (Reservation reservation : reservations) {
            if (covers(reservation, dayIso)) result.add(reservation);
        }
        return result;
    }
}
