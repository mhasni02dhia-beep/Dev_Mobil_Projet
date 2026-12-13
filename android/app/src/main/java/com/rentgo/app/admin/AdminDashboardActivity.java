package com.rentgo.app.admin;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.gson.JsonObject;
import com.rentgo.app.R;
import com.rentgo.app.activities.LoginActivity;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.DashboardStats;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.NavigationHelper;
import com.rentgo.app.utils.SessionManager;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.StatusViews;
import com.rentgo.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AdminDashboardActivity extends AppCompatActivity {
    private SessionManager session;
    private View loadingState;
    private View emptyState;
    private View errorBanner;
    private LinearLayout recentContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_dashboard);
        MaterialToolbar toolbar = findViewById(R.id.toolbarAdmin);
        setSupportActionBar(toolbar);
        toolbar.setTitle(R.string.admin_dashboard_title);

        session = new SessionManager(this);
        if (!session.isManager()) {
            startActivity(new Intent(this, AdminLoginActivity.class));
            finish();
            return;
        }

        loadingState = findViewById(R.id.loadingState);
        emptyState = findViewById(R.id.emptyState);
        errorBanner = findViewById(R.id.errorBanner);
        recentContainer = findViewById(R.id.recentRequestsContainer);

        ((TextView) findViewById(R.id.textDashboardDate)).setText(
                getString(R.string.admin_today, DateUtils.toFrench(DateUtils.today())));

        BottomNavigationView nav = findViewById(R.id.adminBottomNav);
        NavigationHelper.attachAdmin(this, nav, 0);

        findViewById(R.id.btnSeeRequests).setOnClickListener(v ->
                startActivity(new Intent(this, AdminReservationsActivity.class)));
        findViewById(R.id.btnViewAllRequests).setOnClickListener(v ->
                startActivity(new Intent(this, AdminReservationsActivity.class)));
        findViewById(R.id.btnAdminCalendar).setOnClickListener(v ->
                startActivity(new Intent(this, AdminCalendarActivity.class)));
        findViewById(R.id.btnAdminClients).setOnClickListener(v ->
                startActivity(new Intent(this, AdminClientsActivity.class)));
        findViewById(R.id.btnAdminLogs).setOnClickListener(v ->
                startActivity(new Intent(this, AdminLogsActivity.class)));
        findViewById(R.id.btnAdminTransactions).setOnClickListener(v ->
                startActivity(new Intent(this, AdminTransactionsActivity.class)));
        findViewById(R.id.btnAdminTechnical).setOnClickListener(v ->
                startActivity(new Intent(this, AdminTechnicalMaintenanceActivity.class)));
        findViewById(R.id.btnAdminSettings).setOnClickListener(v ->
                startActivity(new Intent(this, AdminSettingsActivity.class)));
        findViewById(R.id.btnAddVehicle).setOnClickListener(v ->
                startActivity(new Intent(this, AdminVehicleFormActivity.class)));
        findViewById(R.id.btnActiveRentals).setOnClickListener(v ->
                startActivity(new Intent(this, AdminRentalsActivity.class)));
        findViewById(R.id.btnExpirePending).setOnClickListener(v -> confirmExpire());
        findViewById(R.id.btnAdminLogout).setOnClickListener(v -> logout());
        applyRoleVisibility();

        loadStats();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (session != null && session.isManager()) loadStats();
    }

    private void applyRoleVisibility() {
        int visibility = session.isAdmin() ? View.VISIBLE : View.GONE;
        int[] adminOnlyButtons = {
                R.id.btnAdminClients,
                R.id.btnAdminLogs,
                R.id.btnAdminTransactions,
                R.id.btnAdminSettings,
                R.id.btnExpirePending
        };
        for (int id : adminOnlyButtons) findViewById(id).setVisibility(visibility);
    }

    private void loadStats() {
        ApiClient.api().dashboard().enqueue(new SimpleCallback<DashboardStats>(
                stats -> {
                    if (stats == null) return;
                    ((TextView) findViewById(R.id.textPendingCount)).setText(
                            String.valueOf(stats.pending_reservations));
                    ((TextView) findViewById(R.id.textConfirmedCount)).setText(
                            String.valueOf(stats.confirmed_reservations));
                    ((TextView) findViewById(R.id.textCarsCount)).setText(
                            String.valueOf(stats.vehicles));
                    ((TextView) findViewById(R.id.textActiveCount)).setText(
                            String.valueOf(stats.active_rentals));
                    loadRecentRequests();
                },
                message -> StateViews.error(loadingState, emptyState, errorBanner,
                        message, v -> loadStats())
        ));
    }

    private void loadRecentRequests() {
        StateViews.loading(loadingState, emptyState, errorBanner);
        Map<String, String> filters = new HashMap<>();
        filters.put("status", Constants.STATUS_PENDING);
        ApiClient.api().adminReservations(filters).enqueue(new SimpleCallback<List<Reservation>>(
                reservations -> {
                    List<Reservation> data = reservations == null
                            ? new ArrayList<>() : new ArrayList<>(reservations);
                    if (data.size() > 3) data = data.subList(0, 3);
                    renderRecent(data);
                },
                message -> StateViews.error(loadingState, emptyState, errorBanner,
                        message, v -> loadRecentRequests())
        ));
    }

    private void renderRecent(List<Reservation> data) {
        recentContainer.removeAllViews();
        if (data.isEmpty()) {
            StateViews.empty(loadingState, emptyState, errorBanner,
                    getString(R.string.no_pending_requests),
                    v -> startActivity(new Intent(this, AdminReservationsActivity.class)));
            ((MaterialButton) emptyState.findViewById(R.id.btnEmptyAction))
                    .setText(R.string.admin_see_requests);
            return;
        }
        StateViews.content(loadingState, emptyState, errorBanner);
        LayoutInflater inflater = LayoutInflater.from(this);
        for (Reservation reservation : data) {
            View row = inflater.inflate(R.layout.item_admin_recent_reservation,
                    recentContainer, false);
            String client = reservation.customer_name == null
                    || reservation.customer_name.trim().isEmpty()
                    ? getString(R.string.guest_reservation) : reservation.customer_name;
            ((TextView) row.findViewById(R.id.textRecentClient)).setText(client);
            ((TextView) row.findViewById(R.id.textRecentVehicle))
                    .setText(reservation.vehicleName());
            ((TextView) row.findViewById(R.id.textRecentDate)).setText(
                    DateUtils.toFrench(reservation.start_date) + " → "
                            + DateUtils.toFrench(reservation.end_date));
            StatusViews.apply((TextView) row.findViewById(R.id.textRecentStatus),
                    reservation.status);
            row.setOnClickListener(v -> {
                Intent intent = new Intent(this, ClientInfoActivity.class);
                intent.putExtra(Constants.EXTRA_RESERVATION_ID, reservation.id);
                startActivity(intent);
            });
            recentContainer.addView(row);
        }
    }

    private void confirmExpire() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.btn_expire_pending)
                .setMessage(R.string.expire_confirm)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> expirePending())
                .show();
    }

    private void expirePending() {
        ApiClient.api().expirePending().enqueue(new SimpleCallback<JsonObject>(
                result -> {
                    int count = result != null && result.has("expired")
                            ? result.get("expired").getAsInt() : 0;
                    Toast.makeText(this, getString(R.string.expired_count, count),
                            Toast.LENGTH_SHORT).show();
                    loadStats();
                },
                message -> Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        ));
    }

    private void logout() {
        ApiClient.api().logout().enqueue(new SimpleCallback<Void>(
                ignored -> {
                    session.clear();
                    startActivity(new Intent(this, LoginActivity.class));
                    finish();
                },
                message -> {
                    session.clear();
                    startActivity(new Intent(this, AdminLoginActivity.class));
                    finish();
                }
        ));
    }
}
