from datetime import timedelta

from django.core.exceptions import ValidationError
from django.db import models
from django.utils import timezone

from accounts.models import User
from vehicles.models import Vehicle


class Reservation(models.Model):
    """A booking request. PENDING is NOT a confirmed booking."""

    class Status(models.TextChoices):
        PENDING = "PENDING", "En attente"
        CONFIRMED = "CONFIRMED", "Confirmée"
        REJECTED = "REJECTED", "Refusée"
        CANCELLED = "CANCELLED", "Annulée"
        IN_PROGRESS = "IN_PROGRESS", "En cours"
        COMPLETED = "COMPLETED", "Terminée"

    # Occupying statuses used by the availability service.
    BLOCKING_STATUSES = (Status.CONFIRMED, Status.IN_PROGRESS)

    user = models.ForeignKey(
        User,
        related_name="reservations",
        on_delete=models.SET_NULL,
        null=True,
        blank=True,
    )
    guest_name = models.CharField(max_length=120, blank=True)
    guest_phone = models.CharField(max_length=30, blank=True)
    guest_email = models.EmailField(blank=True)

    vehicle = models.ForeignKey(
        Vehicle,
        related_name="reservations",
        on_delete=models.PROTECT,
    )
    start_date = models.DateField(db_index=True)
    end_date = models.DateField(db_index=True)

    # Indicative hours, supplied optionally by the customer. Availability remains
    # day-based with the half-open convention [start_date, end_date).
    pickup_time = models.TimeField(null=True, blank=True)
    return_time = models.TimeField(null=True, blank=True)

    # Public, human-friendly reference. Guest access additionally requires a
    # secret token whose SHA-256 hash is stored here (never the plaintext).
    reference = models.CharField(max_length=16, unique=True, null=True, blank=True)
    guest_token_hash = models.CharField(max_length=64, blank=True, default="")

    # Optional pickup location supplied by the customer (Tunisian administrative areas).
    pickup_governorate = models.CharField(max_length=80, blank=True)
    pickup_city = models.CharField(max_length=80, blank=True)

    # Price is frozen when the request is created, never recomputed later.
    daily_rate_snapshot = models.DecimalField(max_digits=10, decimal_places=2)
    total_price = models.DecimalField(max_digits=12, decimal_places=2)

    status = models.CharField(
        max_length=20,
        choices=Status.choices,
        default=Status.PENDING,
        db_index=True,
    )
    admin_note = models.TextField(blank=True)
    customer_note = models.TextField(blank=True)
    expires_at = models.DateTimeField(null=True, blank=True, db_index=True)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        ordering = ["-created_at"]
        indexes = [
            models.Index(fields=["vehicle", "start_date", "end_date"]),
            models.Index(fields=["status", "expires_at"]),
        ]

    def clean(self):
        if self.end_date and self.start_date and self.end_date <= self.start_date:
            raise ValidationError(
                {"end_date": "La date de retour doit être strictement après la date de départ."}
            )

    @property
    def duration_days(self):
        if not self.start_date or not self.end_date:
            return 0
        return (self.end_date - self.start_date).days

    @property
    def customer_name(self):
        if self.user_id:
            return self.user.display_name
        return self.guest_name

    @property
    def customer_phone(self):
        return self.user.phone if self.user_id else self.guest_phone

    @property
    def customer_email(self):
        return self.user.email if self.user_id else self.guest_email

    @property
    def is_blocking(self):
        return self.status in self.BLOCKING_STATUSES

    def __str__(self):
        return f"#{self.pk} {self.vehicle} - {self.get_status_display()}"


def pending_expiry_date():
    from django.conf import settings

    return timezone.now() + timedelta(hours=settings.PENDING_EXPIRY_HOURS)
