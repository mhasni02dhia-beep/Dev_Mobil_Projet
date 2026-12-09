package com.rentgo.app.utils;

import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.rentgo.app.R;

/** Status chips with one background/text colour pair per status. */
public final class StatusViews {
    private StatusViews() {
    }

    public static void apply(TextView view, String status) {
        if (status == null) status = "";
        int background;
        int color;
        int dot;
        int label;
        switch (status) {
            case Constants.STATUS_PENDING:
                background = R.drawable.bg_status_pending;
                color = R.color.on_warning_container;
                dot = R.drawable.bg_dot_pending;
                label = R.string.status_pending;
                break;
            case Constants.STATUS_CONFIRMED:
                background = R.drawable.bg_status_confirmed;
                color = R.color.on_info_container;
                dot = R.drawable.bg_dot_confirmed;
                label = R.string.status_confirmed;
                break;
            case Constants.STATUS_IN_PROGRESS:
                background = R.drawable.bg_status_active;
                color = R.color.on_info_container;
                dot = R.drawable.bg_dot_active;
                label = R.string.status_in_progress;
                break;
            case Constants.STATUS_COMPLETED:
                background = R.drawable.bg_status_completed;
                color = R.color.on_success_container;
                dot = R.drawable.bg_dot_done;
                label = R.string.status_completed;
                break;
            case Constants.STATUS_REJECTED:
                background = R.drawable.bg_status_rejected;
                color = R.color.on_error_container;
                dot = R.drawable.bg_dot_done;
                label = R.string.status_rejected;
                break;
            case Constants.STATUS_CANCELLED:
                background = R.drawable.bg_status_cancelled;
                color = R.color.text_secondary;
                dot = R.drawable.bg_dot_done;
                label = R.string.status_cancelled;
                break;
            default:
                background = R.drawable.bg_status_cancelled;
                color = R.color.text_secondary;
                dot = R.drawable.bg_dot_done;
                label = R.string.status_unknown;
                break;
        }
        view.setBackgroundResource(background);
        view.setTextColor(ContextCompat.getColor(view.getContext(), color));
        view.setText(label);
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, 0, 0, 0);
        view.setCompoundDrawablePadding(6);
    }

    public static void availability(TextView view, boolean available) {
        view.setBackgroundResource(available
                ? R.drawable.bg_status_available : R.drawable.bg_status_cancelled);
        view.setTextColor(ContextCompat.getColor(view.getContext(),
                available ? R.color.status_available : R.color.text_secondary));
        view.setText(available ? R.string.vehicle_available : R.string.vehicle_unavailable);
    }
}
