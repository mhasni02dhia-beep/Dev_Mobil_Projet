package com.rentgo.app.local;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.google.gson.Gson;
import com.rentgo.app.models.AgencySettings;
import com.rentgo.app.models.AppNotification;
import com.rentgo.app.models.Rental;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.models.Vehicle;
import com.rentgo.app.utils.Constants;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Offline persistence + business rules; no Django, no HTTP server. */
public final class LocalRentGoStore {
    /** Legacy SharedPreferences JSON source, migrated once into SQLite. */
    private static final String PREFS = "rentgo_local_java_db";
    private static final String KEY_DB = "db";
    private static final String SQLITE_DB = "rentgo_local.sqlite";
    private static final String TABLE_STATE = "rentgo_state";
    private static final int SQLITE_VERSION = 1;
    private static LocalRentGoStore instance;

    private final SharedPreferences legacyPreferences;
    private final SQLiteStateHelper sqlite;
    private final Gson gson = new Gson();
    private final SecureRandom random = new SecureRandom();
    private LocalDatabase db;

    private LocalRentGoStore(Context context) {
        Context appContext = context.getApplicationContext();
        legacyPreferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        sqlite = new SQLiteStateHelper(appContext);
        load();
    }

    public static synchronized LocalRentGoStore get(Context context) {
        if (instance == null) instance = new LocalRentGoStore(context);
        return instance;
    }

    public synchronized LocalDatabase db() {
        return db;
    }

    public synchronized void save() {
        ContentValues values = new ContentValues();
        values.put("id", 1);
        values.put("json", gson.toJson(db));
        sqlite.getWritableDatabase().insertWithOnConflict(
                TABLE_STATE, null, values, SQLiteDatabase.CONFLICT_REPLACE);
    }

    private void load() {
        String sqliteJson = readSqliteSnapshot();
        String legacyJson = legacyPreferences.getString(KEY_DB, null);
        String json = sqliteJson == null ? legacyJson : sqliteJson;
        try {
            db = json == null ? null : gson.fromJson(json, LocalDatabase.class);
        } catch (Exception ignored) {
            db = null;
        }
        if (db == null) {
            db = new LocalDatabase();
            seed();
        } else {
            normalize(db);
        }
        // Always persist / migrate the current snapshot into SQLite.
        save();
    }

    private String readSqliteSnapshot() {
        SQLiteDatabase database = sqlite.getReadableDatabase();
        Cursor cursor = database.query(
                TABLE_STATE, new String[]{"json"}, "id = ?", new String[]{"1"},
                null, null, null, "1");
        try {
            return cursor.moveToFirst() ? cursor.getString(0) : null;
        } finally {
            cursor.close();
        }
    }

    private static void normalize(LocalDatabase database) {
        if (database.vehicles == null) database.vehicles = new ArrayList<>();
        if (database.reservations == null) database.reservations = new ArrayList<>();
        if (database.rentals == null) database.rentals = new ArrayList<>();
        if (database.notifications == null) database.notifications = new ArrayList<>();
        if (database.users == null) database.users = new ArrayList<>();
        if (database.transactions == null) database.transactions = new ArrayList<>();
        if (database.auditLogs == null) database.auditLogs = new ArrayList<>();
        if (database.technicalFuel == null) database.technicalFuel = new ArrayList<>();
        if (database.technicalInspections == null) database.technicalInspections = new ArrayList<>();
        if (database.inspectionAttachments == null) database.inspectionAttachments = new ArrayList<>();
        if (database.technicalParts == null) database.technicalParts = new ArrayList<>();
        if (database.stockMovements == null) database.stockMovements = new ArrayList<>();
        if (database.technicalRepairs == null) database.technicalRepairs = new ArrayList<>();
        if (database.repairParts == null) database.repairParts = new ArrayList<>();
        if (database.repairAttachments == null) database.repairAttachments = new ArrayList<>();
        if (database.technicalAccidents == null) database.technicalAccidents = new ArrayList<>();
        if (database.accidentAttachments == null) database.accidentAttachments = new ArrayList<>();
        if (database.nextTechnicalId < 1) database.nextTechnicalId = 1;
        if (database.passwordResetTokens == null) database.passwordResetTokens = new ArrayList<>();
        migrateLegacyAccounts(database);
        if (database.agency == null) database.agency = new AgencySettings();
        if (database.nextVehicleId < 1) database.nextVehicleId = 1;
        if (database.nextReservationId < 1) database.nextReservationId = 1;
        if (database.nextRentalId < 1) database.nextRentalId = 1;
        if (database.nextNotificationId < 1) database.nextNotificationId = 1;
        if (database.nextUserId < 1) database.nextUserId = 1;
        if (database.nextTransactionId < 1) database.nextTransactionId = 1;
        if (database.nextAuditLogId < 1) database.nextAuditLogId = 1;
        if (database.nextImageId < 1) database.nextImageId = 1;
        if (database.agency != null) {
            String agencyEmail = database.agency.email == null ? "" : database.agency.email.trim();
            if (agencyEmail.isEmpty() || "contact@rentgo.local".equalsIgnoreCase(agencyEmail)
                    || "contact@rentgo.tn".equalsIgnoreCase(agencyEmail)) {
                database.agency.email = "agence@gmail.com";
            }
        }
    }

