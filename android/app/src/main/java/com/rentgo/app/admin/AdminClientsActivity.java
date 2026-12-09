package com.rentgo.app.admin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.rentgo.app.R;
import com.rentgo.app.adapters.AdminAccountAdapter;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.User;
import com.rentgo.app.utils.NavigationHelper;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.TunisiaUtils;
import com.rentgo.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Phase 5.2 — real admin account control, server-filtered + server-permissioned. */
public class AdminClientsActivity extends AppCompatActivity {
    private View loadingState;
    private View emptyState;
    private View errorBanner;
    private RecyclerView recycler;
    private TextInputEditText searchField;
    private int scope = 0; // 0 all, 1 clients, 2 admins, 3 suspended
    private String search = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_clients);
        MaterialToolbar toolbar = findViewById(R.id.toolbarAdminClients);
        UiUtils.setupToolbar(this, toolbar, getString(R.string.account_control_title));

        recycler = findViewById(R.id.recyclerAdminClients);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        loadingState = findViewById(R.id.loadingState);
        emptyState = findViewById(R.id.emptyState);
        errorBanner = findViewById(R.id.errorBanner);
        searchField = findViewById(R.id.editAccountSearch);

        BottomNavigationView nav = findViewById(R.id.adminBottomNav);
        NavigationHelper.attachAdmin(this, nav, 0);

        ChipGroup chips = findViewById(R.id.chipGroupAccountScope);
        chips.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.chipAccountsClients) scope = 1;
            else if (checkedId == R.id.chipAccountsAdmins) scope = 2;
            else if (checkedId == R.id.chipAccountsSuspended) scope = 3;
            else scope = 0;
            load();
        });

        searchField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                search = UiUtils.text(searchField).trim();
                load();
                return true;
            }
            return false;
        });

        load();
    }

    private void load() {
        StateViews.loading(loadingState, emptyState, errorBanner);
        Map<String, String> filters = new HashMap<>();
        filters.put("scope", scopeName());
        if (search != null && !search.isEmpty()) filters.put("search", search);

        ApiClient.api().adminAccounts(filters).enqueue(new SimpleCallback<List<User>>(
                accounts -> {
                    List<User> data = accounts == null ? new ArrayList<>() : accounts;
                    if (data.isEmpty()) {
                        StateViews.empty(loadingState, emptyState, errorBanner,
                                getString(R.string.account_no_results), null);
                        ((com.google.android.material.button.MaterialButton)
                                emptyState.findViewById(R.id.btnEmptyAction)).setVisibility(View.GONE);
                    } else {
                        StateViews.content(loadingState, emptyState, errorBanner);
                    }
                    recycler.setAdapter(new AdminAccountAdapter(data, new AdminAccountAdapter.AccountActions() {
                        @Override
                        public void onCall(User user) {
                            if (hasPhone(user)) TunisiaUtils.callAgency(AdminClientsActivity.this, user.phone);
                        }

                        @Override
                        public void onWhatsApp(User user) {
                            if (hasPhone(user)) TunisiaUtils.openWhatsApp(AdminClientsActivity.this, user.phone);
                        }

                        @Override
                        public void onSuspend(User user) {
                            confirmSuspend(user);
                        }

                        @Override
                        public void onReactivate(User user) {
                            reactivate(user.id);
                        }
                    }));
                },
                message -> StateViews.error(loadingState, emptyState, errorBanner,
                        message, v -> load())
        ));
    }

    private String scopeName() {
        if (scope == 1) return "CLIENT";
        if (scope == 2) return "ADMIN";
        if (scope == 3) return "SUSPENDED";
        return "ALL";
    }

    private boolean hasPhone(User user) {
        return user.phone != null && !user.phone.trim().isEmpty();
    }

    private void confirmSuspend(User user) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_suspend_account, null);
        TextInputEditText reasonField = dialogView.findViewById(R.id.editSuspendReason);
        new AlertDialog.Builder(this)
                .setTitle(R.string.account_suspend_title)
                .setMessage(user.displayName())
                .setView(dialogView)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.account_suspend, (dialog, which) -> {
                    String reason = UiUtils.text(reasonField).trim();
                    if (reason.isEmpty()) {
                        android.widget.Toast.makeText(this, R.string.account_reason_required,
                                android.widget.Toast.LENGTH_SHORT).show();
                        return;
                    }
                    suspend(user.id, reason);
                })
                .show();
    }

    private void suspend(int id, String reason) {
        Map<String, Object> body = new HashMap<>();
        body.put("reason", reason);
        ApiClient.api().suspendAccount(id, body).enqueue(new SimpleCallback<User>(
                ignored -> {
                    android.widget.Toast.makeText(this, R.string.account_suspended_success,
                            android.widget.Toast.LENGTH_SHORT).show();
                    load();
                },
                message -> android.widget.Toast.makeText(this, message,
                        android.widget.Toast.LENGTH_LONG).show()
        ));
    }

    private void reactivate(int id) {
        ApiClient.api().reactivateAccount(id).enqueue(new SimpleCallback<User>(
                ignored -> {
                    android.widget.Toast.makeText(this, R.string.account_reactivated_success,
                            android.widget.Toast.LENGTH_SHORT).show();
                    load();
                },
                message -> android.widget.Toast.makeText(this, message,
                        android.widget.Toast.LENGTH_LONG).show()
        ));
    }
}
