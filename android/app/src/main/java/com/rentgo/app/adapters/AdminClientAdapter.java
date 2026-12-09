package com.rentgo.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.rentgo.app.R;
import com.rentgo.app.models.User;

import java.util.List;

public class AdminClientAdapter extends RecyclerView.Adapter<AdminClientAdapter.ClientViewHolder> {
    public interface ClientActions {
        void onCall(User user);
        void onWhatsApp(User user);
    }

    private final List<User> users;
    private final ClientActions actions;

    public AdminClientAdapter(List<User> users, ClientActions actions) {
        this.users = users;
        this.actions = actions;
    }

    @NonNull
    @Override
    public ClientViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_client, parent, false);
        return new ClientViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ClientViewHolder holder, int position) {
        User user = users.get(position);
        holder.name.setText(user.displayName());
        String phone = user.phone == null || user.phone.trim().isEmpty() ? "—" : user.phone;
        holder.contact.setText(phone + " · " + (user.username == null ? "" : user.username));
        holder.email.setText(user.email == null || user.email.isEmpty() ? "—" : user.email);
        boolean hasPhone = user.phone != null && !user.phone.trim().isEmpty();
        holder.call.setEnabled(hasPhone);
        holder.whatsApp.setEnabled(hasPhone);
        holder.call.setOnClickListener(v -> actions.onCall(user));
        holder.whatsApp.setOnClickListener(v -> actions.onWhatsApp(user));
    }

    @Override
    public int getItemCount() {
        return users.size();
    }

    static class ClientViewHolder extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView contact;
        final TextView email;
        final View call;
        final View whatsApp;

        ClientViewHolder(View itemView) {
            super(itemView);
            name = itemView.findViewById(R.id.textAdminClientName);
            contact = itemView.findViewById(R.id.textAdminClientContact);
            email = itemView.findViewById(R.id.textAdminClientEmail);
            call = itemView.findViewById(R.id.btnAdminClientCall);
            whatsApp = itemView.findViewById(R.id.btnAdminClientWhatsApp);
        }
    }
}
