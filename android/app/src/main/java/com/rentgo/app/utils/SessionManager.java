package com.rentgo.app.utils;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.rentgo.app.models.User;

public class SessionManager {
    private static final String PREF_NAME = "rentgo_session";
    private static final String KEY_TOKEN = "token";
    private static final String KEY_USER = "user";
    private static final String KEY_GUEST_REFERENCE = "guest_reference";
    private static final String KEY_GUEST_TOKEN = "guest_token";

    private final SharedPreferences preferences;
    private final Gson gson = new Gson();

    public SessionManager(Context context) {
        preferences = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void saveSession(String token, User user) {
        preferences.edit()
                .putString(KEY_TOKEN, token)
                .putString(KEY_USER, gson.toJson(user))
                .apply();
    }

    public String getToken() {
        return preferences.getString(KEY_TOKEN, null);
    }

    public User getUser() {
        String json = preferences.getString(KEY_USER, null);
        if (json == null) return null;
        try {
            return gson.fromJson(json, User.class);
        } catch (Exception e) {
            return null;
        }
    }

    public boolean isLoggedIn() {
        return getToken() != null && getUser() != null;
    }

    public boolean isAdmin() {
        User user = getUser();
        return user != null && Constants.ROLE_ADMIN.equals(user.role);
    }

    public boolean isAgence() {
        User user = getUser();
        return user != null && Constants.ROLE_AGENCE.equals(user.role);
    }

    public boolean isManager() {
        User user = getUser();
        return user != null && Constants.isManagerRole(user.role);
    }

    public void saveGuestCredentials(String reference, String token) {
        preferences.edit()
                .putString(KEY_GUEST_REFERENCE, reference)
                .putString(KEY_GUEST_TOKEN, token)
                .apply();
    }

    public String getGuestReference() {
        return preferences.getString(KEY_GUEST_REFERENCE, null);
    }

    public String getGuestToken() {
        return preferences.getString(KEY_GUEST_TOKEN, null);
    }

    public boolean hasGuestCredentials() {
        String reference = getGuestReference();
        String token = getGuestToken();
        return reference != null && !reference.isEmpty() && token != null && !token.isEmpty();
    }

    public void clearGuestCredentials() {
        preferences.edit()
                .remove(KEY_GUEST_REFERENCE)
                .remove(KEY_GUEST_TOKEN)
                .apply();
    }

    public void clear() {
        preferences.edit().clear().apply();
    }
}
