package com.rentgo.app.local;

/** Local-only credential; the password is never exposed to Android screens. */
public class LocalUser {
    public int id;
    public String username;
    public String email;
    public String password;
    public String first_name;
    public String last_name;
    public String phone;
    public String role;
    public boolean is_active = true;
    public String suspended_reason;
    public String suspended_at;
    public String display_name;
    public String date_joined;
}
