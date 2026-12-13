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
import com.rentgo.app.models.TechnicalModels;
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
        if (user != null && user.password != null && user.password.equals(credentials.password)
                && Constants.isManagerRole(user.role)) {
            return LocalCall.failure("Utilisez la connexion administrateur.");
        }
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
                || !Constants.isManagerRole(user.role)) {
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

    // ---------- Gestion technique et maintenance (Offline SQLite) ----------
    private boolean canManageTechnicalVehicle(Vehicle vehicle) {
        User user = currentUser();
        if (user == null || vehicle == null || !Boolean.TRUE.equals(user.is_active)) return false;
        if (Constants.ROLE_ADMIN.equals(user.role)) return true;
        return Constants.ROLE_AGENCE.equals(user.role) && vehicle.owner != null && vehicle.owner == user.id;
    }

    private boolean canManageTechnicalPart(TechnicalModels.SparePart part) {
        User user = currentUser();
        if (user == null || part == null || !Boolean.TRUE.equals(user.is_active)) return false;
        if (Constants.ROLE_ADMIN.equals(user.role)) return true;
        return Constants.ROLE_AGENCE.equals(user.role) && part.owner != null && part.owner == user.id;
    }

    private boolean managerOnly() {
        return isAdmin(); // ADMIN + AGENCE in local mode; backend rechecks role + owner.
    }

    private static String bodyString(Map<String, Object> body, String key, String fallback) {
        if (body == null || body.get(key) == null) return fallback;
        String value = String.valueOf(body.get(key)).trim();
        return value.isEmpty() ? fallback : value;
    }

    private static int bodyInt(Map<String, Object> body, String key, int fallback) {
        if (body == null || body.get(key) == null || String.valueOf(body.get(key)).trim().isEmpty()) return fallback;
        try { return Integer.parseInt(String.valueOf(body.get(key)).trim()); }
        catch (NumberFormatException e) { return fallback; }
    }

    private static BigDecimal bodyDecimal(Map<String, Object> body, String key, BigDecimal fallback) {
        if (body == null || body.get(key) == null || String.valueOf(body.get(key)).trim().isEmpty()) return fallback;
        try {
            BigDecimal value = new BigDecimal(String.valueOf(body.get(key)).replace(',', '.').trim());
            return value.compareTo(BigDecimal.ZERO) < 0 ? fallback : value;
        } catch (NumberFormatException e) { return fallback; }
    }

    private int nextTechnicalId() { return store.db().nextTechnicalId++; }

    private void addTechnicalNotification(String title, String body, String eventKey, String eventType) {
        for (AppNotification notification : store.db().notifications) {
            if (eventKey != null && !eventKey.isEmpty() && eventKey.equals(notification.event_key)) return;
            String existing = notification.title + "|" + notification.body;
            if ((eventKey == null || eventKey.isEmpty()) && existing.equals(title + "|" + body)) return;
        }
        AppNotification notification = new AppNotification();
        notification.id = store.nextNotificationId();
        notification.title = title;
        notification.body = body == null ? "" : body;
        notification.is_read = false;
        notification.created_at = LocalRentGoStore.timestamp();
        notification.event_key = eventKey;
        notification.event_type = eventType;
        store.db().notifications.add(notification);
    }

    @Override
    public Call<List<TechnicalModels.FuelRecord>> technicalFuel(Map<String, String> filters) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis.");
        List<TechnicalModels.FuelRecord> result = new ArrayList<>();
        String vehicleId = filters == null ? "" : safe(filters.get("vehicle_id"));
        String unit = filters == null ? "" : safe(filters.get("unit"));
        String month = filters == null ? "" : safe(filters.get("month"));
        String search = filters == null ? "" : safe(filters.get("search")).toLowerCase();
        String start = filters == null ? "" : safe(filters.get("start_date"));
        String end = filters == null ? "" : safe(filters.get("end_date"));
        boolean isFullFilter = filters != null && !safe(filters.get("is_full")).isEmpty();
        boolean isFull = filters != null && "true".equalsIgnoreCase(safe(filters.get("is_full")));
        for (TechnicalModels.FuelRecord record : store.db().technicalFuel) {
            Vehicle vehicle = store.vehicle(record.vehicle == null ? 0 : record.vehicle);
            if (!canManageTechnicalVehicle(vehicle)) continue;
            if (!vehicleId.isEmpty() && record.vehicle != null && !vehicleId.equals(String.valueOf(record.vehicle))) continue;
            if (!unit.isEmpty() && !unit.equals(record.unit)) continue;
            if (!month.isEmpty() && (record.recorded_date == null || !record.recorded_date.startsWith(month))) continue;
            if (!start.isEmpty() && record.recorded_date != null && record.recorded_date.compareTo(start) < 0) continue;
            if (!end.isEmpty() && record.recorded_date != null && record.recorded_date.compareTo(end) > 0) continue;
            if (isFullFilter && record.is_full != isFull) continue;
            if (!search.isEmpty() && !((record.station == null ? "" : record.station) + " " + (record.note == null ? "" : record.note)).toLowerCase().contains(search)) continue;
            result.add(record);
        }
        return LocalCall.success(result);
    }

    @Override
    public Call<TechnicalModels.FuelRecord> technicalFuelCreate(Map<String, Object> body) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis.");
        Vehicle vehicle = store.vehicle(bodyInt(body, "vehicle", 0));
        if (!canManageTechnicalVehicle(vehicle)) return LocalCall.failure("Véhicule non autorisé.");
        TechnicalModels.FuelRecord record = new TechnicalModels.FuelRecord();
        record.id = nextTechnicalId();
        record.vehicle = vehicle.id;
        record.vehicle_name = vehicle.full_name;
        record.recorded_date = bodyString(body, "recorded_date", LocalRentGoStore.today());
        record.odometer_km = bodyInt(body, "odometer_km", bodyInt(body, "odometer", 0));
        record.unit = "KWH".equals(bodyString(body, "unit", "LITERS")) ? "KWH" : "LITERS";
        BigDecimal volume = bodyDecimal(body, "volume", bodyDecimal(body, "KWH".equals(record.unit) ? "kwh" : "liters", BigDecimal.ZERO));
        if ("KWH".equals(record.unit)) { record.kwh = volume.toPlainString(); record.liters = "0"; }
        else { record.liters = volume.toPlainString(); record.kwh = "0"; }
        if (body != null && body.containsKey("liters") && !body.containsKey("volume")) record.liters = bodyDecimal(body, "liters", BigDecimal.ZERO).toPlainString();
        if (body != null && body.containsKey("kwh") && !body.containsKey("volume")) record.kwh = bodyDecimal(body, "kwh", BigDecimal.ZERO).toPlainString();
        record.unit_price = bodyDecimal(body, "unit_price", BigDecimal.ZERO).toPlainString();
        BigDecimal effectiveVolume = bodyDecimal(body, "volume", new BigDecimal("KWH".equals(record.unit) ? record.kwh : record.liters));
        BigDecimal amount = bodyDecimal(body, "amount", new BigDecimal(record.unit_price).multiply(effectiveVolume));
        record.amount = amount.toPlainString();
        record.station = bodyString(body, "station", "");
        record.is_full = body == null || !body.containsKey("is_full") || Boolean.parseBoolean(String.valueOf(body.get("is_full")));
        record.note = bodyString(body, "note", "");
        record.created_by = currentUserId();
        record.created_by_name = currentUser() == null ? "" : currentUser().displayName();
        record.created_at = LocalRentGoStore.timestamp(); record.updated_at = record.created_at;
        store.db().technicalFuel.add(record);
        recordAudit("fuel.create", "Carburant #" + record.id);
        store.save();
        return LocalCall.success(record);
    }

    @Override
    public Call<TechnicalModels.FuelRecord> technicalFuelUpdate(int id, Map<String, Object> patch) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis.");
        for (TechnicalModels.FuelRecord record : store.db().technicalFuel) {
            if (record.id != id) continue;
            Vehicle vehicle = store.vehicle(record.vehicle == null ? 0 : record.vehicle);
            if (!canManageTechnicalVehicle(vehicle)) return LocalCall.failure("Véhicule non autorisé.");
            if (patch != null) {
                if (patch.containsKey("vehicle")) { Vehicle target=store.vehicle(bodyInt(patch,"vehicle",record.vehicle==null?0:record.vehicle));if(!canManageTechnicalVehicle(target))return LocalCall.failure("Véhicule non autorisé.");record.vehicle=target.id;record.vehicle_name=target.full_name; }
                if (patch.containsKey("recorded_date")) record.recorded_date = bodyString(patch, "recorded_date", record.recorded_date);
                if (patch.containsKey("odometer_km")) record.odometer_km = bodyInt(patch, "odometer_km", record.odometer_km);
                if (patch.containsKey("unit")) record.unit = "KWH".equals(String.valueOf(patch.get("unit"))) ? "KWH" : "LITERS";
                if (patch.containsKey("volume")) {
                    BigDecimal volume = bodyDecimal(patch, "volume", BigDecimal.ZERO);
                    if ("KWH".equals(record.unit)) { record.kwh = volume.toPlainString(); record.liters = "0"; }
                    else { record.liters = volume.toPlainString(); record.kwh = "0"; }
                } else {
                    if (patch.containsKey("liters")) record.liters = bodyDecimal(patch, "liters", BigDecimal.ZERO).toPlainString();
                    if (patch.containsKey("kwh")) record.kwh = bodyDecimal(patch, "kwh", BigDecimal.ZERO).toPlainString();
                }
                if (patch.containsKey("unit_price")) record.unit_price = bodyDecimal(patch, "unit_price", BigDecimal.ZERO).toPlainString();
                if (record.liters==null)record.liters="0";if(record.kwh==null)record.kwh="0";if(record.unit_price==null)record.unit_price="0";
                if (patch.containsKey("amount")) record.amount = bodyDecimal(patch, "amount", BigDecimal.ZERO).toPlainString();
                else if (patch.containsKey("volume") || patch.containsKey("liters") || patch.containsKey("kwh") || patch.containsKey("unit") || patch.containsKey("unit_price")) {
                    BigDecimal volume = "KWH".equals(record.unit) ? safeDecimal(record.kwh) : safeDecimal(record.liters);
                    record.amount = volume.multiply(safeDecimal(record.unit_price)).toPlainString();
                }
                if (patch.containsKey("station")) record.station = bodyString(patch, "station", "");
                if (patch.containsKey("note")) record.note = bodyString(patch, "note", "");
                if (patch.containsKey("is_full")) record.is_full = Boolean.parseBoolean(String.valueOf(patch.get("is_full")));
            }
            record.updated_at = LocalRentGoStore.timestamp();
            recordAudit("fuel.update", "Carburant #" + id); store.save(); return LocalCall.success(record);
        }
        return LocalCall.failure("Ravitaillement introuvable.");
    }

    @Override
    public Call<Void> technicalFuelDelete(int id) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis.");
        TechnicalModels.FuelRecord removed = null;
        for (TechnicalModels.FuelRecord record : store.db().technicalFuel) if (record.id == id) { removed = record; break; }
        if (removed == null) return LocalCall.failure("Ravitaillement introuvable.");
        Vehicle vehicle = store.vehicle(removed.vehicle == null ? 0 : removed.vehicle);
        if (!canManageTechnicalVehicle(vehicle)) return LocalCall.failure("Véhicule non autorisé.");
        store.db().technicalFuel.remove(removed); recordAudit("fuel.delete", "Carburant #" + id); store.save(); return LocalCall.success(null);
    }

    @Override
    public Call<java.util.Map<String, Object>> technicalFuelStatistics(Map<String, String> filters) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis.");
        BigDecimal total = BigDecimal.ZERO; BigDecimal liters = BigDecimal.ZERO; BigDecimal kwh = BigDecimal.ZERO;
        java.util.Map<Integer,BigDecimal[]>perVehicle=new java.util.HashMap<>();java.util.Map<String,BigDecimal[]>monthly=new java.util.HashMap<>();
        String vehicleFilter=filters==null?"":safe(filters.get("vehicle_id"));String monthFilter=filters==null?"":safe(filters.get("month"));
        for (TechnicalModels.FuelRecord record : store.db().technicalFuel) {
            Vehicle vehicle = store.vehicle(record.vehicle == null ? 0 : record.vehicle); if (!canManageTechnicalVehicle(vehicle)) continue;
            if (!vehicleFilter.isEmpty() && !vehicleFilter.equals(String.valueOf(record.vehicle))) continue;
            if (!monthFilter.isEmpty()&&(record.recorded_date==null||!record.recorded_date.startsWith(monthFilter)))continue;
            BigDecimal amount=safeDecimal(record.amount);total=total.add(amount);liters=liters.add(safeDecimal(record.liters));kwh=kwh.add(safeDecimal(record.kwh));
            int id=record.vehicle==null?0:record.vehicle;BigDecimal[]pv=perVehicle.get(id);if(pv==null){pv=new BigDecimal[]{BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO};perVehicle.put(id,pv);}pv[0]=pv[0].add(amount);pv[1]=pv[1].add(safeDecimal(record.liters));pv[2]=pv[2].add(safeDecimal(record.kwh));
            if(record.recorded_date!=null&&record.recorded_date.length()>=7){String key=record.recorded_date.substring(0,7);BigDecimal[]mv=monthly.get(key);if(mv==null){mv=new BigDecimal[]{BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO};monthly.put(key,mv);}mv[0]=mv[0].add(amount);mv[1]=mv[1].add(safeDecimal(record.liters));mv[2]=mv[2].add(safeDecimal(record.kwh));}
        }
        List<java.util.Map<String,Object>>perVehicleRows=new ArrayList<>();for(java.util.Map.Entry<Integer,BigDecimal[]>entry:perVehicle.entrySet()){String name="";for(Vehicle vehicle:store.db().vehicles)if(vehicle.id==entry.getKey()){name=vehicle.full_name;break;}java.util.Map<String,Object>row=new java.util.HashMap<>();row.put("vehicle_id",entry.getKey());row.put("vehicle_name",name);row.put("amount",entry.getValue()[0].toPlainString());row.put("liters",entry.getValue()[1].toPlainString());row.put("kwh",entry.getValue()[2].toPlainString());perVehicleRows.add(row);}
        List<java.util.Map<String,Object>>monthlyRows=new ArrayList<>();for(java.util.Map.Entry<String,BigDecimal[]>entry:monthly.entrySet()){java.util.Map<String,Object>row=new java.util.HashMap<>();row.put("month",entry.getKey());row.put("amount",entry.getValue()[0].toPlainString());row.put("volume",entry.getValue()[1].add(entry.getValue()[2]).toPlainString());row.put("records",0);monthlyRows.add(row);}java.util.Collections.sort(monthlyRows,(a,b)->String.valueOf(a.get("month")).compareTo(String.valueOf(b.get("month"))));
        java.util.Map<String, Object> result = new java.util.HashMap<>(); result.put("total_amount", total.toPlainString()); result.put("total_liters", liters.toPlainString()); result.put("total_kwh", kwh.toPlainString()); result.put("monthly", monthlyRows); result.put("per_vehicle", perVehicleRows); return LocalCall.success(result);
    }

    private static List<Integer> parseTechnicalAlertDays(Object raw) {
        List<Integer> result=new ArrayList<>();if(raw==null){result.add(30);result.add(15);result.add(7);return result;}if(!(raw instanceof List))return null;for(Object item:(List<?>)raw){if(item==null)return null;try{int day=Integer.parseInt(String.valueOf(item).trim());if(day<0||day>3650)return null;if(!result.contains(day))result.add(day);}catch(NumberFormatException e){return null;}}return result;
    }

   private static BigDecimal safeDecimal(String raw) { try { return raw == null ? BigDecimal.ZERO : new BigDecimal(raw); } catch (NumberFormatException e) { return BigDecimal.ZERO; } }

    private static BigDecimal partUnitCost(TechnicalModels.SparePart part) {if(part==null)return BigDecimal.ZERO;boolean hasPurchase=part.purchase_price!=null&&!part.purchase_price.trim().isEmpty();boolean hasUnit=part.unit_price!=null&&!part.unit_price.trim().isEmpty();BigDecimal purchase=safeDecimal(part.purchase_price);BigDecimal unit=safeDecimal(part.unit_price);if(hasPurchase&&purchase.compareTo(BigDecimal.ZERO)!=0)return purchase;if(hasUnit&&unit.compareTo(BigDecimal.ZERO)!=0)return unit;if(hasPurchase)return purchase;if(hasUnit)return unit;if(part.purchase_unit_price!=null&&!part.purchase_unit_price.trim().isEmpty())return safeDecimal(part.purchase_unit_price);return BigDecimal.ZERO;}

    private static void refreshPart(TechnicalModels.SparePart part) {if(part==null)return;if(part.quantity_available==null)part.quantity_available="0";if(part.quantity_minimum==null)part.quantity_minimum="0";part.purchase_unit_price=partUnitCost(part).toPlainString();part.total_stock_value=safeDecimal(part.quantity_available).multiply(partUnitCost(part)).toPlainString();part.is_low_stock=safeDecimal(part.quantity_available).compareTo(safeDecimal(part.quantity_minimum))<=0;}

    @Override
    public Call<List<java.util.Map<String, Object>>> technicalFuelMonthly() {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis.");
        List<java.util.Map<String, Object>> result=new ArrayList<>(); java.util.Map<String,BigDecimal[]> monthly=new java.util.HashMap<>();
        for(TechnicalModels.FuelRecord record:store.db().technicalFuel){Vehicle vehicle=store.vehicle(record.vehicle==null?0:record.vehicle);if(!canManageTechnicalVehicle(vehicle))continue;if(record.recorded_date==null||record.recorded_date.length()<7)continue;String key=record.recorded_date.substring(0,7);BigDecimal[] values=monthly.get(key);if(values==null){values=new BigDecimal[]{BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO};monthly.put(key,values);}values[0]=values[0].add(safeDecimal(record.amount));values[1]=values[1].add(safeDecimal(record.liters));values[2]=values[2].add(safeDecimal(record.kwh));}
        for(java.util.Map.Entry<String,BigDecimal[]>entry:monthly.entrySet()){java.util.Map<String,Object>row=new java.util.HashMap<>();row.put("month",entry.getKey());row.put("amount",entry.getValue()[0].toPlainString());row.put("volume",entry.getValue()[1].add(entry.getValue()[2]).toPlainString());row.put("records",0);result.add(row);}java.util.Collections.sort(result,(a,b)->String.valueOf(a.get("month")).compareTo(String.valueOf(b.get("month"))));return LocalCall.success(result);
    }

    @Override
    public Call<List<TechnicalModels.TechnicalInspection>> technicalInspections(Map<String, String> filters) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis.");
        List<TechnicalModels.TechnicalInspection> result = new ArrayList<>();
        String vehicleId = filters == null ? "" : safe(filters.get("vehicle_id"));
        String inspectionStatus = filters == null ? "" : safe(filters.get("status"));
        String search = filters == null ? "" : safe(filters.get("search")).toLowerCase();
        for (TechnicalModels.TechnicalInspection inspection : store.db().technicalInspections) {
            Vehicle vehicle = store.vehicle(inspection.vehicle == null ? 0 : inspection.vehicle); if (!canManageTechnicalVehicle(vehicle)) continue;
            if (!vehicleId.isEmpty() && inspection.vehicle != null && !vehicleId.equals(String.valueOf(inspection.vehicle))) continue;
            if (!inspectionStatus.isEmpty() && !inspectionStatus.equals(inspection.status)) continue;
            if (!search.isEmpty() && !((inspection.control_center == null ? "" : inspection.control_center) + " " + (inspection.comment == null ? "" : inspection.comment) + " " + vehicle.full_name).toLowerCase().contains(search)) continue;
            attachInspection(inspection); result.add(inspection);
        }
        return LocalCall.success(result);
    }

    private void attachInspection(TechnicalModels.TechnicalInspection inspection) {
        inspection.attachments = new ArrayList<>();
        for (TechnicalModels.InspectionAttachment attachment : store.db().inspectionAttachments) if (attachment.inspection == inspection.id) inspection.attachments.add(attachment);
        String today=LocalRentGoStore.today();String expiration=inspection.expiration_date==null?today:inspection.expiration_date;int remaining=0;try{java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.US);java.util.Date expires=format.parse(expiration);java.util.Date start=format.parse(today);remaining=(int)((expires.getTime()-start.getTime())/(24L*60L*60L*1000L));}catch(java.text.ParseException ignored){ }inspection.days_remaining=remaining;String status=inspection.status==null?"A_REVOIR":inspection.status;inspection.effective_status="VALIDE".equals(status)&&expiration.compareTo(today)<0?"EXPIRE":status;inspection.is_valid="VALIDE".equals(status)&&expiration.compareTo(today)>=0&&!isRefusedInspectionResult(inspection.result);inspection.status_display=inspection.effective_status;
    }

    private static boolean isRefusedInspectionResult(String result) { if(result==null)return false;String value=result.trim().toUpperCase(java.util.Locale.ROOT);return value.contains("REFUSE")||value.contains("REFUSÉ")||value.contains("REFUSÉE")||value.contains("REFUSEE"); }

    @Override
    public Call<TechnicalModels.TechnicalInspection> technicalInspectionCreate(Map<String, Object> body) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis.");
        Vehicle vehicle = store.vehicle(bodyInt(body, "vehicle", 0)); if (!canManageTechnicalVehicle(vehicle)) return LocalCall.failure("Véhicule non autorisé.");
        TechnicalModels.TechnicalInspection inspection = new TechnicalModels.TechnicalInspection();
        inspection.id = nextTechnicalId(); inspection.vehicle = vehicle.id; inspection.vehicle_name = vehicle.full_name;
        inspection.visit_date = bodyString(body, "visit_date", LocalRentGoStore.today()); inspection.expiration_date = bodyString(body, "expiration_date", inspection.visit_date);
        inspection.control_center = bodyString(body, "control_center", ""); inspection.result = bodyString(body, "result", ""); inspection.status = bodyString(body, "status", "A_REVOIR");
        inspection.cost = bodyDecimal(body, "cost", BigDecimal.ZERO).toPlainString(); inspection.odometer_km = bodyInt(body, "odometer_km", 0); inspection.comment = bodyString(body, "note", bodyString(body, "comment", ""));
        List<Integer> alertDays=parseTechnicalAlertDays(body==null?null:body.get("alert_days"));if(alertDays==null)return LocalCall.failure("Jours d'alerte invalides.");inspection.alert_days=alertDays;
        inspection.created_by = currentUserId(); inspection.created_by_name = currentUser() == null ? "" : currentUser().displayName(); inspection.created_at = LocalRentGoStore.timestamp(); inspection.updated_at = inspection.created_at;
        if ("VALIDE".equals(inspection.status) && isRefusedInspectionResult(inspection.result)) return LocalCall.failure("Une visite refusée ne peut pas être considérée comme valide."); if(inspection.expiration_date.compareTo(inspection.visit_date)<0)return LocalCall.failure("La date d'expiration doit suivre la date de visite.");
        store.db().technicalInspections.add(inspection); recordAudit("inspection.create", "Visite technique #" + inspection.id); store.save(); attachInspection(inspection); return LocalCall.success(inspection);
    }

    @Override
    public Call<TechnicalModels.TechnicalInspection> technicalInspectionUpdate(int id, Map<String, Object> patch) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis.");
        for (TechnicalModels.TechnicalInspection inspection : store.db().technicalInspections) {
            if (inspection.id != id) continue; Vehicle vehicle = store.vehicle(inspection.vehicle == null ? 0 : inspection.vehicle); if (!canManageTechnicalVehicle(vehicle)) return LocalCall.failure("Véhicule non autorisé.");
            if (patch != null) {
                if (patch.containsKey("visit_date")) inspection.visit_date = bodyString(patch, "visit_date", inspection.visit_date);
                if (patch.containsKey("expiration_date")) inspection.expiration_date = bodyString(patch, "expiration_date", inspection.expiration_date);
                if (patch.containsKey("control_center")) inspection.control_center = bodyString(patch, "control_center", "");
                if (patch.containsKey("result")) inspection.result = bodyString(patch, "result", "");
                if (patch.containsKey("status")) inspection.status = bodyString(patch, "status", inspection.status);
                if (patch.containsKey("cost")) inspection.cost = bodyDecimal(patch, "cost", BigDecimal.ZERO).toPlainString();
                if (patch.containsKey("odometer_km")) inspection.odometer_km = bodyInt(patch, "odometer_km", inspection.odometer_km);
                if (patch.containsKey("comment")) inspection.comment = bodyString(patch, "comment", "");
                if (patch.containsKey("alert_days")) { List<Integer> alertDays=parseTechnicalAlertDays(patch.get("alert_days"));if(alertDays==null)return LocalCall.failure("Jours d'alerte invalides.");inspection.alert_days=alertDays; }
            }
            if ("VALIDE".equals(inspection.status) && isRefusedInspectionResult(inspection.result)) return LocalCall.failure("Une visite refusée ne peut pas être considérée comme valide.");if(inspection.expiration_date!=null&&inspection.visit_date!=null&&inspection.expiration_date.compareTo(inspection.visit_date)<0)return LocalCall.failure("La date d'expiration doit suivre la date de visite.");
            inspection.updated_at = LocalRentGoStore.timestamp(); inspection.is_valid = "VALIDE".equals(inspection.status) && inspection.expiration_date.compareTo(LocalRentGoStore.today()) >= 0;
            recordAudit("inspection.update", "Visite technique #" + id); store.save(); attachInspection(inspection); return LocalCall.success(inspection);
        }
        return LocalCall.failure("Visite technique introuvable.");
    }

    @Override
