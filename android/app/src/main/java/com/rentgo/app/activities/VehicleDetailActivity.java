package com.rentgo.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.rentgo.app.R;
import com.rentgo.app.adapters.ImagePagerAdapter;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.AgencySettings;
import com.rentgo.app.models.Vehicle;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.StatusViews;
import com.rentgo.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.List;

public class VehicleDetailActivity extends AppCompatActivity {
    private int vehicleId;
    private String startDate;
    private String endDate;
    private ViewPager2 viewPager;
    private TextView imageCounter;
    private TextView nameView;
    private TextView categoryView;
    private TextView priceView;
    private TextView descriptionView;
    private TextView specsView;
    private TextView statusView;
    private TextView conditionsView;
    private TextView estimateDays;
    private TextView estimateTotal;
    private ProgressBar progressBar;
    private View errorBanner;
    private MaterialButton reserveButton;
    private Vehicle vehicle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_vehicle_detail);
        UiUtils.setupToolbar(this, findViewById(R.id.toolbarDetail),
                getString(R.string.vehicle_detail_title));

        vehicleId = getIntent().getIntExtra(Constants.EXTRA_VEHICLE_ID, 0);
        startDate = getIntent().getStringExtra(Constants.EXTRA_START_DATE);
        endDate = getIntent().getStringExtra(Constants.EXTRA_END_DATE);

        viewPager = findViewById(R.id.viewPagerImages);
        imageCounter = findViewById(R.id.textImageCounter);
        nameView = findViewById(R.id.textDetailName);
        categoryView = findViewById(R.id.textDetailCategory);
        priceView = findViewById(R.id.textDetailPrice);
        descriptionView = findViewById(R.id.textDetailDescription);
        specsView = findViewById(R.id.textDetailSpecs);
        statusView = findViewById(R.id.textDetailStatus);
        conditionsView = findViewById(R.id.textDetailConditions);
        estimateDays = findViewById(R.id.textEstimateDays);
        estimateTotal = findViewById(R.id.textEstimateTotal);
        progressBar = findViewById(R.id.progressBar);
        errorBanner = findViewById(R.id.errorBanner);
        reserveButton = findViewById(R.id.btnReserve);

        viewPager.setAdapter(new ImagePagerAdapter(new ArrayList<>()));
        viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updateCounter(position);
            }
        });

        reserveButton.setEnabled(false);
        reserveButton.setOnClickListener(v -> {
            if (vehicle == null) return;
            Intent intent = new Intent(this, ReservationFormActivity.class);
            putReservationExtras(intent);
            startActivity(intent);
        });
        errorBanner.findViewById(R.id.btnRetry).setOnClickListener(v -> {
            loadVehicle();
            loadConditions();
        });

        loadVehicle();
        loadConditions();
    }

    private void putReservationExtras(Intent intent) {
        intent.putExtra(Constants.EXTRA_VEHICLE_ID, vehicle.id);
        intent.putExtra(Constants.EXTRA_VEHICLE_NAME, vehicle.displayName());
        intent.putExtra(Constants.EXTRA_DAILY_PRICE, vehicle.daily_price);
        if (startDate != null) {
            intent.putExtra(Constants.EXTRA_START_DATE, startDate);
            intent.putExtra(Constants.EXTRA_END_DATE, endDate);
        }
    }

    private void updateCounter(int position) {
        int count = viewPager.getAdapter() == null ? 0 : viewPager.getAdapter().getItemCount();
        imageCounter.setText(getString(R.string.image_counter, position + 1, Math.max(count, 1)));
    }

    private void loadVehicle() {
        progressBar.setVisibility(View.VISIBLE);
        errorBanner.setVisibility(View.GONE);
        ApiClient.api().vehicle(vehicleId).enqueue(new SimpleCallback<Vehicle>(
                data -> {
                    progressBar.setVisibility(View.GONE);
                    if (data == null) {
                        showError();
                        return;
                    }
                    vehicle = data;
                    nameView.setText(data.displayName());
                    categoryView.setText(data.category_display == null
                            ? "—" : data.category_display);
                    priceView.setText(getString(R.string.price_per_day, UiUtils.money(data.daily_price)));
                    descriptionView.setText(data.description == null || data.description.isEmpty()
                            ? getString(R.string.no_description) : data.description);
                    specsView.setText(
                            (data.category_display == null ? "—" : data.category_display)
                                    + " · " + data.seats + " " + getString(R.string.seats_short)
                                    + "\n" + nullToDash(data.transmission_display)
                                    + " · " + nullToDash(data.fuel_display)
                    );
                    StatusViews.availability(statusView, data.availableNow());
                    ((TextView) findViewById(R.id.textDetailTransmission))
                            .setText(nullToDash(data.transmission_display));
                    ((TextView) findViewById(R.id.textDetailFuel))
                            .setText(nullToDash(data.fuel_display));
                    ((TextView) findViewById(R.id.textDetailCapacity))
                            .setText(data.seats + " " + getString(R.string.seats_short));
                    ((TextView) findViewById(R.id.textDetailEquipment)).setText("—");

                    List<com.rentgo.app.models.VehicleImage> images = data.images == null
                            ? new ArrayList<>() : data.images;
                    viewPager.setAdapter(new ImagePagerAdapter(images));
                    updateCounter(viewPager.getCurrentItem());
                    showEstimate();
                    reserveButton.setEnabled(true);
                },
                message -> {
                    progressBar.setVisibility(View.GONE);
                    showError();
                }
        ));
    }

    private void loadConditions() {
        ApiClient.api().agencySettings().enqueue(new SimpleCallback<AgencySettings>(
                settings -> {
                    if (settings == null) return;
                    String text = settings.conditions_text;
                    conditionsView.setText(text == null || text.trim().isEmpty()
                            ? getString(R.string.conditions_empty) : text.trim());
                },
                message -> conditionsView.setText(R.string.conditions_empty)
        ));
    }

    private void showEstimate() {
        if (vehicle == null || startDate == null || endDate == null) return;
        try {
            int days = DateUtils.daysBetween(startDate, endDate);
            if (days < 1) return;
            java.math.BigDecimal total = vehicle.priceValue()
                    .multiply(java.math.BigDecimal.valueOf(days));
            estimateDays.setText(getString(R.string.estimate_line, days,
                    UiUtils.money(vehicle.daily_price)));
            estimateTotal.setText(getString(R.string.total_price,
                    com.rentgo.app.utils.TunisiaUtils.money(total.toPlainString())));
            estimateTotal.setVisibility(View.VISIBLE);
        } catch (Exception ignored) {
            estimateDays.setText(R.string.estimate_hint);
        }
    }

    private void showError() {
        ((TextView) errorBanner.findViewById(R.id.textErrorMessage))
                .setText(R.string.error_server_title);
        errorBanner.findViewById(R.id.btnRetry).setOnClickListener(v -> {
            loadVehicle();
            loadConditions();
        });
        errorBanner.setVisibility(View.VISIBLE);
    }

    private String nullToDash(String value) {
        return value == null || value.trim().isEmpty() ? "—" : value;
    }
}
