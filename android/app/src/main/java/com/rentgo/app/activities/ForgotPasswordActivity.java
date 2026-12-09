package com.rentgo.app.activities;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.rentgo.app.R;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.AgencySettings;
import com.rentgo.app.models.PasswordResetRequest;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.TunisiaUtils;
import com.rentgo.app.utils.UiUtils;
import com.rentgo.app.utils.Validators;

/**
 * Stitch forgot-password screen. Requests a real one-time reset link.
 * In Django DEBUG mode the link is printed in the backend console; in production
 * it is sent by e-mail. Offline SQLite prints `RentGoOffline` in logcat.
 * No reset success is claimed for an unknown e-mail.
 */
public class ForgotPasswordActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_forgot_password);

        android.widget.EditText email = findViewById(R.id.editResetEmail);
        android.widget.TextView info = findViewById(R.id.textResetInfo);

        findViewById(R.id.btnSendReset).setOnClickListener(v -> {
            UiUtils.clearError(info);
            String value = UiUtils.text(email);
            if (!Validators.isEmail(value)) {
                UiUtils.showError(info, "Saisissez une adresse e-mail valide.");
                return;
            }
            ApiClient.api().requestPasswordReset(new PasswordResetRequest(value)).enqueue(
                    new SimpleCallback<Void>(
                            ignored -> showInfo(info, getString(R.string.password_reset_generic)),
                            message -> showInfo(info, message)
                    )
            );
        });

        findViewById(R.id.btnContactAgency).setOnClickListener(v -> contactAgency());
        findViewById(R.id.btnBackLogin).setOnClickListener(v -> finish());
        findViewById(R.id.btnBackLoginBottom).setOnClickListener(v -> finish());
    }

    private void showInfo(android.widget.TextView info, String message) {
        info.setVisibility(android.view.View.VISIBLE);
        info.setText(message);
    }

    private void contactAgency() {
        ApiClient.api().agencySettings().enqueue(new SimpleCallback<AgencySettings>(
                settings -> {
                    String phone = Constants.DEFAULT_AGENCY_PHONE;
                    if (settings != null) {
                        if (settings.whatsapp != null && !settings.whatsapp.trim().isEmpty()) {
                            phone = settings.whatsapp;
                        } else if (settings.phone != null && !settings.phone.trim().isEmpty()) {
                            phone = settings.phone;
                        }
                    }
                    TunisiaUtils.openWhatsApp(this, phone);
                },
                message -> {
                    // Real contact route if agency settings can't load.
                    Intent intent = new Intent(Intent.ACTION_DIAL,
                            Uri.parse("tel:" + Constants.DEFAULT_AGENCY_PHONE.replace(" ", "")));
                    startActivity(intent);
                }
        ));
    }
}
