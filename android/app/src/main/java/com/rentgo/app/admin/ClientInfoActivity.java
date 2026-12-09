package com.rentgo.app.admin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.rentgo.app.R;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.StatusViews;
import com.rentgo.app.utils.TunisiaUtils;
import com.rentgo.app.utils.UiUtils;

import java.util.HashMap;
import java.util.Map;

public class ClientInfoActivity extends AppCompatActivity {
    private int reservationId;
    private Reservation reservation;
    private View content;
    private View loadingState;
    private View errorBanner;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_client_info);
        MaterialToolbar toolbar = findViewById(R.id.toolbarClientInfo);
        UiUtils.setupToolbar(this, toolbar, getString(R.string.client_info_title));

        reservationId = getIntent().getIntExtra(Constants.EXTRA_RESERVATION_ID, 0);
        content = findViewById(R.id.clientContent);
        loadingState = findViewById(R.id.loadingState);
        errorBanner = findViewById(R.id.errorBanner);

        findViewById(R.id.btnCallClient).setOnClickListener(v ->
                TunisiaUtils.callAgency(this, reservation == null
                        ? null : reservation.customer_phone));
        findViewById(R.id.btnWhatsAppClient).setOnClickListener(v ->
                TunisiaUtils.openWhatsApp(this, reservation == null
                        ? null : reservation.customer_phone));
        findViewById(R.id.btnAcceptClient).setOnClickListener(v ->
                new AlertDialog.Builder(this)
                        .setTitle(R.string.btn_accept)
                        .setMessage(R.string.accept_confirm)
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.confirm, (dialog, which) -> accept())
                        .show());
        findViewById(R.id.btnRejectClient).setOnClickListener(v -> confirmReject());

        load();
    }

    private void load() {
        StateViews.loading(loadingState, content, errorBanner);
        ApiClient.api().adminReservation(reservationId)
                .enqueue(new SimpleCallback<Reservation>(
                        data -> {
                            if (data == null) {
                                StateViews.error(loadingState, content, errorBanner,
                                        getString(R.string.error_generic), v -> load());
                                return;
                            }
                            reservation = data;
                            render();
                        },
                        message -> StateViews.error(loadingState, content, errorBanner,
                                message, v -> load())
                ));
    }

    private void render() {
        StateViews.content(loadingState, content, errorBanner);
        content.setVisibility(View.VISIBLE);

        boolean guest = reservation.customer_name == null
                || reservation.customer_name.trim().isEmpty();
        ((TextView) findViewById(R.id.textClientName)).setText(
                guest ? getString(R.string.guest_reservation) : reservation.customer_name);
        findViewById(R.id.textClientGuest).setVisibility(guest ? View.VISIBLE : View.GONE);
        StatusViews.apply((TextView) findViewById(R.id.textClientStatus), reservation.status);

        ((TextView) findViewById(R.id.textClientPhone)).setText(
                reservation.customer_phone == null || reservation.customer_phone.trim().isEmpty()
                        ? "—" : TunisiaUtils.formatPhone(reservation.customer_phone));
        ((TextView) findViewById(R.id.textClientEmail)).setText(
                reservation.customer_email == null || reservation.customer_email.trim().isEmpty()
                        ? "—" : reservation.customer_email);

        ((TextView) findViewById(R.id.textClientVehicle)).setText(reservation.vehicleName());
        ((TextView) findViewById(R.id.textClientPeriod)).setText(
                DateUtils.toFrench(reservation.start_date) + " → "
                        + DateUtils.toFrench(reservation.end_date));
        ((TextView) findViewById(R.id.textClientDays)).setText(
                getString(R.string.days_count, reservation.duration_days));
        ((TextView) findViewById(R.id.textClientTotal)).setText(
                getString(R.string.total_price, TunisiaUtils.money(reservation.total_price)));

        TextView note = findViewById(R.id.textClientNote);
        if (reservation.customer_note != null && !reservation.customer_note.trim().isEmpty()) {
            note.setText(getString(R.string.note) + " : " + reservation.customer_note);
            note.setVisibility(View.VISIBLE);
        } else {
            note.setVisibility(View.GONE);
        }
    }

    private void accept() {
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
                                .setPositiveButton(R.string.close, null)
                                .show()
                ));
    }

    private void confirmReject() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_reject_note, null);
        TextInputEditText noteField = dialogView.findViewById(R.id.editRejectNote);
        new AlertDialog.Builder(this)
                .setTitle(R.string.btn_reject)
                .setView(dialogView)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.reject_confirm_button, (dialog, which) -> {
                    Map<String, Object> body = new HashMap<>();
                    body.put("note", UiUtils.text(noteField));
                    reject(body);
                })
                .show();
    }

    private void reject(Map<String, Object> body) {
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
}
