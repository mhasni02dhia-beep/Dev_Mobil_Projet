package com.rentgo.app.admin;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.rentgo.app.R;
import com.rentgo.app.adapters.AdminReservationAdapter;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.Rental;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.NavigationHelper;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdminReservationsActivity extends AppCompatActivity {
    private RecyclerView recycler;
    private SwipeRefreshLayout swipeRefresh;
    private View loadingState;
    private View emptyState;
    private View errorBanner;
    private int filter = 0; // 0 = pending, 1 = confirmed, 2 = all

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_reservations);
        MaterialToolbar toolbar = findViewById(R.id.toolbarAdminReservations);
        setSupportActionBar(toolbar);
        toolbar.setTitle(R.string.admin_reservations_title);

        recycler = findViewById(R.id.recyclerAdminReservations);
        swipeRefresh = findViewById(R.id.swipeRefreshAdmin);
        loadingState = findViewById(R.id.loadingState);
        emptyState = findViewById(R.id.emptyState);
        errorBanner = findViewById(R.id.errorBanner);
        recycler.setLayoutManager(new LinearLayoutManager(this));

        BottomNavigationView nav = findViewById(R.id.adminBottomNav);
        NavigationHelper.attachAdmin(this, nav, 2);

        findViewById(R.id.btnAdminOpenCalendar).setOnClickListener(
                v -> startActivity(new Intent(this, AdminCalendarActivity.class)));
        swipeRefresh.setOnRefreshListener(this::load);
        ((ChipGroup) findViewById(R.id.chipGroupAdminReservations))
                .setOnCheckedChangeListener((group, checkedId) -> {
                    if (checkedId == R.id.chipAdminPending) filter = 0;
                    else if (checkedId == R.id.chipAdminConfirmed) filter = 1;
                    else filter = 2;
                    load();
                });

        load();
    }

    private void load() {
        StateViews.loading(loadingState, emptyState, errorBanner);
        Map<String, String> filters = new HashMap<>();
        if (filter == 0) filters.put("status", Constants.STATUS_PENDING);
        else if (filter == 1) filters.put("status", Constants.STATUS_CONFIRMED);

        ApiClient.api().adminReservations(filters)
                .enqueue(new SimpleCallback<List<Reservation>>(
                        reservations -> {
                            swipeRefresh.setRefreshing(false);
                            List<Reservation> data = reservations == null
                                    ? new ArrayList<>() : new ArrayList<>(reservations);
                            if (data.isEmpty()) {
                                StateViews.empty(loadingState, emptyState, errorBanner,
                                        getString(R.string.no_admin_reservations),
                                        v -> load());
                                ((MaterialButton) emptyState.findViewById(R.id.btnEmptyAction))
                                        .setText(R.string.retry);
                            } else {
                                StateViews.content(loadingState, emptyState, errorBanner);
                            }
                            recycler.setAdapter(new AdminReservationAdapter(
                                    data, new ReservationActions()));
                        },
                        message -> {
                            swipeRefresh.setRefreshing(false);
                            StateViews.error(loadingState, emptyState, errorBanner,
                                    message, v -> load());
                            recycler.setAdapter(new AdminReservationAdapter(
                                    new ArrayList<>(), new ReservationActions()));
                        }
                ));
    }

    private class ReservationActions implements AdminReservationAdapter.AdminReservationActions {
        @Override
        public void onAccept(Reservation reservation) {
            confirmAccept(reservation);
        }

        @Override
        public void onReject(Reservation reservation) {
            confirmReject(reservation);
        }

        @Override
        public void onStart(Reservation reservation) {
            new AlertDialog.Builder(AdminReservationsActivity.this)
                    .setTitle(R.string.btn_start_rental)
                    .setMessage(R.string.start_rental_confirm)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.confirm,
                            (dialog, which) -> startRental(reservation.id))
                    .show();
        }

        @Override
        public void onReturn(Reservation reservation) {
            if (reservation.rental_id == null) return;
            new AlertDialog.Builder(AdminReservationsActivity.this)
                    .setTitle(R.string.btn_return_rental)
                    .setMessage(R.string.return_confirm)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.confirm,
                            (dialog, which) -> returnRental(reservation.rental_id))
                    .show();
        }

        @Override
        public void onClient(Reservation reservation) {
            Intent intent = new Intent(AdminReservationsActivity.this,
                    ClientInfoActivity.class);
            intent.putExtra(Constants.EXTRA_RESERVATION_ID, reservation.id);
            startActivity(intent);
        }
    }

    private void confirmAccept(Reservation reservation) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.btn_accept)
                .setMessage(R.string.accept_confirm)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm,
                        (dialog, which) -> accept(reservation.id))
                .show();
    }

    private void accept(int reservationId) {
        ApiClient.api().acceptReservation(reservationId)
                .enqueue(new SimpleCallback<Reservation>(
                        ignored -> {
                            android.widget.Toast.makeText(this, R.string.request_accepted,
                                    android.widget.Toast.LENGTH_SHORT).show();
                            load();
                        },
                        message -> new AlertDialog.Builder(this)
                                .setTitle(R.string.request_not_accepted)
                                .setMessage(getString(R.string.accept_conflict_hint)
                                        + "\n" + message)
                                .setPositiveButton(R.string.close, (dialog, which) -> load())
                                .show()
                ));
    }

    private void confirmReject(Reservation reservation) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_reject_note, null);
        TextInputEditText noteField = dialogView.findViewById(R.id.editRejectNote);
        new AlertDialog.Builder(this)
                .setTitle(R.string.btn_reject)
                .setView(dialogView)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.reject_confirm_button,
                        (dialog, which) -> {
                            Map<String, Object> body = new HashMap<>();
                            body.put("note", UiUtils.text(noteField));
                            reject(reservation.id, body);
                        })
                .show();
    }

    private void reject(int reservationId, Map<String, Object> body) {
        ApiClient.api().rejectReservation(reservationId, body)
                .enqueue(new SimpleCallback<Reservation>(
                        ignored -> {
                            android.widget.Toast.makeText(this, R.string.request_rejected,
                                    android.widget.Toast.LENGTH_SHORT).show();
                            load();
                        },
                        message -> android.widget.Toast.makeText(this, message,
                                android.widget.Toast.LENGTH_LONG).show()
                ));
    }

    private void startRental(int reservationId) {
        ApiClient.api().startRental(reservationId, new HashMap<>())
                .enqueue(new SimpleCallback<Rental>(
                        ignored -> {
                            android.widget.Toast.makeText(this, R.string.rental_started,
                                    android.widget.Toast.LENGTH_SHORT).show();
                            load();
                        },
                        message -> android.widget.Toast.makeText(this, message,
                                android.widget.Toast.LENGTH_LONG).show()
                ));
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
