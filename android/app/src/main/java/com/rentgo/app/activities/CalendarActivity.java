package com.rentgo.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.rentgo.app.R;
import com.rentgo.app.adapters.CalendarDayAdapter;
import com.rentgo.app.adapters.CalendarReservationAdapter;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.GuestAccessRequest;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.models.Vehicle;
import com.rentgo.app.utils.CalendarUtils;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.NavigationHelper;
import com.rentgo.app.utils.SessionManager;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** C1/C3 — client calendar: own reservations, guest access and period selection. */
public class CalendarActivity extends AppCompatActivity {
    private SessionManager session;
    private Calendar anchor;
    private String selectedIso;
    private String periodStart;
    private String periodEnd;
    private boolean guestMode;
    private List<Reservation> all = new ArrayList<>();

    private TextView textMonth;
    private TextView textPeriod;
    private TextView textDayTitle;
    private TextView textGuestError;
    private RecyclerView daysRecycler;
    private RecyclerView reservationsRecycler;
    private MaterialButton btnBook;
    private MaterialButton btnGuestForget;
    private TextInputEditText editReference;
    private TextInputEditText editToken;
    private View cardGuestAccess;
    private View loadingState;
    private View emptyState;
    private View errorBanner;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_client_calendar);

        MaterialToolbar toolbar = findViewById(R.id.toolbarClientCalendar);
        UiUtils.setupToolbar(this, toolbar, getString(R.string.client_calendar_title));
        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        NavigationHelper.attach(this, bottomNav, NavigationHelper.TAB_RESERVATIONS);

        textMonth = findViewById(R.id.textCalendarMonth);
        textPeriod = findViewById(R.id.textPeriod);
        textDayTitle = findViewById(R.id.textDayReservations);
        textGuestError = findViewById(R.id.textGuestError);
        daysRecycler = findViewById(R.id.recyclerCalendarDays);
        reservationsRecycler = findViewById(R.id.recyclerDayReservations);
        btnBook = findViewById(R.id.btnBookPeriod);
        btnGuestForget = findViewById(R.id.btnGuestForget);
        editReference = findViewById(R.id.editGuestReference);
        editToken = findViewById(R.id.editGuestToken);
        cardGuestAccess = findViewById(R.id.cardGuestAccess);
        loadingState = findViewById(R.id.loadingState);
        emptyState = findViewById(R.id.emptyState);
        errorBanner = findViewById(R.id.errorBanner);

        session = new SessionManager(this);
        anchor = CalendarUtils.calendar();
        selectedIso = DateUtils.today();

        daysRecycler.setLayoutManager(new GridLayoutManager(this, 7));
        reservationsRecycler.setLayoutManager(new LinearLayoutManager(this));

        findViewById(R.id.btnPrevMonth).setOnClickListener(v -> moveMonth(-1));
        findViewById(R.id.btnNextMonth).setOnClickListener(v -> moveMonth(1));
        btnBook.setOnClickListener(v -> openNewRequest());
        findViewById(R.id.btnGuestLookup).setOnClickListener(v -> submitGuestCredentials());
        btnGuestForget.setOnClickListener(v -> forgetGuestCredentials());

        guestMode = !session.isLoggedIn();
        if (guestMode) {
            cardGuestAccess.setVisibility(View.VISIBLE);
            if (session.hasGuestCredentials()) {
                editReference.setText(session.getGuestReference());
                editToken.setText(session.getGuestToken());
                btnGuestForget.setVisibility(View.VISIBLE);
            }
            load();
        } else {
            cardGuestAccess.setVisibility(View.GONE);
            load();
        }
        updatePeriodText();
    }

    private void moveMonth(int delta) {
        anchor.add(Calendar.MONTH, delta);
        Calendar first = CalendarUtils.calendar();
        first.set(anchor.get(Calendar.YEAR), anchor.get(Calendar.MONTH), 1);
        selectedIso = CalendarUtils.iso(first);
        periodStart = null;
        periodEnd = null;
        btnBook.setEnabled(false);
        updatePeriodText();
        load();
    }

    private void submitGuestCredentials() {
        String reference = UiUtils.text(editReference).trim().toUpperCase(Locale.US);
        String token = UiUtils.text(editToken).trim();
        if (reference.isEmpty() || token.isEmpty()) {
            textGuestError.setText(R.string.calendar_guest_invalid);
            textGuestError.setVisibility(View.VISIBLE);
            return;
        }
        textGuestError.setVisibility(View.GONE);
        session.saveGuestCredentials(reference, token);
        btnGuestForget.setVisibility(View.VISIBLE);
        load();
    }

    private void forgetGuestCredentials() {
        session.clearGuestCredentials();
        editReference.setText("");
        editToken.setText("");
        btnGuestForget.setVisibility(View.GONE);
        all = new ArrayList<>();
        render();
    }

    private void load() {
        StateViews.loading(loadingState, emptyState, errorBanner);
        if (guestMode) {
            String reference = UiUtils.text(editReference).trim().toUpperCase(Locale.US);
            String token = UiUtils.text(editToken).trim();
            if (reference.isEmpty() || token.isEmpty()) {
                all = new ArrayList<>();
                render();
                return;
            }
            ApiClient.api().guestLookup(new GuestAccessRequest(reference, token))
                    .enqueue(new SimpleCallback<Reservation>(
                            reservation -> {
                                all = new ArrayList<>();
                                if (reservation != null) all.add(reservation);
                                render();
                            },
                            message -> {
                                textGuestError.setText(R.string.calendar_guest_invalid);
                                textGuestError.setVisibility(View.VISIBLE);
                                all = new ArrayList<>();
                                render();
                                StateViews.error(loadingState, emptyState, errorBanner,
                                        getString(R.string.calendar_guest_invalid), v -> load());
                            }
                    ));
            return;
        }

        Calendar first = CalendarUtils.calendar();
        first.set(anchor.get(Calendar.YEAR), anchor.get(Calendar.MONTH), 1);
        Calendar next = CalendarUtils.calendar();
        next.setTime(first.getTime());
        next.add(Calendar.MONTH, 1);
        Map<String, String> filters = new HashMap<>();
        filters.put("start_date", CalendarUtils.iso(first));
        filters.put("end_date", CalendarUtils.iso(next));
        ApiClient.api().myReservations(filters)
                .enqueue(new SimpleCallback<List<Reservation>>(
                        reservations -> {
                            all = reservations == null
                                    ? new ArrayList<>() : new ArrayList<>(reservations);
                            render();
                        },
                        message -> StateViews.error(loadingState, emptyState, errorBanner,
                                getString(R.string.calendar_load_error), v -> load())
                ));
    }

    private void render() {
        textMonth.setText(CalendarUtils.monthTitle(anchor));
        List<com.rentgo.app.models.CalendarDay> grid =
                CalendarUtils.monthDays(anchor, all, selectedIso);
        daysRecycler.setAdapter(new CalendarDayAdapter(this, grid, day -> onDayClick(day.iso)));
        renderDay();
    }

    private void onDayClick(String iso) {
        if (iso == null || iso.isEmpty()) return;
        if (periodStart == null || periodEnd != null) {
            periodStart = iso;
            periodEnd = null;
        } else if (iso.compareTo(periodStart) > 0) {
            periodEnd = iso;
        } else {
            periodStart = iso;
            periodEnd = null;
        }
        selectedIso = iso;
        btnBook.setEnabled(periodStart != null && periodEnd != null);
        updatePeriodText();
        render();
    }

    private void updatePeriodText() {
        if (periodStart != null && periodEnd != null) {
            textPeriod.setText(getString(R.string.calendar_period_selected,
                    DateUtils.toFrench(periodStart), DateUtils.toFrench(periodEnd)));
        } else if (periodStart != null) {
            textPeriod.setText(getString(R.string.calendar_period_start_only,
                    DateUtils.toFrench(periodStart)));
        } else {
            textPeriod.setText(R.string.calendar_period_hint);
        }
    }

    private void renderDay() {
        List<Reservation> dayReservations = CalendarUtils.forDay(all, selectedIso);
        String label = selectedIso == null ? "" : CalendarUtils.weekdayLabel(
                CalendarUtils.fromIso(selectedIso));
        textDayTitle.setText(getString(R.string.calendar_day_reservations,
                label, dayReservations.size()));
        reservationsRecycler.setAdapter(new CalendarReservationAdapter(
                dayReservations, this::openDetail));
        if (all.isEmpty()) {
            StateViews.empty(loadingState, emptyState, errorBanner,
                    getString(R.string.calendar_empty_month), null);
        } else {
            StateViews.content(loadingState, emptyState, errorBanner);
        }
    }

    private void openDetail(Reservation reservation) {
        Intent intent = new Intent(this, ReservationDetailActivity.class);
        intent.putExtra(Constants.EXTRA_RESERVATION_ID, reservation.id);
        intent.putExtra(Constants.EXTRA_GUEST_MODE, guestMode);
        startActivity(intent);
    }

    private void openNewRequest() {
        if (periodStart == null || periodEnd == null) return;
        List<Reservation> existing = CalendarUtils.forDay(all, periodStart);
        if (!existing.isEmpty() && existing.get(0).vehicle_id > 0) {
            Vehicle vehicle = existing.get(0).vehicle;
            Intent intent = new Intent(this, ReservationFormActivity.class);
            intent.putExtra(Constants.EXTRA_VEHICLE_ID, existing.get(0).vehicle_id);
            intent.putExtra(Constants.EXTRA_VEHICLE_NAME,
                    vehicle == null ? existing.get(0).vehicleName() : vehicle.displayName());
            intent.putExtra(Constants.EXTRA_DAILY_PRICE,
                    vehicle == null ? existing.get(0).daily_rate_snapshot : vehicle.daily_price);
            intent.putExtra(Constants.EXTRA_START_DATE, periodStart);
            intent.putExtra(Constants.EXTRA_END_DATE, periodEnd);
            startActivity(intent);
            return;
        }
        Intent intent = new Intent(this, CatalogueActivity.class);
        intent.putExtra(Constants.EXTRA_START_DATE, periodStart);
        intent.putExtra(Constants.EXTRA_END_DATE, periodEnd);
        startActivity(intent);
    }
}
