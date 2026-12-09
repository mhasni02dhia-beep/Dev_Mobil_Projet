package com.rentgo.app.models;

import java.math.BigDecimal;

public class Reservation {
    public int id;
    public Vehicle vehicle;
    public int vehicle_id;
    public int user_id;
    public String start_date;
    public String end_date;
    public String pickup_time;
    public String return_time;
    public String reference;
    public String guest_access_token;
    public String guest_token_hash;
    public int duration_days;
    public String daily_rate_snapshot;
    public String total_price;
    public String status;
    public String status_display;
    public String customer_name;
    public String customer_phone;
    public String customer_email;
    public String pickup_governorate;
    public String pickup_city;
    public String admin_note;
    public String customer_note;
    public String expires_at;
    public boolean can_cancel;
    public Integer rental_id;
    public String created_at;
    public String updated_at;

    public String vehicleName() {
        return vehicle != null ? vehicle.displayName() : "Véhicule #" + vehicle_id;
    }

    public BigDecimal totalValue() {
        try {
            return new BigDecimal(total_price == null ? "0" : total_price);
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }
}
