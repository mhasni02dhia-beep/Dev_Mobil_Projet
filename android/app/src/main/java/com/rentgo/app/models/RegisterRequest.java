package com.rentgo.app.models;

public class RegisterRequest {
    public final String username;
    public final String email;
    public final String password;
    public final String first_name;
    public final String last_name;
    public final String phone;

    public RegisterRequest(String username, String email, String password,
                           String firstName, String lastName, String phone) {
        this.username = username;
        this.email = email;
        this.password = password;
        this.first_name = firstName;
        this.last_name = lastName;
        this.phone = phone;
    }
}