public Call<Void> technicalInspectionDelete(int id) {
    if (!managerOnly()) return LocalCall.failure("Accès administrateur requis.");
    TechnicalModels.TechnicalInspection removed=null;for(TechnicalModels.TechnicalInspection inspection:store.db().technicalInspections)if(inspection.id==id){removed=inspection;break;}if(removed==null)return LocalCall.failure("Visite technique introuvable.");if(!canManageTechnicalVehicle(store.vehicle(removed.vehicle==null?0:removed.vehicle)))return LocalCall.failure("Véhicule non autorisé.");store.db().technicalInspections.remove(removed);List<TechnicalModels.InspectionAttachment>orphaned=new ArrayList<>();for(TechnicalModels.InspectionAttachment attachment:store.db().inspectionAttachments)if(attachment.inspection==id)orphaned.add(attachment);store.db().inspectionAttachments.removeAll(orphaned);recordAudit("inspection.delete","Visite technique #"+id);store.save();return LocalCall.success(null);
}

    @Override
public Call<java.util.Map<String, Object>> technicalInspectionScanAlerts(Map<String, Object> body) {
    if (!managerOnly()) return LocalCall.failure("Accès administrateur requis."); int created=0;List<Integer>notificationIds=new ArrayList<>();String today=LocalRentGoStore.today();String tomorrow=today;java.util.Calendar calendar=java.util.Calendar.getInstance();calendar.add(java.util.Calendar.DAY_OF_MONTH,30);java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.US);String future=format.format(calendar.getTime());
    for(TechnicalModels.TechnicalInspection inspection:store.db().technicalInspections){if(inspection.vehicle==null||!canManageTechnicalVehicle(store.vehicle(inspection.vehicle))||inspection.expiration_date==null)continue;String label=store.vehicle(inspection.vehicle).full_name;int remaining=0;try{java.util.Date expires=format.parse(inspection.expiration_date);java.util.Date start=format.parse(today);remaining=(int)((expires.getTime()-start.getTime())/(24L*60L*60L*1000L));}catch(java.text.ParseException ignored){continue;}if(remaining<0){int before=store.db().notifications.size();addTechnicalNotification("Visite technique expirée",label+" — expiration.","inspection:"+inspection.id+":expired","technical.inspection_expired");if(store.db().notifications.size()>before){created++;notificationIds.add(store.db().notifications.get(store.db().notifications.size()-1).id);}if("VALIDE".equals(inspection.status)){inspection.status="EXPIRE";}}else if("VALIDE".equals(inspection.status)){List<Integer>thresholds=new ArrayList<>();for(Integer value:inspection.alert_days){if(value!=null&&value>=0)thresholds.add(value);}if(thresholds.isEmpty()){thresholds.add(30);thresholds.add(15);thresholds.add(7);}List<Integer>applicable=new ArrayList<>();for(Integer threshold:thresholds)if(remaining<=threshold)applicable.add(threshold);if(!applicable.isEmpty()){int min=Integer.MAX_VALUE;for(Integer value:applicable)min=Math.min(min,value);int before=store.db().notifications.size();addTechnicalNotification("Visite technique bientôt expirée",label+" — "+remaining+" jour(s), alerte "+min+".","inspection:"+inspection.id+":days:"+min,"technical.inspection_expiring");if(store.db().notifications.size()>before){created++;notificationIds.add(store.db().notifications.get(store.db().notifications.size()-1).id);}}}}
    for(TechnicalModels.SparePart part:store.db().technicalParts){if(!canManageTechnicalPart(part))continue;if(safeDecimal(part.quantity_available).compareTo(safeDecimal(part.quantity_minimum))>0)continue;int before=store.db().notifications.size();addTechnicalNotification("Stock de pièces faible",part.name+" — disponible "+part.quantity_available+", minimum "+part.quantity_minimum+".","part:"+part.id+":low-stock","technical.low_stock");if(store.db().notifications.size()>before){created++;notificationIds.add(store.db().notifications.get(store.db().notifications.size()-1).id);}}
    if(created>0)store.save();java.util.Map<String,Object>result=new java.util.HashMap<>();result.put("created",created);result.put("notifications",notificationIds);return LocalCall.success(result);
}

    @Override
    public Call<List<TechnicalModels.InspectionAttachment>> technicalInspectionAttachmentUpload(int id, MultipartBody.Part file, String kind) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis."); TechnicalModels.TechnicalInspection inspection = null;
        for (TechnicalModels.TechnicalInspection candidate : store.db().technicalInspections) if (candidate.id == id) { inspection = candidate; break; } if (inspection == null) return LocalCall.failure("Visite technique introuvable."); if (!canManageTechnicalVehicle(store.vehicle(inspection.vehicle==null?0:inspection.vehicle))) return LocalCall.failure("Véhicule non autorisé.");
        java.io.File copied; try { copied = copyTechnicalPart(file); } catch (java.io.IOException e) { return LocalCall.failure("Impossible de lire le document."); }
        String attachmentKind=kind==null||kind.isEmpty()?"DOCUMENT":kind;if(!"DOCUMENT".equals(attachmentKind)&&!"PHOTO".equals(attachmentKind))return LocalCall.failure("Type de pièce jointe invalide.");TechnicalModels.InspectionAttachment attachment = new TechnicalModels.InspectionAttachment(); attachment.id = nextTechnicalId(); attachment.inspection = id; attachment.file = android.net.Uri.fromFile(copied).toString(); attachment.kind = attachmentKind; attachment.uploaded_by = currentUserId(); attachment.created_at = LocalRentGoStore.timestamp(); store.db().inspectionAttachments.add(attachment); recordAudit("inspection.attachment_upload", "Visite #" + id); store.save(); List<TechnicalModels.InspectionAttachment> result = new ArrayList<>(); result.add(attachment); return LocalCall.success(result);
    }

    @Override
