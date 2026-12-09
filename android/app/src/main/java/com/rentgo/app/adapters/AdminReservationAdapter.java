package com.rentgo.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.rentgo.app.R;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.StatusViews;
import com.rentgo.app.utils.TunisiaUtils;

import java.util.List;

public class AdminReservationAdapter
        extends RecyclerView.Adapter<AdminReservationAdapter.ReservationViewHolder> {
    public interface AdminReservationActions {
        void onAccept(Reservation reservation);
        void onReject(Reservation reservation);
        void onStart(Reservation reservation);
        void onReturn(Reservation reservation);
        void onClient(Reservation reservation);
    }

    private final List<Reservation> reservations;
    private final AdminReservationActions actions;

    public AdminReservationAdapter(List<Reservation> reservations,
                                   AdminReservationActions actions) {
        this.reservations = reservations;
        this.actions = actions;
    }

    @NonNull
    @Override
    public ReservationViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_reservation, parent, false);
        return new ReservationViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ReservationViewHolder holder, int position) {
        Reservation reservation = reservations.get(position);
        String client = reservation.customer_name == null
                || reservation.customer_name.trim().isEmpty()
                ? holder.itemView.getContext().getString(R.string.guest_reservation)
                : reservation.customer_name;
        holder.client.setText(client);
        holder.vehicle.setText(reservation.vehicleName());
        holder.dates.setText(DateUtils.toFrench(reservation.start_date) + " → "
                + DateUtils.toFrench(reservation.end_date) + " · "
                + holder.itemView.getContext().getString(
                        R.string.days_count, reservation.duration_days));
        StatusViews.apply(holder.status, reservation.status);
        holder.price.setText(TunisiaUtils.money(reservation.total_price));

        boolean pending = Constants.STATUS_PENDING.equals(reservation.status);
        boolean confirmed = Constants.STATUS_CONFIRMED.equals(reservation.status);
        boolean inProgress = Constants.STATUS_IN_PROGRESS.equals(reservation.status);

        holder.accept.setVisibility(pending ? View.VISIBLE : View.GONE);
        holder.reject.setVisibility(pending ? View.VISIBLE : View.GONE);
        holder.start.setVisibility(confirmed ? View.VISIBLE : View.GONE);
        holder.returnRental.setVisibility(
                inProgress && reservation.rental_id != null ? View.VISIBLE : View.GONE);

        holder.accept.setOnClickListener(v -> actions.onAccept(reservation));
        holder.reject.setOnClickListener(v -> actions.onReject(reservation));
        holder.start.setOnClickListener(v -> actions.onStart(reservation));
        holder.returnRental.setOnClickListener(v -> actions.onReturn(reservation));
        holder.clientButton.setOnClickListener(v -> actions.onClient(reservation));
    }

    @Override
    public int getItemCount() {
        return reservations.size();
    }

    static class ReservationViewHolder extends RecyclerView.ViewHolder {
        final TextView client;
        final TextView vehicle;
        final TextView dates;
        final TextView status;
        final TextView price;
        final View accept;
        final View reject;
        final View start;
        final View returnRental;
        final View clientButton;

        ReservationViewHolder(View itemView) {
            super(itemView);
            client = itemView.findViewById(R.id.textAdminResClient);
            vehicle = itemView.findViewById(R.id.textAdminResVehicle);
            dates = itemView.findViewById(R.id.textAdminResDates);
            status = itemView.findViewById(R.id.textAdminResStatus);
            price = itemView.findViewById(R.id.textAdminResPrice);
            accept = itemView.findViewById(R.id.btnAccept);
            reject = itemView.findViewById(R.id.btnReject);
            start = itemView.findViewById(R.id.btnStartRental);
            returnRental = itemView.findViewById(R.id.btnReturnRental);
            clientButton = itemView.findViewById(R.id.btnViewClient);
        }
    }
}
