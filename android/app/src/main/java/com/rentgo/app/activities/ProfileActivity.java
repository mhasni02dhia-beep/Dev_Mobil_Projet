package com.rentgo.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.rentgo.app.R;
import com.rentgo.app.admin.AdminDashboardActivity;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.AgencySettings;
import com.rentgo.app.models.User;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.NavigationHelper;
import com.rentgo.app.utils.SessionManager;
import com.rentgo.app.utils.SimpleSpinnerListener;
import com.rentgo.app.utils.ThemeManager;
import com.rentgo.app.utils.TunisiaUtils;
import com.rentgo.app.utils.UiUtils;

public class ProfileActivity extends AppCompatActivity {
    private SessionManager session;
    private AgencySettings agency;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        MaterialToolbar toolbar = findViewById(R.id.toolbarProfile);
        setSupportActionBar(toolbar);
        toolbar.setTitle(R.string.profile_title);
        setupThemePicker();
        setupDataModePicker();

        session = new SessionManager(this);
        progressBar = findViewById(R.id.progressBar);

        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        NavigationHelper.attach(this, bottomNav, NavigationHelper.TAB_PROFILE);

        User user = session.getUser();
        boolean logged = session.isLoggedIn() && user != null;
        renderUser(user, logged);

        findViewById(R.id.btnLoginFromProfile).setOnClickListener(
                v -> startActivity(new Intent(this, LoginActivity.class)));
        findViewById(R.id.btnEditProfile).setOnClickListener(
                v -> startActivity(new Intent(this, ProfileEditActivity.class)));
        findViewById(R.id.btnCallAgency).setOnClickListener(
                v -> TunisiaUtils.callAgency(this, agencyPhone()));
        findViewById(R.id.btnWhatsAppAgency).setOnClickListener(
                v -> TunisiaUtils.openWhatsApp(this, agencyPhone()));

        MaterialButton adminButton = findViewById(R.id.btnAdminArea);
        adminButton.setVisibility(logged && Constants.isManagerRole(user.role)
                ? View.VISIBLE : View.GONE);
        adminButton.setOnClickListener(v ->
                startActivity(new Intent(this, AdminDashboardActivity.class)));

        MaterialButton logoutButton = findViewById(R.id.btnLogout);
        logoutButton.setVisibility(logged ? View.VISIBLE : View.GONE);
        logoutButton.setOnClickListener(v -> logout());

        loadAgency();
    }

    private void setupDataModePicker() {
        Spinner spinner = findViewById(R.id.spinnerDataMode);
        if (spinner == null) return;
        String[] labels = {getString(R.string.data_mode_server), getString(R.string.data_mode_offline)};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(ApiClient.isLocalMode() ? 1 : 0, false);
        spinner.setOnItemSelectedListener(new SimpleSpinnerListener(() -> {
            boolean localMode = spinner.getSelectedItemPosition() == 1;
            if (localMode == ApiClient.isLocalMode()) return;
            ApiClient.setLocalMode(this, localMode);
            if (session != null) session.clear();
            android.widget.Toast.makeText(this, R.string.data_mode_changed, android.widget.Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(this, SplashActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            finish();
        }));
    }

    private void setupThemePicker() {
        Spinner spinner = findViewById(R.id.spinnerTheme);
        if (spinner == null) return;
        String[] modes = {
                ThemeManager.MODE_SYSTEM,
                ThemeManager.MODE_LIGHT,
                ThemeManager.MODE_DARK
        };
        String[] labels = {
                getString(R.string.theme_system),
                getString(R.string.theme_light),
                getString(R.string.theme_dark)
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        int selected = 0;
        String saved = ThemeManager.getMode(this);
        for (int i = 0; i < modes.length; i++) if (modes[i].equals(saved)) selected = i;
        spinner.setSelection(selected, false);
        spinner.setOnItemSelectedListener(new SimpleSpinnerListener(() -> {
            int position = spinner.getSelectedItemPosition();
            int safe = Math.max(0, Math.min(modes.length - 1, position));
            ThemeManager.setMode(this, modes[safe]);
        }));
    }

    @Override
    protected void onResume() {
        super.onResume();
        User user = session == null ? null : session.getUser();
        renderUser(user, session != null && session.isLoggedIn() && user != null);
    }

    private void renderUser(User user, boolean logged) {
        TextView avatar = findViewById(R.id.textAvatar);
        TextView name = findViewById(R.id.textProfileName);
        TextView role = findViewById(R.id.textProfileRole);
        View info = findViewById(R.id.profileInfo);

        if (!logged) {
            avatar.setText("R");
            name.setText(R.string.greeting_guest);
            role.setText(R.string.role_client);
            info.setVisibility(View.GONE);
            findViewById(R.id.btnLoginFromProfile).setVisibility(View.VISIBLE);
            findViewById(R.id.btnEditProfile).setVisibility(View.GONE);
            return;
        }

        name.setText(user.displayName());
        findViewById(R.id.btnLoginFromProfile).setVisibility(View.GONE);
        findViewById(R.id.btnEditProfile).setVisibility(View.VISIBLE);
        boolean isAdmin = Constants.ROLE_ADMIN.equals(user.role);
        boolean isAgence = Constants.ROLE_AGENCE.equals(user.role);
        role.setText(isAdmin ? R.string.role_admin : (isAgence ? R.string.role_agence : R.string.role_client));
        avatar.setText(initials(user.displayName()));
        ((TextView) findViewById(R.id.textProfilePhone)).setText(
                user.phone == null || user.phone.trim().isEmpty()
                        ? "—" : TunisiaUtils.formatPhone(user.phone));
        ((TextView) findViewById(R.id.textProfileEmail)).setText(
                user.email == null || user.email.trim().isEmpty() ? "—" : user.email);
    }

    private String initials(String name) {
        if (name == null || name.trim().isEmpty()) return "?";
        String[] parts = name.trim().split("\\s+");
        StringBuilder result = new StringBuilder();
        result.append(Character.toUpperCase(parts[0].charAt(0)));
        if (parts.length > 1) result.append(Character.toUpperCase(parts[1].charAt(0)));
        return result.toString();
    }

    private String agencyPhone() {
        if (agency == null) return Constants.DEFAULT_AGENCY_PHONE;
        if (agency.whatsapp != null && !agency.whatsapp.trim().isEmpty()) return agency.whatsapp;
        return agency.phone == null ? "" : agency.phone;
    }

    private void loadAgency() {
        ApiClient.api().agencySettings().enqueue(new SimpleCallback<AgencySettings>(
                settings -> {
                    if (settings != null) agency = settings;
                },
                message -> { /* Keep the default number offline. */ }
        ));
    }

    private void logout() {
        UiUtils.showProgress(progressBar, true);
        ApiClient.api().logout().enqueue(new SimpleCallback<Void>(
                ignored -> {
                    UiUtils.showProgress(progressBar, false);
                    session.clear();
                    Toast.makeText(this, R.string.logged_out, Toast.LENGTH_SHORT).show();
                    startActivity(new Intent(this, LoginActivity.class));
                    finish();
                },
                message -> {
                    UiUtils.showProgress(progressBar, false);
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                }
        ));
    }
}
