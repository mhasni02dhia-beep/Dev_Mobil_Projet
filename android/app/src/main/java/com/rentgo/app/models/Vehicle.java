package com.rentgo.app.models;

import java.math.BigDecimal;
import java.util.List;

public class Vehicle {
    public int id;
    public Integer owner;
    public String owner_name;
    public String brand;
    public String model;
    public String full_name;
    public String category;
    public String category_display;
    public String daily_price;
    public String transmission;
    public String transmission_display;
    public String fuel;
    public String fuel_display;
    public int seats;
    public String description;
    public boolean is_active;
    public boolean is_archived;
    public List<VehicleImage> images;
    public Boolean is_available_now;
    public Boolean available_for_period;
    public String created_at;

    public String displayName() {
        if (full_name != null && !full_name.trim().isEmpty()) return full_name;
        return ((brand == null ? "" : brand) + " " + (model == null ? "" : model)).trim();
    }

    public BigDecimal priceValue() {
        try {
            return new BigDecimal(daily_price == null ? "0" : daily_price);
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    public String primaryImageUrl() {
        if (images == null) return null;
        for (VehicleImage image : images) {
            if (image != null && image.is_primary && hasImage(image)) return image.image.trim();
        }
        for (VehicleImage image : images) {
            if (image != null && hasImage(image)) return image.image.trim();
        }
        return null;
    }

    private boolean hasImage(VehicleImage image) {
        return image.image != null && !image.image.trim().isEmpty();
    }

    public boolean availableNow() {
        return Boolean.TRUE.equals(is_available_now);
    }
}
