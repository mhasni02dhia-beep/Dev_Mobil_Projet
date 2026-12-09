package com.rentgo.app.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.rentgo.app.R;
import com.rentgo.app.models.InternalTransaction;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.UiUtils;

import java.util.List;

public class AdminTransactionAdapter extends RecyclerView.Adapter<AdminTransactionAdapter.TransactionViewHolder> {
    public interface TransactionActions {
        void onStatusChange(InternalTransaction transaction, String status);
        void onDelete(InternalTransaction transaction);
    }

    private static final String[] STATUSES = {"PAID", "PENDING", "PARTIAL", "CANCELLED"};

    private final List<InternalTransaction> transactions;
    private final TransactionActions actions;

    public AdminTransactionAdapter(List<InternalTransaction> transactions, TransactionActions actions) {
        this.transactions = transactions;
        this.actions = actions;
    }

    @NonNull
    @Override
    public TransactionViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_transaction, parent, false);
        return new TransactionViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TransactionViewHolder holder, int position) {
        InternalTransaction transaction = transactions.get(position);
        Context context = holder.itemView.getContext();
        holder.title.setText(context.getString(R.string.transaction_number, transaction.id));
        holder.reference.setText(context.getString(R.string.transaction_reservation_line,
                value(transaction.reservation_reference), value(transaction.customer_name)));
        holder.vehicle.setText(value(transaction.vehicle_name));
        holder.amount.setText(UiUtils.money(transaction.amount));
        holder.method.setText(value(transaction.method_display));
        holder.dates.setText(DateUtils.toFrench(transaction.reservation_start) + " → "
                + DateUtils.toFrench(transaction.reservation_end));
        holder.created.setText(shortDateTime(transaction.created_at));
        holder.note.setText(value(transaction.note));
        holder.note.setVisibility(transaction.note == null || transaction.note.trim().isEmpty()
                ? View.GONE : View.VISIBLE);
        holder.delete.setVisibility(com.rentgo.app.api.ApiClient.isLocalMode() ? View.VISIBLE : View.GONE);
        holder.delete.setOnClickListener(v -> actions.onDelete(transaction));

        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(
                context, android.R.layout.simple_spinner_item, statusLabels(context));
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        holder.statusSpinner.setAdapter(spinnerAdapter);
        int selected = statusPosition(transaction.status);
        holder.statusSpinner.setOnItemSelectedListener(null);
        holder.statusSpinner.setSelection(selected, false);
        holder.statusSpinner.post(() -> holder.statusSpinner.setOnItemSelectedListener(
                new com.rentgo.app.utils.SimpleSpinnerListener(() -> {
                    int pos = holder.statusSpinner.getSelectedItemPosition();
                    String newStatus = STATUSES[Math.max(0, Math.min(STATUSES.length - 1, pos))];
                    if (!newStatus.equals(transaction.status)) actions.onStatusChange(transaction, newStatus);
                })
        ));
    }

    private String[] statusLabels(Context context) {
        return new String[]{
                context.getString(R.string.transaction_status_paid),
                context.getString(R.string.transaction_status_pending),
                context.getString(R.string.transaction_status_partial),
                context.getString(R.string.transaction_status_cancelled)
        };
    }

    private int statusPosition(String status) {
        for (int i = 0; i < STATUSES.length; i++) if (STATUSES[i].equals(status)) return i;
        return 1;
    }

    private String shortDateTime(String raw) {
        if (raw == null || raw.isEmpty()) return "—";
        String value = raw.replace('T', ' ');
        return value.length() >= 16 ? value.substring(0, 16) : value;
    }

    private String value(String raw) { return raw == null || raw.isEmpty() ? "—" : raw; }

    @Override
    public int getItemCount() { return transactions.size(); }

    static class TransactionViewHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView reference;
        final TextView vehicle;
        final TextView amount;
        final TextView method;
        final TextView dates;
        final TextView created;
        final TextView note;
        final Spinner statusSpinner;
        final android.widget.Button delete;

        TransactionViewHolder(View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.textTransactionNumber);
            reference = itemView.findViewById(R.id.textTransactionReservation);
            vehicle = itemView.findViewById(R.id.textTransactionVehicle);
            amount = itemView.findViewById(R.id.textTransactionAmount);
            method = itemView.findViewById(R.id.textTransactionMethod);
            dates = itemView.findViewById(R.id.textTransactionDates);
            created = itemView.findViewById(R.id.textTransactionCreated);
            note = itemView.findViewById(R.id.textTransactionNote);
            statusSpinner = itemView.findViewById(R.id.spinnerTransactionStatusRow);
            delete = itemView.findViewById(R.id.btnDeleteTransaction);
        }
    }
}
