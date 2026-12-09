from django.db import models

from accounts.models import User


def vehicle_image_path(instance, filename):
    vehicle_id = instance.vehicle_id or "tmp"
    return f"vehicles/{vehicle_id}/{filename}"


class Vehicle(models.Model):
    """A car owned by the single RentGo agency."""

    class Category(models.TextChoices):
        ECONOMY = "ECONOMY", "Économique"
        COMPACT = "COMPACT", "Compact"
        SUV = "SUV", "SUV"
        LUXURY = "LUXURY", "Luxe"
        VAN = "VAN", "Utilitaire"

    class Transmission(models.TextChoices):
        MANUAL = "MANUAL", "Manuelle"
        AUTOMATIC = "AUTOMATIC", "Automatique"

    class Fuel(models.TextChoices):
        PETROL = "PETROL", "Essence"
        DIESEL = "DIESEL", "Diesel"
        HYBRID = "HYBRID", "Hybride"
        ELECTRIC = "ELECTRIC", "Électrique"

    brand = models.CharField(max_length=80)
    model = models.CharField(max_length=80)
    category = models.CharField(max_length=20, choices=Category.choices, db_index=True)
    daily_price = models.DecimalField(max_digits=10, decimal_places=2)
    transmission = models.CharField(max_length=20, choices=Transmission.choices)
    fuel = models.CharField(max_length=20, choices=Fuel.choices)
    seats = models.PositiveSmallIntegerField(default=5)
    description = models.TextField(blank=True)
    is_active = models.BooleanField(default=True, db_index=True)
    is_archived = models.BooleanField(default=False, db_index=True)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)
    owner = models.ForeignKey(
        User,
        null=True,
        blank=True,
        related_name="vehicles",
        on_delete=models.SET_NULL,
    )

    class Meta:
        ordering = ["brand", "model"]
        indexes = [models.Index(fields=["is_active", "is_archived"])]

    @property
    def full_name(self):
        return f"{self.brand} {self.model}"

    def __str__(self):
        return self.full_name


class VehicleImage(models.Model):
    image = models.ImageField(upload_to=vehicle_image_path)
    vehicle = models.ForeignKey(
        Vehicle,
        related_name="images",
        on_delete=models.CASCADE,
    )
    caption = models.CharField(max_length=120, blank=True)
    is_primary = models.BooleanField(default=False)
    uploaded_at = models.DateTimeField(auto_now_add=True)

    class Meta:
        ordering = ["-is_primary", "uploaded_at"]

    def __str__(self):
        return f"Photo {self.id} - {self.vehicle}"
