package com.rentgo.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.rentgo.app.R;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.AuthResponse;
import com.rentgo.app.models.RegisterRequest;
import com.rentgo.app.utils.SessionManager;
import com.rentgo.app.utils.UiUtils;
import com.rentgo.app.utils.Validators;

public class RegisterActivity extends AppCompatActivity {
    private EditText username;
    private EditText email;
    private EditText phone;
    private EditText firstName;
    private EditText lastName;
    private EditText password;
    private TextView errorView;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        username = findViewById(R.id.editRegUsername);
        email = findViewById(R.id.editRegEmail);
        phone = findViewById(R.id.editRegPhone);
        firstName = findViewById(R.id.editRegFirstName);
        lastName = findViewById(R.id.editRegLastName);
        password = findViewById(R.id.editRegPassword);
        errorView = findViewById(R.id.textError);
        progressBar = findViewById(R.id.progressBar);

        findViewById(R.id.btnRegister).setOnClickListener(v -> register());
        findViewById(R.id.btnBackLogin).setOnClickListener(v -> finish());
    }

    private boolean isPendingReservation() {
        return getIntent().getBooleanExtra(
                com.rentgo.app.utils.Constants.EXTRA_PENDING_RESERVATION, false);
    }

    private void navigateAfterAuth() {
        if (isPendingReservation()) {
            Intent reservation = new Intent(this, ReservationFormActivity.class);
            reservation.putExtra(com.rentgo.app.utils.Constants.EXTRA_VEHICLE_ID,
                    getIntent().getIntExtra(com.rentgo.app.utils.Constants.EXTRA_VEHICLE_ID, 0));
            reservation.putExtra(com.rentgo.app.utils.Constants.EXTRA_VEHICLE_NAME,
                    getIntent().getStringExtra(com.rentgo.app.utils.Constants.EXTRA_VEHICLE_NAME));
            String price = getIntent().getStringExtra(com.rentgo.app.utils.Constants.EXTRA_DAILY_PRICE);
            reservation.putExtra(com.rentgo.app.utils.Constants.EXTRA_DAILY_PRICE,
                    price == null ? "0" : price);
            String start = getIntent().getStringExtra(com.rentgo.app.utils.Constants.EXTRA_START_DATE);
            if (start != null) {
                reservation.putExtra(com.rentgo.app.utils.Constants.EXTRA_START_DATE, start);
                reservation.putExtra(com.rentgo.app.utils.Constants.EXTRA_END_DATE,
                        getIntent().getStringExtra(com.rentgo.app.utils.Constants.EXTRA_END_DATE));
            }
            startActivity(reservation);
        } else {
            startActivity(new Intent(this, ProfileActivity.class));
        }
        finish();
    }

    private void register() {
        UiUtils.clearError(errorView);
        String usernameValue = UiUtils.text(username);
        String emailValue = UiUtils.text(email);
        String phoneValue = UiUtils.text(phone);
        String passwordValue = UiUtils.text(password);

        if (!Validators.isNotBlank(usernameValue)) {
            UiUtils.showError(errorView, "Le nom d'utilisateur est obligatoire.");
            return;
        }
        if (!Validators.isEmail(emailValue)) {
            UiUtils.showError(errorView, "Saisissez une adresse e-mail valide.");
            return;
        }
        String normalizedPhone = com.rentgo.app.utils.TunisiaUtils.normalizePhone(phoneValue);
        if (!com.rentgo.app.utils.TunisiaUtils.isValidPhone(normalizedPhone)) {
            UiUtils.showError(errorView, getString(R.string.error_phone_tunisia));
            return;
        }
        if (passwordValue.length() < 8) {
            UiUtils.showError(errorView, "Le mot de passe doit contenir au moins 8 caractères.");
            return;
        }

        UiUtils.showProgress(progressBar, true);
        RegisterRequest request = new RegisterRequest(
                usernameValue,
                emailValue,
                passwordValue,
                UiUtils.text(firstName),
                UiUtils.text(lastName),
                normalizedPhone
        );
        ApiClient.api().register(request).enqueue(new SimpleCallback<AuthResponse>(
                response -> {
                    UiUtils.showProgress(progressBar, false);
                    if (response == null || response.token == null) {
                        UiUtils.showError(errorView, getString(R.string.error_generic));
                        return;
                    }
                    new SessionManager(this).saveSession(response.token, response.user);
                    Toast.makeText(this, "Compte créé avec succès", Toast.LENGTH_SHORT).show();
                    navigateAfterAuth();
                },
                message -> {
                    UiUtils.showProgress(progressBar, false);
                    UiUtils.showError(errorView, message);
                }
        ));
    }
}