    private static void migrateLegacyAccounts(LocalDatabase database) {
        renameLegacyUser(database, "admin.rentgo", "admin@gmail.com", "admin@gmail.com");
        renameLegacyUser(database, "client", "client@gmail.com", "client@gmail.com");
        renameLegacyUser(database, "client.demo", "client@gmail.com", "client@gmail.com");
        for (LocalUser user : database.users) {
            if (user.username != null && user.username.equalsIgnoreCase("agence@gmail.com")
                    && !Constants.ROLE_ADMIN.equals(user.role)) {
                user.role = Constants.ROLE_AGENCE;
            }
        }
        if (!hasUsername(database.users, "agence@gmail.com")
                && !hasEmail(database.users, "agence@gmail.com")) {
            LocalUser agence = new LocalUser();
            agence.id = nextFreeUserId(database.users);
            agence.username = "agence@gmail.com";
            agence.email = "agence@gmail.com";
            agence.password = "Agence@1234";
            agence.first_name = "Agence";
            agence.last_name = "";
            agence.phone = "+216 20 000 000";
            agence.role = Constants.ROLE_AGENCE;
            agence.is_active = true;
            agence.display_name = "Agence";
            agence.date_joined = today();
            database.users.add(agence);
            if (database.nextUserId <= agence.id) database.nextUserId = agence.id + 1;
        }
    }

    private static void renameLegacyUser(LocalDatabase database, String oldName,
                                         String newName, String newEmail) {
        if (hasUsername(database.users, newName)) return;
        for (LocalUser user : database.users) {
            if (user.username != null && user.username.equalsIgnoreCase(oldName)) {
                user.username = newName;
                user.email = newEmail;
                return;
            }
        }
    }

    private static boolean hasUsername(List<LocalUser> users, String username) {
        for (LocalUser user : users) {
            if (user.username != null && user.username.equalsIgnoreCase(username)) return true;
        }
        return false;
    }

    private static boolean hasEmail(List<LocalUser> users, String email) {
        for (LocalUser user : users) {
            if (user.email != null && user.email.equalsIgnoreCase(email)) return true;
        }
        return false;
    }

    private static int nextFreeUserId(List<LocalUser> users) {
        int id = 1;
        while (true) {
            boolean used = false;
            for (LocalUser user : users) if (user.id == id) { used = true; break; }
            if (!used) return id;
            id++;
        }
    }

    private static final class SQLiteStateHelper extends SQLiteOpenHelper {
        SQLiteStateHelper(Context context) {
            super(context, SQLITE_DB, null, SQLITE_VERSION);
        }

        @Override
        public void onCreate(SQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS rentgo_state "
                    + "(id INTEGER PRIMARY KEY, json TEXT NOT NULL)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase database, int oldVersion, int newVersion) {
            // Snapshot schema remains stable; application-level Gson fields are additive.
        }
    }

