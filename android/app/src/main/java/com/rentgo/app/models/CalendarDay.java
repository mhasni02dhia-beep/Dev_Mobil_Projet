package com.rentgo.app.models;

import java.util.List;

/** One cell of the calendar grid. */
public class CalendarDay {
    public final String iso;
    public final int dayOfMonth;
    public final boolean inMonth;
    public final boolean today;
    public final boolean selected;
    public final int eventCount;
    public final List<String> statuses;

    public CalendarDay(String iso, int dayOfMonth, boolean inMonth, boolean today,
                       boolean selected, int eventCount, List<String> statuses) {
        this.iso = iso;
        this.dayOfMonth = dayOfMonth;
        this.inMonth = inMonth;
        this.today = today;
        this.selected = selected;
        this.eventCount = eventCount;
        this.statuses = statuses;
    }
}
