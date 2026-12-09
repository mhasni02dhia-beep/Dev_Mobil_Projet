package com.rentgo.app.models;

/** Public agency information, editable only by the agency administrator. */
public class AgencySettings {
    public int id;
    public String name;
    public String phone;
    public String whatsapp;
    public String email;
    public String address;
    public String governorate;
    public String city;
    public String region;
    public String conditions_text;
    public String currency;
    public String currency_symbol;
    public String updated_at;

    public String locationLine() {
        String place = (city == null || city.trim().isEmpty())
                ? (governorate == null ? "" : governorate) : city;
        return place.trim().isEmpty() ? "Tunisie" : place.trim() + ", Tunisie";
    }
}