public Call<Void> technicalInspectionAttachmentDelete(int id, int attachmentId) {
    if (!managerOnly()) return LocalCall.failure("Accès administrateur requis."); TechnicalModels.InspectionAttachment removed=null;for(TechnicalModels.InspectionAttachment attachment:store.db().inspectionAttachments)if(attachment.id==attachmentId){removed=attachment;break;}if(removed==null||removed.inspection!=id)return LocalCall.failure("Pièce jointe introuvable.");TechnicalModels.TechnicalInspection inspection=null;for(TechnicalModels.TechnicalInspection candidate:store.db().technicalInspections)if(candidate.id==id){inspection=candidate;break;}if(inspection==null||!canManageTechnicalVehicle(store.vehicle(inspection.vehicle==null?0:inspection.vehicle)))return LocalCall.failure("Véhicule non autorisé.");store.db().inspectionAttachments.remove(removed);recordAudit("inspection.attachment_delete","Pièce #"+attachmentId);store.save();return LocalCall.success(null);
}

    @Override
    public Call<List<TechnicalModels.SparePart>> technicalParts(Map<String, String> filters) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis."); List<TechnicalModels.SparePart> result = new ArrayList<>(); String search = filters == null ? "" : safe(filters.get("search")).toLowerCase(); String category = filters == null ? "" : safe(filters.get("category"));
        boolean low = filters != null && ("true".equalsIgnoreCase(safe(filters.get("low_stock"))) || "1".equals(safe(filters.get("low_stock"))));
        for (TechnicalModels.SparePart part : store.db().technicalParts) { if (!canManageTechnicalPart(part)) continue; if (!search.isEmpty() && !((part.name == null ? "" : part.name) + " " + (part.reference == null ? "" : part.reference) + " " + (part.supplier == null ? "" : part.supplier)).toLowerCase().contains(search)) continue; if (!category.isEmpty() && !category.equalsIgnoreCase(part.category == null ? "" : part.category)) continue; refreshPart(part); if (low && !part.is_low_stock) continue; result.add(part); } return LocalCall.success(result);
    }

    @Override
    public Call<TechnicalModels.SparePart> technicalPartCreate(Map<String, Object> body) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis."); TechnicalModels.SparePart part = new TechnicalModels.SparePart(); part.id = nextTechnicalId(); part.name = bodyString(body, "name", ""); part.reference = bodyString(body, "reference", ""); part.category = bodyString(body, "category", ""); part.description = bodyString(body, "description", ""); part.quantity_available = bodyDecimal(body, "quantity_available", BigDecimal.ZERO).toPlainString(); part.quantity_minimum = bodyDecimal(body, "quantity_minimum", BigDecimal.ZERO).toPlainString(); part.unit_price = bodyDecimal(body, "unit_price", bodyDecimal(body, "purchase_price", BigDecimal.ZERO)).toPlainString(); part.purchase_price = bodyDecimal(body, "purchase_price", bodyDecimal(body, "unit_price", BigDecimal.ZERO)).toPlainString(); part.purchase_unit_price = part.purchase_price; part.supplier = bodyString(body, "supplier", ""); part.purchase_date = bodyString(body, "purchase_date", ""); part.storage_location = bodyString(body, "storage_location", ""); part.owner = Constants.ROLE_AGENCE.equals(currentUser() == null ? "" : currentUser().role) ? currentUserId() : null; part.created_by = currentUserId(); part.created_at = LocalRentGoStore.timestamp(); part.updated_at = part.created_at; if (part.name.isEmpty()) return LocalCall.failure("Nom de pièce requis."); refreshPart(part); store.db().technicalParts.add(part); recordAudit("part.create", "Pièce #" + part.id + " · " + part.name); notifyPartLow(part); store.save(); return LocalCall.success(part);
    }

    private void notifyPartLow(TechnicalModels.SparePart part) { if (safeDecimal(part.quantity_available).compareTo(safeDecimal(part.quantity_minimum)) <= 0) addTechnicalNotification("Stock de pièces faible", part.name + " — disponible " + part.quantity_available + ", minimum " + part.quantity_minimum + ".", "part:" + part.id + ":low-stock", "technical.low_stock"); }

    @Override
    public Call<TechnicalModels.SparePart> technicalPartUpdate(int id, Map<String, Object> patch) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis."); for (TechnicalModels.SparePart part : store.db().technicalParts) { if (part.id != id) continue; if (!canManageTechnicalPart(part)) return LocalCall.failure("Pièce non autorisée."); if (patch != null) { if (patch.containsKey("name")) part.name = bodyString(patch, "name", part.name); if (patch.containsKey("reference")) part.reference = bodyString(patch, "reference", ""); if (patch.containsKey("category")) part.category = bodyString(patch, "category", ""); if (patch.containsKey("description")) part.description = bodyString(patch, "description", ""); if (patch.containsKey("quantity_available")) part.quantity_available = bodyDecimal(patch, "quantity_available", BigDecimal.ZERO).toPlainString(); if (patch.containsKey("quantity_minimum")) part.quantity_minimum = bodyDecimal(patch, "quantity_minimum", BigDecimal.ZERO).toPlainString(); if (patch.containsKey("purchase_price")) part.purchase_price = bodyDecimal(patch, "purchase_price", BigDecimal.ZERO).toPlainString(); if (patch.containsKey("unit_price")) part.unit_price = bodyDecimal(patch, "unit_price", BigDecimal.ZERO).toPlainString(); if (patch.containsKey("supplier")) part.supplier = bodyString(patch, "supplier", ""); if (patch.containsKey("storage_location")) part.storage_location = bodyString(patch, "storage_location", ""); } part.updated_at = LocalRentGoStore.timestamp(); refreshPart(part); recordAudit("part.update", "Pièce #" + id); notifyPartLow(part); store.save(); return LocalCall.success(part); } return LocalCall.failure("Pièce introuvable.");
    }

    @Override public Call<Void> technicalPartDelete(int id) { if (!managerOnly()) return LocalCall.failure("Accès administrateur requis."); TechnicalModels.SparePart removed=null; for(TechnicalModels.SparePart p:store.db().technicalParts)if(p.id==id){removed=p;break;}if(removed==null)return LocalCall.failure("Pièce introuvable.");if(!canManageTechnicalPart(removed))return LocalCall.failure("Pièce non autorisée.");store.db().technicalParts.remove(removed);recordAudit("part.delete","Pièce #"+id);store.save();return LocalCall.success(null); }

    private TechnicalModels.SparePart findPart(int id) { for (TechnicalModels.SparePart part : store.db().technicalParts) if (part.id == id) return part; return null; }

    @Override
    public synchronized Call<TechnicalModels.StockMovement> technicalStockIn(int id, Map<String, Object> body) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis."); TechnicalModels.SparePart part = findPart(id); if (part == null) return LocalCall.failure("Pièce introuvable."); if (!canManageTechnicalPart(part)) return LocalCall.failure("Pièce non autorisée."); if(bodyInt(body,"vehicle_id",0)>0&&!canManageTechnicalVehicle(store.vehicle(bodyInt(body,"vehicle_id",0))))return LocalCall.failure("Véhicule non autorisé."); BigDecimal quantity = bodyDecimal(body, "quantity", BigDecimal.ZERO); if (quantity.compareTo(BigDecimal.ZERO) <= 0) return LocalCall.failure("Quantité invalide."); part.quantity_available = safeDecimal(part.quantity_available).add(quantity).toPlainString(); part.updated_at = LocalRentGoStore.timestamp(); refreshPart(part); BigDecimal unitCost = bodyDecimal(body, "unit_cost", partUnitCost(part)); TechnicalModels.StockMovement movement = addStockMovement(part, "IN", quantity, unitCost); movement.reference = bodyString(body, "reference", ""); movement.note = bodyString(body, "note", ""); if (bodyInt(body, "vehicle_id", 0) > 0) { Vehicle relatedVehicle=store.vehicle(bodyInt(body,"vehicle_id",0));movement.vehicle=relatedVehicle.id;movement.vehicle_name=relatedVehicle.full_name; } recordAudit("stock.in", part.name + " +" + quantity); store.save(); return LocalCall.success(movement);
    }

    @Override
    public synchronized Call<TechnicalModels.StockMovement> technicalStockOut(int id, Map<String, Object> body) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis."); TechnicalModels.SparePart part = findPart(id); if (part == null) return LocalCall.failure("Pièce introuvable."); if (!canManageTechnicalPart(part)) return LocalCall.failure("Pièce non autorisée."); BigDecimal quantity = bodyDecimal(body, "quantity", BigDecimal.ZERO); if (quantity.compareTo(BigDecimal.ZERO) <= 0) return LocalCall.failure("Quantité invalide.");
        int vehicleId=bodyInt(body,"vehicle_id",0); Vehicle relatedVehicle=null; if(vehicleId>0){relatedVehicle=store.vehicle(vehicleId);if(!canManageTechnicalVehicle(relatedVehicle))return LocalCall.failure("Véhicule non autorisé.");}
        int repairId=bodyInt(body,"repair_id",0); if(repairId>0){TechnicalModels.Repair relatedRepair=null;for(TechnicalModels.Repair candidate:store.db().technicalRepairs)if(candidate.id==repairId){relatedRepair=candidate;break;}if(relatedRepair==null||!canManageTechnicalVehicle(store.vehicle(relatedRepair.vehicle==null?0:relatedRepair.vehicle)))return LocalCall.failure("Réparation non autorisée.");if(relatedVehicle==null){relatedVehicle=store.vehicle(relatedRepair.vehicle==null?0:relatedRepair.vehicle);vehicleId=relatedVehicle==null?0:relatedVehicle.id;}}
        int reservationId=bodyInt(body,"reservation_id",0); if(reservationId>0){Reservation reservation=store.reservation(reservationId);if(reservation==null||!canManageTechnicalVehicle(store.vehicle(reservation.vehicle_id)))return LocalCall.failure("Réservation non autorisée.");if(relatedVehicle==null){relatedVehicle=store.vehicle(reservation.vehicle_id);vehicleId=relatedVehicle==null?0:relatedVehicle.id;}}
        if (safeDecimal(part.quantity_available).compareTo(quantity) < 0) return LocalCall.failure("Sortie supérieure au stock disponible."); part.quantity_available = safeDecimal(part.quantity_available).subtract(quantity).toPlainString(); part.updated_at = LocalRentGoStore.timestamp(); refreshPart(part); TechnicalModels.StockMovement movement = addStockMovement(part, "OUT", quantity, partUnitCost(part)); movement.reference = bodyString(body, "reference", ""); movement.note = bodyString(body, "note", ""); if (vehicleId > 0) {movement.vehicle=vehicleId;if(relatedVehicle!=null)movement.vehicle_name=relatedVehicle.full_name;} if (repairId > 0) movement.repair=repairId; if (reservationId > 0) movement.reservation=reservationId; recordAudit("stock.out", part.name + " -" + quantity); notifyPartLow(part); store.save(); return LocalCall.success(movement);
    }

    private TechnicalModels.StockMovement addStockMovement(TechnicalModels.SparePart part, String type, BigDecimal quantity, BigDecimal unitCost) { TechnicalModels.StockMovement movement = new TechnicalModels.StockMovement(); movement.id = nextTechnicalId(); movement.part = part.id; movement.part_name = part.name; movement.part_reference = part.reference; movement.movement_type = type; movement.movement_type_display = "IN".equals(type) ? "Entrée" : "Sortie"; movement.quantity = quantity.toPlainString(); movement.unit_cost = unitCost.toPlainString(); movement.created_by = currentUserId(); movement.created_by_name=currentUser()==null?"":currentUser().displayName(); movement.created_at = LocalRentGoStore.timestamp(); movement.updated_at = movement.created_at; store.db().stockMovements.add(movement); return movement; }

    @Override
    public Call<List<TechnicalModels.StockMovement>> technicalStockMovements(Map<String, String> filters) { if (!managerOnly()) return LocalCall.failure("Accès administrateur requis."); List<TechnicalModels.StockMovement> result = new ArrayList<>(); for (TechnicalModels.StockMovement movement : store.db().stockMovements) { TechnicalModels.SparePart part = findPart(movement.part); if (part == null || !canManageTechnicalPart(part)) continue; if (filters != null && !safe(filters.get("movement_type")).isEmpty() && !safe(filters.get("movement_type")).equals(movement.movement_type)) continue; result.add(movement); } return LocalCall.success(result); }

    @Override public Call<List<TechnicalModels.SparePart>> technicalLowStock() { Map<String,String> filters = new java.util.HashMap<>(); filters.put("low_stock","true"); Call<List<TechnicalModels.SparePart>> call=technicalParts(filters); return call; }

    @Override public Call<java.util.Map<String, Object>> technicalStockValue() { BigDecimal total=BigDecimal.ZERO; if (managerOnly()) for(TechnicalModels.SparePart part:store.db().technicalParts)if(canManageTechnicalPart(part)){BigDecimal price=partUnitCost(part);total=total.add(safeDecimal(part.quantity_available).multiply(price));}java.util.Map<String,Object>result=new java.util.HashMap<>();result.put("total_stock_value",total.toPlainString());result.put("currency","DT");return LocalCall.success(result); }

    @Override
    public Call<List<TechnicalModels.Repair>> technicalRepairs(Map<String, String> filters) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis."); List<TechnicalModels.Repair> result=new ArrayList<>();String vehicleId=filters==null?"":safe(filters.get("vehicle_id"));String repairStatus=filters==null?"":safe(filters.get("status"));String severity=filters==null?"":safe(filters.get("severity"));String search=filters==null?"":safe(filters.get("search")).toLowerCase();for(TechnicalModels.Repair repair:store.db().technicalRepairs){Vehicle vehicle=store.vehicle(repair.vehicle==null?0:repair.vehicle);if(!canManageTechnicalVehicle(vehicle))continue;if(!vehicleId.isEmpty()&&repair.vehicle!=null&&!vehicleId.equals(String.valueOf(repair.vehicle)))continue;if(!repairStatus.isEmpty()&&!repairStatus.equals(repair.status))continue;if(!severity.isEmpty()&&!severity.equals(repair.severity))continue;if(!search.isEmpty()&&!((repair.description==null?"":repair.description)+" "+(repair.repair_type==null?"":repair.repair_type)+" "+vehicle.full_name).toLowerCase().contains(search))continue;attachRepair(repair);result.add(repair);}return LocalCall.success(result);
    }

    private void attachRepair(TechnicalModels.Repair repair) { repair.parts_used=new ArrayList<>();repair.attachments=new ArrayList<>();for(TechnicalModels.RepairPart p:store.db().repairParts)if(p.repair==repair.id)repair.parts_used.add(p);for(TechnicalModels.RepairAttachment a:store.db().repairAttachments)if(a.repair==repair.id)repair.attachments.add(a); }

    @Override
    public Call<TechnicalModels.Repair> technicalRepairCreate(Map<String, Object> body) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis.");Vehicle vehicle=store.vehicle(bodyInt(body,"vehicle",0));if(!canManageTechnicalVehicle(vehicle))return LocalCall.failure("Véhicule non autorisé.");TechnicalModels.Repair repair=new TechnicalModels.Repair();repair.id=nextTechnicalId();repair.vehicle=vehicle.id;repair.vehicle_name=vehicle.full_name;repair.declared_at=bodyString(body,"declared_at",LocalRentGoStore.timestamp());repair.odometer_km=bodyInt(body,"odometer_km",0);repair.repair_type=bodyString(body,"repair_type","");repair.description=bodyString(body,"description","");repair.severity=bodyString(body,"severity","MEDIUM");repair.status=bodyString(body,"status","DECLARED");repair.garage=bodyString(body,"garage","");repair.mechanic=bodyString(body,"mechanic","");repair.estimated_cost=bodyDecimal(body,"estimated_cost",BigDecimal.ZERO).toPlainString();repair.actual_cost=bodyDecimal(body,"actual_cost",BigDecimal.ZERO).toPlainString();repair.total_cost=repair.actual_cost;repair.repair_started_at=bodyString(body,"repair_started_at","");repair.repair_finished_at=bodyString(body,"repair_finished_at","");repair.comment=bodyString(body,"comment","");repair.is_vehicle_immobilized=body!=null&&Boolean.parseBoolean(String.valueOf(body.get("is_vehicle_immobilized")));repair.created_by=currentUserId();repair.created_at=LocalRentGoStore.timestamp();repair.updated_at=repair.created_at;if(repair.description.isEmpty())return LocalCall.failure("Description de panne requise.");store.db().technicalRepairs.add(repair);recordAudit("repair.create",repair.vehicle_name+" · "+repair.repair_type);addTechnicalNotification("Nouveau dossier de panne",repair.vehicle_name+" — "+(repair.repair_type.isEmpty()?repair.description:repair.repair_type),"repair:"+repair.id+":created","technical.repair_created");store.save();return LocalCall.success(repair);
    }

    @Override
    public Call<TechnicalModels.Repair> technicalRepairUpdate(int id, Map<String, Object> patch) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis.");for(TechnicalModels.Repair repair:store.db().technicalRepairs){if(repair.id!=id)continue;Vehicle vehicle=store.vehicle(repair.vehicle==null?0:repair.vehicle);if(!canManageTechnicalVehicle(vehicle))return LocalCall.failure("Véhicule non autorisé.");String previous=repair.status;if(patch!=null){if(patch.containsKey("repair_type"))repair.repair_type=bodyString(patch,"repair_type","");if(patch.containsKey("description"))repair.description=bodyString(patch,"description",repair.description);if(patch.containsKey("severity"))repair.severity=bodyString(patch,"severity",repair.severity);if(patch.containsKey("status"))repair.status=bodyString(patch,"status",repair.status);if(patch.containsKey("garage"))repair.garage=bodyString(patch,"garage","");if(patch.containsKey("mechanic"))repair.mechanic=bodyString(patch,"mechanic","");if(patch.containsKey("estimated_cost"))repair.estimated_cost=bodyDecimal(patch,"estimated_cost",BigDecimal.ZERO).toPlainString();if(patch.containsKey("actual_cost")){repair.actual_cost=bodyDecimal(patch,"actual_cost",BigDecimal.ZERO).toPlainString();repair.total_cost=repair.actual_cost;}if(patch.containsKey("repair_started_at"))repair.repair_started_at=bodyString(patch,"repair_started_at","");if(patch.containsKey("repair_finished_at"))repair.repair_finished_at=bodyString(patch,"repair_finished_at","");if(patch.containsKey("comment"))repair.comment=bodyString(patch,"comment","");if(patch.containsKey("is_vehicle_immobilized"))repair.is_vehicle_immobilized=Boolean.parseBoolean(String.valueOf(patch.get("is_vehicle_immobilized")));}if(("REPAIRED".equals(repair.status)||"CLOSED".equals(repair.status))&&!"REPAIRED".equals(previous)&&!"CLOSED".equals(previous)){if(repair.repair_finished_at==null||repair.repair_finished_at.isEmpty())repair.repair_finished_at=LocalRentGoStore.today();addTechnicalNotification("Réparation terminée",repair.vehicle_name+" terminée.","repair:"+repair.id+":repaired","technical.repair_completed");}repair.updated_at=LocalRentGoStore.timestamp();recordAudit("repair.update","Réparation #"+id);store.save();return LocalCall.success(repair);}return LocalCall.failure("Réparation introuvable.");
    }

    @Override