    private void seed() {
        db.agency.id = 1;
        db.agency.name = "RentGo Tunisie";
        db.agency.phone = "+216 20 000 000";
        db.agency.whatsapp = "+216 20 000 000";
        db.agency.email = "agence@gmail.com";
        db.agency.address = "Tunis, Tunisie";
        db.agency.governorate = "Tunis";
        db.agency.city = "Tunis";
        db.agency.region = "Grand Tunis";
        db.agency.conditions_text = "";
        db.agency.currency = "TND";
        db.agency.currency_symbol = "DT";

        addUser("admin@gmail.com", "Admin@1234", "Agence", "RentGo",
                Constants.ROLE_ADMIN, "+216 20 000 000", "admin@gmail.com");
        addUser("client@gmail.com", "Client@1234", "Client", "",
                Constants.ROLE_CLIENT, "+216 21 111 111", "client@gmail.com");
        addUser("agence@gmail.com", "Agence@1234", "Agence", "",
                Constants.ROLE_AGENCE, "+216 20 000 000", "agence@gmail.com");
        addUser("client2.demo", "Client2@1234", "Ines", "Trabelsi",
                Constants.ROLE_CLIENT, "+216 22 222 222", "client2@rentgo.local");

        addVehicle("Mercedes", "Classe A", "Mercedes Classe A", "LUXURY", "Luxe",
                "320.00", "AUTOMATIC", "Automatique", "PETROL", "Essence", 5,
                "Mercedes Classe A entretenue régulièrement, climatisation, assurance incluse.");
        addVehicle("Peugeot", "208", "Peugeot 208", "ECONOMY", "Économique",
                "85.00", "MANUAL", "Manuelle", "PETROL", "Essence", 5, "Citadine économique.");
        addVehicle("Renault", "Clio", "Renault Clio", "ECONOMY", "Économique",
                "80.00", "MANUAL", "Manuelle", "PETROL", "Essence", 5, "Citadine compacte.");
        addVehicle("Dacia", "Sandero", "Dacia Sandero", "ECONOMY", "Économique",
                "75.00", "MANUAL", "Manuelle", "PETROL", "Essence", 5, "Économique et pratique.");
        addVehicle("Renault", "Captur", "Renault Captur", "SUV", "SUV",
                "120.00", "AUTOMATIC", "Automatique", "DIESEL", "Diesel", 5, "SUV compact.");
        addVehicle("Citroën", "Berlingo", "Citroën Berlingo", "VAN", "Utilitaire",
                "115.00", "MANUAL", "Manuelle", "PETROL", "Essence", 7, "Utilitaire familial.");
    }

    private void addUser(String username, String password, String first, String last,
                         String role, String phone, String email) {
        LocalUser user = new LocalUser();
        user.id = db.nextUserId++;
        user.username = username;
        user.password = password;
        user.first_name = first;
        user.last_name = last;
        user.role = role;
        user.phone = phone;
        user.email = email;
        user.display_name = (first + " " + last).trim();
        user.date_joined = today();
        db.users.add(user);
    }

    private void addVehicle(String brand, String model, String fullName, String category,
                            String categoryDisplay, String price, String transmission,
                            String transmissionDisplay, String fuel, String fuelDisplay,
                            int seats, String description) {
        Vehicle vehicle = new Vehicle();
        vehicle.id = db.nextVehicleId++;
        vehicle.brand = brand;
        vehicle.model = model;
        vehicle.full_name = fullName;
        vehicle.category = category;
        vehicle.category_display = categoryDisplay;
        vehicle.daily_price = price;
        vehicle.transmission = transmission;
        vehicle.transmission_display = transmissionDisplay;
        vehicle.fuel = fuel;
        vehicle.fuel_display = fuelDisplay;
        vehicle.seats = seats;
        vehicle.description = description;
        vehicle.is_active = true;
        vehicle.is_archived = false;
        vehicle.is_available_now = true;
        vehicle.available_for_period = null;
        vehicle.created_at = today();
        vehicle.images = new ArrayList<>();
        db.vehicles.add(vehicle);
    }

