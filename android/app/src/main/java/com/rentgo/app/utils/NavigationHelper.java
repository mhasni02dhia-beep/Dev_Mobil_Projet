package com.rentgo.app.utils;

import android.app.Activity;
import android.content.Intent;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.rentgo.app.R;
import com.rentgo.app.activities.HomeActivity;
import com.rentgo.app.activities.MyReservationsActivity;
import com.rentgo.app.activities.ProfileActivity;
import com.rentgo.app.activities.CatalogueActivity;
import com.rentgo.app.admin.AdminDashboardActivity;
import com.rentgo.app.admin.AdminReservationsActivity;
import com.rentgo.app.admin.AdminVehiclesActivity;

/** Shared bottom navigation for the four client tabs. */
public final class NavigationHelper {
    public static final int TAB_HOME = 0;
    public static final int TAB_CARS = 1;
    public static final int TAB_RESERVATIONS = 2;
    public static final int TAB_PROFILE = 3;

    private NavigationHelper() {
    }

    public static void attachAdmin(Activity activity, BottomNavigationView nav, int currentTab) {
        int[] itemIds = {
                R.id.nav_admin_dashboard, R.id.nav_admin_vehicles, R.id.nav_admin_reservations
        };
        nav.setSelectedItemId(itemIds[currentTab]);
        nav.setOnItemSelectedListener(item -> {
            int target = item.getItemId();
            if (target == itemIds[currentTab]) return true;
            Class<?> activityClass;
            if (target == R.id.nav_admin_dashboard) activityClass = AdminDashboardActivity.class;
            else if (target == R.id.nav_admin_vehicles) activityClass = AdminVehiclesActivity.class;
            else activityClass = AdminReservationsActivity.class;

            if (activity.getClass() == activityClass) return true;
            Intent intent = new Intent(activity, activityClass);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            activity.startActivity(intent);
            return true;
        });
    }

    public static void attach(Activity activity, BottomNavigationView nav, int currentTab) {
        int[] itemIds = {
                R.id.nav_home, R.id.nav_cars, R.id.nav_reservations, R.id.nav_profile
        };
        nav.setSelectedItemId(itemIds[currentTab]);
        nav.setOnItemSelectedListener(item -> {
            int target = item.getItemId();
            if (target == itemIds[currentTab]) return true;
            Class<?> activityClass;
            if (target == R.id.nav_home) activityClass = HomeActivity.class;
            else if (target == R.id.nav_cars) activityClass = CatalogueActivity.class;
            else if (target == R.id.nav_reservations) activityClass = MyReservationsActivity.class;
            else activityClass = ProfileActivity.class;

            if (activity.getClass() == activityClass) return true;
            Intent intent = new Intent(activity, activityClass);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            activity.startActivity(intent);
            return true;
        });
    }
}
