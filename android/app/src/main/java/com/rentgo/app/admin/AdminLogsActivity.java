package com.rentgo.app.admin;

import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.rentgo.app.R;
import com.rentgo.app.adapters.AuditLogAdapter;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.AuditLog;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.NavigationHelper;
import com.rentgo.app.utils.SimpleSpinnerListener;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Phase 5.3 — real, filterable administrative history. */
public class AdminLogsActivity extends AppCompatActivity {
    private static final int SCOPE_ALL = 0;
    private static final int SCOPE_RESERVATIONS = 1;
    private static final int SCOPE_ACCOUNTS = 2;
    private static final int SCOPE_VEHICLES = 3;
    private static final int SCOPE_RENTALS = 4;
    private static final int SCOPE_AGENCY = 5;
    private static final int SCOPE_PHOTOS = 6;

    private ViewState state;
    private RecyclerView recycler;
    private android.widget.EditText searchField;
    private Spinner actionSpinner;
    private TextView startDate;
    private TextView endDate;
    private int scope = SCOPE_ALL;
    private String start = "";
    private String end = "";

    private static class ViewState {
        android.view.View loading;
        android.view.View empty;
        android.view.View error;

        ViewState(android.view.View loading, android.view.View empty, android.view.View error) {
            this.loading = loading;
            this.empty = empty;
            this.error = error;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_logs);
        MaterialToolbar toolbar = findViewById(R.id.toolbarAdminLogs);
        UiUtils.setupToolbar(this, toolbar, getString(R.string.audit_log_title));

        recycler = findViewById(R.id.recyclerAdminLogs);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        state = new ViewState(findViewById(R.id.loadingState),
                findViewById(R.id.emptyState), findViewById(R.id.errorBanner));
        searchField = findViewById(R.id.editLogSearch);
        actionSpinner = findViewById(R.id.spinnerLogAction);
        startDate = findViewById(R.id.textLogStartDate);
        endDate = findViewById(R.id.textLogEndDate);

        BottomNavigationView nav = findViewById(R.id.adminBottomNav);
        NavigationHelper.attachAdmin(this, nav, 0);

        String[] labels = {
                getString(R.string.audit_log_all),
                getString(R.string.audit_log_filter_reservations),
                getString(R.string.audit_log_filter_accounts),
                getString(R.string.audit_log_filter_vehicles),
                getString(R.string.audit_log_filter_rentals),
                getString(R.string.audit_log_filter_agency),
                getString(R.string.audit_log_filter_photos)
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        actionSpinner.setAdapter(adapter);
        actionSpinner.setOnItemSelectedListener(new SimpleSpinnerListener(this::updateActionFilter));

        searchField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                load();
                return true;
            }
            return false;
        });

        startDate.setOnClickListener(v -> DateUtils.pickDate(this, start, date -> {
            start = DateUtils.format(date);
            startDate.setText(DateUtils.toFrench(start));
            load();
        }));
        endDate.setOnClickListener(v -> DateUtils.pickDate(this, end, date -> {
            end = DateUtils.format(date);
            endDate.setText(DateUtils.toFrench(end));
            load();
        }));
        findViewById(R.id.btnLogResetDates).setOnClickListener(v -> {
            start = "";
            end = "";
            startDate.setText(R.string.audit_log_start_date);
            endDate.setText(R.string.audit_log_end_date);
            load();
        });

        load();
    }

    private void updateActionFilter() {
        int position = actionSpinner.getSelectedItemPosition();
        if (position == 1) scope = SCOPE_RESERVATIONS;
        else if (position == 2) scope = SCOPE_ACCOUNTS;
        else if (position == 3) scope = SCOPE_VEHICLES;
        else if (position == 4) scope = SCOPE_RENTALS;
        else if (position == 5) scope = SCOPE_AGENCY;
        else if (position == 6) scope = SCOPE_PHOTOS;
        else scope = SCOPE_ALL;
        load();
    }

    private void load() {
        StateViews.loading(state.loading, state.empty, state.error);
        Map<String, String> filters = new HashMap<>();
        if (scope == SCOPE_RESERVATIONS) filters.put("action_prefix", "reservation.");
        else if (scope == SCOPE_ACCOUNTS) filters.put("action_prefix", "account.");
        else if (scope == SCOPE_VEHICLES) filters.put("action_prefix", "vehicle.");
        else if (scope == SCOPE_RENTALS) filters.put("action_prefix", "rental.");
        else if (scope == SCOPE_AGENCY) filters.put("action", "agency.settings");
        else if (scope == SCOPE_PHOTOS) filters.put("action_prefix", "photo.");
        String typed = UiUtils.text(searchField).trim();
        if (!typed.isEmpty()) filters.put("search", typed);
        if (start != null && !start.isEmpty()) filters.put("start_date", start);
        if (end != null && !end.isEmpty()) filters.put("end_date", end);

        ApiClient.api().adminLogs(filters).enqueue(new SimpleCallback<List<AuditLog>>(
                logs -> {
                    List<AuditLog> data = logs == null ? new ArrayList<>() : logs;
                    if (data.isEmpty()) {
                        StateViews.empty(state.loading, state.empty, state.error,
                                getString(R.string.audit_log_no_results), null);
                        ((com.google.android.material.button.MaterialButton)
                                state.empty.findViewById(R.id.btnEmptyAction)).setVisibility(android.view.View.GONE);
                    } else {
                        StateViews.content(state.loading, state.empty, state.error);
                    }
                    recycler.setAdapter(new AuditLogAdapter(data));
                },
                message -> StateViews.error(state.loading, state.empty, state.error,
                        message, v -> load())
        ));
    }
}
