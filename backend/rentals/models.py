from decimal import Decimal

from django.core.validators import MinValueValidator
from django.db import models
from django.utils import timezone

from accounts.models import User
from reservations.models import Reservation
from vehicles.models import Vehicle


class Rental(models.Model):
    """Materialised rental created when the agency starts a confirmed booking."""

    class Status(models.TextChoices):
        ACTIVE = "ACTIVE", "En cours"
        COMPLETED = "COMPLETED", "Terminée"

    reservation = models.OneToOneField(
        Reservation,
        related_name="rental",
        on_delete=models.PROTECT,
    )
    vehicle = models.ForeignKey(
        Vehicle,
        related_name="rentals",
        on_delete=models.PROTECT,
    )
    pickup_date = models.DateField(default=timezone.localdate)
    return_date = models.DateField(null=True, blank=True)
    status = models.CharField(
        max_length=20,
        choices=Status.choices,
        default=Status.ACTIVE,
        db_index=True,
    )
    notes = models.TextField(blank=True)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        ordering = ["-created_at"]
        indexes = [models.Index(fields=["vehicle", "status"])]

    def __str__(self):
        return f"Location #{self.pk} - {self.vehicle} ({self.get_status_display()})"


class InternalTransaction(models.Model):
    """Agency-side cash/TPE tracking only; no online payment."""

    class Method(models.TextChoices):
        CASH = "CASH", "Espèces"
        TPE = "TPE", "TPE"
        PAY_AT_PICKUP = "PAY_AT_PICKUP", "À régler au départ"

    class Status(models.TextChoices):
        PAID = "PAID", "Encaissée"
        PENDING = "PENDING", "En attente"
        PARTIAL = "PARTIAL", "Partielle"
        CANCELLED = "CANCELLED", "Annulée"

    reservation = models.ForeignKey(
        Reservation,
        related_name="internal_transactions",
        on_delete=models.PROTECT,
    )
    amount = models.DecimalField(
        max_digits=12,
        decimal_places=2,
        validators=[MinValueValidator(Decimal("0.00"))],
    )
    method = models.CharField(
        max_length=20, choices=Method.choices, default=Method.PAY_AT_PICKUP
    )
    status = models.CharField(
        max_length=20, choices=Status.choices, default=Status.PENDING, db_index=True
    )
    note = models.CharField(max_length=500, blank=True)
    recorded_by = models.ForeignKey(
        User,
        null=True,
        blank=True,
        on_delete=models.SET_NULL,
        related_name="internal_transactions",
    )
    created_at = models.DateTimeField(auto_now_add=True, db_index=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        ordering = ["-created_at", "-id"]

    def __str__(self):
        return f"Transaction #{self.pk} - {self.amount} {self.method} {self.status}"
