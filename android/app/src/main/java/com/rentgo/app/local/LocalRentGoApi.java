package com.rentgo.app.local;

import android.content.Context;

import com.google.gson.JsonObject;
import com.rentgo.app.models.AgencySettings;
import com.rentgo.app.models.AgencySettingsPayload;
import com.rentgo.app.models.AppNotification;
import com.rentgo.app.models.AuditLog;
import com.rentgo.app.models.AuthResponse;
import com.rentgo.app.models.AvailabilityResult;
import com.rentgo.app.models.Credentials;
import com.rentgo.app.models.DashboardStats;
import com.rentgo.app.models.GuestAccessRequest;
import com.rentgo.app.models.InternalTransaction;
import com.rentgo.app.models.PasswordResetConfirmRequest;
import com.rentgo.app.models.PasswordResetRequest;
import com.rentgo.app.models.RegisterRequest;
import com.rentgo.app.models.Rental;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.models.ReservationRequest;
import com.rentgo.app.models.User;
import com.rentgo.app.models.Vehicle;
import com.rentgo.app.models.VehicleImage;
import com.rentgo.app.models.VehiclePayload;
import com.rentgo.app.api.RentGoApi;
import com.rentgo.app.utils.Constants;
import com.rentgo.app.utils.SessionManager;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import okhttp3.MultipartBody;
import retrofit2.Call;

/** Fully local SQLite implementation of RentGoApi. No network and no Django. */
public final class LocalRentGoApi implements RentGoApi {
    private final Context appContext;
    private final LocalRentGoStore store;
    private final SessionManager session;

    public LocalRentGoApi(Context context) {
        this.appContext = context.getApplicationContext();
        this.store = LocalRentGoStore.get(appContext);
        this.session = new SessionManager(appContext);
    }

    private User currentUser() {
        return session.getUser();
    }

    private int currentUserId() {
        User user = currentUser();
        return user == null ? 0 : user.id;
    }

    private boolean canManageReservation(Reservation reservation) {
        User user = currentUser();
        if (user == null || reservation == null || !Boolean.TRUE.equals(user.is_active)) return false;
        if (Constants.ROLE_ADMIN.equals(user.role)) return true;
        if (!Constants.ROLE_AGENCE.equals(user.role)) return false;
        Vehicle vehicle = store.vehicle(reservation.vehicle_id);
        return vehicle != null && vehicle.owner != null && vehicle.owner == user.id;
    }

    private boolean isAdmin() {
        User user = currentUser();
        return user != null && Constants.isManagerRole(user.role) && Boolean.TRUE.equals(user.is_active);
    }

    private static User mapUser(LocalUser local) {
        if (local == null) return null;
        User user = new User();
        user.id = local.id;
        user.username = local.username;
        user.email = local.email;
        user.first_name = local.first_name;
        user.last_name = local.last_name;
        user.phone = local.phone;
        user.role = local.role;
        user.is_active = local.is_active;
        user.suspended_reason = local.suspended_reason;
        user.suspended_at = local.suspended_at;
        user.display_name = local.display_name;
        user.date_joined = local.date_joined;
        return user;
    }

    private AuthResponse auth(LocalUser local, String role) {
        AuthResponse response = new AuthResponse();
        response.user = mapUser(local);
        response.token = "local-" + local.id + "-" + LocalRentGoStore.sha256(local.username + ":" + role)
                .substring(0, 16);
        return response;
    }

    // ---------- Agency ----------
    @Override
    public Call<AgencySettings> agencySettings() {
        return LocalCall.success(store.db().agency);
    }

    @Override
    public Call<AgencySettings> updateAgencySettings(AgencySettingsPayload payload) {
        AgencySettings agency = store.db().agency;
        agency.name = payload.name;
        agency.phone = payload.phone;
        agency.whatsapp = payload.whatsapp;
        agency.email = payload.email;
        agency.address = payload.address;
        agency.governorate = payload.governorate;
        agency.city = payload.city;
        agency.region = payload.region;
        agency.conditions_text = payload.conditions_text;
        agency.updated_at = LocalRentGoStore.today();
        recordAudit("agency.settings", "Paramètres agence");
        store.save();
        return LocalCall.success(agency);
    }

    // ---------- Authentication ----------
    @Override
    public Call<AuthResponse> register(RegisterRequest request) {
        if (request == null || empty(request.username) || empty(request.password)) {
            return LocalCall.failure("Nom d'utilisateur et mot de passe requis.");
        }
        if (store.findUser(request.username) != null) return LocalCall.failure("Ce nom d'utilisateur existe déjà.");
        if (!empty(request.email) && store.findUser(request.email) != null) {
            return LocalCall.failure("Cette adresse email est déjà utilisée.");
        }
        LocalUser user = new LocalUser();
        user.id = store.nextUserId();
        user.username = request.username.trim();
        user.password = request.password;
        user.email = request.email;
        user.first_name = request.first_name;
        user.last_name = request.last_name;
        user.phone = request.phone;
        user.role = Constants.ROLE_CLIENT; // role is never taken from input
        user.is_active = true;
        user.display_name = ((request.first_name == null ? "" : request.first_name) + " "
                + (request.last_name == null ? "" : request.last_name)).trim();
        user.date_joined = LocalRentGoStore.today();
        store.db().users.add(user);
        recordAudit("account.register", "Compte client #" + user.id + " · " + user.username);
        store.save();
        return LocalCall.success(auth(user, Constants.ROLE_CLIENT));
    }

    @Override
    public Call<AuthResponse> login(Credentials credentials) {
        if (credentials == null) return LocalCall.failure("Identifiants incorrects.");
        LocalUser user = store.findUser(credentials.username);
        if (user == null || user.password == null || !user.password.equals(credentials.password)
                || !Constants.ROLE_CLIENT.equals(user.role)) {
            return LocalCall.failure("Identifiants incorrects.");
        }
        if (!user.is_active) return LocalCall.failure("Compte suspendu.");
        return LocalCall.success(auth(user, Constants.ROLE_CLIENT));
    }

    @Override
    public Call<AuthResponse> adminLogin(Credentials credentials) {
        if (credentials == null) return LocalCall.failure("Accès administrateur refusé.");
        LocalUser user = store.findUser(credentials.username);
        if (user == null || user.password == null || !user.password.equals(credentials.password)
                || !Constants.ROLE_ADMIN.equals(user.role)) {
            return LocalCall.failure("Accès administrateur refusé.");
        }
        if (!user.is_active) return LocalCall.failure("Compte administrateur suspendu.");
        return LocalCall.success(auth(user, Constants.ROLE_ADMIN));
    }

