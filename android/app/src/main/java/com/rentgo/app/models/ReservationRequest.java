package com.rentgo.app.models;

public class ReservationRequest {
    public final int vehicle_id;
    public final String start_date;
    public final String end_date;
    public final String guest_name;
    public final String guest_phone;
    public final String guest_email;
    public final String customer_note;
    public final String pickup_governorate;
    public final String pickup_city;
    public String pickup_time;
    public String return_time;

    public ReservationRequest(int vehicleId, String startDate, String endDate,
                              String guestName, String guestPhone, String guestEmail,
                              String note, String governorate, String city) {
        this.vehicle_id = vehicleId;
        this.start_date = startDate;
        this.end_date = endDate;
        this.guest_name = guestName;
        this.guest_phone = guestPhone;
        this.guest_email = guestEmail;
        this.customer_note = note;
        this.pickup_governorate = governorate;
        this.pickup_city = city;
    }

    /** Optional indicative hours; availability stays day-based, [start, end). */
    public ReservationRequest withTimes(String pickupTime, String returnTime) {
        this.pickup_time = pickupTime;
        this.return_time = returnTime;
        return this;
    }
}
