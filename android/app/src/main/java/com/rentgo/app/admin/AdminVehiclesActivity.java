package com.rentgo.app.admin;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.rentgo.app.R;
import com.rentgo.app.adapters.AdminVehicleAdapter;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.Vehicle;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.NavigationHelper;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class AdminVehiclesActivity extends AppCompatActivity {
    private RecyclerView recycler;
    private TextInputEditText searchField;
    private View loadingState;
    private View emptyState;
    private View errorBanner;
    private List<Vehicle> allVehicles = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_vehicles);
        MaterialToolbar toolbar = findViewById(R.id.toolbarAdminVehicles);
        setSupportActionBar(toolbar);
        toolbar.setTitle(R.string.admin_vehicles_title);

        recycler = findViewById(R.id.recyclerAdminVehicles);
        searchField = findViewById(R.id.editVehicleSearch);
        loadingState = findViewById(R.id.loadingState);
        emptyState = findViewById(R.id.emptyState);
        errorBanner = findViewById(R.id.errorBanner);
        recycler.setLayoutManager(new LinearLayoutManager(this));

        BottomNavigationView nav = findViewById(R.id.adminBottomNav);
        NavigationHelper.attachAdmin(this, nav, 1);

        findViewById(R.id.fabAddVehicle).setOnClickListener(v ->
                startActivity(new Intent(this, AdminVehicleFormActivity.class)));
        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                applyFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        load();
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private void load() {
        StateViews.loading(loadingState, emptyState, errorBanner);
        ApiClient.api().listVehicles(new HashMap<>())
                .enqueue(new SimpleCallback<List<Vehicle>>(
                        vehicles -> {
                            allVehicles = vehicles == null
                                    ? new ArrayList<>() : new ArrayList<>(vehicles);
                            applyFilter();
                        },
                        message -> StateViews.error(loadingState, emptyState, errorBanner,
                                message, v -> load())
                ));
    }

    private void applyFilter() {
        String query = UiUtils.text(searchField).toLowerCase(Locale.getDefault());
        List<Vehicle> data = new ArrayList<>();
        for (Vehicle vehicle : allVehicles) {
            String label = vehicle.displayName().toLowerCase(Locale.getDefault());
            if (label.contains(query)) data.add(vehicle);
        }
        if (data.isEmpty()) {
            StateViews.empty(loadingState, emptyState, errorBanner,
                    getString(R.string.no_vehicles),
                    v -> startActivity(new Intent(this, AdminVehicleFormActivity.class)));
            ((MaterialButton) emptyState.findViewById(R.id.btnEmptyAction))
                    .setText(R.string.add_vehicle);
            recycler.setAdapter(new AdminVehicleAdapter(data, new VehicleActions()));
            return;
        }
        StateViews.content(loadingState, emptyState, errorBanner);
        recycler.setAdapter(new AdminVehicleAdapter(data, new VehicleActions()));
    }

    private void patch(int vehicleId, String field, Object value, int successMessage) {
        Map<String, Object> patch = new HashMap<>();
        patch.put(field, value);
        ApiClient.api().patchVehicle(vehicleId, patch)
                .enqueue(new SimpleCallback<Vehicle>(
                        ignored -> {
                            android.widget.Toast.makeText(this, successMessage,
                                    android.widget.Toast.LENGTH_SHORT).show();
                            load();
                        },
                        message -> android.widget.Toast.makeText(this, message,
                                android.widget.Toast.LENGTH_LONG).show()
                ));
    }

    private class VehicleActions implements AdminVehicleAdapter.AdminVehicleActions {
        @Override
        public void onEdit(Vehicle vehicle) {
            Intent intent = new Intent(AdminVehiclesActivity.this,
                    AdminVehicleFormActivity.class);
            intent.putExtra(Constants.EXTRA_VEHICLE_ID, vehicle.id);
            startActivity(intent);
        }

        @Override
        public void onToggleActive(Vehicle vehicle) {
            patch(vehicle.id, "is_active", !vehicle.is_active, R.string.vehicle_updated);
        }

        @Override
        public void onArchive(Vehicle vehicle) {
            new AlertDialog.Builder(AdminVehiclesActivity.this)
                    .setTitle(R.string.btn_archive_vehicle)
                    .setMessage(R.string.archive_vehicle_confirm)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.confirm,
                            (dialog, which) -> patch(vehicle.id, "is_archived", true,
                                    R.string.vehicle_updated))
                    .show();
        }

        @Override
        public void onDelete(Vehicle vehicle) {
            new AlertDialog.Builder(AdminVehiclesActivity.this)
                    .setTitle(R.string.hard_delete)
                    .setMessage(R.string.hard_delete_vehicle_confirm)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.confirm, (dialog, which) ->
                            ApiClient.api().deleteVehicle(vehicle.id).enqueue(new SimpleCallback<Void>(
                                    ignored -> {
                                        android.widget.Toast.makeText(AdminVehiclesActivity.this,
                                                R.string.vehicle_deleted_or_archived, android.widget.Toast.LENGTH_SHORT).show();
                                        load();
                                    },
                                    message -> android.widget.Toast.makeText(AdminVehiclesActivity.this,
                                            message, android.widget.Toast.LENGTH_LONG).show()
                            )))
                    .show();
        }

        @Override
        public void onPhotos(Vehicle vehicle) {
            Intent intent = new Intent(AdminVehiclesActivity.this, AdminPhotosActivity.class);
            intent.putExtra(Constants.EXTRA_VEHICLE_ID, vehicle.id);
            intent.putExtra(Constants.EXTRA_VEHICLE_NAME, vehicle.displayName());
            startActivity(intent);
        }
    }
}
