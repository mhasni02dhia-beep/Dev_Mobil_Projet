package com.rentgo.app.local;

import com.rentgo.app.models.AgencySettings;
import com.rentgo.app.models.AppNotification;
import com.rentgo.app.models.AuditLog;
import com.rentgo.app.models.InternalTransaction;
import com.rentgo.app.models.Rental;
import com.rentgo.app.models.Reservation;
import com.rentgo.app.models.Vehicle;

import java.util.ArrayList;
import java.util.List;

/** Whole offline database persisted as one SQLite snapshot. */
public class LocalDatabase {
    public int nextVehicleId = 1;
    public int nextReservationId = 1;
    public int nextRentalId = 1;
    public int nextNotificationId = 1;
    public int nextUserId = 3;
    public int nextTransactionId = 1;
    public int nextAuditLogId = 1;
    public int nextImageId = 1;
    public List<Vehicle> vehicles = new ArrayList<>();
    public List<Reservation> reservations = new ArrayList<>();
    public List<Rental> rentals = new ArrayList<>();
    public List<AppNotification> notifications = new ArrayList<>();
    public List<LocalUser> users = new ArrayList<>();
    public List<InternalTransaction> transactions = new ArrayList<>();
    public List<AuditLog> auditLogs = new ArrayList<>();
    public List<LocalPasswordResetToken> passwordResetTokens = new ArrayList<>();
    public AgencySettings agency = new AgencySettings();
}
