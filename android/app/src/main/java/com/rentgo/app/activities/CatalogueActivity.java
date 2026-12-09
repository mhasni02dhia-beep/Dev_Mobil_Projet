package com.rentgo.app.activities;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.rentgo.app.R;
import com.rentgo.app.adapters.VehicleAdapter;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.Vehicle;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.DateUtils;
import com.rentgo.app.utils.NavigationHelper;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.UiUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CatalogueActivity extends AppCompatActivity {
    private TextInputEditText searchField;
    private ChipGroup chipGroupCategory;
    private TextView textResultCount;
    private RecyclerView recycler;
    private View loadingState;
    private View emptyState;
    private View errorBanner;
    private String category;
    private String startDate;
    private String endDate;
    private String minPrice;
    private String maxPrice;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_catalogue);

        MaterialToolbar toolbar = findViewById(R.id.toolbarCatalogue);
        UiUtils.setupToolbar(this, toolbar, getString(R.string.nav_cars));
        toolbar.inflateMenu(R.menu.menu_catalogue);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_filter) {
                showFilters();
                return true;
            }
            return false;
        });

        searchField = findViewById(R.id.editSearch);
        chipGroupCategory = findViewById(R.id.chipGroupCategory);
        textResultCount = findViewById(R.id.textResultCount);
        recycler = findViewById(R.id.recyclerVehicles);
        loadingState = findViewById(R.id.loadingState);
        emptyState = findViewById(R.id.emptyState);
        errorBanner = findViewById(R.id.errorBanner);

        String initialSearch = getIntent().getStringExtra(Constants.EXTRA_SEARCH);
        if (initialSearch != null) searchField.setText(initialSearch);
        category = getIntent().getStringExtra(Constants.EXTRA_CATEGORY);
        startDate = getIntent().getStringExtra(Constants.EXTRA_START_DATE);
        endDate = getIntent().getStringExtra(Constants.EXTRA_END_DATE);
        selectChip(category);

        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        NavigationHelper.attach(this, bottomNav, NavigationHelper.TAB_CARS);

        recycler.setLayoutManager(new LinearLayoutManager(this));
        searchField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                loadVehicles();
                return true;
            }
            return false;
        });
        chipGroupCategory.setOnCheckedChangeListener((group, checkedId) -> {
            category = codeForChip(checkedId);
            loadVehicles();
        });

        loadVehicles();
    }

    private void selectChip(String code) {
        int id = R.id.chipAll;
        if ("ECONOMY".equals(code)) id = R.id.chipEconomy;
        else if ("COMPACT".equals(code)) id = R.id.chipCompact;
        else if ("SUV".equals(code)) id = R.id.chipSuv;
        else if ("LUXURY".equals(code)) id = R.id.chipLuxury;
        else if ("VAN".equals(code)) id = R.id.chipVan;
        chipGroupCategory.check(id);
    }

    private String codeForChip(int id) {
        if (id == R.id.chipEconomy) return "ECONOMY";
        if (id == R.id.chipCompact) return "COMPACT";
        if (id == R.id.chipSuv) return "SUV";
        if (id == R.id.chipLuxury) return "LUXURY";
        if (id == R.id.chipVan) return "VAN";
        return null;
    }

    private void showFilters() {
        View sheet = LayoutInflater.from(this).inflate(R.layout.sheet_catalogue_filters, null);
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        dialog.setContentView(sheet);

        TextInputEditText minField = sheet.findViewById(R.id.editMinPrice);
        TextInputEditText maxField = sheet.findViewById(R.id.editMaxPrice);
        TextView startView = sheet.findViewById(R.id.sheetStartDate);
        TextView endView = sheet.findViewById(R.id.sheetEndDate);
        minField.setText(minPrice);
        maxField.setText(maxPrice);
        startView.setText(startDate == null ? "" : DateUtils.toFrench(startDate));
        endView.setText(endDate == null ? "" : DateUtils.toFrench(endDate));

        startView.setOnClickListener(v -> DateUtils.pickDate(this, startDate, date -> {
            startDate = DateUtils.format(date);
            startView.setText(DateUtils.toFrench(startDate));
            if (endDate != null && endDate.compareTo(startDate) <= 0) {
                endDate = null;
                endView.setText("");
            }
        }));
        endView.setOnClickListener(v -> {
            if (startDate == null) {
                Toast.makeText(this, R.string.choose_start_date_first, Toast.LENGTH_SHORT).show();
                startView.performClick();
                return;
            }
            DateUtils.pickDate(this, endDate, date -> {
                if (DateUtils.format(date).compareTo(startDate) <= 0) {
                    Toast.makeText(this, R.string.error_end_date, Toast.LENGTH_SHORT).show();
                    return;
                }
                endDate = DateUtils.format(date);
                endView.setText(DateUtils.toFrench(endDate));
            });
        });

        sheet.findViewById(R.id.btnApplyFilters).setOnClickListener(v -> {
            String nextMin = UiUtils.text(minField);
            String nextMax = UiUtils.text(maxField);
            if (!nextMin.isEmpty() && !nextMax.isEmpty()
                    && Double.parseDouble(nextMin) > Double.parseDouble(nextMax)) {
                Toast.makeText(this, R.string.error_price_range, Toast.LENGTH_SHORT).show();
                return;
            }
            minPrice = nextMin.isEmpty() ? null : nextMin;
            maxPrice = nextMax.isEmpty() ? null : nextMax;
            dialog.dismiss();
            loadVehicles();
        });
        sheet.findViewById(R.id.btnResetFilters).setOnClickListener(v -> {
            minPrice = null;
            maxPrice = null;
            startDate = null;
            endDate = null;
            category = null;
            searchField.setText("");
            selectChip(null);
            dialog.dismiss();
            loadVehicles();
        });
        dialog.show();
    }

    private void resetFilters() {
        minPrice = null;
        maxPrice = null;
        startDate = null;
        endDate = null;
        category = null;
        searchField.setText("");
        selectChip(null);
    }

    private void loadVehicles() {
        StateViews.loading(loadingState, emptyState, errorBanner);
        textResultCount.setText("");
        Map<String, String> filters = new HashMap<>();
        String search = UiUtils.text(searchField);
        if (!search.isEmpty()) filters.put("search", search);
        if (category != null) filters.put("category", category);
        if (minPrice != null) filters.put("min_price", minPrice);
        if (maxPrice != null) filters.put("max_price", maxPrice);
        if (startDate != null && endDate != null) {
            filters.put("start_date", startDate);
            filters.put("end_date", endDate);
        }

        ApiClient.api().listVehicles(filters).enqueue(new SimpleCallback<List<Vehicle>>(
                vehicles -> {
                    List<Vehicle> data = vehicles == null
                            ? new ArrayList<>() : new ArrayList<>(vehicles);
                    textResultCount.setText(getString(R.string.catalogue_count, data.size()));
                    if (data.isEmpty()) {
                        StateViews.empty(loadingState, emptyState, errorBanner,
                                getString(R.string.catalogue_empty), v -> {
                                    resetFilters();
                                    loadVehicles();
                                });
                        recycler.setAdapter(new VehicleAdapter(
                                Collections.emptyList(), vehicle -> { }));
                        return;
                    }
                    StateViews.content(loadingState, emptyState, errorBanner);
                    recycler.setAdapter(new VehicleAdapter(data, vehicle -> {
                        android.content.Intent intent = new android.content.Intent(
                                this, VehicleDetailActivity.class);
                        intent.putExtra(Constants.EXTRA_VEHICLE_ID, vehicle.id);
                        if (startDate != null) {
                            intent.putExtra(Constants.EXTRA_START_DATE, startDate);
                            intent.putExtra(Constants.EXTRA_END_DATE, endDate);
                        }
                        startActivity(intent);
                    }));
                },
                message -> {
                    textResultCount.setText("");
                    StateViews.error(loadingState, emptyState, errorBanner,
                            getString(R.string.error_server_title), v -> loadVehicles());
                    recycler.setAdapter(new VehicleAdapter(
                            Collections.emptyList(), vehicle -> { }));
                }
        ));
    }
}
