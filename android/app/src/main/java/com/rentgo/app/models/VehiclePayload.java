package com.rentgo.app.models;

public class VehiclePayload {
    public final String brand;
    public final String model;
    public final String category;
    public final String daily_price;
    public final String transmission;
    public final String fuel;
    public final int seats;
    public final String description;
    public final boolean is_active;
    public final boolean is_archived;

    public VehiclePayload(String brand, String model, String category, String dailyPrice,
                          String transmission, String fuel, int seats, String description,
                          boolean active, boolean archived) {
        this.brand = brand;
        this.model = model;
        this.category = category;
        this.daily_price = dailyPrice;
        this.transmission = transmission;
        this.fuel = fuel;
        this.seats = seats;
        this.description = description;
        this.is_active = active;
        this.is_archived = archived;
    }
}
