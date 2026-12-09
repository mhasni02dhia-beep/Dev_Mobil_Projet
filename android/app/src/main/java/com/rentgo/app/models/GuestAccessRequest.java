package com.rentgo.app.models;

/** Reference + one-time secret required to read or cancel a guest booking. */
public class GuestAccessRequest {
    public final String reference;
    public final String access_token;

    public GuestAccessRequest(String reference, String accessToken) {
        this.reference = reference;
        this.access_token = accessToken;
    }
}
