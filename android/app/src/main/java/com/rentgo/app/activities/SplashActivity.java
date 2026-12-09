package com.rentgo.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;

import com.rentgo.app.R;
import com.rentgo.app.admin.AdminDashboardActivity;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.SessionManager;

public class SplashActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        SessionManager session = new SessionManager(this);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            Class<?> target;
            if (!session.isLoggedIn()) {
                // Guests can browse and view all available cars first.
                target = CatalogueActivity.class;
            } else if (Constants.isManagerRole(session.getUser().role)) {
                target = AdminDashboardActivity.class;
            } else {
                target = HomeActivity.class;
            }
            startActivity(new Intent(this, target));
            finish();
        }, 900);
    }
}
