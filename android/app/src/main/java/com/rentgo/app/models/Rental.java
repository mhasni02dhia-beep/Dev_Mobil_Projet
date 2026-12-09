package com.rentgo.app.models;

public class Rental {
    public int id;
    public int reservation;
    public Vehicle vehicle;
    public String customer_name;
    public String customer_phone;
    public String reservation_start;
    public String reservation_end;
    public String pickup_date;
    public String return_date;
    public String status;
    public String status_display;
    public String notes;
    public String created_at;
    public String updated_at;

    public String vehicleName() {
        return vehicle != null ? vehicle.displayName() : "Véhicule #" + reservation;
    }
}
