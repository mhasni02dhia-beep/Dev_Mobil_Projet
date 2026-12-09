package com.rentgo.app.activities;

import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.rentgo.app.R;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.User;
import com.rentgo.app.utils.SessionManager;
import com.rentgo.app.utils.TunisiaUtils;
import com.rentgo.app.utils.UiUtils;
import com.rentgo.app.utils.Validators;

import java.util.HashMap;
import java.util.Map;

/** Client profile editing backed by PATCH /api/accounts/me/. */
public class ProfileEditActivity extends AppCompatActivity {
    private EditText firstName;
    private EditText lastName;
    private EditText email;
    private EditText phone;
    private TextView errorView;
    private SessionManager session;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile_edit);
        UiUtils.setupToolbar(this, findViewById(R.id.toolbarProfileEdit), "Modifier mon profil");

        firstName = findViewById(R.id.editProfileFirstName);
        lastName = findViewById(R.id.editProfileLastName);
        email = findViewById(R.id.editProfileEmail);
        phone = findViewById(R.id.editProfilePhone);
        errorView = findViewById(R.id.textProfileEditError);
        session = new SessionManager(this);

        User user = session.getUser();
        if (user != null) {
            firstName.setText(user.first_name == null ? "" : user.first_name);
            lastName.setText(user.last_name == null ? "" : user.last_name);
            email.setText(user.email == null ? "" : user.email);
            phone.setText(user.phone == null ? "" : user.phone);
        }

        findViewById(R.id.btnSaveProfile).setOnClickListener(v -> save());
        findViewById(R.id.btnProfileEditBack).setOnClickListener(v -> finish());
    }

    private void save() {
        UiUtils.clearError(errorView);
        String first = UiUtils.text(firstName);
        String last = UiUtils.text(lastName);
        String emailValue = UiUtils.text(email);
        String phoneValue = UiUtils.text(phone);

        if (!Validators.isEmail(emailValue)) {
            showError("Saisissez une adresse e-mail valide.");
            return;
        }
        String normalizedPhone = TunisiaUtils.normalizePhone(phoneValue);
        if (!normalizedPhone.isEmpty() && !TunisiaUtils.isValidPhone(normalizedPhone)) {
            showError(getString(R.string.error_phone_tunisia));
            return;
        }

        Map<String, Object> patch = new HashMap<>();
        patch.put("first_name", first);
        patch.put("last_name", last);
        patch.put("email", emailValue);
        patch.put("phone", normalizedPhone.isEmpty() ? phoneValue.trim() : normalizedPhone);

        ApiClient.api().updateProfile(patch).enqueue(new SimpleCallback<User>(
                updated -> {
                    if (updated == null) {
                        showError(getString(R.string.error_generic));
                        return;
                    }
                    String token = session.getToken();
                    session.saveSession(token == null ? "" : token, updated);
                    Toast.makeText(this, "Profil enregistré", Toast.LENGTH_SHORT).show();
                    finish();
                },
                this::showError
        ));
    }

    private void showError(String message) {
        UiUtils.showError(errorView, message);
    }
}
