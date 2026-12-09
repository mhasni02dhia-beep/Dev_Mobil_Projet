package com.rentgo.app.utils;

import android.view.View;
import android.widget.AdapterView;
import android.widget.AdapterView.OnItemSelectedListener;

/** Fires the same action for any spinner selection (position 0 = no filter). */
public class SimpleSpinnerListener implements OnItemSelectedListener {
    private final Runnable onChange;

    public SimpleSpinnerListener(Runnable onChange) {
        this.onChange = onChange;
    }

    @Override
    public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
        onChange.run();
    }

    @Override
    public void onNothingSelected(AdapterView<?> parent) {
        // Nothing to do.
    }
}
