package com.rentgo.app.admin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.rentgo.app.R;
import com.rentgo.app.adapters.AdminTransactionAdapter;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.InternalTransaction;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.NavigationHelper;
import com.rentgo.app.utils.SimpleSpinnerListener;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.UiUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Phase 5.4 — internal agency transactions only; no online payment. */
public class AdminTransactionsActivity extends AppCompatActivity {
    private static final String[] METHOD_VALUES = {null, "CASH", "TPE", "PAY_AT_PICKUP"};
    private static final String[] STATUS_VALUES = {null, "PAID", "PENDING", "PARTIAL", "CANCELLED"};

    private View loadingState;
    private View emptyState;
    private View errorBanner;
    private RecyclerView recycler;
    private EditText searchField;
    private Spinner methodFilter;
    private Spinner statusFilter;
    private TextView totalPaid;
    private TextView totalPending;
    private TextView totalPartial;
    private TextView totalCancelled;
    private List<InternalTransaction> current = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_transactions);
        MaterialToolbar toolbar = findViewById(R.id.toolbarAdminTransactions);
        UiUtils.setupToolbar(this, toolbar, getString(R.string.transaction_admin_title));

        recycler = findViewById(R.id.recyclerAdminTransactions);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        loadingState = findViewById(R.id.loadingState);
        emptyState = findViewById(R.id.emptyState);
        errorBanner = findViewById(R.id.errorBanner);
        searchField = findViewById(R.id.editTransactionSearch);
        methodFilter = findViewById(R.id.spinnerTransactionFilterMethod);
        statusFilter = findViewById(R.id.spinnerTransactionFilterStatus);
        totalPaid = findViewById(R.id.textTotalPaid);
        totalPending = findViewById(R.id.textTotalPending);
        totalPartial = findViewById(R.id.textTotalPartial);
        totalCancelled = findViewById(R.id.textTotalCancelled);

        BottomNavigationView nav = findViewById(R.id.adminBottomNav);
        NavigationHelper.attachAdmin(this, nav, 0);

        setSpinner(methodFilter, new String[]{
                getString(R.string.transaction_all_methods),
                getString(R.string.transaction_method_cash),
                getString(R.string.transaction_method_tpe),
                getString(R.string.transaction_method_pay_at_pickup)
        });
        setSpinner(statusFilter, new String[]{
                getString(R.string.transaction_all_statuses),
                getString(R.string.transaction_status_paid),
                getString(R.string.transaction_status_pending),
                getString(R.string.transaction_status_partial),
                getString(R.string.transaction_status_cancelled)
        });
        methodFilter.setOnItemSelectedListener(new SimpleSpinnerListener(this::load));
        statusFilter.setOnItemSelectedListener(new SimpleSpinnerListener(this::load));
        searchField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) { load(); return true; }
            return false;
        });
        findViewById(R.id.btnAddTransaction).setOnClickListener(v -> showAddTransactionDialog());
        load();
    }

    private void setSpinner(Spinner spinner, String[] labels) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
    }

    private void load() {
        StateViews.loading(loadingState, emptyState, errorBanner);
        Map<String, String> filters = new HashMap<>();
        int methodPosition = methodFilter.getSelectedItemPosition();
        int statusPosition = statusFilter.getSelectedItemPosition();
        if (methodPosition > 0 && methodPosition < METHOD_VALUES.length) {
            filters.put("method", METHOD_VALUES[methodPosition]);
        }
        if (statusPosition > 0 && statusPosition < STATUS_VALUES.length) {
            filters.put("status", STATUS_VALUES[statusPosition]);
        }
        String search = UiUtils.text(searchField).trim();
        if (!search.isEmpty()) filters.put("search", search);

        ApiClient.api().adminTransactions(filters).enqueue(new SimpleCallback<List<InternalTransaction>>(
                transactions -> {
                    current = transactions == null ? new ArrayList<>() : transactions;
                    renderSummary(current);
                    if (current.isEmpty()) {
                        StateViews.empty(loadingState, emptyState, errorBanner,
                                getString(R.string.transaction_no_results), null);
                        ((com.google.android.material.button.MaterialButton)
                                emptyState.findViewById(R.id.btnEmptyAction)).setVisibility(View.GONE);
                    } else {
                        StateViews.content(loadingState, emptyState, errorBanner);
                    }
                    recycler.setAdapter(new AdminTransactionAdapter(current,
                            new AdminTransactionAdapter.TransactionActions() {
                                @Override
                                public void onStatusChange(InternalTransaction transaction, String status) {
                                    updateStatus(transaction, status);
                                }

                                @Override
                                public void onDelete(InternalTransaction transaction) {
                                    confirmDeleteTransaction(transaction);
                                }
                            }));
                },
                message -> StateViews.error(loadingState, emptyState, errorBanner,
                        message, v -> load())
        ));
    }

    private void renderSummary(List<InternalTransaction> transactions) {
        BigDecimal paid = BigDecimal.ZERO;
        BigDecimal pending = BigDecimal.ZERO;
        BigDecimal partial = BigDecimal.ZERO;
        BigDecimal cancelled = BigDecimal.ZERO;
        for (InternalTransaction transaction : transactions) {
            BigDecimal amount;
            try { amount = new BigDecimal(transaction.amount == null ? "0" : transaction.amount); }
            catch (NumberFormatException e) { amount = BigDecimal.ZERO; }
            if ("PAID".equals(transaction.status)) paid = paid.add(amount);
            else if ("PENDING".equals(transaction.status)) pending = pending.add(amount);
            else if ("PARTIAL".equals(transaction.status)) partial = partial.add(amount);
            else if ("CANCELLED".equals(transaction.status)) cancelled = cancelled.add(amount);
        }
        totalPaid.setText(getString(R.string.transaction_total_paid, UiUtils.money(paid.toPlainString())));
        totalPending.setText(getString(R.string.transaction_total_pending, UiUtils.money(pending.toPlainString())));
        totalPartial.setText(getString(R.string.transaction_total_partial, UiUtils.money(partial.toPlainString())));
        totalCancelled.setText(getString(R.string.transaction_total_cancelled, UiUtils.money(cancelled.toPlainString())));
    }

    private void updateStatus(InternalTransaction transaction, String status) {
        Map<String, Object> patch = new HashMap<>();
        patch.put("status", status);
        ApiClient.api().updateTransaction(transaction.id, patch).enqueue(new SimpleCallback<InternalTransaction>(
                ignored -> {
                    android.widget.Toast.makeText(this, R.string.transaction_updated,
                            android.widget.Toast.LENGTH_SHORT).show();
                    load();
                },
                message -> android.widget.Toast.makeText(this, message,
                        android.widget.Toast.LENGTH_LONG).show()
        ));
    }

    private void confirmDeleteTransaction(InternalTransaction transaction) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.hard_delete)
                .setMessage(R.string.hard_delete_transaction_confirm)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (dialog, which) ->
                        ApiClient.api().deleteTransaction(transaction.id).enqueue(new SimpleCallback<Void>(
                                ignored -> {
                                    android.widget.Toast.makeText(this, R.string.transaction_deleted,
                                            android.widget.Toast.LENGTH_SHORT).show();
                                    load();
                                },
                                message -> android.widget.Toast.makeText(this, message,
                                        android.widget.Toast.LENGTH_LONG).show()
                        )))
                .show();
    }

    private void showAddTransactionDialog() {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_internal_transaction, null);
        Spinner reservationSpinner = dialogView.findViewById(R.id.spinnerTransactionReservation);
        Spinner methodSpinner = dialogView.findViewById(R.id.spinnerTransactionMethod);
        Spinner statusSpinner = dialogView.findViewById(R.id.spinnerTransactionStatus);
        EditText amountField = dialogView.findViewById(R.id.editTransactionAmount);
        EditText noteField = dialogView.findViewById(R.id.editTransactionNote);
        List<Integer> reservationIds = new ArrayList<>();

        setSpinner(methodSpinner, new String[]{
                getString(R.string.transaction_method_cash),
                getString(R.string.transaction_method_tpe),
                getString(R.string.transaction_method_pay_at_pickup)
        });
        setSpinner(statusSpinner, new String[]{
                getString(R.string.transaction_status_paid),
                getString(R.string.transaction_status_pending),
                getString(R.string.transaction_status_partial),
                getString(R.string.transaction_status_cancelled)
        });
        statusSpinner.setSelection(1);

        ArrayAdapter<String> reservationAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, new ArrayList<String>());
        reservationAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        reservationSpinner.setAdapter(reservationAdapter);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.transaction_add)
                .setView(dialogView)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (d, which) -> { /* replaced below */ })
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int reservationPosition = reservationSpinner.getSelectedItemPosition();
            String amountRaw = UiUtils.text(amountField).replace(',', '.').trim();
            if (reservationPosition < 0 || reservationPosition >= reservationIds.size() || amountRaw.isEmpty()) {
                android.widget.Toast.makeText(this, R.string.transaction_reason_required,
                        android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            double amount;
            try { amount = Double.parseDouble(amountRaw); }
            catch (NumberFormatException e) {
                android.widget.Toast.makeText(this, R.string.transaction_reason_required,
                        android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            String[] methods = {"CASH", "TPE", "PAY_AT_PICKUP"};
            String[] statuses = {"PAID", "PENDING", "PARTIAL", "CANCELLED"};
            int methodPosition = Math.max(0, Math.min(methods.length - 1, methodSpinner.getSelectedItemPosition()));
            int statusPosition = Math.max(0, Math.min(statuses.length - 1, statusSpinner.getSelectedItemPosition()));

            Map<String, Object> body = new HashMap<>();
            body.put("reservation", reservationIds.get(reservationPosition));
            body.put("amount", amountRaw);
            body.put("method", methods[methodPosition]);
            body.put("status", statuses[statusPosition]);
            body.put("note", UiUtils.text(noteField));

            ApiClient.api().createTransaction(body).enqueue(new SimpleCallback<InternalTransaction>(
                    created -> {
                        android.widget.Toast.makeText(this, R.string.transaction_created,
                                android.widget.Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                        load();
                    },
                    message -> android.widget.Toast.makeText(this, message,
                            android.widget.Toast.LENGTH_LONG).show()
            ));
        }));

        // Real reservations only; never inject Stitch examples.
        ApiClient.api().adminReservations(new HashMap<>()).enqueue(new SimpleCallback<List<Reservation>>(
                reservations -> {
                    List<String> labels = new ArrayList<>();
                    reservationIds.clear();
                    if (reservations != null) {
                        for (Reservation reservation : reservations) {
                            String label = (reservation.reference == null || reservation.reference.isEmpty()
                                    ? "#" + reservation.id : reservation.reference)
                                    + " · " + reservation.vehicleName()
                                    + " · " + reservation.customer_name
                                    + " · " + DateUtils.toFrench(reservation.start_date)
                                    + " → " + DateUtils.toFrench(reservation.end_date);
                            labels.add(label);
                            reservationIds.add(reservation.id);
                        }
                    }
                    reservationAdapter.clear();
                    reservationAdapter.addAll(labels);
                    reservationAdapter.notifyDataSetChanged();
                },
                message -> android.widget.Toast.makeText(this, message,
                        android.widget.Toast.LENGTH_LONG).show()
        ));
        dialog.show();
    }
}
