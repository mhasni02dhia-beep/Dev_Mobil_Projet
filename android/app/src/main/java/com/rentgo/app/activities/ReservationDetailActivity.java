package com.rentgo.app.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.rentgo.app.R;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.GuestAccessRequest;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.utils.CalendarUtils;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.SessionManager;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.StatusViews;
import com.rentgo.app.utils.TunisiaUtils;
import com.rentgo.app.utils.UiUtils;

/** C2 — reservation detail opened from the calendar (client or guest). */
public class ReservationDetailActivity extends AppCompatActivity {
    private int reservationId;
    private boolean guestMode;
    private Reservation reservation;
    private SessionManager session;
    private View loadingState;
    private View emptyState;
    private View errorBanner;
    private MaterialButton btnCancel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_calendar_reservation_detail);
        MaterialToolbar toolbar = findViewById(R.id.toolbarCalendarDetail);
        UiUtils.setupToolbar(this, toolbar, getString(R.string.calendar_detail_title));

        reservationId = getIntent().getIntExtra(Constants.EXTRA_RESERVATION_ID, 0);
        guestMode = getIntent().getBooleanExtra(Constants.EXTRA_GUEST_MODE, false);
        session = new SessionManager(this);
        loadingState = findViewById(R.id.loadingState);
        emptyState = findViewById(R.id.emptyState);
        errorBanner = findViewById(R.id.errorBanner);
        btnCancel = findViewById(R.id.btnDetailCancel);
        btnCancel.setOnClickListener(v -> confirmCancel());
        load();
    }

    private void load() {
        StateViews.loading(loadingState, emptyState, errorBanner);
        if (guestMode) {
            String reference = session.getGuestReference();
            String token = session.getGuestToken();
            if (reference == null || token == null) {
                StateViews.error(loadingState, emptyState, errorBanner,
                        getString(R.string.calendar_guest_invalid), v -> finish());
                return;
            }
            ApiClient.api().guestLookup(new GuestAccessRequest(reference, token))
                    .enqueue(new SimpleCallback<Reservation>(
                            this::show, message -> showError()));
            return;
        }
        ApiClient.api().reservation(reservationId).enqueue(new SimpleCallback<Reservation>(
                this::show, message -> showError()));
    }

    private void showError() {
        StateViews.error(loadingState, emptyState, errorBanner,
                getString(R.string.calendar_detail_load_error), v -> load());
    }

    private void show(Reservation data) {
        if (data == null || data.id != reservationId && reservationId != 0) {
            StateViews.empty(loadingState, emptyState, errorBanner,
                    getString(R.string.calendar_no_events), null);
            return;
        }
        reservation = data;
        StateViews.content(loadingState, emptyState, errorBanner);

        ((TextView) findViewById(R.id.textDetailVehicle)).setText(data.vehicleName());
        StatusViews.apply((TextView) findViewById(R.id.textDetailStatus), data.status);
        ((TextView) findViewById(R.id.textDetailPeriod)).setText(getString(
                R.string.calendar_detail_period,
                DateUtils.toFrench(data.start_date), DateUtils.toFrench(data.end_date)));

        String pickup = CalendarUtils.shortTime(data.pickup_time);
        String returned = CalendarUtils.shortTime(data.return_time);
        String unknown = getString(R.string.calendar_time_unknown);
        ((TextView) findViewById(R.id.textDetailTimes)).setText(
                getString(R.string.calendar_detail_pickup_time, pickup.isEmpty() ? unknown : pickup)
                        + " · " + getString(R.string.calendar_detail_return_time,
                        returned.isEmpty() ? unknown : returned));
        ((TextView) findViewById(R.id.textDetailDuration)).setText(
                getString(R.string.days_count, data.duration_days));
        ((TextView) findViewById(R.id.textDetailPrice)).setText(
                getString(R.string.total_price, TunisiaUtils.money(data.total_price)));

        TextView location = findViewById(R.id.textDetailLocation);
        if (data.pickup_governorate != null || data.pickup_city != null) {
            String place = trim(data.pickup_governorate) + ", " + trim(data.pickup_city);
            if (!place.trim().isEmpty() && !", ".equals(place)) {
                location.setText(getString(R.string.calendar_detail_location, place));
                location.setVisibility(View.VISIBLE);
            } else {
                location.setVisibility(View.GONE);
            }
        } else {
            location.setVisibility(View.GONE);
        }

        TextView note = findViewById(R.id.textDetailNote);
        if (!trim(data.admin_note).isEmpty()) {
            note.setText(getString(R.string.calendar_detail_note, data.admin_note));
            note.setVisibility(View.VISIBLE);
        } else {
            note.setVisibility(View.GONE);
        }

        TextView reference = findViewById(R.id.textDetailReference);
        if (data.reference != null && !data.reference.isEmpty()) {
            reference.setText(getString(R.string.calendar_reference_label)
                    + " : " + data.reference);
            reference.setVisibility(View.VISIBLE);
        } else {
            reference.setVisibility(View.GONE);
        }

        btnCancel.setVisibility(data.can_cancel ? View.VISIBLE : View.GONE);

        ImageView image = findViewById(R.id.imageDetailVehicle);
        String url = data.vehicle == null ? null : data.vehicle.primaryImageUrl();
        if (url == null || url.isEmpty()) {
            image.setImageResource(R.drawable.ic_car_placeholder);
        } else {
            Glide.with(this).load(url).placeholder(R.drawable.ic_car_placeholder).into(image);
        }
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private void confirmCancel() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.btn_cancel_reservation)
                .setMessage(R.string.cancel_reservation_confirm)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) -> cancel())
                .show();
    }

    private void cancel() {
        SimpleCallback<Reservation> callback = new SimpleCallback<Reservation>(
                ignored -> {
                    Toast.makeText(this, R.string.calendar_cancel_success,
                            Toast.LENGTH_SHORT).show();
                    load();
                },
                message -> Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        );
        if (guestMode) {
            ApiClient.api().guestCancel(new GuestAccessRequest(
                    session.getGuestReference(), session.getGuestToken())).enqueue(callback);
        } else {
            ApiClient.api().cancelReservation(reservationId).enqueue(callback);
        }
    }
}
