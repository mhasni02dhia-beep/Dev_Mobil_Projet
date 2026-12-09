package com.rentgo.app.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.rentgo.app.R;
import com.rentgo.app.models.User;
import com.rentgo.app.utils.Constants;

import java.util.List;

/** Admin account-control rows; server has already filtered + permissioned data. */
public class AdminAccountAdapter extends RecyclerView.Adapter<AdminAccountAdapter.AccountViewHolder> {
    public interface AccountActions {
        void onCall(User user);
        void onWhatsApp(User user);
        void onSuspend(User user);
        void onReactivate(User user);
    }

    private final List<User> users;
    private final AccountActions actions;

    public AdminAccountAdapter(List<User> users, AccountActions actions) {
        this.users = users;
        this.actions = actions;
    }

    @NonNull
    @Override
    public AccountViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_account, parent, false);
        return new AccountViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull AccountViewHolder holder, int position) {
        User user = users.get(position);
        boolean active = Boolean.TRUE.equals(user.is_active);
        String name = user.displayName();
        holder.avatar.setText(initials(name));
        holder.name.setText(name);
        holder.username.setText(user.username == null ? "" : user.username);
        holder.role.setText(Constants.ROLE_ADMIN.equals(user.role)
                ? holder.itemView.getContext().getString(R.string.account_role_admin)
                : holder.itemView.getContext().getString(R.string.account_role_client));
        holder.state.setText(active
                ? holder.itemView.getContext().getString(R.string.account_active)
                : holder.itemView.getContext().getString(R.string.account_suspended));
        holder.state.setBackgroundResource(active
                ? R.drawable.bg_status_completed : R.drawable.bg_status_rejected);
        holder.contact.setText(user.phone == null || user.phone.trim().isEmpty() ? "—" : user.phone);
        holder.email.setText(user.email == null || user.email.isEmpty() ? "—" : user.email);
        if (!active && user.suspended_reason != null && !user.suspended_reason.trim().isEmpty()) {
            holder.reason.setVisibility(View.VISIBLE);
            holder.reason.setText(holder.itemView.getContext().getString(
                    R.string.account_suspended_reason, user.suspended_reason));
        } else {
            holder.reason.setVisibility(View.GONE);
        }
        boolean hasPhone = user.phone != null && !user.phone.trim().isEmpty();
        holder.call.setEnabled(hasPhone);
        holder.whatsApp.setEnabled(hasPhone);
        holder.call.setOnClickListener(v -> actions.onCall(user));
        holder.whatsApp.setOnClickListener(v -> actions.onWhatsApp(user));
        holder.suspend.setVisibility(active ? View.VISIBLE : View.GONE);
        holder.reactivate.setVisibility(active ? View.GONE : View.VISIBLE);
        holder.suspend.setOnClickListener(v -> actions.onSuspend(user));
        holder.reactivate.setOnClickListener(v -> actions.onReactivate(user));
    }

    private String initials(String name) {
        if (name == null || name.trim().isEmpty()) return "?";
        String[] parts = name.trim().split("\\s+");
        StringBuilder result = new StringBuilder();
        result.append(Character.toUpperCase(parts[0].charAt(0)));
        if (parts.length > 1) result.append(Character.toUpperCase(parts[1].charAt(0)));
        return result.toString();
    }

    @Override
    public int getItemCount() {
        return users.size();
    }

    static class AccountViewHolder extends RecyclerView.ViewHolder {
        final TextView avatar;
        final TextView name;
        final TextView username;
        final TextView role;
        final TextView state;
        final TextView contact;
        final TextView email;
        final TextView reason;
        final View call;
        final View whatsApp;
        final View suspend;
        final View reactivate;

        AccountViewHolder(View itemView) {
            super(itemView);
            avatar = itemView.findViewById(R.id.textAccountAvatar);
            name = itemView.findViewById(R.id.textAccountName);
            username = itemView.findViewById(R.id.textAccountUsername);
            role = itemView.findViewById(R.id.textAccountRole);
            state = itemView.findViewById(R.id.textAccountState);
            contact = itemView.findViewById(R.id.textAccountContact);
            email = itemView.findViewById(R.id.textAccountEmail);
            reason = itemView.findViewById(R.id.textAccountReason);
            call = itemView.findViewById(R.id.btnAccountCall);
            whatsApp = itemView.findViewById(R.id.btnAccountWhatsApp);
            suspend = itemView.findViewById(R.id.btnAccountSuspend);
            reactivate = itemView.findViewById(R.id.btnAccountReactivate);
        }
    }
}
