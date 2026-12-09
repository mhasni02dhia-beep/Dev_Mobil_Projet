package com.rentgo.app.models;

/** Confirm a Django `default_token_generator` reset link with a new password. */
public class PasswordResetConfirmRequest {
    public final String uid;
    public final String token;
    public final String password;

    public PasswordResetConfirmRequest(String uid, String token, String password) {
        this.uid = uid;
        this.token = token;
        this.password = password;
    }
}
