package com.rentgo.app.utils;

import android.view.View;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.rentgo.app.R;

/** Common loading / empty / error states shared by list screens. */
public final class StateViews {
    private StateViews() {
    }

    public static void loading(View loading, View empty, View error) {
        loading.setVisibility(View.VISIBLE);
        empty.setVisibility(View.GONE);
        error.setVisibility(View.GONE);
    }

    public static void content(View loading, View empty, View error) {
        loading.setVisibility(View.GONE);
        empty.setVisibility(View.GONE);
        error.setVisibility(View.GONE);
    }

    public static void empty(View loading, View empty, View error, String message,
                             View.OnClickListener action) {
        loading.setVisibility(View.GONE);
        error.setVisibility(View.GONE);
        empty.setVisibility(View.VISIBLE);
        ((TextView) empty.findViewById(R.id.textEmptyMessage)).setText(message);
        MaterialButton button = empty.findViewById(R.id.btnEmptyAction);
        if (action == null) {
            button.setVisibility(View.GONE);
        } else {
            button.setVisibility(View.VISIBLE);
            button.setOnClickListener(action);
        }
    }

    public static void error(View loading, View empty, View error, String message,
                             View.OnClickListener retry) {
        loading.setVisibility(View.GONE);
        empty.setVisibility(View.GONE);
        error.setVisibility(View.VISIBLE);
        ((TextView) error.findViewById(R.id.textErrorMessage)).setText(message);
        error.findViewById(R.id.btnRetry).setOnClickListener(retry);
    }
}
