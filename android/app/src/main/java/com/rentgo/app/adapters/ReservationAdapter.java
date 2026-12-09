package com.rentgo.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.rentgo.app.R;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.StatusViews;
import com.rentgo.app.utils.TunisiaUtils;

import java.util.List;

public class ReservationAdapter extends RecyclerView.Adapter<ReservationAdapter.ReservationViewHolder> {
    public interface ReservationActions {
        void onCancel(Reservation reservation);
        void onView(Reservation reservation);
    }

    private final List<Reservation> reservations;
    private final ReservationActions actions;

    public ReservationAdapter(List<Reservation> reservations, ReservationActions actions) {
        this.reservations = reservations;
        this.actions = actions;
    }

    @NonNull
    @Override
    public ReservationViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_reservation, parent, false);
        return new ReservationViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ReservationViewHolder holder, int position) {
        Reservation reservation = reservations.get(position);
        holder.vehicle.setText(reservation.vehicleName());
        holder.dates.setText(DateUtils.toFrench(reservation.start_date) + " → "
                + DateUtils.toFrench(reservation.end_date));
        StatusViews.apply(holder.status, reservation.status);
        holder.price.setText(TunisiaUtils.money(reservation.total_price));

        holder.cancel.setVisibility(reservation.can_cancel ? View.VISIBLE : View.GONE);
        holder.cancel.setOnClickListener(v -> actions.onCancel(reservation));
        holder.view.setOnClickListener(v -> actions.onView(reservation));
    }

    @Override
    public int getItemCount() {
        return reservations.size();
    }

    static class ReservationViewHolder extends RecyclerView.ViewHolder {
        final TextView vehicle;
        final TextView dates;
        final TextView status;
        final TextView price;
        final Button cancel;
        final Button view;

        ReservationViewHolder(View itemView) {
            super(itemView);
            vehicle = itemView.findViewById(R.id.textReservationVehicle);
            dates = itemView.findViewById(R.id.textReservationDates);
            status = itemView.findViewById(R.id.textReservationStatus);
            price = itemView.findViewById(R.id.textReservationPrice);
            cancel = itemView.findViewById(R.id.btnCancelReservation);
            view = itemView.findViewById(R.id.btnViewReservation);
        }
    }
}