    @Override
    public Call<Void> logout() {
        return LocalCall.success(null);
    }

    @Override
    public Call<Void> requestPasswordReset(PasswordResetRequest request) {
        // Non-disclosure: response is identical whether the e-mail exists or not.
        if (request == null || empty(request.email)) return LocalCall.success(null);
        LocalUser user = null;
        for (LocalUser candidate : store.db().users) {
            if (candidate.email != null && candidate.email.equalsIgnoreCase(request.email.trim())
                    && candidate.is_active) { user = candidate; break; }
        }
        if (user != null) {
            java.util.Iterator<LocalPasswordResetToken> iterator = store.db().passwordResetTokens.iterator();
            while (iterator.hasNext()) if (iterator.next().userId == user.id) iterator.remove();
            LocalPasswordResetToken reset = new LocalPasswordResetToken();
            reset.userId = user.id;
            reset.token = store.randomToken();
            reset.expiresAt = System.currentTimeMillis() + 30L * 60L * 1000L;
            store.db().passwordResetTokens.add(reset);
            String uid = android.util.Base64.encodeToString(String.valueOf(user.id).getBytes(),
                    android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
            String link = "rentgo://password-reset?uid=" + uid + "&token=" + reset.token;
            android.util.Log.i("RentGoOffline", "Reset link: " + link);
            store.save();
        }
        return LocalCall.success(null);
    }

    @Override
    public Call<Void> confirmPasswordReset(PasswordResetConfirmRequest request) {
        if (request == null || empty(request.uid) || empty(request.token) || empty(request.password)) {
            return LocalCall.failure("Demande de réinitialisation invalide.");
        }
        if (request.password.length() < 8) return LocalCall.failure("Le mot de passe doit contenir au moins 8 caractères.");
        int userId;
        try {
            String decoded = new String(android.util.Base64.decode(request.uid,
                    android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING));
            userId = Integer.parseInt(decoded);
        } catch (Exception e) { return LocalCall.failure("Demande de réinitialisation invalide."); }
        LocalPasswordResetToken match = null;
        for (LocalPasswordResetToken candidate : store.db().passwordResetTokens) {
            if (candidate.userId == userId && request.token.equals(candidate.token)
                    && !candidate.used && candidate.expiresAt > System.currentTimeMillis()) {
                match = candidate; break;
            }
        }
        if (match == null) return LocalCall.failure("Lien invalide ou expiré.");
        LocalUser user = store.findUserById(userId);
        if (user == null) return LocalCall.failure("Compte introuvable.");
        user.password = request.password;
        match.used = true;
        recordAudit("account.password_reset", "Compte #" + user.id + " · " + user.username);
        store.save();
        return LocalCall.success(null);
    }

    @Override
    public Call<User> updateProfile(Map<String, Object> patch) {
        User current = currentUser();
        if (current == null) return LocalCall.failure("Connexion requise.");
        LocalUser local = store.findUserById(current.id);
        if (local == null) return LocalCall.failure("Compte introuvable.");
        if (patch == null) return LocalCall.success(mapUser(local));
        if (patch.containsKey("email")) local.email = String.valueOf(patch.get("email"));
        if (patch.containsKey("first_name")) local.first_name = String.valueOf(patch.get("first_name"));
        if (patch.containsKey("last_name")) local.last_name = String.valueOf(patch.get("last_name"));
        if (patch.containsKey("phone")) local.phone = String.valueOf(patch.get("phone"));
        local.display_name = ((local.first_name == null ? "" : local.first_name) + " "
                + (local.last_name == null ? "" : local.last_name)).trim();
        recordAudit("account.update", "Compte #" + local.id + " · " + local.username);
        store.save();
        return LocalCall.success(mapUser(local));
    }

    // ---------- Vehicles ----------
    @Override
    public Call<List<Vehicle>> listVehicles(Map<String, String> filters) {
        List<Vehicle> result = new ArrayList<>();
        String search = filters == null || filters.get("search") == null ? "" : filters.get("search");
        String category = filters == null ? null : filters.get("category");
        String start = filters == null ? null : filters.get("start_date");
        String end = filters == null ? null : filters.get("end_date");
        User user = currentUser();
        boolean admin = user != null && Constants.ROLE_ADMIN.equals(user.role);
        boolean agence = user != null && Constants.ROLE_AGENCE.equals(user.role);
        boolean manager = admin || agence;
        for (Vehicle vehicle : store.db().vehicles) {
            if (!manager && (!vehicle.is_active || vehicle.is_archived)) continue;
            if (agence && (vehicle.owner == null || vehicle.owner != currentUserId())) continue;
            if (search != null && !search.trim().isEmpty()) {
                String haystack = (vehicle.brand + " " + vehicle.model + " " + vehicle.full_name).toLowerCase();
                if (!haystack.contains(search.trim().toLowerCase())) continue;
            }
            if (category != null && !category.isEmpty() && !category.equals(vehicle.category)) continue;
            if (start != null && !start.isEmpty() && end != null && !end.isEmpty()
                    && !store.available(vehicle, start, end, null)) continue;
            result.add(vehicle);
        }
        return LocalCall.success(result);
    }

    @Override
    public Call<Vehicle> vehicle(int id) {
        Vehicle vehicle = store.vehicle(id);
        return vehicle == null ? LocalCall.failure("Véhicule introuvable.") : LocalCall.success(vehicle);
    }

    @Override
    public Call<Vehicle> createVehicle(VehiclePayload payload) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        if (payload == null) return LocalCall.failure("Véhicule invalide.");
        Vehicle vehicle = new Vehicle();
        vehicle.id = store.nextVehicleId();
        vehicle.owner = currentUser() != null && Constants.ROLE_AGENCE.equals(currentUser().role)
                ? currentUserId() : null;
        applyVehicle(vehicle, payload);
        vehicle.created_at = LocalRentGoStore.today();
        vehicle.images = new ArrayList<>();
        store.db().vehicles.add(vehicle);
        recordAudit("vehicle.create", "Véhicule #" + vehicle.id + " · " + vehicle.full_name);
        store.save();
        return LocalCall.success(vehicle);
    }

