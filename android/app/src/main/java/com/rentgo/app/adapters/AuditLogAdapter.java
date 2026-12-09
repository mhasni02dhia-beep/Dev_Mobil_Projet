package com.rentgo.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.rentgo.app.R;
import com.rentgo.app.models.AuditLog;

import java.util.List;

public class AuditLogAdapter extends RecyclerView.Adapter<AuditLogAdapter.LogViewHolder> {
    private final List<AuditLog> logs;

    public AuditLogAdapter(List<AuditLog> logs) {
        this.logs = logs;
    }

    @NonNull
    @Override
    public LogViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_log, parent, false);
        return new LogViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull LogViewHolder holder, int position) {
        AuditLog log = logs.get(position);
        holder.action.setText(actionLabel(log.action));
        holder.createdAt.setText(holder.itemView.getContext().getString(
                R.string.audit_log_date, shortDateTime(log.created_at)));
        holder.actor.setText(holder.itemView.getContext().getString(
                R.string.audit_log_actor, log.actor_name == null || log.actor_name.isEmpty()
                        ? "—" : log.actor_name));
        holder.target.setText(holder.itemView.getContext().getString(
                R.string.audit_log_target, log.target == null || log.target.isEmpty()
                        ? "—" : log.target));
        holder.ip.setText(holder.itemView.getContext().getString(
                R.string.audit_log_ip, log.ip_address == null || log.ip_address.isEmpty()
                        ? "—" : log.ip_address));
    }

    private String shortDateTime(String raw) {
        if (raw == null || raw.isEmpty()) return "—";
        String value = raw.replace('T', ' ');
        return value.length() >= 16 ? value.substring(0, 16) : value;
    }

    private String actionLabel(String action) {
        if (action == null) return "—";
        switch (action) {
            case "reservation.create": return "Réservation créée";
            case "reservation.accept": return "Réservation confirmée";
            case "reservation.reject": return "Réservation refusée";
            case "reservation.cancel": return "Réservation annulée";
            case "rental.start": return "Location démarrée";
            case "rental.return": return "Location terminée";
            case "account.suspend": return "Compte suspendu";
            case "account.reactivate": return "Compte réactivé";
            case "vehicle.create": return "Véhicule ajouté";
            case "vehicle.update": return "Véhicule modifié";
            case "vehicle.archive": return "Véhicule archivé";
            case "photo.upload": return "Photo ajoutée";
            case "photo.delete": return "Photo supprimée";
            case "agency.settings": return "Paramètres agence";
            default: return action;
        }
    }

    @Override
    public int getItemCount() {
        return logs.size();
    }

    static class LogViewHolder extends RecyclerView.ViewHolder {
        final TextView action;
        final TextView createdAt;
        final TextView actor;
        final TextView target;
        final TextView ip;

        LogViewHolder(View itemView) {
            super(itemView);
            action = itemView.findViewById(R.id.textLogAction);
            createdAt = itemView.findViewById(R.id.textLogDate);
            actor = itemView.findViewById(R.id.textLogActor);
            target = itemView.findViewById(R.id.textLogTarget);
            ip = itemView.findViewById(R.id.textLogIp);
        }
    }
}