public Call<Void> technicalRepairDelete(int id) {
    if(!managerOnly())return LocalCall.failure("Accès administrateur requis.");TechnicalModels.Repair removed=null;for(TechnicalModels.Repair repair:store.db().technicalRepairs)if(repair.id==id){removed=repair;break;}if(removed==null)return LocalCall.failure("Réparation introuvable.");if(!canManageTechnicalVehicle(store.vehicle(removed.vehicle==null?0:removed.vehicle)))return LocalCall.failure("Véhicule non autorisé.");store.db().technicalRepairs.remove(removed);List<TechnicalModels.RepairAttachment>orphaned=new ArrayList<>();for(TechnicalModels.RepairAttachment attachment:store.db().repairAttachments)if(attachment.repair==id)orphaned.add(attachment);store.db().repairAttachments.removeAll(orphaned);recordAudit("repair.delete","Réparation #"+id);store.save();return LocalCall.success(null);
}

    @Override
    public synchronized Call<TechnicalModels.Repair> technicalRepairAddPart(int id, Map<String, Object> body) {
        if (!managerOnly()) return LocalCall.failure("Accès administrateur requis.");TechnicalModels.Repair repair=null;for(TechnicalModels.Repair candidate:store.db().technicalRepairs)if(candidate.id==id){repair=candidate;break;}if(repair==null)return LocalCall.failure("Réparation introuvable.");Vehicle vehicle=store.vehicle(repair.vehicle==null?0:repair.vehicle);if(!canManageTechnicalVehicle(vehicle))return LocalCall.failure("Véhicule non autorisé.");TechnicalModels.SparePart part=findPart(bodyInt(body,"part",0));if(part==null)return LocalCall.failure("Pièce introuvable.");if(!canManageTechnicalPart(part))return LocalCall.failure("Pièce non autorisée.");BigDecimal quantity=bodyDecimal(body,"quantity",BigDecimal.ZERO);if(quantity.compareTo(BigDecimal.ZERO)<=0)return LocalCall.failure("Quantité invalide.");if(safeDecimal(part.quantity_available).compareTo(quantity)<0)return LocalCall.failure("Sortie supérieure au stock disponible.");BigDecimal unitCost=partUnitCost(part);BigDecimal added=unitCost.multiply(quantity);part.quantity_available=safeDecimal(part.quantity_available).subtract(quantity).toPlainString();part.updated_at=LocalRentGoStore.timestamp();refreshPart(part);TechnicalModels.RepairPart usage=null;for(TechnicalModels.RepairPart p:store.db().repairParts)if(p.repair==repair.id&&p.part==part.id){usage=p;break;}if(usage==null){usage=new TechnicalModels.RepairPart();usage.id=nextTechnicalId();usage.repair=repair.id;usage.part=part.id;usage.part_name=part.name;usage.part_reference=part.reference;usage.vehicle=vehicle.id;usage.unit_cost=unitCost.toPlainString();usage.quantity=quantity.toPlainString();usage.total_cost=added.toPlainString();usage.note=bodyString(body,"note","");usage.recorded_by=currentUserId();usage.created_at=LocalRentGoStore.timestamp();usage.updated_at=usage.created_at;store.db().repairParts.add(usage);}else{usage.quantity=safeDecimal(usage.quantity).add(quantity).toPlainString();usage.total_cost=safeDecimal(usage.total_cost).add(added).toPlainString();}repair.parts_cost=safeDecimal(repair.parts_cost).add(added).toPlainString();repair.actual_cost=safeDecimal(repair.actual_cost).add(added).toPlainString();repair.total_cost=repair.actual_cost;if("WAITING_PARTS".equals(repair.status))repair.status="IN_REPAIR";repair.updated_at=LocalRentGoStore.timestamp();TechnicalModels.StockMovement movement=addStockMovement(part,"OUT",quantity,unitCost);movement.repair=repair.id;movement.vehicle=vehicle.id;movement.reference="Réparation #"+repair.id;movement.note=bodyString(body,"note","");if(bodyInt(body,"reservation",0)>0)movement.reservation=bodyInt(body,"reservation",0);if(bodyInt(body,"reservation_id",0)>0)movement.reservation=bodyInt(body,"reservation_id",0);recordAudit("repair.part_add",part.name+" +"+quantity);store.save();attachRepair(repair);return LocalCall.success(repair);
    }

    @Override public Call<TechnicalModels.Repair> technicalRepairAssignGarage(int id, Map<String, Object> body) { if(!managerOnly())return LocalCall.failure("Accès administrateur requis.");for(TechnicalModels.Repair repair:store.db().technicalRepairs){if(repair.id!=id)continue;if(!canManageTechnicalVehicle(store.vehicle(repair.vehicle==null?0:repair.vehicle)))return LocalCall.failure("Véhicule non autorisé.");repair.garage=body!=null&&body.get("garage")!=null?String.valueOf(body.get("garage")).trim():(repair.garage==null?"":repair.garage);repair.mechanic=body!=null&&body.get("mechanic")!=null?String.valueOf(body.get("mechanic")).trim():(repair.mechanic==null?"":repair.mechanic);repair.updated_at=LocalRentGoStore.timestamp();recordAudit("repair.assign_garage",repair.garage);store.save();return LocalCall.success(repair);}return LocalCall.failure("Réparation introuvable."); }

    @Override
    public Call<TechnicalModels.Repair> technicalRepairMarkUnavailable(int id, Map<String, Object> body) {
        if(!managerOnly())return LocalCall.failure("Accès administrateur requis.");TechnicalModels.Repair repair=null;for(TechnicalModels.Repair candidate:store.db().technicalRepairs)if(candidate.id==id){repair=candidate;break;}if(repair==null)return LocalCall.failure("Réparation introuvable.");Vehicle vehicle=store.vehicle(repair.vehicle==null?0:repair.vehicle);if(!canManageTechnicalVehicle(vehicle))return LocalCall.failure("Véhicule non autorisé.");List<java.util.Map<String,Object>>conflicts=new ArrayList<>();for(Reservation reservation:store.db().reservations){if(reservation.vehicle_id!=vehicle.id)continue;if(!Constants.STATUS_CONFIRMED.equals(reservation.status)&&!Constants.STATUS_IN_PROGRESS.equals(reservation.status))continue;java.util.Map<String,Object>row=new java.util.HashMap<>();row.put("id",reservation.id);row.put("reference",reservation.reference);row.put("status",reservation.status);row.put("start_date",reservation.start_date);row.put("end_date",reservation.end_date);conflicts.add(row);}boolean force=body!=null&&(Boolean.parseBoolean(String.valueOf(body.get("force")))||"true".equals(String.valueOf(body.get("force"))));if(!conflicts.isEmpty()&&!force){return LocalCall.failure("Conflit avec une location confirmée ou en cours. Confirmation administrateur requise. Conflit: "+conflicts.size());}vehicle.is_active=false;repair.is_vehicle_immobilized=true;repair.updated_at=LocalRentGoStore.timestamp();recordAudit("vehicle.immobilized",vehicle.full_name);addTechnicalNotification("Véhicule immobilisé",vehicle.full_name+" indisponible à la location.","vehicle:"+vehicle.id+":immobilized","technical.vehicle_immobilized");store.save();return LocalCall.success(repair);
    }

    @Override
    public Call<List<TechnicalModels.RepairAttachment>> technicalRepairAttachmentUpload(int id, MultipartBody.Part file) { if(!managerOnly())return LocalCall.failure("Accès administrateur requis.");TechnicalModels.Repair repair=null;for(TechnicalModels.Repair candidate:store.db().technicalRepairs)if(candidate.id==id){repair=candidate;break;}if(repair==null)return LocalCall.failure("Réparation introuvable.");if(!canManageTechnicalVehicle(store.vehicle(repair.vehicle==null?0:repair.vehicle)))return LocalCall.failure("Véhicule non autorisé.");java.io.File copied;try{copied=copyTechnicalPart(file);}catch(java.io.IOException e){return LocalCall.failure("Impossible de lire le document.");}TechnicalModels.RepairAttachment attachment=new TechnicalModels.RepairAttachment();attachment.id=nextTechnicalId();attachment.repair=id;attachment.file=android.net.Uri.fromFile(copied).toString();attachment.uploaded_by=currentUserId();attachment.created_at=LocalRentGoStore.timestamp();store.db().repairAttachments.add(attachment);recordAudit("repair.attachment_upload","Réparation #"+id);store.save();List<TechnicalModels.RepairAttachment>result=new ArrayList<>();result.add(attachment);return LocalCall.success(result); }

    @Override
