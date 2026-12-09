package com.rentgo.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.rentgo.app.R;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.models.Vehicle;
import com.rentgo.app.utils.UiUtils;

import java.util.List;

public class AdminVehicleAdapter extends RecyclerView.Adapter<AdminVehicleAdapter.VehicleViewHolder> {
    public interface AdminVehicleActions {
        void onEdit(Vehicle vehicle);
        void onToggleActive(Vehicle vehicle);
        void onArchive(Vehicle vehicle);
        void onPhotos(Vehicle vehicle);
        void onDelete(Vehicle vehicle);
    }

    private final List<Vehicle> vehicles;
    private final AdminVehicleActions actions;

    public AdminVehicleAdapter(List<Vehicle> vehicles, AdminVehicleActions actions) {
        this.vehicles = vehicles;
        this.actions = actions;
    }

    @NonNull
    @Override
    public VehicleViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_vehicle, parent, false);
        return new VehicleViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull VehicleViewHolder holder, int position) {
        Vehicle vehicle = vehicles.get(position);
        holder.name.setText(vehicle.displayName());
        holder.price.setText(holder.itemView.getContext().getString(
                R.string.price_per_day,
                com.rentgo.app.utils.TunisiaUtils.money(vehicle.daily_price)));
        String state = holder.itemView.getContext().getString(vehicle.is_archived
                ? R.string.state_archived
                : (vehicle.is_active ? R.string.state_active : R.string.state_inactive));
        holder.state.setText(state);
        holder.state.setTextColor(ContextCompat.getColor(
                holder.itemView.getContext(),
                vehicle.is_archived ? R.color.text_secondary
                        : (vehicle.is_active ? R.color.status_available : R.color.status_unavailable)
        ));

        holder.edit.setOnClickListener(v -> actions.onEdit(vehicle));
        holder.toggle.setOnClickListener(v -> actions.onToggleActive(vehicle));
        holder.archive.setOnClickListener(v -> actions.onArchive(vehicle));
        holder.photos.setOnClickListener(v -> actions.onPhotos(vehicle));
        holder.delete.setVisibility(View.VISIBLE);
        holder.delete.setOnClickListener(v -> actions.onDelete(vehicle));
    }

    @Override
    public int getItemCount() {
        return vehicles.size();
    }

    static class VehicleViewHolder extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView price;
        final TextView state;
        final View edit;
        final View toggle;
        final View archive;
        final View photos;
        final View delete;

        VehicleViewHolder(View itemView) {
            super(itemView);
            name = itemView.findViewById(R.id.textAdminVehicleName);
            price = itemView.findViewById(R.id.textAdminVehiclePrice);
            state = itemView.findViewById(R.id.textAdminVehicleState);
            edit = itemView.findViewById(R.id.btnEditVehicle);
            toggle = itemView.findViewById(R.id.btnToggleActive);
            archive = itemView.findViewById(R.id.btnArchiveVehicle);
            photos = itemView.findViewById(R.id.btnManagePhotos);
            delete = itemView.findViewById(R.id.btnDeleteVehicle);
        }
    }
}
