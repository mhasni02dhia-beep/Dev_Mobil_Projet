package com.rentgo.app.models;

/** Server-side availability verdict for [start_date, end_date). */
public class AvailabilityResult {
    public int vehicle_id;
    public String start_date;
    public String end_date;
    public boolean available;
}