public Call<Void> technicalRepairAttachmentDelete(int id, int attachmentId) {
    if(!managerOnly())return LocalCall.failure("Accès administrateur requis.");TechnicalModels.RepairAttachment removed=null;for(TechnicalModels.RepairAttachment attachment:store.db().repairAttachments)if(attachment.id==attachmentId){removed=attachment;break;}if(removed==null||removed.repair!=id)return LocalCall.failure("Pièce jointe introuvable.");TechnicalModels.Repair repair=null;for(TechnicalModels.Repair candidate:store.db().technicalRepairs)if(candidate.id==id){repair=candidate;break;}if(repair==null||!canManageTechnicalVehicle(store.vehicle(repair.vehicle==null?0:repair.vehicle)))return LocalCall.failure("Véhicule non autorisé.");store.db().repairAttachments.remove(removed);recordAudit("repair.attachment_delete","Pièce #"+attachmentId);store.save();return LocalCall.success(null);
}

    @Override
    public Call<List<TechnicalModels.Accident>> technicalAccidents(Map<String, String> filters) { if(!managerOnly())return LocalCall.failure("Accès administrateur requis.");List<TechnicalModels.Accident>result=new ArrayList<>();String vehicleId=filters==null?"":safe(filters.get("vehicle_id"));String accidentStatus=filters==null?"":safe(filters.get("status"));String severity=filters==null?"":safe(filters.get("severity"));if(severity.isEmpty()&&filters!=null)severity=safe(filters.get("damage_level"));String search=filters==null?"":safe(filters.get("search")).toLowerCase();for(TechnicalModels.Accident accident:store.db().technicalAccidents){Vehicle vehicle=store.vehicle(accident.vehicle==null?0:accident.vehicle);if(!canManageTechnicalVehicle(vehicle))continue;if(!vehicleId.isEmpty()&&accident.vehicle!=null&&!vehicleId.equals(String.valueOf(accident.vehicle)))continue;if(!accidentStatus.isEmpty()&&!accidentStatus.equals(accident.status))continue;if(!severity.isEmpty()&&!severity.equals(accident.damage_level))continue;if(!search.isEmpty()&&!((accident.location==null?"":accident.location)+" "+(accident.circumstances==null?"":accident.circumstances)+" "+(accident.driver==null?"":accident.driver)).toLowerCase().contains(search))continue;attachAccident(accident);result.add(accident);}return LocalCall.success(result); }

    private void attachAccident(TechnicalModels.Accident accident){accident.attachments=new ArrayList<>();for(TechnicalModels.AccidentAttachment attachment:store.db().accidentAttachments)if(attachment.accident==accident.id)accident.attachments.add(attachment);}

    @Override
    public Call<TechnicalModels.Accident> technicalAccidentCreate(Map<String, Object> body) { if(!managerOnly())return LocalCall.failure("Accès administrateur requis.");Vehicle vehicle=store.vehicle(bodyInt(body,"vehicle",0));if(!canManageTechnicalVehicle(vehicle))return LocalCall.failure("Véhicule non autorisé.");TechnicalModels.Accident accident=new TechnicalModels.Accident();accident.id=nextTechnicalId();accident.vehicle=vehicle.id;accident.vehicle_name=vehicle.full_name;accident.occurred_at=bodyString(body,"occurred_at",LocalRentGoStore.timestamp());accident.location=bodyString(body,"location","");accident.odometer_km=bodyInt(body,"odometer_km",0);accident.circumstances=bodyString(body,"circumstances","");accident.driver=bodyString(body,"driver","");accident.third_parties=bodyString(body,"third_parties","");accident.third_party_contact=bodyString(body,"third_party_contact","");accident.material_damage=bodyString(body,"material_damage","");accident.damage_level=bodyString(body,"damage_level","MINOR");accident.estimated_cost=bodyDecimal(body,"estimated_cost",BigDecimal.ZERO).toPlainString();accident.actual_cost=bodyDecimal(body,"actual_cost",BigDecimal.ZERO).toPlainString();accident.insurance=bodyString(body,"insurance","");accident.claim_number=bodyString(body,"claim_number","");accident.garage=bodyString(body,"garage","");accident.status=bodyString(body,"status","DECLARED");accident.comment=bodyString(body,"comment","");accident.created_by=currentUserId();accident.created_at=LocalRentGoStore.timestamp();accident.updated_at=accident.created_at;store.db().technicalAccidents.add(accident);recordAudit("accident.create",accident.vehicle_name+" · "+accident.location);addTechnicalNotification("Accident déclaré",accident.vehicle_name+" — "+(accident.location.isEmpty()?"lieu non renseigné":accident.location),"accident:"+accident.id+":declared","technical.accident_declared");store.save();return LocalCall.success(accident); }

    @Override public Call<TechnicalModels.Accident> technicalAccidentUpdate(int id, Map<String, Object> patch) { if(!managerOnly())return LocalCall.failure("Accès administrateur requis.");for(TechnicalModels.Accident accident:store.db().technicalAccidents){if(accident.id!=id)continue;Vehicle vehicle=store.vehicle(accident.vehicle==null?0:accident.vehicle);if(!canManageTechnicalVehicle(vehicle))return LocalCall.failure("Véhicule non autorisé.");if(patch!=null){if(patch.containsKey("occurred_at"))accident.occurred_at=bodyString(patch,"occurred_at",accident.occurred_at);if(patch.containsKey("location"))accident.location=bodyString(patch,"location","");if(patch.containsKey("odometer_km"))accident.odometer_km=bodyInt(patch,"odometer_km",accident.odometer_km);if(patch.containsKey("circumstances"))accident.circumstances=bodyString(patch,"circumstances","");if(patch.containsKey("driver"))accident.driver=bodyString(patch,"driver","");if(patch.containsKey("third_parties"))accident.third_parties=bodyString(patch,"third_parties","");if(patch.containsKey("third_party_contact"))accident.third_party_contact=bodyString(patch,"third_party_contact","");if(patch.containsKey("material_damage"))accident.material_damage=bodyString(patch,"material_damage","");if(patch.containsKey("damage_level"))accident.damage_level=bodyString(patch,"damage_level",accident.damage_level);if(patch.containsKey("estimated_cost"))accident.estimated_cost=bodyDecimal(patch,"estimated_cost",BigDecimal.ZERO).toPlainString();if(patch.containsKey("actual_cost"))accident.actual_cost=bodyDecimal(patch,"actual_cost",BigDecimal.ZERO).toPlainString();if(patch.containsKey("insurance"))accident.insurance=bodyString(patch,"insurance","");if(patch.containsKey("claim_number"))accident.claim_number=bodyString(patch,"claim_number","");if(patch.containsKey("garage"))accident.garage=bodyString(patch,"garage","");if(patch.containsKey("status"))accident.status=bodyString(patch,"status",accident.status);if(patch.containsKey("comment"))accident.comment=bodyString(patch,"comment","");}accident.updated_at=LocalRentGoStore.timestamp();recordAudit("accident.update","Accident #"+id);store.save();return LocalCall.success(accident);}return LocalCall.failure("Accident introuvable."); }

    @Override
