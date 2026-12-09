package com.rentgo.app.admin;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.rentgo.app.R;
import com.rentgo.app.adapters.AdminReservationAdapter;
import com.rentgo.app.adapters.CalendarDayAdapter;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.Rental;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.models.Vehicle;
import com.rentgo.app.utils.CalendarUtils;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.NavigationHelper;
import com.rentgo.app.utils.SimpleSpinnerListener;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** D1 — admin calendar with month/week/day views, filters and moderation actions. */
public class AdminCalendarActivity extends AppCompatActivity {
    private static final int MODE_MONTH = 0;
    private static final int MODE_WEEK = 1;
    private static final int MODE_DAY = 2;

    private int mode = MODE_MONTH;
    private Calendar anchor;
    private String selectedIso;
    private List<Reservation> all = new ArrayList<>();
    private List<Integer> vehicleIds = new ArrayList<>();

    private TextView textTitle;
    private TextView textRentalSummary;
    private TextView textDayTitle;
    private View weekdayHeader;
    private RecyclerView daysRecycler;
    private RecyclerView detailsRecycler;
    private Spinner spinnerVehicle;
    private Spinner spinnerStatus;
    private View loadingState;
    private View emptyState;
    private View errorBanner;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_calendar);
        MaterialToolbar toolbar = findViewById(R.id.toolbarAdminCalendar);
        UiUtils.setupToolbar(this, toolbar, getString(R.string.admin_calendar_title));
        BottomNavigationView nav = findViewById(R.id.adminBottomNav);
        NavigationHelper.attachAdmin(this, nav, 2);

        textTitle = findViewById(R.id.textAdminCalendarTitle);
        textRentalSummary = findViewById(R.id.textRentalSummary);
        textDayTitle = findViewById(R.id.textAdminDayTitle);
        weekdayHeader = findViewById(R.id.weekdayHeader);
        daysRecycler = findViewById(R.id.recyclerAdminCalendarDays);
        detailsRecycler = findViewById(R.id.recyclerAdminDayReservations);
        spinnerVehicle = findViewById(R.id.spinnerCalendarVehicle);
        spinnerStatus = findViewById(R.id.spinnerCalendarStatus);
        loadingState = findViewById(R.id.loadingState);
        emptyState = findViewById(R.id.emptyState);
        errorBanner = findViewById(R.id.errorBanner);

        anchor = CalendarUtils.calendar();
        selectedIso = DateUtils.today();

        daysRecycler.setLayoutManager(new GridLayoutManager(this, 7));
        detailsRecycler.setLayoutManager(new LinearLayoutManager(this));

        ((MaterialButtonToggleGroup) findViewById(R.id.toggleCalendarMode))
                .addOnButtonCheckedListener((group, checkedId, isChecked) -> {
                    if (!isChecked) return;
                    if (checkedId == R.id.btnCalendarMonth) mode = MODE_MONTH;
                    else if (checkedId == R.id.btnCalendarWeek) mode = MODE_WEEK;
                    else mode = MODE_DAY;
                    selectedIso = DateUtils.today();
                    load();
                });

        findViewById(R.id.btnAdminPrev).setOnClickListener(v -> movePeriod(-1));
        findViewById(R.id.btnAdminNext).setOnClickListener(v -> movePeriod(1));
        spinnerStatus.setOnItemSelectedListener(new SimpleSpinnerListener(this::load));
        loadVehicles();
        load();
    }

    private void loadVehicles() {
        ApiClient.api().listVehicles(new HashMap<>())
                .enqueue(new SimpleCallback<List<Vehicle>>(
                        vehicles -> {
                            List<String> labels = new ArrayList<>();
                            vehicleIds = new ArrayList<>();
                            labels.add(getString(R.string.calendar_all_vehicles));
                            vehicleIds.add(0);
                            if (vehicles != null) {
                                for (Vehicle vehicle : vehicles) {
                                    labels.add(vehicle.displayName());
                                    vehicleIds.add(vehicle.id);
                                }
                            }
                            ArrayAdapter<String> adapter = new ArrayAdapter<>(
                                    this, android.R.layout.simple_spinner_item, labels);
                            adapter.setDropDownViewResource(
                                    android.R.layout.simple_spinner_dropdown_item);
                            spinnerVehicle.setAdapter(adapter);
                            spinnerVehicle.setOnItemSelectedListener(
                                    new SimpleSpinnerListener(this::load));
                        },
                        message -> { /* Filters stay usable with all vehicles only. */ }
                ));
    }

    private void movePeriod(int delta) {
        if (mode == MODE_MONTH) anchor.add(Calendar.MONTH, delta);
        else if (mode == MODE_WEEK) anchor.add(Calendar.WEEK_OF_YEAR, delta);
        else anchor.add(Calendar.DAY_OF_MONTH, delta);
        selectedIso = DateUtils.format(anchor.getTime());
        load();
    }

    private String[] periodBounds() {
        if (mode == MODE_MONTH) {
            Calendar first = CalendarUtils.calendar();
            first.set(anchor.get(Calendar.YEAR), anchor.get(Calendar.MONTH), 1);
            Calendar end = CalendarUtils.calendar();
            end.setTime(first.getTime());
            end.add(Calendar.MONTH, 1);
            return new String[]{CalendarUtils.iso(first), CalendarUtils.iso(end)};
        }
        if (mode == MODE_WEEK) {
            Calendar first = CalendarUtils.startOfWeek(anchor);
            Calendar end = CalendarUtils.calendar();
            end.setTime(first.getTime());
            end.add(Calendar.DAY_OF_MONTH, 7);
            return new String[]{CalendarUtils.iso(first), CalendarUtils.iso(end)};
        }
        Calendar first = CalendarUtils.fromIso(selectedIso);
        Calendar end = CalendarUtils.calendar();
        end.setTime(first.getTime());
        end.add(Calendar.DAY_OF_MONTH, 1);
        return new String[]{CalendarUtils.iso(first), CalendarUtils.iso(end)};
    }

    private Map<String, String> filters() {
        String[] bounds = periodBounds();
        Map<String, String> filters = new HashMap<>();
        filters.put("start_date", bounds[0]);
        filters.put("end_date", bounds[1]);
        int position = spinnerVehicle.getSelectedItemPosition();
        if (position > 0 && position < vehicleIds.size()) {
            filters.put("vehicle_id", String.valueOf(vehicleIds.get(position)));
        }
        String status = Constants.statusCode(spinnerStatus.getSelectedItemPosition());
        if (status != null) filters.put("status", status);
        return filters;
    }

    private void load() {
        StateViews.loading(loadingState, emptyState, errorBanner);
        Map<String, String> filters = filters();
        ApiClient.api().adminReservations(filters)
                .enqueue(new SimpleCallback<List<Reservation>>(
                        reservations -> {
                            all = reservations == null
                                    ? new ArrayList<>() : new ArrayList<>(reservations);
                            render();
                        },
                        message -> StateViews.error(loadingState, emptyState, errorBanner,
                                getString(R.string.calendar_load_error), v -> load())
                ));
        loadRentals();
    }

    private void loadRentals() {
        Map<String, String> filters = new HashMap<>();
        filters.put("status", Constants.STATUS_ACTIVE);
        int position = spinnerVehicle.getSelectedItemPosition();
        if (position > 0 && position < vehicleIds.size()) {
            filters.put("vehicle_id", String.valueOf(vehicleIds.get(position)));
        }
        ApiClient.api().adminRentals(filters)
                .enqueue(new SimpleCallback<List<Rental>>(
                        rentals -> {
                            int count = rentals == null ? 0 : rentals.size();
                            String next = null;
                            if (rentals != null) {
                                for (Rental rental : rentals) {
                                    String date = rental.return_date != null
                                            ? rental.return_date : rental.reservation_end;
                                    if (date != null && (next == null || date.compareTo(next) < 0)) {
                                        next = date;
                                    }
                                }
                            }
                            String summary = getString(R.string.calendar_active_rentals, count);
                            if (next != null) {
                                summary += " · " + getString(R.string.calendar_next_return,
                                        DateUtils.toFrench(next));
                            }
                            textRentalSummary.setText(summary);
                        },
                        message -> textRentalSummary.setText(
                                getString(R.string.calendar_active_rentals, 0))
                ));
    }

    private void render() {
        updateTitle();
        boolean showGrid = mode != MODE_DAY;
        daysRecycler.setVisibility(showGrid ? View.VISIBLE : View.GONE);
        weekdayHeader.setVisibility(showGrid ? View.VISIBLE : View.GONE);
        if (showGrid) {
            List<com.rentgo.app.models.CalendarDay> grid = mode == MODE_MONTH
                    ? CalendarUtils.monthDays(anchor, all, selectedIso)
                    : CalendarUtils.weekDays(anchor, all, selectedIso);
            daysRecycler.setAdapter(new CalendarDayAdapter(this, grid, day -> {
                if (day.iso == null || day.iso.isEmpty()) return;
                selectedIso = day.iso;
                updateTitle();
                render();
            }));
        }
        renderDay();
    }

    private void updateTitle() {
        if (mode == MODE_MONTH) {
            textTitle.setText(CalendarUtils.monthTitle(anchor));
        } else if (mode == MODE_WEEK) {
            textTitle.setText(getString(R.string.calendar_week) + " · "
                    + CalendarUtils.weekdayLabel(CalendarUtils.startOfWeek(anchor)));
        } else {
            textTitle.setText(CalendarUtils.weekdayLabel(CalendarUtils.fromIso(selectedIso)));
        }
    }

    private void renderDay() {
        List<Reservation> dayReservations = CalendarUtils.forDay(all, selectedIso);
        String label = selectedIso == null ? "" : CalendarUtils.weekdayLabel(
                CalendarUtils.fromIso(selectedIso));
        textDayTitle.setText(getString(R.string.calendar_day_reservations,
                label, dayReservations.size()));
        detailsRecycler.setAdapter(new AdminReservationAdapter(
                dayReservations, new ReservationActions()));
        if (all.isEmpty()) {
            StateViews.empty(loadingState, emptyState, errorBanner,
                    getString(R.string.calendar_no_events_period), v -> load());
        } else {
            StateViews.content(loadingState, emptyState, errorBanner);
        }
    }

    private class ReservationActions implements AdminReservationAdapter.AdminReservationActions {
        @Override
        public void onAccept(Reservation reservation) {
            new AlertDialog.Builder(AdminCalendarActivity.this)
                    .setTitle(R.string.btn_accept)
                    .setMessage(R.string.accept_confirm)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.confirm,
                            (dialog, which) -> accept(reservation.id))
                    .show();
        }

        @Override
        public void onReject(Reservation reservation) {
            View dialogView = LayoutInflater.from(AdminCalendarActivity.this)
                    .inflate(R.layout.dialog_reject_note, null);
            TextInputEditText noteField = dialogView.findViewById(R.id.editRejectNote);
            new AlertDialog.Builder(AdminCalendarActivity.this)
                    .setTitle(R.string.btn_reject)
                    .setView(dialogView)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.reject_confirm_button, (dialog, which) -> {
                        Map<String, Object> body = new HashMap<>();
                        body.put("note", UiUtils.text(noteField));
                        ApiClient.api().rejectReservation(reservation.id, body)
                                .enqueue(new SimpleCallback<Reservation>(
                                        ignored -> {
                                            Toast.makeText(AdminCalendarActivity.this,
                                                    R.string.request_rejected,
                                                    Toast.LENGTH_SHORT).show();
                                            load();
                                        },
                                        message -> Toast.makeText(AdminCalendarActivity.this,
                                                message, Toast.LENGTH_LONG).show()
                                ));
                    })
                    .show();
        }

        @Override
        public void onStart(Reservation reservation) {
            ApiClient.api().startRental(reservation.id, new HashMap<>())
                    .enqueue(new SimpleCallback<Rental>(
                            ignored -> {
                                Toast.makeText(AdminCalendarActivity.this,
                                        R.string.rental_started, Toast.LENGTH_SHORT).show();
                                load();
                            },
                            message -> Toast.makeText(AdminCalendarActivity.this,
                                    message, Toast.LENGTH_LONG).show()
                    ));
        }

        @Override
        public void onReturn(Reservation reservation) {
            if (reservation.rental_id == null) return;
            ApiClient.api().returnRental(reservation.rental_id, new HashMap<>())
                    .enqueue(new SimpleCallback<Rental>(
                            ignored -> {
                                Toast.makeText(AdminCalendarActivity.this,
                                        R.string.rental_returned, Toast.LENGTH_SHORT).show();
                                load();
                            },
                            message -> Toast.makeText(AdminCalendarActivity.this,
                                    message, Toast.LENGTH_LONG).show()
                    ));
        }

        @Override
        public void onClient(Reservation reservation) {
            Intent intent = new Intent(AdminCalendarActivity.this, ClientInfoActivity.class);
            intent.putExtra(Constants.EXTRA_RESERVATION_ID, reservation.id);
            startActivity(intent);
        }
    }

    private void accept(int reservationId) {
        ApiClient.api().acceptReservation(reservationId)
                .enqueue(new SimpleCallback<Reservation>(
                        ignored -> {
                            Toast.makeText(this, R.string.request_accepted,
                                    Toast.LENGTH_SHORT).show();
                            load();
                        },
                        message -> new AlertDialog.Builder(this)
                                .setTitle(R.string.request_not_accepted)
                                .setMessage(getString(R.string.accept_conflict_hint)
                                        + "\n" + message)
                                .setPositiveButton(R.string.close,
                                        (dialog, which) -> load())
                                .show()
                ));
    }
}
