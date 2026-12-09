package com.rentgo.app.models;

/** Editable fields only; read-only API fields are never sent back. */
public class AgencySettingsPayload {
    public final String name;
    public final String phone;
    public final String whatsapp;
    public final String email;
    public final String address;
    public final String governorate;
    public final String city;
    public final String region;
    public final String conditions_text;

    public AgencySettingsPayload(String name, String phone, String whatsapp, String email,
                                 String address, String governorate, String city, String region,
                                 String conditionsText) {
        this.name = name;
        this.phone = phone;
        this.whatsapp = whatsapp;
        this.email = email;
        this.address = address;
        this.governorate = governorate;
        this.city = city;
        this.region = region;
        this.conditions_text = conditionsText;
    }
}
