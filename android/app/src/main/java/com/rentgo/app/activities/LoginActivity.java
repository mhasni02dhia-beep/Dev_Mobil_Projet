package com.rentgo.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.rentgo.app.R;
import com.rentgo.app.admin.AdminLoginActivity;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.AuthResponse;
import com.rentgo.app.models.Credentials;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.SessionManager;
import com.rentgo.app.utils.UiUtils;
import com.rentgo.app.utils.Validators;

public class LoginActivity extends AppCompatActivity {
    private EditText usernameField;
    private EditText passwordField;
    private TextView errorView;
    private ProgressBar progressBar;
    private SessionManager session;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        usernameField = findViewById(R.id.editUsername);
        passwordField = findViewById(R.id.editPassword);
        errorView = findViewById(R.id.textError);
        progressBar = findViewById(R.id.progressBar);
        session = new SessionManager(this);

        if (session.isLoggedIn()) {
            navigateAfterAuth();
            return;
        }

        findViewById(R.id.btnLogin).setOnClickListener(v -> login());
        findViewById(R.id.btnGoRegister).setOnClickListener(v -> openRegister());
        findViewById(R.id.btnForgotPassword).setOnClickListener(v ->
                startActivity(new Intent(this, ForgotPasswordActivity.class)));
        findViewById(R.id.btnBackCatalogue).setOnClickListener(v -> {
            startActivity(new Intent(this, CatalogueActivity.class));
            finish();
        });
        findViewById(R.id.btnAdminLogin).setOnClickListener(v ->
                startActivity(new Intent(this, AdminLoginActivity.class)));
    }

    private boolean isPendingReservation() {
        return getIntent().getBooleanExtra(Constants.EXTRA_PENDING_RESERVATION, false);
    }

    private void openRegister() {
        Intent intent = new Intent(this, RegisterActivity.class);
        if (isPendingReservation()) {
            intent.putExtra(Constants.EXTRA_PENDING_RESERVATION, true);
            intent.putExtra(Constants.EXTRA_VEHICLE_ID,
                    getIntent().getIntExtra(Constants.EXTRA_VEHICLE_ID, 0));
            intent.putExtra(Constants.EXTRA_VEHICLE_NAME,
                    getIntent().getStringExtra(Constants.EXTRA_VEHICLE_NAME));
            intent.putExtra(Constants.EXTRA_DAILY_PRICE,
                    getIntent().getStringExtra(Constants.EXTRA_DAILY_PRICE));
            intent.putExtra(Constants.EXTRA_START_DATE,
                    getIntent().getStringExtra(Constants.EXTRA_START_DATE));
            intent.putExtra(Constants.EXTRA_END_DATE,
                    getIntent().getStringExtra(Constants.EXTRA_END_DATE));
        }
        startActivity(intent);
    }

    private void login() {
        UiUtils.clearError(errorView);
        String username = UiUtils.text(usernameField);
        String password = UiUtils.text(passwordField);
        if (!Validators.isNotBlank(username) || !Validators.isNotBlank(password)) {
            UiUtils.showError(errorView, "Renseignez l'identifiant et le mot de passe.");
            return;
        }

        UiUtils.showProgress(progressBar, true);
        ApiClient.api().login(new Credentials(username, password))
                .enqueue(new SimpleCallback<AuthResponse>(
                        response -> {
                            UiUtils.showProgress(progressBar, false);
                            if (response == null || response.token == null) {
                                UiUtils.showError(errorView, getString(R.string.error_generic));
                                return;
                            }
                            session.saveSession(response.token, response.user);
                            Toast.makeText(this, "Connexion réussie", Toast.LENGTH_SHORT).show();
                            navigateAfterAuth();
                        },
                        message -> {
                            UiUtils.showProgress(progressBar, false);
                            UiUtils.showError(errorView, message);
                        }
                ));
    }

    /** Login/register finishes inside the user's account; pending reservation resumes first. */
    private void navigateAfterAuth() {
        if (isPendingReservation()) {
            Intent reservation = new Intent(this, ReservationFormActivity.class);
            reservation.putExtra(Constants.EXTRA_VEHICLE_ID,
                    getIntent().getIntExtra(Constants.EXTRA_VEHICLE_ID, 0));
            reservation.putExtra(Constants.EXTRA_VEHICLE_NAME,
                    getIntent().getStringExtra(Constants.EXTRA_VEHICLE_NAME));
            String price = getIntent().getStringExtra(Constants.EXTRA_DAILY_PRICE);
            reservation.putExtra(Constants.EXTRA_DAILY_PRICE, price == null ? "0" : price);
            String start = getIntent().getStringExtra(Constants.EXTRA_START_DATE);
            if (start != null) {
                reservation.putExtra(Constants.EXTRA_START_DATE, start);
                reservation.putExtra(Constants.EXTRA_END_DATE,
                        getIntent().getStringExtra(Constants.EXTRA_END_DATE));
            }
            startActivity(reservation);
        } else {
            // No pending action: land inside the client account.
            startActivity(new Intent(this, ProfileActivity.class));
        }
        finish();
    }
}