public Call<Void> technicalAccidentDelete(int id) {
    if(!managerOnly())return LocalCall.failure("Accès administrateur requis.");TechnicalModels.Accident removed=null;for(TechnicalModels.Accident accident:store.db().technicalAccidents)if(accident.id==id){removed=accident;break;}if(removed==null)return LocalCall.failure("Accident introuvable.");if(!canManageTechnicalVehicle(store.vehicle(removed.vehicle==null?0:removed.vehicle)))return LocalCall.failure("Véhicule non autorisé.");store.db().technicalAccidents.remove(removed);List<TechnicalModels.AccidentAttachment>orphaned=new ArrayList<>();for(TechnicalModels.AccidentAttachment attachment:store.db().accidentAttachments)if(attachment.accident==id)orphaned.add(attachment);store.db().accidentAttachments.removeAll(orphaned);recordAudit("accident.delete","Accident #"+id);store.save();return LocalCall.success(null);
}

    @Override
    public Call<List<TechnicalModels.AccidentAttachment>> technicalAccidentAttachmentUpload(int id, MultipartBody.Part file, String kind) { if(!managerOnly())return LocalCall.failure("Accès administrateur requis.");TechnicalModels.Accident accident=null;for(TechnicalModels.Accident candidate:store.db().technicalAccidents)if(candidate.id==id){accident=candidate;break;}if(accident==null)return LocalCall.failure("Accident introuvable.");if(!canManageTechnicalVehicle(store.vehicle(accident.vehicle==null?0:accident.vehicle)))return LocalCall.failure("Véhicule non autorisé.");String attachmentKind=kind==null||kind.isEmpty()?"DOCUMENT":kind;if(!"DOCUMENT".equals(attachmentKind)&&!"PHOTO_BEFORE".equals(attachmentKind)&&!"PHOTO_AFTER".equals(attachmentKind))return LocalCall.failure("Type de pièce jointe invalide.");java.io.File copied;try{copied=copyTechnicalPart(file);}catch(java.io.IOException e){return LocalCall.failure("Impossible de lire le document.");}TechnicalModels.AccidentAttachment attachment=new TechnicalModels.AccidentAttachment();attachment.id=nextTechnicalId();attachment.accident=id;attachment.file=android.net.Uri.fromFile(copied).toString();attachment.kind=attachmentKind;attachment.uploaded_by=currentUserId();attachment.created_at=LocalRentGoStore.timestamp();store.db().accidentAttachments.add(attachment);recordAudit("accident.attachment_upload","Accident #"+id);store.save();List<TechnicalModels.AccidentAttachment>result=new ArrayList<>();result.add(attachment);return LocalCall.success(result); }

    @Override
