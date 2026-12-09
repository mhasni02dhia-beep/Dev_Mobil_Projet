package com.rentgo.app.admin;

import android.os.Bundle;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.rentgo.app.R;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.Vehicle;
import com.rentgo.app.models.VehiclePayload;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.UiUtils;
import com.rentgo.app.utils.Validators;

public class AdminVehicleFormActivity extends AppCompatActivity {
    private int vehicleId;
    private EditText brand;
    private EditText model;
    private EditText price;
    private EditText seats;
    private EditText description;
    private Spinner categorySpinner;
    private Spinner transmissionSpinner;
    private Spinner fuelSpinner;
    private CompoundButton activeSwitch;
    private TextView errorView;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_vehicle_form);
        MaterialToolbar toolbar = findViewById(R.id.toolbarVehicleForm);
        UiUtils.setupToolbar(this, toolbar, getString(R.string.admin_vehicle_form_title));

        vehicleId = getIntent().getIntExtra(Constants.EXTRA_VEHICLE_ID, 0);
        if (vehicleId != 0) toolbar.setTitle(R.string.edit_vehicle_title);

        brand = findViewById(R.id.editBrand);
        model = findViewById(R.id.editModel);
        price = findViewById(R.id.editPrice);
        seats = findViewById(R.id.editSeats);
        description = findViewById(R.id.editDescription);
        categorySpinner = findViewById(R.id.spinnerVehicleCategory);
        transmissionSpinner = findViewById(R.id.spinnerTransmission);
        fuelSpinner = findViewById(R.id.spinnerFuel);
        activeSwitch = findViewById(R.id.switchActive);
        errorView = findViewById(R.id.textError);
        progressBar = findViewById(R.id.progressBar);

        activeSwitch.setChecked(true);
        findViewById(R.id.btnSaveVehicle).setOnClickListener(v -> save());

        if (vehicleId != 0) loadVehicle();
    }

    private void loadVehicle() {
        ApiClient.api().vehicle(vehicleId).enqueue(new SimpleCallback<Vehicle>(
                data -> {
                    if (data == null) return;
                    brand.setText(data.brand);
                    model.setText(data.model);
                    price.setText(data.daily_price);
                    seats.setText(String.valueOf(data.seats));
                    description.setText(data.description);
                    categorySpinner.setSelection(
                            Constants.vehicleCategoryPosition(data.category));
                    transmissionSpinner.setSelection(
                            Constants.transmissionPosition(data.transmission));
                    fuelSpinner.setSelection(Constants.fuelPosition(data.fuel));
                    activeSwitch.setChecked(data.is_active);
                },
                message -> UiUtils.showError(errorView, message)
        ));
    }

    private void save() {
        UiUtils.clearError(errorView);
        if (!Validators.isNotBlank(UiUtils.text(brand))
                || !Validators.isNotBlank(UiUtils.text(model))) {
            UiUtils.showError(errorView, getString(R.string.error_vehicle_identity));
            return;
        }
        if (!Validators.isPositiveNumber(UiUtils.text(price))) {
            UiUtils.showError(errorView, getString(R.string.error_vehicle_price));
            return;
        }
        if (!Validators.isPositiveNumber(UiUtils.text(seats))) {
            UiUtils.showError(errorView, getString(R.string.error_vehicle_seats));
            return;
        }

        int seatsCount;
        try {
            seatsCount = Integer.parseInt(UiUtils.text(seats));
        } catch (NumberFormatException e) {
            UiUtils.showError(errorView, getString(R.string.error_vehicle_seats));
            return;
        }
        if (seatsCount < 2 || seatsCount > 9) {
            UiUtils.showError(errorView, getString(R.string.error_vehicle_seats));
            return;
        }

        VehiclePayload payload = new VehiclePayload(
                UiUtils.text(brand),
                UiUtils.text(model),
                Constants.vehicleCategoryCode(categorySpinner.getSelectedItemPosition()),
                UiUtils.text(price),
                Constants.transmissionCode(transmissionSpinner.getSelectedItemPosition()),
                Constants.fuelCode(fuelSpinner.getSelectedItemPosition()),
                seatsCount,
                UiUtils.text(description),
                activeSwitch.isChecked(),
                false
        );

        UiUtils.showProgress(progressBar, true);
        retrofit2.Call<Vehicle> call = vehicleId == 0
                ? ApiClient.api().createVehicle(payload)
                : ApiClient.api().updateVehicle(vehicleId, payload);
        call.enqueue(new SimpleCallback<Vehicle>(
                ignored -> {
                    UiUtils.showProgress(progressBar, false);
                    Toast.makeText(this, R.string.vehicle_saved, Toast.LENGTH_SHORT).show();
                    finish();
                },
                message -> {
                    UiUtils.showProgress(progressBar, false);
                    UiUtils.showError(errorView, message);
                }
        ));
    }
}