    public synchronized LocalUser findUser(String identifier) {
        if (identifier == null) return null;
        String trimmed = identifier.trim();
        for (LocalUser user : db.users) {
            if (user.username != null && user.username.equalsIgnoreCase(trimmed)) return user;
            if (user.email != null && user.email.equalsIgnoreCase(trimmed)) return user;
        }
        return null;
    }

    public synchronized LocalUser findUserById(int id) {
        for (LocalUser user : db.users) if (user.id == id) return user;
        return null;
    }

    public synchronized Vehicle vehicle(int id) {
        for (Vehicle vehicle : db.vehicles) if (vehicle.id == id) return vehicle;
        return null;
    }

    public synchronized Reservation reservation(int id) {
        for (Reservation reservation : db.reservations) if (reservation.id == id) return reservation;
        return null;
    }

    public synchronized boolean available(Vehicle vehicle, String start, String end,
                                          Integer excludeReservationId) {
        if (vehicle == null || !vehicle.is_active || vehicle.is_archived) return false;
        if (start == null || end == null || end.compareTo(start) <= 0) return false;
        for (Reservation reservation : db.reservations) {
            if (reservation.vehicle_id != vehicle.id) continue;
            if (excludeReservationId != null && reservation.id == excludeReservationId) continue;
            if (!Constants.STATUS_CONFIRMED.equals(reservation.status)
                    && !Constants.STATUS_IN_PROGRESS.equals(reservation.status)) continue;
            if (reservation.start_date.compareTo(end) < 0
                    && reservation.end_date.compareTo(start) > 0) return false;
        }
        return true;
    }

    public static List<Reservation> filter(List<Reservation> source, java.util.Map<String, String> filters) {
        List<Reservation> result = new ArrayList<>();
        if (source == null) return result;
        String status = filters == null ? null : filters.get("status");
        String vehicleId = filters == null ? null : filters.get("vehicle_id");
        String start = filters == null ? null : filters.get("start_date");
        String end = filters == null ? null : filters.get("end_date");
        for (Reservation reservation : source) {
            if (status != null && !status.isEmpty() && !status.equals(reservation.status)) continue;
            if (vehicleId != null && !vehicleId.isEmpty()) {
                try {
                    if (Integer.parseInt(vehicleId) != reservation.vehicle_id) continue;
                } catch (NumberFormatException ignored) {
                    continue;
                }
            }
            if (start != null && !start.isEmpty() && reservation.end_date.compareTo(start) <= 0) continue;
            if (end != null && !end.isEmpty() && reservation.start_date.compareTo(end) >= 0) continue;
            result.add(reservation);
        }
        return result;
    }

    public synchronized int nextReservationId() { return db.nextReservationId++; }
    public synchronized int nextRentalId() { return db.nextRentalId++; }
    public synchronized int nextVehicleId() { return db.nextVehicleId++; }
    public synchronized int nextNotificationId() { return db.nextNotificationId++; }
    public synchronized int nextUserId() { return db.nextUserId++; }

    public String randomReference() {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder builder = new StringBuilder("RG-");
        for (int i = 0; i < 6; i++) builder.append(alphabet.charAt(random.nextInt(alphabet.length())));
        return builder.toString();
    }

    public String randomToken() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return android.util.Base64.encodeToString(bytes,
                android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
    }

    public static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte b : hash) builder.append(String.format(Locale.US, "%02x", b & 0xff));
            return builder.toString();
        } catch (Exception ignored) {
            return "";
        }
    }

    public static int daysBetween(String start, String end) {
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            long diff = format.parse(end).getTime() - format.parse(start).getTime();
            return (int) Math.max(0, diff / (24L * 60L * 60L * 1000L));
        } catch (Exception ignored) {
            return 0;
        }
    }

    public static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().getTime());
    }

    public static String timestamp() {
        return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
                .format(Calendar.getInstance().getTime());
    }

    public static String timestampAfterHours(long hours) {
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.HOUR_OF_DAY, (int) hours);
        return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(calendar.getTime());
    }
}
