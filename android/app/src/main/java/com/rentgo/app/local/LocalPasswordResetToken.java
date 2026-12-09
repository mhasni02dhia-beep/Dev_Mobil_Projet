package com.rentgo.app.local;

/** Offline-only, short-lived reset token; only applied to local SQLite users. */
public class LocalPasswordResetToken {
    public int userId;
    public String token;
    public long expiresAt;
    public boolean used;
}
