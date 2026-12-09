package com.rentgo.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.rentgo.app.R;
import com.rentgo.app.adapters.VehicleAdapter;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.AgencySettings;
import com.rentgo.app.models.Vehicle;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.NavigationHelper;
import com.rentgo.app.utils.SessionManager;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.TunisiaUtils;
import com.rentgo.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class HomeActivity extends AppCompatActivity {
    private TextView textGreeting;
    private TextView textAgencyName;
    private TextView textAgencyLocation;
    private TextView textStartDate;
    private TextView textEndDate;
    private Spinner spinnerCategory;
    private RecyclerView recyclerFeatured;
    private View loadingState;
    private View emptyState;
    private View errorBanner;
    private SessionManager session;
    private AgencySettings agency;
    private String startDate;
    private String endDate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        MaterialToolbar toolbar = findViewById(R.id.toolbarHome);
        setSupportActionBar(toolbar);
        toolbar.setTitle(R.string.app_name);

        textGreeting = findViewById(R.id.textGreeting);
        textAgencyName = findViewById(R.id.textAgencyName);
        textAgencyLocation = findViewById(R.id.textAgencyLocation);
        textStartDate = findViewById(R.id.textStartDate);
        textEndDate = findViewById(R.id.textEndDate);
        spinnerCategory = findViewById(R.id.spinnerHomeCategory);
        recyclerFeatured = findViewById(R.id.recyclerFeatured);
        loadingState = findViewById(R.id.loadingState);
        emptyState = findViewById(R.id.emptyState);
        errorBanner = findViewById(R.id.errorBanner);
        session = new SessionManager(this);

        if (session.isLoggedIn() && session.getUser() != null) {
            textGreeting.setText(getString(R.string.greeting_client,
                    session.getUser().displayName()));
        } else {
            textGreeting.setText(R.string.greeting_guest);
        }

        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        NavigationHelper.attach(this, bottomNav, NavigationHelper.TAB_HOME);

        recyclerFeatured.setLayoutManager(
                new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false));
        spinnerCategory.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                loadFeatured();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        textStartDate.setOnClickListener(v -> pickStartDate());
        textEndDate.setOnClickListener(v -> pickEndDate());

        findViewById(R.id.btnHomeSearch).setOnClickListener(v -> openCatalogue());
        findViewById(R.id.btnHomeCalendar).setOnClickListener(
                v -> startActivity(new Intent(this, CalendarActivity.class)));
        findViewById(R.id.btnCatalog).setOnClickListener(v -> openCatalogue());
        findViewById(R.id.btnCallAgency).setOnClickListener(
                v -> TunisiaUtils.callAgency(this, agencyPhone()));
        findViewById(R.id.btnWhatsAppAgency).setOnClickListener(
                v -> TunisiaUtils.openWhatsApp(this, agencyPhone()));
        errorBanner.findViewById(R.id.btnRetry).setOnClickListener(v -> {
            loadAgency();
            loadFeatured();
        });

        showAgencyFallback();
        loadAgency();
        loadFeatured();
    }

    private String agencyPhone() {
        if (agency == null) return Constants.DEFAULT_AGENCY_PHONE;
        if (agency.whatsapp != null && !agency.whatsapp.trim().isEmpty()) return agency.whatsapp;
        return agency.phone == null ? "" : agency.phone;
    }

    private void showAgencyFallback() {
        textAgencyName.setText(Constants.DEFAULT_AGENCY_NAME);
        textAgencyLocation.setText(getString(R.string.agency_unknown_location));
    }

    private void loadAgency() {
        ApiClient.api().agencySettings().enqueue(new SimpleCallback<AgencySettings>(
                settings -> {
                    if (settings == null) return;
                    agency = settings;
                    textAgencyName.setText(settings.name == null
                            ? Constants.DEFAULT_AGENCY_NAME : settings.name);
                    textAgencyLocation.setText(settings.locationLine());
                },
                message -> {
                    // Keep the offline-friendly default; the catalogue still works.
                    showAgencyFallback();
                }
        ));
    }

    private void pickStartDate() {
        DateUtils.pickDate(this, startDate, date -> {
            startDate = DateUtils.format(date);
            textStartDate.setText(DateUtils.toFrench(startDate));
            if (endDate != null && endDate.compareTo(startDate) <= 0) {
                endDate = null;
                textEndDate.setText("");
            }
            loadFeatured();
        });
    }

    private void pickEndDate() {
        if (startDate == null) {
            Toast.makeText(this, R.string.choose_start_date_first, Toast.LENGTH_SHORT).show();
            pickStartDate();
            return;
        }
        DateUtils.pickDate(this, endDate, date -> {
            if (DateUtils.format(date).compareTo(startDate) <= 0) {
                Toast.makeText(this, R.string.error_end_date, Toast.LENGTH_SHORT).show();
                return;
            }
            endDate = DateUtils.format(date);
            textEndDate.setText(DateUtils.toFrench(endDate));
            loadFeatured();
        });
    }

    private void openCatalogue() {
        Intent intent = new Intent(this, CatalogueActivity.class);
        String category = Constants.categoryCode(spinnerCategory.getSelectedItemPosition());
        if (category != null) intent.putExtra(Constants.EXTRA_CATEGORY, category);
        if (startDate != null) intent.putExtra(Constants.EXTRA_START_DATE, startDate);
        if (endDate != null) intent.putExtra(Constants.EXTRA_END_DATE, endDate);
        startActivity(intent);
    }

    private void loadFeatured() {
        StateViews.loading(loadingState, emptyState, errorBanner);
        Map<String, String> filters = new HashMap<>();
        String category = Constants.categoryCode(spinnerCategory.getSelectedItemPosition());
        if (category != null) filters.put("category", category);
        if (startDate != null && endDate != null) {
            filters.put("start_date", startDate);
            filters.put("end_date", endDate);
        }

        ApiClient.api().listVehicles(filters).enqueue(new SimpleCallback<List<Vehicle>>(
                vehicles -> {
                    List<Vehicle> data = vehicles == null
                            ? new ArrayList<>() : new ArrayList<>(vehicles);
                    if (data.size() > 5) data = data.subList(0, 5);
                    if (data.isEmpty()) {
                        StateViews.empty(loadingState, emptyState, errorBanner,
                                getString(R.string.empty_no_cars), v -> openCatalogue());
                        recyclerFeatured.setAdapter(new VehicleAdapter(
                                Collections.emptyList(), vehicle -> { }));
                        return;
                    }
                    StateViews.content(loadingState, emptyState, errorBanner);
                    recyclerFeatured.setAdapter(new VehicleAdapter(data, vehicle -> {
                        Intent intent = new Intent(this, VehicleDetailActivity.class);
                        intent.putExtra(Constants.EXTRA_VEHICLE_ID, vehicle.id);
                        if (startDate != null) {
                            intent.putExtra(Constants.EXTRA_START_DATE, startDate);
                            intent.putExtra(Constants.EXTRA_END_DATE, endDate);
                        }
                        startActivity(intent);
                    }));
                },
                message -> {
                    StateViews.error(loadingState, emptyState, errorBanner,
                            getString(R.string.error_server_title), v -> {
                                loadAgency();
                                loadFeatured();
                            });
                    recyclerFeatured.setAdapter(new VehicleAdapter(
                            Collections.emptyList(), vehicle -> { }));
                }
        ));
    }
}
