package com.rentgo.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.rentgo.app.R;
import com.rentgo.app.models.Rental;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.StatusViews;

import java.util.List;

public class RentalAdapter extends RecyclerView.Adapter<RentalAdapter.RentalViewHolder> {
    public interface RentalActions {
        void onReturn(Rental rental);
    }

    private final List<Rental> rentals;
    private final RentalActions actions;

    public RentalAdapter(List<Rental> rentals, RentalActions actions) {
        this.rentals = rentals;
        this.actions = actions;
    }

    @NonNull
    @Override
    public RentalViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_rental, parent, false);
        return new RentalViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RentalViewHolder holder, int position) {
        Rental rental = rentals.get(position);
        holder.vehicle.setText(rental.vehicleName());
        holder.client.setText(holder.itemView.getContext().getString(
                R.string.rental_client_label) + " : " + rental.customer_name);
        holder.period.setText(holder.itemView.getContext().getString(
                R.string.rental_return_label) + " : "
                + (rental.return_date == null
                        ? holder.itemView.getContext().getString(R.string.rental_ongoing)
                        : DateUtils.toFrench(rental.return_date)));
        StatusViews.apply(holder.status, Constants.STATUS_ACTIVE.equals(rental.status)
                ? Constants.STATUS_IN_PROGRESS : rental.status);

        boolean active = Constants.STATUS_ACTIVE.equals(rental.status);
        holder.returnButton.setVisibility(active ? View.VISIBLE : View.GONE);
        holder.returnButton.setOnClickListener(v -> actions.onReturn(rental));
    }

    @Override
    public int getItemCount() {
        return rentals.size();
    }

    static class RentalViewHolder extends RecyclerView.ViewHolder {
        final TextView vehicle;
        final TextView client;
        final TextView period;
        final TextView status;
        final View returnButton;

        RentalViewHolder(View itemView) {
            super(itemView);
            vehicle = itemView.findViewById(R.id.textRentalVehicle);
            client = itemView.findViewById(R.id.textRentalClient);
            period = itemView.findViewById(R.id.textRentalPeriod);
            status = itemView.findViewById(R.id.textRentalStatus);
            returnButton = itemView.findViewById(R.id.btnReturnRental);
        }
    }
}
