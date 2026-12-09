package com.rentgo.app.admin;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.rentgo.app.R;
import com.rentgo.app.adapters.PhotoAdapter;
import com.rentgo.app.api.ApiClient;
import com.rentgo.app.api.SimpleCallback;
import com.rentgo.app.models.Vehicle;
import com.rentgo.app.models.VehicleImage;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.FileUtils;
import com.rentgo.app.utils.StateViews;
import com.rentgo.app.utils.UiUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;

public class AdminPhotosActivity extends AppCompatActivity {
    private static final int PICK_IMAGE_REQUEST = 71;

    private int vehicleId;
    private RecyclerView recycler;
    private View loadingState;
    private View emptyState;
    private View errorBanner;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_photos);
        MaterialToolbar toolbar = findViewById(R.id.toolbarPhotos);
        UiUtils.setupToolbar(this, toolbar, getString(R.string.admin_photos_title));

        vehicleId = getIntent().getIntExtra(Constants.EXTRA_VEHICLE_ID, 0);
        String vehicleName = getIntent().getStringExtra(Constants.EXTRA_VEHICLE_NAME);
        if (vehicleName != null && !vehicleName.trim().isEmpty()) {
            toolbar.setTitle(getString(R.string.photos_for_vehicle, vehicleName));
        }

        recycler = findViewById(R.id.recyclerPhotos);
        loadingState = findViewById(R.id.loadingState);
        emptyState = findViewById(R.id.emptyState);
        errorBanner = findViewById(R.id.errorBanner);
        recycler.setLayoutManager(new GridLayoutManager(this, 2));

        findViewById(R.id.fabAddPhoto).setOnClickListener(v -> pickImages());
        load();
    }

    private void pickImages() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(Intent.createChooser(intent,
                getString(R.string.choose_photos)), PICK_IMAGE_REQUEST);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_IMAGE_REQUEST || resultCode != RESULT_OK || data == null) return;

        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                uris.add(data.getClipData().getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) return;

        List<MultipartBody.Part> parts = new ArrayList<>();
        try {
            for (Uri uri : uris) {
                File file = FileUtils.fromUri(this, uri);
                RequestBody body = RequestBody.create(MediaType.parse("image/*"), file);
                parts.add(MultipartBody.Part.createFormData("images", file.getName(), body));
            }
        } catch (Exception e) {
            android.widget.Toast.makeText(this, R.string.photo_read_error,
                    android.widget.Toast.LENGTH_SHORT).show();
            return;
        }

        ApiClient.api().uploadImages(vehicleId, parts)
                .enqueue(new SimpleCallback<List<VehicleImage>>(
                        ignored -> {
                            android.widget.Toast.makeText(this, R.string.photos_added,
                                    android.widget.Toast.LENGTH_SHORT).show();
                            load();
                        },
                        message -> android.widget.Toast.makeText(this, message,
                                android.widget.Toast.LENGTH_LONG).show()
                ));
    }

    private void load() {
        StateViews.loading(loadingState, emptyState, errorBanner);
        ApiClient.api().vehicle(vehicleId).enqueue(new SimpleCallback<Vehicle>(
                data -> {
                    List<VehicleImage> images = data != null && data.images != null
                            ? data.images : new ArrayList<>();
                    if (images.isEmpty()) {
                        StateViews.empty(loadingState, emptyState, errorBanner,
                                getString(R.string.no_photos), v -> pickImages());
                        ((MaterialButton) emptyState.findViewById(R.id.btnEmptyAction))
                                .setText(R.string.add_photo);
                        recycler.setAdapter(new PhotoAdapter(images, image -> { }));
                        return;
                    }
                    StateViews.content(loadingState, emptyState, errorBanner);
                    recycler.setAdapter(new PhotoAdapter(images, image ->
                            new AlertDialog.Builder(this)
                                    .setTitle(R.string.btn_delete_photo)
                                    .setMessage(R.string.delete_photo_confirm)
                                    .setNegativeButton(R.string.cancel, null)
                                    .setPositiveButton(R.string.confirm,
                                            (dialog, which) -> delete(image.id))
                                    .show()));
                },
                message -> {
                    StateViews.error(loadingState, emptyState, errorBanner,
                            message, v -> load());
                    recycler.setAdapter(new PhotoAdapter(Collections.emptyList(), i -> { }));
                }
        ));
    }

    private void delete(int imageId) {
        ApiClient.api().deleteImage(vehicleId, imageId)
                .enqueue(new SimpleCallback<Void>(
                        ignored -> {
                            android.widget.Toast.makeText(this, R.string.photo_deleted,
                                    android.widget.Toast.LENGTH_SHORT).show();
                            load();
                        },
                        message -> android.widget.Toast.makeText(this, message,
                                android.widget.Toast.LENGTH_LONG).show()
                ));
    }
}
