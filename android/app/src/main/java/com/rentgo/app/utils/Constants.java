package com.rentgo.app.utils;

public final class Constants {
    // Emulator: 10.0.2.2 = the Windows host running Django.
    // Physical device on the same Wi-Fi: replace with http://<IP_PC>:8000/api/
    public static final String BASE_URL = "http://10.0.2.2:8000/api/";

    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_AGENCE = "AGENCE";
    public static final String ROLE_CLIENT = "CLIENT";

    public static boolean isAdminRole(String role) { return ROLE_ADMIN.equals(role); }

    public static boolean isManagerRole(String role) {
        return ROLE_ADMIN.equals(role) || ROLE_AGENCE.equals(role);
    }

    public static final String EXTRA_VEHICLE_ID = "vehicle_id";
    public static final String EXTRA_VEHICLE_NAME = "vehicle_name";
    public static final String EXTRA_DAILY_PRICE = "daily_price";
    public static final String EXTRA_RESERVATION_ID = "reservation_id";
    public static final String EXTRA_SEARCH = "search";
    public static final String EXTRA_CATEGORY = "category";
    public static final String EXTRA_START_DATE = "start_date";
    public static final String EXTRA_END_DATE = "end_date";
    public static final String EXTRA_GUEST_MODE = "guest_mode";
    public static final String EXTRA_PENDING_RESERVATION = "pending_reservation";

    public static final String DEFAULT_AGENCY_NAME = "RentGo Tunisie";
    public static final String DEFAULT_AGENCY_PHONE = "+216 20 000 000";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_CONFIRMED = "CONFIRMED";
    public static final String STATUS_REJECTED = "REJECTED";
    public static final String STATUS_CANCELLED = "CANCELLED";
    public static final String STATUS_IN_PROGRESS = "IN_PROGRESS";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_ACTIVE = "ACTIVE";

    private Constants() {
    }

    /** Position from R.array.category_filters -> API code. */
    public static String categoryCode(int position) {
        switch (position) {
            case 1: return "ECONOMY";
            case 2: return "COMPACT";
            case 3: return "SUV";
            case 4: return "LUXURY";
            case 5: return "VAN";
            default: return null;
        }
    }

    /** Position from R.array.vehicle_categories -> API code. */
    public static String vehicleCategoryCode(int position) {
        switch (position) {
            case 0: return "ECONOMY";
            case 1: return "COMPACT";
            case 2: return "SUV";
            case 3: return "LUXURY";
            case 4: return "VAN";
            default: return "ECONOMY";
        }
    }

    public static int vehicleCategoryPosition(String code) {
        if (code == null) return 0;
        switch (code) {
            case "COMPACT": return 1;
            case "SUV": return 2;
            case "LUXURY": return 3;
            case "VAN": return 4;
            default: return 0;
        }
    }

    public static String transmissionCode(int position) {
        return position == 1 ? "AUTOMATIC" : "MANUAL";
    }

    public static int transmissionPosition(String code) {
        return "AUTOMATIC".equals(code) ? 1 : 0;
    }

    public static String fuelCode(int position) {
        switch (position) {
            case 1: return "DIESEL";
            case 2: return "HYBRID";
            case 3: return "ELECTRIC";
            default: return "PETROL";
        }
    }

    public static int fuelPosition(String code) {
        if (code == null) return 0;
        switch (code) {
            case "DIESEL": return 1;
            case "HYBRID": return 2;
            case "ELECTRIC": return 3;
            default: return 0;
        }
    }

    /** Position from R.array.reservation_status_filters -> API code. */
    public static String statusCode(int position) {
        switch (position) {
            case 1: return STATUS_PENDING;
            case 2: return STATUS_CONFIRMED;
            case 3: return STATUS_REJECTED;
            case 4: return STATUS_CANCELLED;
            case 5: return STATUS_IN_PROGRESS;
            case 6: return STATUS_COMPLETED;
            default: return null;
        }
    }
}