public Call<Void> technicalAccidentAttachmentDelete(int id, int attachmentId) {
    if(!managerOnly())return LocalCall.failure("Accès administrateur requis.");TechnicalModels.AccidentAttachment removed=null;for(TechnicalModels.AccidentAttachment attachment:store.db().accidentAttachments)if(attachment.id==attachmentId){removed=attachment;break;}if(removed==null||removed.accident!=id)return LocalCall.failure("Pièce jointe introuvable.");TechnicalModels.Accident accident=null;for(TechnicalModels.Accident candidate:store.db().technicalAccidents)if(candidate.id==id){accident=candidate;break;}if(accident==null||!canManageTechnicalVehicle(store.vehicle(accident.vehicle==null?0:accident.vehicle)))return LocalCall.failure("Véhicule non autorisé.");store.db().accidentAttachments.remove(removed);recordAudit("accident.attachment_delete","Pièce #"+attachmentId);store.save();return LocalCall.success(null);
}

    private java.io.File copyTechnicalPart(MultipartBody.Part part) throws java.io.IOException { if(part==null||part.body()==null)throw new java.io.IOException("Pièce jointe vide.");okio.Buffer buffer=new okio.Buffer();part.body().writeTo(buffer);byte[]bytes=buffer.readByteArray();buffer.close();if(bytes.length==0)throw new java.io.IOException("Pièce jointe vide.");java.io.File directory=new java.io.File(appContext.getFilesDir(),"technical_maintenance");if(!directory.exists()&&!directory.mkdirs())throw new java.io.IOException("Dossier indisponible.");java.io.File output=new java.io.File(directory,"technical_"+java.util.UUID.randomUUID()+".bin");try(java.io.FileOutputStream stream=new java.io.FileOutputStream(output)){stream.write(bytes);}return output; }

    @Override
    public Call<TechnicalModels.Dashboard> technicalDashboard() {
        if(!managerOnly())return LocalCall.failure("Accès administrateur requis.");TechnicalModels.Dashboard result=new TechnicalModels.Dashboard();List<Vehicle>vehicles=new ArrayList<>();User user=currentUser();for(Vehicle vehicle:store.db().vehicles){if(canManageTechnicalVehicle(vehicle))vehicles.add(vehicle);}List<Integer>vehicleIds=new ArrayList<>();for(Vehicle vehicle:vehicles)vehicleIds.add(vehicle.id);result.vehicles_tracked=vehicles.size();String today=LocalRentGoStore.today();BigDecimal fuelTotal=BigDecimal.ZERO;BigDecimal repairTotal=BigDecimal.ZERO;BigDecimal accidentTotal=BigDecimal.ZERO;java.util.Map<Integer,BigDecimal>perVehicleFuel=new java.util.HashMap<>();java.util.Map<Integer,BigDecimal>perVehicleRepairs=new java.util.HashMap<>();java.util.Map<Integer,BigDecimal>perVehicleAccidents=new java.util.HashMap<>();java.util.Map<String,BigDecimal[]>monthly=new java.util.HashMap<>();for(TechnicalModels.FuelRecord record:store.db().technicalFuel){if(record.vehicle==null||!vehicleIds.contains(record.vehicle))continue;BigDecimal amount=safeDecimal(record.amount);fuelTotal=fuelTotal.add(amount);int vid=record.vehicle;perVehicleFuel.put(vid,(perVehicleFuel.get(vid)==null?BigDecimal.ZERO:perVehicleFuel.get(vid)).add(amount));String key=record.recorded_date==null||record.recorded_date.length()<7?today.substring(0,7):record.recorded_date.substring(0,7);monthlyBucket(monthly,key)[0]=monthlyBucket(monthly,key)[0].add(amount);}for(TechnicalModels.Repair repair:store.db().technicalRepairs){if(repair.vehicle==null||!vehicleIds.contains(repair.vehicle))continue;if("DECLARED".equals(repair.status)||"DIAGNOSIS".equals(repair.status)||"IN_REPAIR".equals(repair.status)||"WAITING_PARTS".equals(repair.status))result.repairs_in_progress++;if(repair.is_vehicle_immobilized&&!"CLOSED".equals(repair.status))result.vehicles_immobilized++;BigDecimal amount=safeDecimal(repair.actual_cost);repairTotal=repairTotal.add(amount);int vid=repair.vehicle;perVehicleRepairs.put(vid,(perVehicleRepairs.get(vid)==null?BigDecimal.ZERO:perVehicleRepairs.get(vid)).add(amount));String key=repair.declared_at==null||repair.declared_at.length()<7?today.substring(0,7):repair.declared_at.substring(0,7);monthlyBucket(monthly,key)[1]=monthlyBucket(monthly,key)[1].add(amount);}for(TechnicalModels.Accident accident:store.db().technicalAccidents){if(accident.vehicle==null||!vehicleIds.contains(accident.vehicle))continue;if(!"CLOSED".equals(accident.status))result.accidents_open++;BigDecimal amount=safeDecimal(accident.actual_cost).compareTo(BigDecimal.ZERO)>0?safeDecimal(accident.actual_cost):safeDecimal(accident.estimated_cost);accidentTotal=accidentTotal.add(amount);int vid=accident.vehicle;perVehicleAccidents.put(vid,(perVehicleAccidents.get(vid)==null?BigDecimal.ZERO:perVehicleAccidents.get(vid)).add(amount));String key=accident.occurred_at==null||accident.occurred_at.length()<7?today.substring(0,7):accident.occurred_at.substring(0,7);monthlyBucket(monthly,key)[2]=monthlyBucket(monthly,key)[2].add(amount);}for(TechnicalModels.TechnicalInspection inspection:store.db().technicalInspections){if(inspection.vehicle==null||!vehicleIds.contains(inspection.vehicle))continue;if(inspection.expiration_date==null)continue;if(inspection.expiration_date.compareTo(today)<0)result.inspections_expired++;else if("VALIDE".equals(inspection.status)&&inspection.expiration_date.compareTo(today)>=0){attachInspection(inspection);if(inspection.days_remaining<=30)result.inspections_expiring++;}}for(TechnicalModels.SparePart part:store.db().technicalParts){if(!canManageTechnicalPart(part))continue;if(safeDecimal(part.quantity_available).compareTo(safeDecimal(part.quantity_minimum))<=0)result.parts_low_stock++;}result.fuel_expenses=fuelTotal.doubleValue();result.repair_expenses=repairTotal.doubleValue();result.accident_expenses=accidentTotal.doubleValue();result.technical_expenses_total=fuelTotal.add(repairTotal).add(accidentTotal).doubleValue();List<TechnicalModels.FuelRecord>consumptionFuel=new ArrayList<>();for(TechnicalModels.FuelRecord record:store.db().technicalFuel)if(record.vehicle!=null&&vehicleIds.contains(record.vehicle))consumptionFuel.add(record);result.consumption=TechnicalReporting.consumption(vehicles,consumptionFuel);result.fuel=TechnicalReporting.fuelSummary(vehicles,consumptionFuel);for(java.util.Map.Entry<String,BigDecimal[]>entry:monthly.entrySet()){BigDecimal[]values=entry.getValue();java.util.Map<String,Object>row=new java.util.HashMap<>();row.put("month",entry.getKey());row.put("fuel",values[0].toPlainString());row.put("repairs",values[1].toPlainString());row.put("accidents",values[2].toPlainString());row.put("total",values[0].add(values[1]).add(values[2]).toPlainString());result.monthly.add(row);}java.util.Collections.sort(result.monthly,(a,b)->String.valueOf(a.get("month")).compareTo(String.valueOf(b.get("month"))));for(Integer id:vehicleIds){BigDecimal fuel=getOrZero(perVehicleFuel,id);BigDecimal repairs=getOrZero(perVehicleRepairs,id);BigDecimal accidents=getOrZero(perVehicleAccidents,id);if(fuel.compareTo(BigDecimal.ZERO)==0&&repairs.compareTo(BigDecimal.ZERO)==0&&accidents.compareTo(BigDecimal.ZERO)==0)continue;String name="";for(Vehicle vehicle:vehicles)if(vehicle.id==id){name=vehicle.full_name;break;}java.util.Map<String,Object>row=new java.util.HashMap<>();row.put("vehicle_id",id);row.put("vehicle_name",name);row.put("fuel",fuel.toPlainString());row.put("repairs",repairs.toPlainString());row.put("accidents",accidents.toPlainString());row.put("total",fuel.add(repairs).add(accidents).toPlainString());result.by_vehicle.add(row);}return LocalCall.success(result);
    }

    @Override
