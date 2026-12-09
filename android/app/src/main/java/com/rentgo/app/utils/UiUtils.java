package com.rentgo.app.utils;

import android.app.Activity;
import android.view.View;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;

public final class UiUtils {
    private UiUtils() {
    }

    public static String text(EditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    public static void setupToolbar(Activity activity, MaterialToolbar toolbar, String title) {
        if (!(activity instanceof AppCompatActivity)) return;
        ((AppCompatActivity) activity).setSupportActionBar(toolbar);
        toolbar.setTitle(title);
        ActionBar actionBar = ((AppCompatActivity) activity).getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setHomeButtonEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> activity.finish());
    }

    public static void showError(TextView errorView, String message) {
        errorView.setText(message);
        errorView.setVisibility(View.VISIBLE);
    }

    public static void clearError(TextView errorView) {
        errorView.setText("");
        errorView.setVisibility(View.GONE);
    }

    public static void showProgress(ProgressBar progressBar, boolean show) {
        progressBar.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    public static String money(String rawAmount) {
        return TunisiaUtils.money(rawAmount);
    }

    public static String statusColorLabel(String status) {
        if (status == null) return "—";
        return status.replace('_', ' ');
    }
}
