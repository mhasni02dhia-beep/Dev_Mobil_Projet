package com.rentgo.app.api;

import com.google.gson.JsonObject;
import com.rentgo.app.models.AgencySettings;
import com.rentgo.app.models.AgencySettingsPayload;
import com.rentgo.app.models.AppNotification;
import com.rentgo.app.models.AuditLog;
import com.rentgo.app.models.AuthResponse;
import com.rentgo.app.models.AvailabilityResult;
import com.rentgo.app.models.Credentials;
import com.rentgo.app.models.GuestAccessRequest;
import com.rentgo.app.models.DashboardStats;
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

import java.util.List;
import java.util.Map;

import okhttp3.MultipartBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.Multipart;
import retrofit2.http.PATCH;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Part;
import retrofit2.http.Path;
import retrofit2.http.QueryMap;

public interface RentGoApi {

    // ---------- Agency ----------
    @GET("agency/settings/")
    Call<AgencySettings> agencySettings();

    @PUT("agency/settings/")
    Call<AgencySettings> updateAgencySettings(@Body AgencySettingsPayload payload);

    // ---------- Authentication ----------
    @POST("accounts/register/")
    Call<AuthResponse> register(@Body RegisterRequest request);

    @POST("accounts/login/")
    Call<AuthResponse> login(@Body Credentials credentials);

    @POST("accounts/password-reset/")
    Call<Void> requestPasswordReset(@Body PasswordResetRequest request);

    @POST("accounts/password-reset-confirm/")
    Call<Void> confirmPasswordReset(@Body PasswordResetConfirmRequest request);

    @POST("accounts/admin-login/")
    Call<AuthResponse> adminLogin(@Body Credentials credentials);

    @POST("accounts/logout/")
    Call<Void> logout();

    @PATCH("accounts/me/")
    Call<User> updateProfile(@Body java.util.Map<String, Object> patch);

    // ---------- Vehicles ----------
    @GET("vehicles/")
    Call<List<Vehicle>> listVehicles(@QueryMap Map<String, String> filters);

    @GET("vehicles/{id}/")
    Call<Vehicle> vehicle(@Path("id") int id);

    @POST("admin/vehicles/")
    Call<Vehicle> createVehicle(@Body VehiclePayload payload);

    @PUT("admin/vehicles/{id}/")
    Call<Vehicle> updateVehicle(@Path("id") int id, @Body VehiclePayload payload);

    @PATCH("admin/vehicles/{id}/")
    Call<Vehicle> patchVehicle(@Path("id") int id, @Body Map<String, Object> patch);

    /** Online Django `DELETE` safely archives; Offline SQLite hard-deletes only history-free vehicles. */
    @DELETE("admin/vehicles/{id}/")
    Call<Void> deleteVehicle(@Path("id") int id);

    @Multipart
    @POST("admin/vehicles/{id}/images/")
    Call<List<VehicleImage>> uploadImages(
            @Path("id") int id,
            @Part List<MultipartBody.Part> images
    );

    @DELETE("admin/vehicles/{id}/images/{imageId}/")
    Call<Void> deleteImage(@Path("id") int id, @Path("imageId") int imageId);

    // ---------- Reservations ----------
    @POST("reservations/")
    Call<Reservation> createReservation(@Body ReservationRequest request);

    @GET("reservations/mine/")
    Call<List<Reservation>> myReservations();

    /** Calendar feed: vehicle, status and overlapping [start, end) filters. */
    @GET("reservations/mine/")
    Call<List<Reservation>> myReservations(@QueryMap Map<String, String> filters);

    @POST("reservations/guest/lookup/")
    Call<Reservation> guestLookup(@Body GuestAccessRequest credentials);

    @POST("reservations/guest/cancel/")
    Call<Reservation> guestCancel(@Body GuestAccessRequest credentials);

    @GET("reservations/availability/")
    Call<AvailabilityResult> vehicleAvailability(@QueryMap Map<String, String> filters);

    @GET("reservations/{id}/")
    Call<Reservation> reservation(@Path("id") int id);

    @POST("reservations/{id}/cancel/")
    Call<Reservation> cancelReservation(@Path("id") int id);

    @GET("admin/reservations/")
    Call<List<Reservation>> adminReservations(@QueryMap Map<String, String> filters);

    @GET("admin/reservations/{id}/")
    Call<Reservation> adminReservation(@Path("id") int id);

    @POST("admin/reservations/{id}/accept/")
    Call<Reservation> acceptReservation(@Path("id") int id);

    @POST("admin/reservations/{id}/reject/")
    Call<Reservation> rejectReservation(@Path("id") int id, @Body Map<String, Object> body);

    @POST("admin/reservations/expire-pending/")
    Call<JsonObject> expirePending();

    @GET("admin/clients/")
    Call<List<User>> adminClients();

    @GET("admin/logs/")
    Call<List<AuditLog>> adminLogs(@QueryMap Map<String, String> filters);

    @GET("admin/accounts/")
    Call<List<User>> adminAccounts(@QueryMap Map<String, String> filters);

    @POST("admin/accounts/{id}/suspend/")
    Call<User> suspendAccount(@Path("id") int id, @Body Map<String, Object> body);

    @POST("admin/accounts/{id}/reactivate/")
    Call<User> reactivateAccount(@Path("id") int id);

    @GET("admin/dashboard/")
    Call<DashboardStats> dashboard();

    // ---------- Rentals ----------
    @GET("admin/rentals/")
    Call<List<Rental>> adminRentals(@QueryMap Map<String, String> filters);

    @POST("admin/reservations/{id}/start-rental/")
    Call<Rental> startRental(@Path("id") int id, @Body Map<String, Object> body);

    @POST("admin/rentals/{id}/return/")
    Call<Rental> returnRental(@Path("id") int id, @Body Map<String, Object> body);

    // ---------- Internal agency transactions (no online payment) ----------
    @GET("admin/transactions/")
    Call<List<InternalTransaction>> adminTransactions(@QueryMap Map<String, String> filters);

    @POST("admin/transactions/")
    Call<InternalTransaction> createTransaction(@Body Map<String, Object> body);

    @PATCH("admin/transactions/{id}/")
    Call<InternalTransaction> updateTransaction(@Path("id") int id, @Body Map<String, Object> patch);

    /** Offline SQLite only; Django online intentionally keeps append/audit transactions. */
    @DELETE("admin/transactions/{id}/")
    Call<Void> deleteTransaction(@Path("id") int id);

    @GET("rentals/mine/")
    Call<List<Rental>> myRentals();

    // ---------- Notifications ----------
    @GET("notifications/")
    Call<List<AppNotification>> notifications();
}
