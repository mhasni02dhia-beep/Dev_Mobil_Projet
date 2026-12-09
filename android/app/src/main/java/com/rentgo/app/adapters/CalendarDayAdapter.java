package com.rentgo.app.adapters;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.rentgo.app.R;
import com.rentgo.app.models.CalendarDay;

import java.util.List;

/** Month/week grid. Dots summarise up to three reservation statuses (+N). */
public class CalendarDayAdapter extends RecyclerView.Adapter<CalendarDayAdapter.DayViewHolder> {
    public interface DayClick {
        void onDay(CalendarDay day);
    }

    private final Context context;
    private final List<CalendarDay> days;
    private final DayClick click;

    public CalendarDayAdapter(Context context, List<CalendarDay> days, DayClick click) {
        this.context = context;
        this.days = days;
        this.click = click;
    }

    @NonNull
    @Override
    public DayViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_calendar_day, parent, false);
        return new DayViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull DayViewHolder holder, int position) {
        CalendarDay day = days.get(position);
        if (day.iso == null || day.iso.isEmpty()) {
            holder.root.setVisibility(View.INVISIBLE);
            holder.root.setOnClickListener(null);
            return;
        }
        holder.root.setVisibility(View.VISIBLE);
        holder.number.setText(String.valueOf(day.dayOfMonth));

        GradientDrawable background = new GradientDrawable();
        background.setShape(GradientDrawable.RECTANGLE);
        background.setCornerRadius(dp(12));
        if (day.selected) {
            background.setColor(ContextCompat.getColor(context, R.color.navy_800));
            holder.number.setTextColor(ContextCompat.getColor(context, R.color.white));
        } else if (day.today) {
            background.setColor(ContextCompat.getColor(context, R.color.blue_50));
            background.setStroke(dp(2), ContextCompat.getColor(context, R.color.accent));
            holder.number.setTextColor(ContextCompat.getColor(context, R.color.navy_800));
        } else {
            background.setColor(ContextCompat.getColor(context,
                    day.inMonth ? R.color.white : R.color.surface_alt));
            holder.number.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
        }
        holder.root.setBackground(background);

        holder.dots.removeAllViews();
        int shown = Math.min(3, day.statuses.size());
        for (int i = 0; i < shown; i++) {
            View dot = new View(context);
            int size = dp(7);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
            params.setMargins(dp(2), 0, dp(2), 0);
            dot.setLayoutParams(params);
            dot.setBackground(ContextCompat.getDrawable(context, dotDrawable(day.statuses.get(i))));
            holder.dots.addView(dot);
        }
        if (day.eventCount > 3) {
            holder.more.setText(context.getString(R.string.calendar_dots_more, day.eventCount - 3));
            holder.more.setVisibility(View.VISIBLE);
        } else {
            holder.more.setVisibility(View.GONE);
        }
        holder.root.setOnClickListener(v -> click.onDay(day));
    }

    private int dotDrawable(String status) {
        if (com.rentgo.app.utils.Constants.STATUS_PENDING.equals(status)) {
            return R.drawable.bg_dot_pending;
        }
        if (com.rentgo.app.utils.Constants.STATUS_CONFIRMED.equals(status)) {
            return R.drawable.bg_dot_confirmed;
        }
        if (com.rentgo.app.utils.Constants.STATUS_IN_PROGRESS.equals(status)
                || com.rentgo.app.utils.Constants.STATUS_ACTIVE.equals(status)) {
            return R.drawable.bg_dot_active;
        }
        return R.drawable.bg_dot_done;
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics());
    }

    @Override
    public int getItemCount() {
        return days.size();
    }

    static class DayViewHolder extends RecyclerView.ViewHolder {
        final View root;
        final TextView number;
        final LinearLayout dots;
        final TextView more;

        DayViewHolder(View itemView) {
            super(itemView);
            root = itemView.findViewById(R.id.dayRoot);
            number = itemView.findViewById(R.id.textDayNumber);
            dots = itemView.findViewById(R.id.dotRow);
            more = itemView.findViewById(R.id.textDayMore);
        }
    }
}
