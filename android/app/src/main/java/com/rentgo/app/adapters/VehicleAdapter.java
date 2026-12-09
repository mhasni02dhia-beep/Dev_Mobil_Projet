package com.rentgo.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.rentgo.app.R;
import com.rentgo.app.models.Vehicle;
import com.rentgo.app.utils.StatusViews;
import com.rentgo.app.utils.UiUtils;

import java.util.List;

public class VehicleAdapter extends RecyclerView.Adapter<VehicleAdapter.VehicleViewHolder> {
    public interface OnVehicleClickListener {
        void onVehicleClick(Vehicle vehicle);
    }

    private final List<Vehicle> vehicles;
    private final OnVehicleClickListener listener;

    public VehicleAdapter(List<Vehicle> vehicles, OnVehicleClickListener listener) {
        this.vehicles = vehicles;
        this.listener = listener;
    }

    @NonNull
    @Override
    public VehicleViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_vehicle, parent, false);
        return new VehicleViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull VehicleViewHolder holder, int position) {
        Vehicle vehicle = vehicles.get(position);
        holder.name.setText(vehicle.displayName());
        holder.price.setText(holder.itemView.getContext().getString(
                R.string.price_per_day, UiUtils.money(vehicle.daily_price)));
        holder.category.setText(vehicle.category_display);
        holder.specs.setText(vehicle.seats + " places · "
                + nullToDash(vehicle.transmission_display) + " · "
                + nullToDash(vehicle.fuel_display));
        StatusViews.availability(holder.status, vehicle.availableNow());

        String imageUrl = vehicle.primaryImageUrl();
        holder.image.setContentDescription(vehicle.displayName());
        if (imageUrl == null || imageUrl.trim().isEmpty()) {
            Glide.with(holder.image).clear(holder.image);
            holder.image.setImageResource(R.drawable.ic_car_placeholder);
        } else {
            Glide.with(holder.image).load(imageUrl)
                    .placeholder(R.drawable.ic_car_placeholder)
                    .error(R.drawable.ic_car_placeholder)
                    .into(holder.image);
        }

        View.OnClickListener click = v -> listener.onVehicleClick(vehicle);
        holder.itemView.setOnClickListener(click);
        holder.details.setOnClickListener(click);
    }

    private String nullToDash(String value) {
        return value == null || value.trim().isEmpty() ? "—" : value;
    }

    @Override
    public int getItemCount() {
        return vehicles.size();
    }

    static class VehicleViewHolder extends RecyclerView.ViewHolder {
        final ImageView image;
        final TextView name;
        final TextView price;
        final TextView status;
        final TextView category;
        final TextView specs;
        final MaterialButton details;

        VehicleViewHolder(View itemView) {
            super(itemView);
            image = itemView.findViewById(R.id.imageVehicle);
            name = itemView.findViewById(R.id.textVehicleName);
            price = itemView.findViewById(R.id.textVehiclePrice);
            status = itemView.findViewById(R.id.textVehicleStatus);
            category = itemView.findViewById(R.id.textVehicleCategory);
            specs = itemView.findViewById(R.id.textVehicleSpecs);
            details = itemView.findViewById(R.id.btnViewDetails);
        }
    }
}
