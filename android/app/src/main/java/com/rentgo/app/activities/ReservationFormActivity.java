package com.rentgo.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.rentgo.app.R;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.models.ReservationRequest;
import com.rentgo.app.models.User;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.SessionManager;
import com.rentgo.app.utils.TunisiaUtils;
import com.rentgo.app.utils.UiUtils;
import com.rentgo.app.utils.Validators;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;

public class ReservationFormActivity extends AppCompatActivity {
    private int vehicleId;
    private String vehicleName;
    private String dailyPrice;
    private String startDate;
    private String endDate;
    private int step = 1;
    private SessionManager session;

    private MaterialToolbar toolbar;
    private TextView textStep;
    private View[] stepViews;
    private View[] dots;
    private TextView textStartDate;
    private TextView textEndDate;
    private TextView textReservationPrice;
    private Spinner spinnerGovernorate;
    private Spinner spinnerCity;
    private TextInputEditText editName;
    private TextInputEditText editPhone;
    private TextInputEditText editEmail;
    private TextInputEditText editNote;
    private TextView textRecapVehicle;
    private TextView textRecapDates;
    private TextView textRecapDays;
    private TextView textRecapTotal;
    private TextView[] errorViews;
    private ProgressBar progressBar;
    private MaterialButton linkLogin;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reservation_form);

        toolbar = findViewById(R.id.toolbarReservation);
        UiUtils.setupToolbar(this, toolbar, getString(R.string.reservation_form_title));

        vehicleId = getIntent().getIntExtra(Constants.EXTRA_VEHICLE_ID, 0);
        vehicleName = getIntent().getStringExtra(Constants.EXTRA_VEHICLE_NAME);
        dailyPrice = getIntent().getStringExtra(Constants.EXTRA_DAILY_PRICE);
        if (dailyPrice == null) dailyPrice = "0";
        if (vehicleName == null || vehicleName.trim().isEmpty()) {
            vehicleName = getString(R.string.reservation_vehicle_label);
        }
        startDate = getIntent().getStringExtra(Constants.EXTRA_START_DATE);
        endDate = getIntent().getStringExtra(Constants.EXTRA_END_DATE);
        if (startDate == null) startDate = DateUtils.today();
        if (endDate == null) {
            endDate = DateUtils.format(new Date(System.currentTimeMillis() + 24L * 60 * 60 * 1000));
        }
        session = new SessionManager(this);

        textStep = findViewById(R.id.textStep);
        stepViews = new View[]{
                findViewById(R.id.step1), findViewById(R.id.step2), findViewById(R.id.step3)
        };
        dots = new View[]{
                findViewById(R.id.stepDot1), findViewById(R.id.stepDot2), findViewById(R.id.stepDot3)
        };
        textStartDate = findViewById(R.id.textStartDate);
        textEndDate = findViewById(R.id.textEndDate);
        textReservationPrice = findViewById(R.id.textReservationPrice);
        spinnerGovernorate = findViewById(R.id.spinnerGovernorate);
        spinnerCity = findViewById(R.id.spinnerCity);
        editName = findViewById(R.id.editGuestName);
        editPhone = findViewById(R.id.editGuestPhone);
        editEmail = findViewById(R.id.editGuestEmail);
        editNote = findViewById(R.id.editNote);
        textRecapVehicle = findViewById(R.id.textRecapVehicle);
        textRecapDates = findViewById(R.id.textRecapDates);
        textRecapDays = findViewById(R.id.textRecapDays);
        textRecapTotal = findViewById(R.id.textRecapTotal);
        errorViews = new TextView[]{
                findViewById(R.id.textErrorStep1),
                findViewById(R.id.textErrorStep2),
                findViewById(R.id.textErrorStep3)
        };
        progressBar = findViewById(R.id.progressBar);
        linkLogin = findViewById(R.id.linkLogin);

        ((TextView) findViewById(R.id.textReservationVehicle)).setText(vehicleName);
        textReservationPrice.setText(getString(R.string.price_per_day, UiUtils.money(dailyPrice)));
        showDates();
        setupSpinners();

        User user = session.getUser();
        if (user != null) {
            editName.setText(user.displayName());
            editPhone.setText(user.phone == null ? "" : TunisiaUtils.normalizePhone(user.phone)
                    .replace("+216", "").trim());
            editEmail.setText(user.email);
        } else {
            linkLogin.setVisibility(View.VISIBLE);
            linkLogin.setOnClickListener(v -> startActivity(new Intent(this, LoginActivity.class)));
        }

        textStartDate.setOnClickListener(v -> DateUtils.pickDate(this, startDate, date -> {
            startDate = DateUtils.format(date);
            showDates();
            clearError(1);
        }));
        textEndDate.setOnClickListener(v -> DateUtils.pickDate(this, endDate, date -> {
            endDate = DateUtils.format(date);
            showDates();
            clearError(1);
        }));

        findViewById(R.id.btnContinue1).setOnClickListener(v -> {
            if (validateStep1()) showStep(2);
        });
        findViewById(R.id.btnContinue2).setOnClickListener(v -> {
            if (validateStep2()) {
                showRecap();
                showStep(3);
            }
        });
        findViewById(R.id.btnSubmitReservation).setOnClickListener(v -> submit());

        showStep(1);
    }

    private void setupSpinners() {
        List<String> governorates = new ArrayList<>();
        governorates.add(getString(R.string.pickup_none));
        governorates.addAll(Arrays.asList(getResources().getStringArray(R.array.governorate_entries)));
        ArrayAdapter<String> governorateAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, governorates);
        governorateAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerGovernorate.setAdapter(governorateAdapter);

        List<String> cities = new ArrayList<>();
        cities.add(getString(R.string.pickup_none));
        cities.addAll(Arrays.asList(getResources().getStringArray(R.array.city_entries)));
        ArrayAdapter<String> cityAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, cities);
        cityAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerCity.setAdapter(cityAdapter);

        spinnerGovernorate.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                // Governorate and city are independent optional fields.
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    private void showDates() {
        textStartDate.setText(DateUtils.toFrench(startDate));
        textEndDate.setText(DateUtils.toFrench(endDate));
    }

    private void showStep(int target) {
        step = target;
        for (int i = 0; i < stepViews.length; i++) {
            stepViews[i].setVisibility(i == target - 1 ? View.VISIBLE : View.GONE);
            dots[i].setBackgroundResource(i < target
                    ? R.drawable.bg_step_active : R.drawable.bg_step_inactive);
        }
        textStep.setText(getString(R.string.step_count, target));
        toolbar.setTitle(target == 1 ? R.string.reservation_form_title
                : target == 2 ? R.string.contact_title : R.string.recap_title);
    }

    private void clearError(int index) {
        errorViews[index - 1].setVisibility(View.GONE);
    }

    private void showError(int index, int messageRes) {
        errorViews[index - 1].setText(messageRes);
        errorViews[index - 1].setVisibility(View.VISIBLE);
    }

    private boolean validateStep1() {
        clearError(1);
        try {
            if (DateUtils.daysBetween(startDate, endDate) < 1
                    || startDate.compareTo(DateUtils.today()) < 0) {
                showError(1, R.string.error_dates);
                return false;
            }
        } catch (Exception e) {
            showError(1, R.string.error_dates);
            return false;
        }
        return true;
    }

    private boolean validateStep2() {
        clearError(2);
        String name = UiUtils.text(editName);
        String phone = UiUtils.text(editPhone);
        String email = UiUtils.text(editEmail);
        if (!Validators.isNotBlank(name) || !Validators.isEmail(email)) {
            showError(2, R.string.error_guest_fields);
            return false;
        }
        if (!TunisiaUtils.isValidPhone(TunisiaUtils.normalizePhone(phone))) {
            showError(2, R.string.error_phone_tunisia);
            return false;
        }
        return true;
    }

    private void showRecap() {
        textRecapVehicle.setText(vehicleName);
        textRecapDates.setText(DateUtils.toFrench(startDate) + " → " + DateUtils.toFrench(endDate));
        int days = 0;
        try {
            days = DateUtils.daysBetween(startDate, endDate);
        } catch (Exception ignored) {
            // Step 1 already validated the period.
        }
        BigDecimal total = new BigDecimal(dailyPrice).multiply(BigDecimal.valueOf(days));
        textRecapDays.setText(getString(R.string.estimate_line, days, UiUtils.money(dailyPrice)));
        textRecapTotal.setText(getString(R.string.total_price,
                TunisiaUtils.money(total.toPlainString())));
    }

    private void submit() {
        clearError(3);
        if (!validateStep1() || !validateStep2()) return;
        progressBar.setVisibility(View.VISIBLE);
        findViewById(R.id.btnSubmitReservation).setEnabled(false);

        String governorate = spinnerGovernorate.getSelectedItemPosition() == 0
                ? "" : spinnerGovernorate.getSelectedItem().toString();
        String city = spinnerCity.getSelectedItemPosition() == 0
                ? "" : spinnerCity.getSelectedItem().toString();
        String phone = TunisiaUtils.normalizePhone(UiUtils.text(editPhone));

        ReservationRequest request = new ReservationRequest(
                vehicleId, startDate, endDate,
                UiUtils.text(editName), phone, UiUtils.text(editEmail),
                UiUtils.text(editNote), governorate, city
        );
        ApiClient.api().createReservation(request).enqueue(new SimpleCallback<Reservation>(
                reservation -> {
                    progressBar.setVisibility(View.GONE);
                    findViewById(R.id.btnSubmitReservation).setEnabled(true);
                    if (reservation == null) {
                        showError(3, R.string.error_generic);
                        return;
                    }
                    if (reservation.guest_access_token != null
                            && !reservation.guest_access_token.isEmpty()) {
                        // Shown once by the server; keep it on this device only.
                        session.saveGuestCredentials(reservation.reference,
                                reservation.guest_access_token);
                    }
                    showSentDialog(reservation);
                },
                message -> {
                    progressBar.setVisibility(View.GONE);
                    findViewById(R.id.btnSubmitReservation).setEnabled(true);
                    errorViews[2].setText(message);
                    errorViews[2].setVisibility(View.VISIBLE);
                }
        ));
    }

    private void showSentDialog(Reservation reservation) {
        boolean logged = session.isLoggedIn();
        boolean guestCredentials = !logged && reservation.guest_access_token != null
                && !reservation.guest_access_token.isEmpty();
        String message = getString(logged
                ? R.string.reservation_sent_client : R.string.reservation_sent_guest);
        if (guestCredentials) {
            message += "\n\n" + getString(R.string.calendar_guest_credentials_message,
                    reservation.reference, reservation.guest_access_token);
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(R.string.reservation_sent_title)
                .setMessage(message)
                .setCancelable(false)
                .setPositiveButton(guestCredentials ? R.string.calendar_guest_open
                        : logged ? R.string.track_request : R.string.close,
                        (dialog, which) -> {
                            if (guestCredentials) {
                                startActivity(new Intent(this, CalendarActivity.class));
                            } else if (logged) {
                                startActivity(new Intent(this, MyReservationsActivity.class));
                            } else {
                                startActivity(new Intent(this, LoginActivity.class));
                            }
                            finish();
                        });
        builder.show();
    }
}
