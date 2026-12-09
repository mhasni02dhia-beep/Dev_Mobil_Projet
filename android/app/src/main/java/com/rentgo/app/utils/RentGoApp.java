package com.rentgo.app.utils;

import android.app.Application;

import com.rentgo.app.api.ApiClient;

public class RentGoApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ThemeManager.applySavedTheme(this);
        ApiClient.init(this);
    }
}
