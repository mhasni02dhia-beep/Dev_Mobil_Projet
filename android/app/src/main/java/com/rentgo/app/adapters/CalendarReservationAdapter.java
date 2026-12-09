package com.rentgo.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.rentgo.app.R;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.utils.CalendarUtils;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.StatusViews;
import com.rentgo.app.utils.TunisiaUtils;

import java.util.List;

/** One reservation of the selected day; tap opens its detail sheet. */
public class CalendarReservationAdapter
        extends RecyclerView.Adapter<CalendarReservationAdapter.ReservationViewHolder> {
    public interface ReservationClick {
        void onOpen(Reservation reservation);
    }

    private final List<Reservation> reservations;
    private final ReservationClick click;

    public CalendarReservationAdapter(List<Reservation> reservations, ReservationClick click) {
        this.reservations = reservations;
        this.click = click;
    }

    @NonNull
    @Override
    public ReservationViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_calendar_reservation, parent, false);
        return new ReservationViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ReservationViewHolder holder, int position) {
        Reservation reservation = reservations.get(position);
        holder.vehicle.setText(reservation.vehicleName());
        StatusViews.apply(holder.status, reservation.status);
        holder.dates.setText(DateUtils.toFrench(reservation.start_date) + " → "
                + DateUtils.toFrench(reservation.end_date) + " · "
                + holder.itemView.getContext().getString(
                        R.string.days_count, reservation.duration_days));
        String pickup = CalendarUtils.shortTime(reservation.pickup_time);
        String returned = CalendarUtils.shortTime(reservation.return_time);
        String unknown = holder.itemView.getContext().getString(R.string.calendar_time_unknown);
        holder.times.setText(holder.itemView.getContext().getString(
                R.string.calendar_detail_pickup_time, pickup.isEmpty() ? unknown : pickup)
                + " · " + holder.itemView.getContext().getString(
                R.string.calendar_detail_return_time, returned.isEmpty() ? unknown : returned));
        holder.reference.setText(reservation.reference == null || reservation.reference.isEmpty()
                ? "" : holder.itemView.getContext().getString(
                        R.string.calendar_reference_label) + " : " + reservation.reference);
        holder.price.setText(TunisiaUtils.money(reservation.total_price));
        holder.card.setOnClickListener(v -> click.onOpen(reservation));
    }

    @Override
    public int getItemCount() {
        return reservations.size();
    }

    static class ReservationViewHolder extends RecyclerView.ViewHolder {
        final View card;
        final TextView vehicle;
        final TextView status;
        final TextView dates;
        final TextView times;
        final TextView reference;
        final TextView price;

        ReservationViewHolder(View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.cardCalendarReservation);
            vehicle = itemView.findViewById(R.id.textCalendarVehicle);
            status = itemView.findViewById(R.id.textCalendarStatus);
            dates = itemView.findViewById(R.id.textCalendarDates);
            times = itemView.findViewById(R.id.textCalendarTimes);
            reference = itemView.findViewById(R.id.textCalendarReference);
            price = itemView.findViewById(R.id.textCalendarPrice);
        }
    }
}
