package com.rentgo.app.utils;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

/** Persistent light / dark / system appearance, shared by client and admin screens. */
public final class ThemeManager {
    public static final String MODE_SYSTEM = "system";
    public static final String MODE_LIGHT = "light";
    public static final String MODE_DARK = "dark";

    private static final String PREF_NAME = "rentgo_theme";
    private static final String KEY_MODE = "mode";

    private ThemeManager() {
    }

    public static String getMode(Context context) {
        SharedPreferences preferences = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        String saved = preferences.getString(KEY_MODE, MODE_SYSTEM);
        return validMode(saved) ? saved : MODE_SYSTEM;
    }

    public static void setMode(Context context, String mode) {
        String selected = validMode(mode) ? mode : MODE_SYSTEM;
        SharedPreferences preferences = context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        preferences.edit().putString(KEY_MODE, selected).apply();
        applyMode(selected);
    }

    public static void applySavedTheme(Context context) {
        applyMode(getMode(context));
    }

    private static boolean validMode(String mode) {
        return MODE_SYSTEM.equals(mode) || MODE_LIGHT.equals(mode) || MODE_DARK.equals(mode);
    }

    private static void applyMode(String mode) {
        if (MODE_LIGHT.equals(mode)) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        } else if (MODE_DARK.equals(mode)) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        }
    }
}