    @Override
    public Call<Vehicle> updateVehicle(int id, VehiclePayload payload) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        Vehicle vehicle = store.vehicle(id);
        if (vehicle == null) return LocalCall.failure("Véhicule introuvable.");
        if (payload == null) return LocalCall.failure("Véhicule invalide.");
        applyVehicle(vehicle, payload);
        recordAudit("vehicle.update", "Véhicule #" + vehicle.id + " · " + vehicle.full_name);
        store.save();
        return LocalCall.success(vehicle);
    }

    private void applyVehicle(Vehicle vehicle, VehiclePayload payload) {
        vehicle.brand = payload.brand == null ? "" : payload.brand.trim();
        vehicle.model = payload.model == null ? "" : payload.model.trim();
        vehicle.full_name = (vehicle.brand + " " + vehicle.model).trim();
        vehicle.category = payload.category == null ? "ECONOMY" : payload.category;
        vehicle.daily_price = payload.daily_price == null ? "0" : payload.daily_price;
        vehicle.transmission = payload.transmission == null ? "MANUAL" : payload.transmission;
        vehicle.fuel = payload.fuel == null ? "PETROL" : payload.fuel;
        vehicle.seats = payload.seats;
        vehicle.description = payload.description == null ? "" : payload.description;
        vehicle.is_active = payload.is_active;
        vehicle.is_archived = payload.is_archived;
        vehicle.is_available_now = payload.is_active && !payload.is_archived;
        refreshVehicleDisplays(vehicle);
    }

    private void refreshVehicleDisplays(Vehicle vehicle) {
        vehicle.category_display = categoryDisplay(vehicle.category);
        vehicle.transmission_display = "AUTOMATIC".equals(vehicle.transmission) ? "Automatique" : "Manuelle";
        if ("DIESEL".equals(vehicle.fuel)) vehicle.fuel_display = "Diesel";
        else if ("HYBRID".equals(vehicle.fuel)) vehicle.fuel_display = "Hybride";
        else if ("ELECTRIC".equals(vehicle.fuel)) vehicle.fuel_display = "Électrique";
        else vehicle.fuel_display = "Essence";
        vehicle.is_available_now = vehicle.is_active && !vehicle.is_archived;
    }

    private String categoryDisplay(String category) {
        if ("ECONOMY".equals(category)) return "Économique";
        if ("COMPACT".equals(category)) return "Compact";
        if ("SUV".equals(category)) return "SUV";
        if ("LUXURY".equals(category)) return "Luxe";
        if ("VAN".equals(category)) return "Utilitaire";
        return category == null ? "" : category;
    }

    @Override
    public Call<Vehicle> patchVehicle(int id, Map<String, Object> patch) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        Vehicle vehicle = store.vehicle(id);
        if (vehicle == null) return LocalCall.failure("Véhicule introuvable.");
        boolean archiving = false;
        if (patch != null) {
            if (patch.containsKey("brand")) vehicle.brand = String.valueOf(patch.get("brand"));
            if (patch.containsKey("model")) vehicle.model = String.valueOf(patch.get("model"));
            if (patch.containsKey("category")) vehicle.category = String.valueOf(patch.get("category"));
            if (patch.containsKey("daily_price")) vehicle.daily_price = String.valueOf(patch.get("daily_price"));
            if (patch.containsKey("transmission")) vehicle.transmission = String.valueOf(patch.get("transmission"));
            if (patch.containsKey("fuel")) vehicle.fuel = String.valueOf(patch.get("fuel"));
            if (patch.containsKey("seats")) {
                try { vehicle.seats = Integer.parseInt(String.valueOf(patch.get("seats"))); }
                catch (NumberFormatException ignored) { return LocalCall.failure("Nombre de places invalide."); }
            }
            if (patch.containsKey("is_active")) vehicle.is_active = Boolean.parseBoolean(String.valueOf(patch.get("is_active")));
            if (patch.containsKey("is_archived")) {
                vehicle.is_archived = Boolean.parseBoolean(String.valueOf(patch.get("is_archived")));
                archiving = vehicle.is_archived;
            }
            if (patch.containsKey("description")) vehicle.description = String.valueOf(patch.get("description"));
        }
        vehicle.full_name = ((vehicle.brand == null ? "" : vehicle.brand) + " "
                + (vehicle.model == null ? "" : vehicle.model)).trim();
        refreshVehicleDisplays(vehicle);
        recordAudit(archiving ? "vehicle.archive" : "vehicle.update",
                "Véhicule #" + vehicle.id + " · " + vehicle.full_name);
        store.save();
        return LocalCall.success(vehicle);
    }

    @Override
    public Call<Void> deleteVehicle(int id) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        Vehicle target = store.vehicle(id);
        if (target == null) return LocalCall.failure("Véhicule introuvable.");
        for (Reservation reservation : store.db().reservations) {
            if (reservation.vehicle_id == id) {
                return LocalCall.failure("Véhicule avec historique : archivez-le au lieu de le supprimer.");
            }
        }
        for (Rental rental : store.db().rentals) {
            if (rental.vehicle != null && rental.vehicle.id == id) {
                return LocalCall.failure("Véhicule avec location : archivez-le au lieu de le supprimer.");
            }
        }
        if (target.images != null) for (VehicleImage image : target.images) deleteLocalImageFile(image.image);
        store.db().vehicles.remove(target);
        recordAudit("vehicle.delete", "Véhicule #" + id + " · " + target.full_name);
        store.save();
        return LocalCall.success(null);
    }

    @Override
    public Call<List<VehicleImage>> uploadImages(int id, List<MultipartBody.Part> images) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        Vehicle vehicle = store.vehicle(id);
        if (vehicle == null) return LocalCall.failure("Véhicule introuvable.");
        if (images == null || images.isEmpty()) return LocalCall.failure("Ajoutez au moins une photo.");
        if (vehicle.images == null) vehicle.images = new ArrayList<>();

        java.io.File outputDirectory = new java.io.File(appContext.getFilesDir(), "vehicle_images");
        if (!outputDirectory.exists() && !outputDirectory.mkdirs()) {
            return LocalCall.failure("Impossible de créer le dossier photos.");
        }

        List<VehicleImage> created = new ArrayList<>();
        for (MultipartBody.Part part : images) {
            if (part == null || part.body() == null) continue;
            okio.Buffer buffer = new okio.Buffer();
            byte[] bytes;
            try {
                part.body().writeTo(buffer);
                bytes = buffer.readByteArray();
                buffer.close();
            } catch (java.io.IOException e) {
                return LocalCall.failure("Impossible de lire une photo.");
            }
            if (bytes.length == 0) continue;

            String disposition = part.headers() == null ? "" : part.headers().get("Content-Disposition");
            String originalName = disposition == null ? "" : disposition.replace("filename=\"", "filename=");
            int filenameAt = originalName.indexOf("filename=");
            if (filenameAt >= 0) {
                originalName = originalName.substring(filenameAt + "filename=".length()).trim();
                int semi = originalName.indexOf(';');
                if (semi >= 0) originalName = originalName.substring(0, semi);
                if (originalName.startsWith("\"")) originalName = originalName.substring(1);
                if (originalName.endsWith("\"")) originalName = originalName.substring(0, originalName.length() - 1);
            } else originalName = "";
            int slash = Math.max(originalName.lastIndexOf('/'), originalName.lastIndexOf('\\'));
            if (slash >= 0) originalName = originalName.substring(slash + 1);

            String extension = ".jpg";
            int dot = originalName.lastIndexOf('.');
            if (dot >= 0 && dot < originalName.length() - 1) {
                String candidate = originalName.substring(dot).replaceAll("[^A-Za-z0-9.]", "");
                if (candidate.length() >= 2 && candidate.length() <= 10 && !".".equals(candidate)) {
                    extension = candidate;
                }
            }
            java.io.File output = new java.io.File(outputDirectory,
                    id + "_" + java.util.UUID.randomUUID() + extension);
            try (java.io.FileOutputStream stream = new java.io.FileOutputStream(output)) {
                stream.write(bytes);
            } catch (java.io.IOException e) {
                return LocalCall.failure("Impossible d'enregistrer une photo.");
            }

            VehicleImage image = new VehicleImage();
            image.id = store.db().nextImageId++;
            image.image = android.net.Uri.fromFile(output).toString();
            image.caption = originalName.isEmpty() ? "" : originalName;
            image.is_primary = vehicle.images.isEmpty() && created.isEmpty();
            image.uploaded_at = LocalRentGoStore.timestamp();
            vehicle.images.add(image);
            created.add(image);
        }
        if (created.isEmpty()) return LocalCall.failure("Aucune photo valide.");
        recordAudit("photo.upload", "Véhicule #" + vehicle.id + " · " + created.size() + " photo(s)");
        store.save();
        return LocalCall.success(created);
    }

    @Override
    public Call<Void> deleteImage(int id, int imageId) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        Vehicle vehicle = store.vehicle(id);
        if (vehicle == null) return LocalCall.failure("Véhicule introuvable.");
        if (vehicle.images == null) vehicle.images = new ArrayList<>();
        VehicleImage removed = null;
        for (VehicleImage image : vehicle.images) {
            if (image.id == imageId) { removed = image; break; }
        }
        if (removed == null) return LocalCall.failure("Photo introuvable.");
        vehicle.images.remove(removed);
        deleteLocalImageFile(removed.image);
        if (removed.is_primary && !vehicle.images.isEmpty()) vehicle.images.get(0).is_primary = true;
        recordAudit("photo.delete", "Véhicule #" + vehicle.id + " · photo #" + imageId);
        store.save();
        return LocalCall.success(null);
    }

    private void deleteLocalImageFile(String imageUrl) {
        if (imageUrl == null || !imageUrl.startsWith("file://")) return;
        try {
            java.io.File root = new java.io.File(appContext.getFilesDir(), "vehicle_images").getCanonicalFile();
            String path = android.net.Uri.parse(imageUrl).getPath();
            if (path == null) return;
            java.io.File candidate = new java.io.File(path).getCanonicalFile();
            String rootPrefix = root.getPath() + java.io.File.separator;
            if (candidate.getPath().startsWith(rootPrefix)) candidate.delete();
        } catch (java.io.IOException ignored) { }
    }

    // ---------- Reservations ----------
    @Override
    public Call<Reservation> createReservation(ReservationRequest request) {
        if (request == null) return LocalCall.failure("Réservation invalide.");
        Vehicle vehicle = store.vehicle(request.vehicle_id);
        if (vehicle == null) return LocalCall.failure("Véhicule introuvable.");
        if (empty(request.start_date) || empty(request.end_date)
                || request.end_date.compareTo(request.start_date) <= 0) {
            return LocalCall.failure("La date de retour doit être postérieure à la date de départ.");
        }
        if (request.start_date.compareTo(LocalRentGoStore.today()) < 0) {
            return LocalCall.failure("La date de départ ne peut pas être dans le passé.");
        }
        if (!store.available(vehicle, request.start_date, request.end_date, null)) {
            return LocalCall.failure("Ce véhicule n'est pas disponible sur cette période.");
        }
        int days = LocalRentGoStore.daysBetween(request.start_date, request.end_date);
        if (days <= 0) return LocalCall.failure("Période invalide.");
        BigDecimal total = new BigDecimal(vehicle.daily_price == null ? "0" : vehicle.daily_price)
                .multiply(BigDecimal.valueOf(days));
        Reservation reservation = new Reservation();
        reservation.id = store.nextReservationId();
        reservation.vehicle = vehicle;
        reservation.vehicle_id = vehicle.id;
        reservation.start_date = request.start_date;
        reservation.end_date = request.end_date;
        reservation.pickup_time = request.pickup_time;
        reservation.return_time = request.return_time;
        reservation.duration_days = days;
        reservation.daily_rate_snapshot = vehicle.daily_price;
        reservation.total_price = total.toPlainString();
        reservation.status = Constants.STATUS_PENDING;
        reservation.status_display = "En attente";
        reservation.user_id = currentUserId();
        User user = currentUser();
        reservation.customer_name = user != null ? user.displayName()
                : (request.guest_name == null ? "" : request.guest_name);
        reservation.customer_phone = user != null ? user.phone
                : (request.guest_phone == null ? "" : request.guest_phone);
        reservation.customer_email = user != null ? user.email
                : (request.guest_email == null ? "" : request.guest_email);
        reservation.pickup_governorate = request.pickup_governorate;
        reservation.pickup_city = request.pickup_city;
        reservation.customer_note = request.customer_note;
        reservation.reference = store.randomReference();
        reservation.can_cancel = true;
        reservation.created_at = LocalRentGoStore.timestamp();
        reservation.updated_at = reservation.created_at;
        reservation.expires_at = LocalRentGoStore.timestampAfterHours(48);
        if (user == null) {
            String token = store.randomToken();
            reservation.guest_access_token = token; // returned once
            reservation.guest_token_hash = LocalRentGoStore.sha256(token);
        }
        store.db().reservations.add(reservation);
        recordAudit("reservation.create", "Réservation #" + reservation.id + " · " + reservation.reference
                + " · " + vehicle.full_name + " · " + reservation.total_price + " TND");
        store.save();
        return LocalCall.success(reservation);
    }

    @Override
    public Call<List<Reservation>> myReservations() {
        return myReservations(new java.util.HashMap<>());
    }

    @Override
    public Call<List<Reservation>> myReservations(Map<String, String> filters) {
        List<Reservation> owned = new ArrayList<>();
        int uid = currentUserId();
        for (Reservation reservation : store.db().reservations) if (reservation.user_id == uid) owned.add(reservation);
        return LocalCall.success(LocalRentGoStore.filter(owned, filters));
    }

    @Override
    public Call<Reservation> guestLookup(GuestAccessRequest credentials) {
        Reservation reservation = findGuest(credentials);
        return reservation == null ? LocalCall.failure("Identifiants incorrects.") : LocalCall.success(reservation);
    }

    @Override
    public Call<Reservation> guestCancel(GuestAccessRequest credentials) {
        Reservation reservation = findGuest(credentials);
        if (reservation == null) return LocalCall.failure("Identifiants incorrects.");
        return cancelLocal(reservation);
    }

    private Reservation findGuest(GuestAccessRequest credentials) {
        if (credentials == null || empty(credentials.reference) || empty(credentials.access_token)) return null;
        String hash = LocalRentGoStore.sha256(credentials.access_token.trim());
        for (Reservation reservation : store.db().reservations) {
            if (credentials.reference.trim().equalsIgnoreCase(reservation.reference)
                    && !empty(reservation.guest_token_hash)
                    && reservation.guest_token_hash.equals(hash)) return reservation;
        }
        return null;
    }

    @Override
    public Call<AvailabilityResult> vehicleAvailability(Map<String, String> filters) {
        AvailabilityResult result = new AvailabilityResult();
        try {
            result.vehicle_id = Integer.parseInt(filters.get("vehicle_id"));
        } catch (Exception ignored) {
            return LocalCall.failure("Identifiant de véhicule invalide.");
        }
        result.start_date = filters.get("start_date");
        result.end_date = filters.get("end_date");
        result.available = store.available(store.vehicle(result.vehicle_id),
                result.start_date, result.end_date, null);
        return LocalCall.success(result);
    }

    @Override
    public Call<Reservation> reservation(int id) {
        Reservation reservation = store.reservation(id);
        return reservation == null ? LocalCall.failure("Réservation introuvable.") : LocalCall.success(reservation);
    }

    @Override
    public Call<Reservation> cancelReservation(int id) {
        Reservation reservation = store.reservation(id);
        if (reservation == null) return LocalCall.failure("Réservation introuvable.");
        User user = currentUser();
        if (!isAdmin() && (user == null || reservation.user_id != user.id)) {
            return LocalCall.failure("Accès non autorisé.");
        }
        return cancelLocal(reservation);
    }

    private Call<Reservation> cancelLocal(Reservation reservation) {
        if (!canCancel(reservation)) return LocalCall.failure("Annulation non autorisée.");
        reservation.status = Constants.STATUS_CANCELLED;
        reservation.status_display = "Annulée";
        reservation.can_cancel = false;
        reservation.updated_at = LocalRentGoStore.timestamp();
        recordAudit("reservation.cancel", "Réservation #" + reservation.id + " · " + reservation.reference);
        store.save();
        return LocalCall.success(reservation);
    }

    private boolean canCancel(Reservation reservation) {
        if (reservation == null || reservation.status == null) return false;
        if (Constants.STATUS_PENDING.equals(reservation.status)) return true;
        if (!Constants.STATUS_CONFIRMED.equals(reservation.status)) return false;
        try {
            java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
            format.setLenient(false);
            java.util.Date start = format.parse(reservation.start_date);
            return start != null && start.getTime() - System.currentTimeMillis() >= 24L * 60L * 60L * 1000L;
        } catch (java.text.ParseException e) {
            return false;
        }
    }

    @Override
    public Call<List<Reservation>> adminReservations(Map<String, String> filters) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        List<Reservation> scoped = new ArrayList<>();
        for (Reservation reservation : store.db().reservations) {
            if (canManageReservation(reservation)) scoped.add(reservation);
        }
        return LocalCall.success(LocalRentGoStore.filter(scoped, filters));
    }

    @Override
    public Call<Reservation> adminReservation(int id) {
        return reservation(id);
    }

    @Override
    public Call<Reservation> acceptReservation(int id) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        Reservation reservation = store.reservation(id);
        if (reservation == null) return LocalCall.failure("Réservation introuvable.");
        if (!canManageReservation(reservation)) return LocalCall.failure("Cette voiture n'appartient pas à votre agence.");
        Vehicle vehicle = store.vehicle(reservation.vehicle_id);
        if (!Constants.STATUS_PENDING.equals(reservation.status)) return LocalCall.failure("Seules les demandes en attente sont acceptables.");
        if (!store.available(vehicle, reservation.start_date, reservation.end_date, reservation.id)) {
            return LocalCall.failure("Ce véhicule vient d'être réservé sur cette période.");
        }
        reservation.status = Constants.STATUS_CONFIRMED;
        reservation.status_display = "Confirmée";
        reservation.can_cancel = canCancel(reservation);
        reservation.updated_at = LocalRentGoStore.timestamp();
        recordAudit("reservation.accept", "Réservation #" + reservation.id + " · " + reservation.reference);
        store.save();
        return LocalCall.success(reservation);
    }

    @Override
    public Call<Reservation> rejectReservation(int id, Map<String, Object> body) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        Reservation reservation = store.reservation(id);
        if (reservation == null) return LocalCall.failure("Réservation introuvable.");
        if (!canManageReservation(reservation)) return LocalCall.failure("Cette voiture n'appartient pas à votre agence.");
        if (!Constants.STATUS_PENDING.equals(reservation.status)) {
            return LocalCall.failure("Seules les demandes en attente peuvent être refusées.");
        }
        reservation.status = Constants.STATUS_REJECTED;
        reservation.status_display = "Refusée";
        reservation.admin_note = body == null ? "" : String.valueOf(
                body.get("note") == null ? "" : body.get("note"));
        reservation.can_cancel = false;
        reservation.updated_at = LocalRentGoStore.timestamp();
        recordAudit("reservation.reject", "Réservation #" + reservation.id + " · " + reservation.reference);
        store.save();
        return LocalCall.success(reservation);
    }

    @Override
    public Call<JsonObject> expirePending() {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        int expired = 0;
        for (Reservation reservation : store.db().reservations) {
            if (!Constants.STATUS_PENDING.equals(reservation.status) || !isPendingExpired(reservation)) continue;
            reservation.status = Constants.STATUS_REJECTED;
            reservation.status_display = "Refusée";
            reservation.admin_note = "Demande expirée";
            reservation.can_cancel = false;
            reservation.updated_at = LocalRentGoStore.timestamp();
            recordAudit("reservation.reject", "Réservation #" + reservation.id + " · expiration");
            expired++;
        }
        if (expired > 0) store.save();
        JsonObject object = new JsonObject();
        object.addProperty("expired", expired);
        return LocalCall.success(object);
    }

    private boolean isPendingExpired(Reservation reservation) {
        if (reservation.expires_at == null || reservation.expires_at.isEmpty()) return false;
        try {
            java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US);
            java.util.Date expiresAt = format.parse(reservation.expires_at);
            return expiresAt != null && expiresAt.getTime() <= System.currentTimeMillis();
        } catch (java.text.ParseException e) { return false; }
    }

    @Override
    public Call<List<User>> adminClients() {
        List<User> result = new ArrayList<>();
        for (LocalUser local : store.db().users) {
            if (Constants.ROLE_CLIENT.equals(local.role)) result.add(mapUser(local));
        }
        return LocalCall.success(result);
    }

    @Override
    public Call<List<AuditLog>> adminLogs(Map<String, String> filters) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        List<AuditLog> result = new ArrayList<>();
        String action = filters == null ? "" : safe(filters.get("action"));
        String actionPrefix = filters == null ? "" : safe(filters.get("action_prefix"));
        String actor = filters == null ? "" : safe(filters.get("actor")).toLowerCase();
        String target = filters == null ? "" : safe(filters.get("target")).toLowerCase();
        String search = filters == null ? "" : safe(filters.get("search")).toLowerCase();
        String startDate = filters == null ? "" : safe(filters.get("start_date"));
        String endDate = filters == null ? "" : safe(filters.get("end_date"));
        for (AuditLog log : store.db().auditLogs) {
            String createdDay = log.created_at == null ? ""
                    : log.created_at.substring(0, Math.min(10, log.created_at.length()));
            if (!action.isEmpty() && !action.equals(log.action)) continue;
            if (!actionPrefix.isEmpty() && (log.action == null || !log.action.startsWith(actionPrefix))) continue;
            if (!actor.isEmpty() && !safe(log.actor_name).toLowerCase().contains(actor)
                    && !String.valueOf(log.actor).contains(actor)) continue;
            if (!target.isEmpty() && !safe(log.target).toLowerCase().contains(target)) continue;
            if (!search.isEmpty()) {
                String haystack = (safe(log.action) + " " + safe(log.actor_name) + " " + safe(log.target)
                        + " " + safe(log.ip_address)).toLowerCase();
                if (!haystack.contains(search)) continue;
            }
            if (!startDate.isEmpty() && createdDay.compareTo(startDate) < 0) continue;
            if (!endDate.isEmpty() && createdDay.compareTo(endDate) > 0) continue;
            result.add(log);
        }
        java.util.Collections.sort(result,
                (a, b) -> safe(b.created_at).compareTo(safe(a.created_at)));
        return LocalCall.success(result);
    }

    @Override
    public Call<List<User>> adminAccounts(Map<String, String> filters) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        List<User> result = new ArrayList<>();
        String scope = filters == null || filters.get("scope") == null
                ? "ALL" : filters.get("scope");
        String search = filters == null || filters.get("search") == null
                ? "" : filters.get("search").toLowerCase();
        for (LocalUser local : store.db().users) {
            if (("CLIENT".equals(scope) || "CLIENTS".equals(scope)) && !Constants.ROLE_CLIENT.equals(local.role)) continue;
            if (("ADMIN".equals(scope) || "ADMINS".equals(scope)) && !Constants.ROLE_ADMIN.equals(local.role)) continue;
            if ("SUSPENDED".equals(scope) && local.is_active) continue;
            String haystack = (safeLocal(local.username) + " " + safeLocal(local.email) + " "
                    + safeLocal(local.first_name) + " " + safeLocal(local.last_name) + " "
                    + safeLocal(local.phone)).toLowerCase();
            if (!search.isEmpty() && !haystack.contains(search)) continue;
            result.add(mapUser(local));
        }
        return LocalCall.success(result);
    }

    private static String safeLocal(String value) { return value == null ? "" : value; }

    @Override
    public Call<User> suspendAccount(int id, Map<String, Object> body) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        User current = currentUser();
        if (current != null && current.id == id) return LocalCall.failure("Vous ne pouvez pas suspendre votre compte.");
        String reason = body == null ? "" : String.valueOf(
                body.get("reason") == null ? "" : body.get("reason")).trim();
        if (reason.isEmpty()) return LocalCall.failure("Le motif est obligatoire.");
        if (reason.length() > 500) return LocalCall.failure("Motif trop long.");
        for (LocalUser local : store.db().users) {
            if (local.id == id) {
                if (Constants.ROLE_ADMIN.equals(local.role) && local.is_active && countActiveAdmins() <= 1) {
                    return LocalCall.failure("Au moins un administrateur actif est requis.");
                }
                local.is_active = false;
                local.suspended_reason = reason;
                local.suspended_at = LocalRentGoStore.timestamp();
                recordAudit("account.suspend", "Compte #" + local.id + " · " + local.username + " · " + reason);
                store.save();
                return LocalCall.success(mapUser(local));
            }
        }
        return LocalCall.failure("Compte introuvable.");
    }

    @Override
    public Call<User> reactivateAccount(int id) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        for (LocalUser local : store.db().users) {
            if (local.id == id) {
                local.is_active = true;
                local.suspended_reason = "";
                local.suspended_at = null;
                recordAudit("account.reactivate", "Compte #" + local.id + " · " + local.username);
                store.save();
                return LocalCall.success(mapUser(local));
            }
        }
        return LocalCall.failure("Compte introuvable.");
    }

    private int countActiveAdmins() {
        int count = 0;
        for (LocalUser local : store.db().users) {
            if (Constants.ROLE_ADMIN.equals(local.role) && local.is_active) count++;
        }
        return count;
    }

    @Override
    public Call<DashboardStats> dashboard() {
        DashboardStats stats = new DashboardStats();
        stats.vehicles = store.db().vehicles.size();
        for (Reservation reservation : store.db().reservations) {
            if (Constants.STATUS_PENDING.equals(reservation.status)) stats.pending_reservations++;
            if (Constants.STATUS_CONFIRMED.equals(reservation.status)) stats.confirmed_reservations++;
        }
        for (Rental rental : store.db().rentals) if ("ACTIVE".equals(rental.status)) stats.active_rentals++;
        return LocalCall.success(stats);
    }

    // ---------- Rentals ----------
    @Override
    public Call<List<Rental>> adminRentals(Map<String, String> filters) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        List<Rental> result = new ArrayList<>();
        String status = filters == null ? "" : safe(filters.get("status"));
        String vehicleId = filters == null ? "" : safe(filters.get("vehicle_id"));
        String start = filters == null ? "" : safe(filters.get("start_date"));
        String end = filters == null ? "" : safe(filters.get("end_date"));
        for (Rental rental : store.db().rentals) {
            Reservation rentalReservation = store.reservation(rental.reservation);
            if (!canManageReservation(rentalReservation)) continue;
            if (!status.isEmpty() && !status.equals(rental.status)) continue;
            if (!vehicleId.isEmpty()) {
                int id;
                try { id = Integer.parseInt(vehicleId); } catch (NumberFormatException e) { continue; }
                Reservation reservation = store.reservation(rental.reservation);
                if (reservation == null || reservation.vehicle_id != id) continue;
            }
            if (!start.isEmpty() && rental.reservation_start != null
                    && rental.reservation_start.compareTo(start) < 0) continue;
            if (!end.isEmpty() && rental.reservation_start != null
                    && rental.reservation_start.compareTo(end) >= 0) continue;
            result.add(rental);
        }
        return LocalCall.success(result);
    }

    @Override
    public Call<Rental> startRental(int id, Map<String, Object> body) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        Reservation reservation = store.reservation(id);
        if (reservation == null) return LocalCall.failure("Réservation introuvable.");
        if (!canManageReservation(reservation)) return LocalCall.failure("Cette voiture n'appartient pas à votre agence.");
        if (!Constants.STATUS_CONFIRMED.equals(reservation.status)) return LocalCall.failure("Réservation confirmée requise.");
        Vehicle vehicle = store.vehicle(reservation.vehicle_id);
        if (vehicle == null) vehicle = reservation.vehicle;
        Rental rental = new Rental();
        rental.id = store.nextRentalId();
        rental.reservation = reservation.id;
        rental.vehicle = vehicle;
        rental.customer_name = reservation.customer_name;
        rental.customer_phone = reservation.customer_phone;
        rental.reservation_start = reservation.start_date;
        rental.reservation_end = reservation.end_date;
        rental.pickup_date = reservation.start_date;
        rental.return_date = reservation.end_date;
        rental.status = "ACTIVE";
        rental.status_display = "En cours";
        rental.notes = body == null ? "" : String.valueOf(
                body.get("notes") == null ? "" : body.get("notes"));
        rental.created_at = LocalRentGoStore.timestamp();
        rental.updated_at = rental.created_at;
        reservation.status = Constants.STATUS_IN_PROGRESS;
        reservation.status_display = "En cours";
        reservation.updated_at = rental.created_at;
        reservation.rental_id = rental.id;
        store.db().rentals.add(rental);
        recordAudit("rental.start", "Location #" + rental.id + " · réservation #" + reservation.id + " · " + reservation.reference);
        store.save();
        return LocalCall.success(rental);
    }

    @Override
    public Call<List<InternalTransaction>> adminTransactions(Map<String, String> filters) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        List<InternalTransaction> result = new ArrayList<>();
        String method = filters == null ? "" : safe(filters.get("method"));
        String status = filters == null ? "" : safe(filters.get("status"));
        String search = filters == null ? "" : safe(filters.get("search")).toLowerCase();
        String startDate = filters == null ? "" : safe(filters.get("start_date"));
        String endDate = filters == null ? "" : safe(filters.get("end_date"));
        for (InternalTransaction transaction : store.db().transactions) {
            if (!method.isEmpty() && !method.equals(transaction.method)) continue;
            if (!status.isEmpty() && !status.equals(transaction.status)) continue;
            String createdDay = transaction.created_at == null ? ""
                    : transaction.created_at.substring(0, Math.min(10, transaction.created_at.length()));
            if (!startDate.isEmpty() && createdDay.compareTo(startDate) < 0) continue;
            if (!endDate.isEmpty() && createdDay.compareTo(endDate) > 0) continue;
            if (!search.isEmpty()) {
                String haystack = (safe(transaction.reservation_reference) + " " + safe(transaction.customer_name)
                        + " " + safe(transaction.vehicle_name) + " " + safe(transaction.note)).toLowerCase();
                if (!haystack.contains(search)) continue;
            }
            result.add(transaction);
        }
        return LocalCall.success(result);
    }

    @Override
    public Call<InternalTransaction> createTransaction(Map<String, Object> body) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        if (body == null) return LocalCall.failure("Transaction invalide.");
        int reservationId;
        try { reservationId = Integer.parseInt(String.valueOf(body.get("reservation"))); }
        catch (NumberFormatException e) { return LocalCall.failure("Réservation invalide."); }
        Reservation reservation = store.reservation(reservationId);
        if (reservation == null) return LocalCall.failure("Réservation introuvable.");

        java.math.BigDecimal amount = parseTransactionAmount(body.get("amount"));
        if (amount == null) return LocalCall.failure("Montant invalide.");
        String method = body.get("method") == null ? "PAY_AT_PICKUP" : String.valueOf(body.get("method"));
        String status = body.get("status") == null ? "PENDING" : String.valueOf(body.get("status"));
        if (!validTransactionMethod(method)) return LocalCall.failure("Moyen invalide.");
        if (!validTransactionStatus(status)) return LocalCall.failure("Statut invalide.");
        String note = body.get("note") == null ? "" : String.valueOf(body.get("note"));
        if (note.length() > 500) return LocalCall.failure("Note trop longue.");

        InternalTransaction transaction = new InternalTransaction();
        transaction.id = store.db().nextTransactionId++;
        transaction.reservation = reservation.id;
        transaction.amount = amount.toPlainString();
        transaction.method = method;
        transaction.status = status;
        transaction.note = note;
        transaction.reservation_reference = safe(reservation.reference);
        transaction.customer_name = safe(reservation.customer_name);
        transaction.vehicle_name = reservation.vehicleName();
        transaction.reservation_total = safe(reservation.total_price);
        transaction.reservation_start = safe(reservation.start_date);
        transaction.reservation_end = safe(reservation.end_date);
        transaction.method_display = transactionMethodDisplay(method);
        transaction.status_display = transactionStatusDisplay(status);
        transaction.recorded_by = currentUser() == null ? null : currentUser().id;
        transaction.recorded_by_name = currentUser() == null ? "" : currentUser().displayName();
        transaction.created_at = LocalRentGoStore.timestamp();
        transaction.updated_at = transaction.created_at;
        store.db().transactions.add(transaction);
        recordAudit("transaction.create", "Transaction #" + transaction.id + " · " + amount.toPlainString()
                + " TND · " + transaction.method_display + " · réservation " + transaction.reservation_reference);
        store.save();
        return LocalCall.success(transaction);
    }

    @Override
    public Call<InternalTransaction> updateTransaction(int id, Map<String, Object> patch) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        InternalTransaction transaction = null;
        for (InternalTransaction candidate : store.db().transactions) {
            if (candidate.id == id) { transaction = candidate; break; }
        }
        if (transaction == null) return LocalCall.failure("Transaction introuvable.");
        if (patch != null) {
            if (patch.containsKey("amount")) {
                java.math.BigDecimal amount = parseTransactionAmount(patch.get("amount"));
                if (amount == null) return LocalCall.failure("Montant invalide.");
                transaction.amount = amount.toPlainString();
            }
            if (patch.containsKey("method")) {
                String method = String.valueOf(patch.get("method"));
                if (!validTransactionMethod(method)) return LocalCall.failure("Moyen invalide.");
                transaction.method = method;
                transaction.method_display = transactionMethodDisplay(method);
            }
            if (patch.containsKey("status")) {
                String status = String.valueOf(patch.get("status"));
                if (!validTransactionStatus(status)) return LocalCall.failure("Statut invalide.");
                transaction.status = status;
                transaction.status_display = transactionStatusDisplay(status);
            }
            if (patch.containsKey("note")) {
                String note = patch.get("note") == null ? "" : String.valueOf(patch.get("note"));
                if (note.length() > 500) return LocalCall.failure("Note trop longue.");
                transaction.note = note;
            }
        }
        transaction.updated_at = LocalRentGoStore.timestamp();
        recordAudit("transaction.update", "Transaction #" + transaction.id + " · " + transaction.amount
                + " TND · " + transaction.status_display + " · réservation " + transaction.reservation_reference);
        store.save();
        return LocalCall.success(transaction);
    }

    @Override
    public Call<Void> deleteTransaction(int id) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        InternalTransaction removed = null;
        for (InternalTransaction candidate : store.db().transactions) {
            if (candidate.id == id) { removed = candidate; break; }
        }
        if (removed == null) return LocalCall.failure("Transaction introuvable.");
        store.db().transactions.remove(removed);
        recordAudit("transaction.delete", "Transaction #" + id + " · réservation " + removed.reservation_reference);
        store.save();
        return LocalCall.success(null);
    }

    private java.math.BigDecimal parseTransactionAmount(Object raw) {
        if (raw == null) return null;
        try {
            java.math.BigDecimal amount = new java.math.BigDecimal(String.valueOf(raw).trim());
            if (amount.compareTo(java.math.BigDecimal.ZERO) < 0) return null;
            return amount.setScale(2, java.math.RoundingMode.UNNECESSARY);
        } catch (NumberFormatException | ArithmeticException e) {
            return null;
        }
    }

    private boolean validTransactionMethod(String value) {
        return "CASH".equals(value) || "TPE".equals(value) || "PAY_AT_PICKUP".equals(value);
    }

    private boolean validTransactionStatus(String value) {
        return "PAID".equals(value) || "PENDING".equals(value)
                || "PARTIAL".equals(value) || "CANCELLED".equals(value);
    }

    private String transactionMethodDisplay(String value) {
        if ("CASH".equals(value)) return "Espèces";
        if ("TPE".equals(value)) return "TPE";
        return "À régler au départ";
    }

    private String transactionStatusDisplay(String value) {
        if ("PAID".equals(value)) return "Encaissée";
        if ("PARTIAL".equals(value)) return "Partielle";
        if ("CANCELLED".equals(value)) return "Annulée";
        return "En attente";
    }

    private String safe(String value) { return value == null ? "" : value; }

    @Override
    public Call<Rental> returnRental(int id, Map<String, Object> body) {
        if (!isAdmin()) return LocalCall.failure("Accès administrateur requis.");
        for (Rental rental : store.db().rentals) {
            if (rental.id == id) {
                Reservation reservation = store.reservation(rental.reservation);
                if (!canManageReservation(reservation)) return LocalCall.failure("Cette voiture n'appartient pas à votre agence.");
                rental.status = "COMPLETED";
                rental.status_display = "Terminée";
                rental.updated_at = LocalRentGoStore.timestamp();
                rental.return_date = LocalRentGoStore.today();
                if (reservation != null) {
                    reservation.status = Constants.STATUS_COMPLETED;
                    reservation.status_display = "Terminée";
                    reservation.updated_at = rental.updated_at;
                }
                recordAudit("rental.return", "Location #" + rental.id + " · " + rental.vehicleName());
                store.save();
                return LocalCall.success(rental);
            }
        }
        return LocalCall.failure("Location introuvable.");
    }

    @Override
    public Call<List<Rental>> myRentals() {
        int uid = currentUserId();
        List<Rental> result = new ArrayList<>();
        for (Rental rental : store.db().rentals) {
            Reservation reservation = store.reservation(rental.reservation);
            if (reservation != null && reservation.user_id == uid) result.add(rental);
        }
        return LocalCall.success(result);
    }

    // ---------- Notifications ----------
    @Override
    public Call<List<AppNotification>> notifications() {
        return LocalCall.success(new ArrayList<>(store.db().notifications));
    }

    private void recordAudit(String action, String target) {
        AuditLog log = new AuditLog();
        log.id = store.db().nextAuditLogId++;
        User actor = currentUser();
        log.actor = actor == null ? null : actor.id;
        log.actor_name = actor == null ? "" : actor.displayName();
        log.action = action;
        log.target = target == null ? "" : target;
        log.ip_address = "offline";
        log.created_at = LocalRentGoStore.timestamp();
        store.db().auditLogs.add(log);
    }

    private static boolean empty(String value) {
        return value == null || value.trim().isEmpty();
    }
}
