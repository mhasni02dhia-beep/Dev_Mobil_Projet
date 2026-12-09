package com.rentgo.app.admin;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.textfield.TextInputEditText;
import com.rentgo.app.R;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.AgencySettings;
import com.rentgo.app.models.AgencySettingsPayload;
import com.rentgo.app.utils.SessionManager;
import com.rentgo.app.utils.TunisiaUtils;
import com.rentgo.app.utils.UiUtils;
import com.rentgo.app.utils.Validators;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class AdminSettingsActivity extends AppCompatActivity {
    private TextInputEditText editName;
    private TextInputEditText editAddress;
    private TextInputEditText editPhone;
    private TextInputEditText editWhatsapp;
    private TextInputEditText editEmail;
    private TextInputEditText editConditions;
    private Spinner spinnerGovernorate;
    private Spinner spinnerCity;
    private Spinner spinnerRegion;
    private TextView errorView;
    private ProgressBar progressBar;
    private SessionManager session;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_settings);
        MaterialToolbar toolbar = findViewById(R.id.toolbarAgencySettings);
        UiUtils.setupToolbar(this, toolbar, getString(R.string.agency_settings_title));

        session = new SessionManager(this);
        if (!session.isAdmin()) {
            startActivity(new Intent(this, AdminLoginActivity.class));
            finish();
            return;
        }

        editName = findViewById(R.id.editAgencyName);
        editAddress = findViewById(R.id.editAgencyAddress);
        editPhone = findViewById(R.id.editAgencyPhone);
        editWhatsapp = findViewById(R.id.editAgencyWhatsapp);
        editEmail = findViewById(R.id.editAgencyEmail);
        editConditions = findViewById(R.id.editConditions);
        spinnerGovernorate = findViewById(R.id.spinnerAgencyGovernorate);
        spinnerCity = findViewById(R.id.spinnerAgencyCity);
        spinnerRegion = findViewById(R.id.spinnerAgencyRegion);
        errorView = findViewById(R.id.textError);
        progressBar = findViewById(R.id.progressBar);

        findViewById(R.id.btnSaveAgency).setOnClickListener(v -> save());
        load();
    }

    private void load() {
        ApiClient.api().agencySettings().enqueue(new SimpleCallback<AgencySettings>(
                settings -> {
                    if (settings == null) return;
                    editName.setText(settings.name);
                    editAddress.setText(settings.address);
                    editPhone.setText(localPhone(settings.phone));
                    editWhatsapp.setText(localPhone(settings.whatsapp));
                    editEmail.setText(settings.email);
                    editConditions.setText(settings.conditions_text);
                    setupSpinner(spinnerGovernorate, R.array.governorate_entries,
                            settings.governorate);
                    setupSpinner(spinnerCity, R.array.city_entries, settings.city);
                    setupSpinner(spinnerRegion, R.array.region_entries, settings.region);
                },
                message -> UiUtils.showError(errorView, message)
        ));
    }

    private void setupSpinner(Spinner spinner, int arrayRes, String current) {
        List<String> values = new ArrayList<>();
        values.add(getString(R.string.pickup_none));
        values.addAll(Arrays.asList(getResources().getStringArray(arrayRes)));
        if (!TextUtils.isEmpty(current) && !values.contains(current)) values.add(current);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        if (!TextUtils.isEmpty(current)) spinner.setSelection(values.indexOf(current));
    }

    private String spinnerValue(Spinner spinner) {
        int position = spinner.getSelectedItemPosition();
        if (position <= 0 || spinner.getAdapter() == null) return "";
        Object item = spinner.getAdapter().getItem(position);
        return item == null ? "" : item.toString().trim();
    }

    private String phoneValue(TextInputEditText field) {
        String raw = UiUtils.text(field);
        if (raw.isEmpty()) return "";
        String normalized = TunisiaUtils.normalizePhone(raw);
        return normalized.replace("+216", "").trim();
    }

    private String fullPhone(String local) {
        return local.isEmpty() ? "" : TunisiaUtils.normalizePhone(local);
    }

    private void save() {
        UiUtils.clearError(errorView);
        String name = UiUtils.text(editName);
        String email = UiUtils.text(editEmail);
        if (!Validators.isNotBlank(name)) {
            UiUtils.showError(errorView, getString(R.string.error_agency_name));
            return;
        }
        if (!email.isEmpty() && !Validators.isEmail(email)) {
            UiUtils.showError(errorView, getString(R.string.error_email));
            return;
        }

        String localPhone = phoneValue(editPhone);
        String localWhatsapp = phoneValue(editWhatsapp);
        if (!localPhone.isEmpty()
                && !TunisiaUtils.isValidPhone(TunisiaUtils.normalizePhone(localPhone))) {
            UiUtils.showError(errorView, getString(R.string.error_phone_tunisia));
            return;
        }
        if (!localWhatsapp.isEmpty()
                && !TunisiaUtils.isValidPhone(TunisiaUtils.normalizePhone(localWhatsapp))) {
            UiUtils.showError(errorView, getString(R.string.error_phone_tunisia));
            return;
        }

        AgencySettingsPayload payload = new AgencySettingsPayload(
                name,
                fullPhone(localPhone),
                fullPhone(localWhatsapp),
                email,
                UiUtils.text(editAddress),
                spinnerValue(spinnerGovernorate),
                spinnerValue(spinnerCity),
                spinnerValue(spinnerRegion),
                editConditions.getText() == null ? "" : editConditions.getText().toString()
        );

        UiUtils.showProgress(progressBar, true);
        ApiClient.api().updateAgencySettings(payload)
                .enqueue(new SimpleCallback<AgencySettings>(
                        ignored -> {
                            UiUtils.showProgress(progressBar, false);
                            Toast.makeText(this, R.string.agency_saved,
                                    Toast.LENGTH_SHORT).show();
                        },
                        message -> {
                            UiUtils.showProgress(progressBar, false);
                            UiUtils.showError(errorView, message);
                        }
                ));
    }

    private String localPhone(String raw) {
        String normalized = TunisiaUtils.normalizePhone(raw);
        return normalized.startsWith("+216")
                ? normalized.replace("+216", "").trim()
                : (raw == null ? "" : raw.trim());
    }
}
