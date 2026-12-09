package com.rentgo.app.admin;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.rentgo.app.R;
import com.rentgo.app.activities.LoginActivity;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.AuthResponse;
import com.rentgo.app.models.Credentials;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.SessionManager;
import com.rentgo.app.utils.UiUtils;
import com.rentgo.app.utils.Validators;

public class AdminLoginActivity extends AppCompatActivity {
    private EditText usernameField;
    private EditText passwordField;
    private TextView errorView;
    private ProgressBar progressBar;
    private SessionManager session;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_login);
        MaterialToolbar toolbar = findViewById(R.id.toolbarAdminLogin);
        setSupportActionBar(toolbar);
        toolbar.setTitle(R.string.admin_login_title);

        usernameField = findViewById(R.id.editAdminUsername);
        passwordField = findViewById(R.id.editAdminPassword);
        errorView = findViewById(R.id.textError);
        progressBar = findViewById(R.id.progressBar);
        session = new SessionManager(this);

        findViewById(R.id.btnAdminSignIn).setOnClickListener(v -> signIn());
        findViewById(R.id.btnBackClient).setOnClickListener(v -> {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });
    }

    private void signIn() {
        UiUtils.clearError(errorView);
        String username = UiUtils.text(usernameField);
        String password = UiUtils.text(passwordField);
        if (!Validators.isNotBlank(username) || !Validators.isNotBlank(password)) {
            UiUtils.showError(errorView, getString(R.string.admin_credentials_required));
            return;
        }

        UiUtils.showProgress(progressBar, true);
        ApiClient.api().adminLogin(new Credentials(username, password))
                .enqueue(new SimpleCallback<AuthResponse>(
                        response -> {
                            UiUtils.showProgress(progressBar, false);
                            if (response == null || response.token == null
                                    || response.user == null
                                    || !Constants.isManagerRole(response.user.role)) {
                                UiUtils.showError(errorView,
                                        getString(R.string.admin_access_denied));
                                return;
                            }
                            session.saveSession(response.token, response.user);
                            Toast.makeText(this, R.string.admin_welcome,
                                    Toast.LENGTH_SHORT).show();
                            startActivity(new Intent(this, AdminDashboardActivity.class));
                            finish();
                        },
                        message -> {
                            UiUtils.showProgress(progressBar, false);
                            UiUtils.showError(errorView, message);
                        }
                ));
    }
}
