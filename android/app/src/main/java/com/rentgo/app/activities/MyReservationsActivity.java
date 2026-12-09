package com.rentgo.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.chip.ChipGroup;
import com.rentgo.app.R;
import com.rentgo.app.adapters.ReservationAdapter;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.NavigationHelper;
import com.rentgo.app.utils.SessionManager;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.TunisiaUtils;

import java.util.ArrayList;
import java.util.List;

public class MyReservationsActivity extends AppCompatActivity {
    private RecyclerView recycler;
    private SwipeRefreshLayout swipeRefresh;
    private View loadingState;
    private View emptyState;
    private View errorBanner;
    private SessionManager session;
    private List<Reservation> all = new ArrayList<>();
    private int filter = 0; // 0 = all, 1 = current, 2 = past

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_my_reservations);

        MaterialToolbar toolbar = findViewById(R.id.toolbarReservations);
        com.rentgo.app.utils.UiUtils.setupToolbar(this, toolbar,
                getString(R.string.my_reservations_title));

        recycler = findViewById(R.id.recyclerReservations);
        swipeRefresh = findViewById(R.id.swipeRefreshReservations);
        loadingState = findViewById(R.id.loadingState);
        emptyState = findViewById(R.id.emptyState);
        errorBanner = findViewById(R.id.errorBanner);
        session = new SessionManager(this);

        if (!session.isLoggedIn()) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        NavigationHelper.attach(this, bottomNav, NavigationHelper.TAB_RESERVATIONS);

        recycler.setLayoutManager(new LinearLayoutManager(this));
        findViewById(R.id.btnOpenCalendar).setOnClickListener(
                v -> startActivity(new Intent(this, CalendarActivity.class)));
        swipeRefresh.setOnRefreshListener(this::load);
        ((ChipGroup) findViewById(R.id.chipGroupReservations)).setOnCheckedChangeListener(
                (group, checkedId) -> {
                    if (checkedId == R.id.chipCurrentReservations) filter = 1;
                    else if (checkedId == R.id.chipPastReservations) filter = 2;
                    else filter = 0;
                    applyFilter();
                });

        load();
    }

    private void load() {
        StateViews.loading(loadingState, emptyState, errorBanner);
        ApiClient.api().myReservations().enqueue(new SimpleCallback<List<Reservation>>(
                reservations -> {
                    swipeRefresh.setRefreshing(false);
                    all = reservations == null ? new ArrayList<>() : new ArrayList<>(reservations);
                    applyFilter();
                },
                message -> {
                    swipeRefresh.setRefreshing(false);
                    StateViews.error(loadingState, emptyState, errorBanner,
                            getString(R.string.error_server_title), v -> load());
                    recycler.setAdapter(new ReservationAdapter(
                            new ArrayList<>(), new ReservationActions()));
                }
        ));
    }

    private void applyFilter() {
        List<Reservation> data = new ArrayList<>();
        for (Reservation reservation : all) {
            String status = reservation.status;
            boolean current = Constants.STATUS_PENDING.equals(status)
                    || Constants.STATUS_CONFIRMED.equals(status)
                    || Constants.STATUS_IN_PROGRESS.equals(status);
            if (filter == 0 || (filter == 1 && current) || (filter == 2 && !current)) {
                data.add(reservation);
            }
        }
        if (data.isEmpty()) {
            StateViews.empty(loadingState, emptyState, errorBanner,
                    filter == 0 ? getString(R.string.empty_no_reservations)
                            : getString(R.string.empty_list),
                    v -> startActivity(new Intent(this, CatalogueActivity.class)));
            emptyState.findViewById(R.id.btnEmptyAction).setVisibility(
                    filter == 0 ? View.VISIBLE : View.GONE);
            recycler.setAdapter(new ReservationAdapter(data, new ReservationActions()));
            return;
        }
        StateViews.content(loadingState, emptyState, errorBanner);
        recycler.setAdapter(new ReservationAdapter(data, new ReservationActions()));
    }

    private class ReservationActions implements ReservationAdapter.ReservationActions {
        @Override
        public void onCancel(Reservation reservation) {
            new AlertDialog.Builder(MyReservationsActivity.this)
                    .setTitle(R.string.btn_cancel_reservation)
                    .setMessage(R.string.cancel_reservation_confirm)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.confirm, (dialog, which) -> cancel(reservation))
                    .show();
        }

        @Override
        public void onView(Reservation reservation) {
            showDetails(reservation);
        }
    }

    private void cancel(Reservation reservation) {
        ApiClient.api().cancelReservation(reservation.id).enqueue(new SimpleCallback<Reservation>(
                updated -> {
                    android.widget.Toast.makeText(this, R.string.reservation_cancelled,
                            android.widget.Toast.LENGTH_SHORT).show();
                    load();
                },
                message -> android.widget.Toast.makeText(this, message,
                        android.widget.Toast.LENGTH_LONG).show()
        ));
    }

    private void showDetails(Reservation reservation) {
        StringBuilder details = new StringBuilder();
        details.append(getString(R.string.reservation_vehicle_label)).append(" : ")
                .append(reservation.vehicleName()).append("\n")
                .append(getString(R.string.when_label)).append(" : ")
                .append(DateUtils.toFrench(reservation.start_date)).append(" → ")
                .append(DateUtils.toFrench(reservation.end_date)).append("\n")
                .append(getString(R.string.days_count, reservation.duration_days)).append("\n")
                .append(getString(R.string.total_price,
                        TunisiaUtils.money(reservation.total_price))).append("\n")
                .append(getString(R.string.status_label)).append(" : ")
                .append(reservation.status_display == null
                        ? reservation.status : reservation.status_display);
        if (reservation.admin_note != null && !reservation.admin_note.trim().isEmpty()) {
            details.append("\n").append(getString(R.string.admin_note_label)).append(" : ")
                    .append(reservation.admin_note);
        }
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.reservation_number, reservation.id))
                .setMessage(details.toString())
                .setPositiveButton(R.string.close, null)
                .show();
    }
}
