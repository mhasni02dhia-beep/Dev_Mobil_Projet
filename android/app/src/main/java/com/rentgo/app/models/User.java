package com.rentgo.app.models;

public class User {
    public int id;
    public String username;
    public String email;
    public String first_name;
    public String last_name;
    public String phone;
    public String role;
    public Boolean is_active;
    public String suspended_reason;
    public String suspended_at;
    public String display_name;
    public String date_joined;

    public String displayName() {
        if (display_name != null && !display_name.trim().isEmpty()) return display_name;
        String full = ((first_name == null ? "" : first_name) + " " +
                (last_name == null ? "" : last_name)).trim();
        return full.isEmpty() ? username : full;
    }
}
