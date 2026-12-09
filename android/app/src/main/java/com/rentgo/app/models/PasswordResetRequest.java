package com.rentgo.app.models;

/** Request a one-time password reset link. */
public class PasswordResetRequest {
    public final String email;

    public PasswordResetRequest(String email) {
        this.email = email;
    }
}
