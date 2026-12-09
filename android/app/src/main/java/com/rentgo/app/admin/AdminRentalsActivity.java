package com.rentgo.app.admin;

import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.rentgo.app.R;
import com.rentgo.app.adapters.RentalAdapter;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.Rental;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdminRentalsActivity extends AppCompatActivity {
    private RecyclerView recycler;
    private View loadingState;
    private View emptyState;
    private View errorBanner;
    private int filter = 0; // 0 = active, 1 = completed

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_rentals);
        MaterialToolbar toolbar = findViewById(R.id.toolbarAdminRentals);
        UiUtils.setupToolbar(this, toolbar, getString(R.string.admin_rentals_title));

        recycler = findViewById(R.id.recyclerRentals);
        loadingState = findViewById(R.id.loadingState);
        emptyState = findViewById(R.id.emptyState);
        errorBanner = findViewById(R.id.errorBanner);
        recycler.setLayoutManager(new LinearLayoutManager(this));

        ((ChipGroup) findViewById(R.id.chipGroupRentals))
                .setOnCheckedChangeListener((group, checkedId) -> {
                    filter = checkedId == R.id.chipCompletedRentals ? 1 : 0;
                    load();
                });

        load();
    }

    private void load() {
        StateViews.loading(loadingState, emptyState, errorBanner);
        Map<String, String> filters = new HashMap<>();
        filters.put("status", filter == 0 ? Constants.STATUS_ACTIVE
                : Constants.STATUS_COMPLETED);
        ApiClient.api().adminRentals(filters)
                .enqueue(new SimpleCallback<List<Rental>>(
                        rentals -> {
                            List<Rental> data = rentals == null
                                    ? new ArrayList<>() : new ArrayList<>(rentals);
                            if (data.isEmpty()) {
                                StateViews.empty(loadingState, emptyState, errorBanner,
                                        getString(filter == 0
                                                ? R.string.no_active_rentals
                                                : R.string.no_completed_rentals),
                                        v -> load());
                                ((MaterialButton) emptyState.findViewById(R.id.btnEmptyAction))
                                        .setText(R.string.retry);
                            } else {
                                StateViews.content(loadingState, emptyState, errorBanner);
                            }
                            recycler.setAdapter(new RentalAdapter(data, this::confirmReturn));
                        },
                        message -> {
                            StateViews.error(loadingState, emptyState, errorBanner,
                                    message, v -> load());
                            recycler.setAdapter(new RentalAdapter(
                                    new ArrayList<>(), rental -> { }));
                        }
                ));
    }

    private void confirmReturn(Rental rental) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.btn_return_rental)
                .setMessage(R.string.return_confirm)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> returnRental(rental.id))
                .show();
    }

    private void returnRental(int rentalId) {
        ApiClient.api().returnRental(rentalId, new HashMap<>())
                .enqueue(new SimpleCallback<Rental>(
                        ignored -> {
                            android.widget.Toast.makeText(this, R.string.rental_returned,
                                    android.widget.Toast.LENGTH_SHORT).show();
                            load();
                        },
                        message -> android.widget.Toast.makeText(this, message,
                                android.widget.Toast.LENGTH_LONG).show()
                ));
    }
}