public Call<java.util.Map<String, Object>> technicalReports() {
    if(!managerOnly())return LocalCall.failure("Accès administrateur requis.");List<Vehicle>vehicles=new ArrayList<>();for(Vehicle vehicle:store.db().vehicles)if(canManageTechnicalVehicle(vehicle))vehicles.add(vehicle);for(TechnicalModels.SparePart part:store.db().technicalParts)if(canManageTechnicalPart(part))refreshPart(part);for(TechnicalModels.TechnicalInspection inspection:store.db().technicalInspections){Vehicle vehicle=store.vehicle(inspection.vehicle==null?0:inspection.vehicle);if(canManageTechnicalVehicle(vehicle))attachInspection(inspection);}return LocalCall.success(TechnicalReporting.reports(store.db(),vehicles,LocalRentGoStore.today()));
}

    private static BigDecimal[] monthlyBucket(java.util.Map<String, BigDecimal[]> monthly, String key) {
        BigDecimal[] values=monthly.get(key);
        if(values==null){values=new BigDecimal[]{BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO};monthly.put(key,values);}
        return values;
    }

    private static BigDecimal getOrZero(java.util.Map<Integer,BigDecimal> map,Integer key){BigDecimal value=map.get(key);return value==null?BigDecimal.ZERO:value;}

    private static boolean empty(String value) {
        return value == null || value.trim().isEmpty();
    }
}
