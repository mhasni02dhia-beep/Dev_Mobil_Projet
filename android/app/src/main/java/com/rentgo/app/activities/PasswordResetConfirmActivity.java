package com.rentgo.app.activities;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.rentgo.app.R;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.PasswordResetConfirmRequest;
import com.rentgo.app.utils.UiUtils;

/** Receives `rentgo://password-reset?uid=...&token=...`, or manual uid/token. */
public class PasswordResetConfirmActivity extends AppCompatActivity {
    private EditText uidField;
    private EditText tokenField;
    private EditText passwordField;
    private EditText passwordConfirmField;
    private TextView errorView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_password_reset_confirm);

        uidField = findViewById(R.id.editResetUid);
        tokenField = findViewById(R.id.editResetToken);
        passwordField = findViewById(R.id.editResetPassword);
        passwordConfirmField = findViewById(R.id.editResetPasswordConfirm);
        errorView = findViewById(R.id.textError);

        findViewById(R.id.btnResetPassword).setOnClickListener(v -> reset());
        findViewById(R.id.btnBackLogin).setOnClickListener(v -> goLogin());
        applyLink(getIntent() == null ? null : getIntent().getData());
    }

    private void applyLink(Uri uri) {
        if (uri == null) return;
        String uid = uri.getQueryParameter("uid");
        String token = uri.getQueryParameter("token");
        if (uid != null && !uid.isEmpty()) uidField.setText(uid);
        if (token != null && !token.isEmpty()) tokenField.setText(token);
    }

    private void reset() {
        UiUtils.clearError(errorView);
        String uid = UiUtils.text(uidField).trim();
        String token = UiUtils.text(tokenField).trim();
        String password = UiUtils.text(passwordField);
        String confirmation = UiUtils.text(passwordConfirmField);

        if (uid.isEmpty() || token.isEmpty()) {
            UiUtils.showError(errorView, getString(R.string.password_reset_invalid));
            return;
        }
        if (password.length() < 8) {
            UiUtils.showError(errorView, getString(R.string.password_reset_too_short));
            return;
        }
        if (!password.equals(confirmation)) {
            UiUtils.showError(errorView, getString(R.string.password_reset_mismatch));
            return;
        }

        ApiClient.api().confirmPasswordReset(new PasswordResetConfirmRequest(uid, token, password))
                .enqueue(new SimpleCallback<Void>(
                        ignored -> {
                            Toast.makeText(this, R.string.password_reset_success,
                                    Toast.LENGTH_SHORT).show();
                            goLogin();
                        },
                        message -> UiUtils.showError(errorView, message)
                ));
    }

    private void goLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }
}
