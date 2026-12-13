"""Fleet technical operations and maintenance; additive to existing RentGo data."""
from decimal import Decimal

from django.core.validators import MinValueValidator
from django.db import models
from django.utils import timezone

from accounts.models import User
from reservations.models import Reservation
from vehicles.models import Vehicle


ZERO = Decimal("0.00")


class TechnicalBase(models.Model):
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        abstract = True


class FuelRecord(TechnicalBase):
    class Unit(models.TextChoices):
        LITERS = "LITERS", "Litres"
        KWH = "KWH", "kWh"

    vehicle = models.ForeignKey(Vehicle, related_name="fuel_records", on_delete=models.PROTECT)
    recorded_date = models.DateField(default=timezone.localdate, db_index=True)
    odometer_km = models.PositiveIntegerField(default=0)
    liters = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    kwh = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    unit = models.CharField(max_length=10, choices=Unit.choices, default=Unit.LITERS, db_index=True)
    unit_price = models.DecimalField(max_digits=12, decimal_places=4, default=ZERO, validators=[MinValueValidator(ZERO)])
    amount = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    station = models.CharField(max_length=180, blank=True)
    is_full = models.BooleanField(default=True)
    note = models.TextField(blank=True)
    created_by = models.ForeignKey(User, null=True, blank=True, on_delete=models.SET_NULL, related_name="fuel_records_created")

    class Meta:
        ordering = ["-recorded_date", "-id"]

    @property
    def volume(self):
        return self.kwh if self.unit == self.Unit.KWH else self.liters

    @property
    def month_key(self):
        return self.recorded_date.strftime("%Y-%m")

    def __str__(self):
        return f"Carburant #{self.pk} - {self.vehicle} - {self.recorded_date}"


class TechnicalInspection(TechnicalBase):
    class Status(models.TextChoices):
        VALIDE = "VALIDE", "Valide"
        EXPIRE = "EXPIRE", "Expirée"
        REFUSE = "REFUSE", "Refusée"
        A_REVOIR = "A_REVOIR", "À revoir"

    vehicle = models.ForeignKey(Vehicle, related_name="technical_inspections", on_delete=models.PROTECT)
    visit_date = models.DateField(default=timezone.localdate, db_index=True)
    expiration_date = models.DateField(db_index=True)
    control_center = models.CharField(max_length=180, blank=True)
    result = models.CharField(max_length=40, blank=True, help_text="Résultat de la visite")
    status = models.CharField(max_length=20, choices=Status.choices, default=Status.A_REVOIR, db_index=True)
    cost = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    odometer_km = models.PositiveIntegerField(default=0)
    comment = models.TextField(blank=True)
    alert_days = models.JSONField(default=list, blank=True, help_text="Par défaut 30, 15, 7 jours.")
    created_by = models.ForeignKey(User, null=True, blank=True, on_delete=models.SET_NULL, related_name="technical_inspections_created")

    class Meta:
        ordering = ["expiration_date", "-id"]

    @property
    def days_remaining(self):
        return (self.expiration_date - timezone.localdate()).days

    @property
    def is_valid(self):
        return self.status == self.Status.VALIDE and self.expiration_date >= timezone.localdate()

    @property
    def effective_status(self):
        if self.status == self.Status.VALIDE and self.expiration_date < timezone.localdate():
            return self.Status.EXPIRE
        return self.status

    def clean(self):
        super().clean()
        if self.expiration_date < self.visit_date:
            from django.core.exceptions import ValidationError
            raise ValidationError({"expiration_date": "La date d'expiration doit suivre la date de visite."})

    def __str__(self):
        return f"Visite technique #{self.pk} - {self.vehicle}"


class InspectionAttachment(TechnicalBase):
    class Kind(models.TextChoices):
        DOCUMENT = "DOCUMENT", "Document justificatif"
        PHOTO = "PHOTO", "Photo"

    inspection = models.ForeignKey(TechnicalInspection, related_name="attachments", on_delete=models.CASCADE)
    file = models.FileField(upload_to="technical_maintenance/inspections/")
    kind = models.CharField(max_length=20, choices=Kind.choices, default=Kind.DOCUMENT)
    caption = models.CharField(max_length=180, blank=True)
    uploaded_by = models.ForeignKey(User, null=True, blank=True, on_delete=models.SET_NULL, related_name="inspection_attachments_created")

    class Meta:
        ordering = ["-created_at", "-id"]


class SparePart(TechnicalBase):
    name = models.CharField(max_length=180, db_index=True)
    reference = models.CharField(max_length=120, db_index=True, blank=True)
    category = models.CharField(max_length=120, blank=True, db_index=True)
    description = models.TextField(blank=True)
    quantity_available = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    quantity_minimum = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    unit_price = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)], help_text="Prix unitaire d'achat") 
    purchase_price = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    supplier = models.CharField(max_length=180, blank=True)
    purchase_date = models.DateField(null=True, blank=True)
    storage_location = models.CharField(max_length=180, blank=True)
    owner = models.ForeignKey(User, null=True, blank=True, on_delete=models.SET_NULL, related_name="technical_parts")
    created_by = models.ForeignKey(User, null=True, blank=True, on_delete=models.SET_NULL, related_name="technical_parts_created")

    class Meta:
        ordering = ["name", "reference"]
        constraints = [
            models.UniqueConstraint(
                fields=["owner", "reference"],
                condition=~models.Q(reference=""),
                name="unique_part_reference_per_owner",
            )
        ]

    @property
    def is_low_stock(self):
        return self.quantity_available <= self.quantity_minimum

    @property
    def total_stock_value(self):
        price = self.purchase_price or self.unit_price
        return (self.quantity_available * price).quantize(Decimal("0.01"))

    @property
    def purchase_unit_price(self):
        return self.purchase_price or self.unit_price

    def __str__(self):
        return self.name + (f" ({self.reference})" if self.reference else "")


class StockMovement(TechnicalBase):
    class MovementType(models.TextChoices):
        IN = "IN", "Entrée"
        OUT = "OUT", "Sortie"

    part = models.ForeignKey(SparePart, related_name="stock_movements", on_delete=models.PROTECT)
    movement_type = models.CharField(max_length=10, choices=MovementType.choices, db_index=True)
    quantity = models.DecimalField(max_digits=12, decimal_places=2, validators=[MinValueValidator(Decimal("0.01"))])
    unit_cost = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    reference = models.CharField(max_length=180, blank=True)
    note = models.TextField(blank=True)
    vehicle = models.ForeignKey(Vehicle, null=True, blank=True, on_delete=models.SET_NULL, related_name="technical_stock_movements")
    reservation = models.ForeignKey(Reservation, null=True, blank=True, on_delete=models.SET_NULL, related_name="technical_stock_movements")
    repair = models.ForeignKey("Repair", null=True, blank=True, on_delete=models.SET_NULL, related_name="stock_movements")
    created_by = models.ForeignKey(User, null=True, blank=True, on_delete=models.SET_NULL, related_name="technical_stock_movements")

    class Meta:
        ordering = ["-created_at", "-id"]


class Repair(TechnicalBase):
    class Severity(models.TextChoices):
        LOW = "LOW", "Faible"
        MEDIUM = "MEDIUM", "Moyenne"
        HIGH = "HIGH", "Élevée"
        CRITICAL = "CRITICAL", "Critique"

    class Status(models.TextChoices):
        DECLARED = "DECLARED", "Déclarée"
        DIAGNOSIS = "DIAGNOSIS", "Diagnostic"
        IN_REPAIR = "IN_REPAIR", "En réparation"
        WAITING_PARTS = "WAITING_PARTS", "En attente pièces"
        REPAIRED = "REPAIRED", "Réparée"
        CLOSED = "CLOSED", "Clôturée"

    vehicle = models.ForeignKey(Vehicle, related_name="technical_repairs", on_delete=models.PROTECT)
    declared_at = models.DateTimeField(default=timezone.now, db_index=True)
    odometer_km = models.PositiveIntegerField(default=0)
    repair_type = models.CharField(max_length=120, blank=True, db_index=True)
    description = models.TextField()
    severity = models.CharField(max_length=20, choices=Severity.choices, default=Severity.MEDIUM, db_index=True)
    status = models.CharField(max_length=30, choices=Status.choices, default=Status.DECLARED, db_index=True)
    photos = models.TextField(blank=True, help_text="Legacy photo notes; use attachments.")
    garage = models.CharField(max_length=180, blank=True)
    mechanic = models.CharField(max_length=180, blank=True)
    estimated_cost = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    actual_cost = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    parts_cost = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    repair_started_at = models.DateField(null=True, blank=True)
    repair_finished_at = models.DateField(null=True, blank=True)
    comment = models.TextField(blank=True)
    is_vehicle_immobilized = models.BooleanField(default=False, db_index=True)
    accident = models.ForeignKey("Accident", null=True, blank=True, related_name="repairs", on_delete=models.SET_NULL)
    created_by = models.ForeignKey(User, null=True, blank=True, on_delete=models.SET_NULL, related_name="technical_repairs_created")

    class Meta:
        ordering = ["-declared_at", "-id"]

    def __str__(self):
        return f"Panne / réparation #{self.pk} - {self.vehicle}"


class RepairPart(TechnicalBase):
    repair = models.ForeignKey(Repair, related_name="parts_used", on_delete=models.PROTECT)
    part = models.ForeignKey(SparePart, related_name="repair_usages", on_delete=models.PROTECT)
    quantity = models.DecimalField(max_digits=12, decimal_places=2, validators=[MinValueValidator(Decimal("0.01"))])
    unit_cost = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    total_cost = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    note = models.CharField(max_length=500, blank=True)
    recorded_by = models.ForeignKey(User, null=True, blank=True, on_delete=models.SET_NULL, related_name="repair_parts_recorded")

    class Meta:
        ordering = ["-created_at", "-id"]
        constraints = [
            models.UniqueConstraint(fields=["repair", "part"], name="unique_part_per_repair"),
        ]


class RepairAttachment(TechnicalBase):
    repair = models.ForeignKey(Repair, related_name="attachments", on_delete=models.CASCADE)
    file = models.FileField(upload_to="technical_maintenance/repairs/")
    caption = models.CharField(max_length=180, blank=True)
    uploaded_by = models.ForeignKey(User, null=True, blank=True, on_delete=models.SET_NULL, related_name="repair_attachments_created")

    class Meta:
        ordering = ["-created_at", "-id"]


class Accident(TechnicalBase):
    class Severity(models.TextChoices):
        MINOR = "MINOR", "Mineur"
        MODERATE = "MODERATE", "Modéré"
        MAJOR = "MAJOR", "Majeur"
        CRITICAL = "CRITICAL", "Critique"

    class Status(models.TextChoices):
        DECLARED = "DECLARED", "Déclaré"
        INSURANCE_PENDING = "INSURANCE_PENDING", "Assurance en attente"
        UNDER_REVIEW = "UNDER_REVIEW", "En examen"
        IN_REPAIR = "IN_REPAIR", "En réparation"
        REPAIRED = "REPAIRED", "Réparé"
        CLOSED = "CLOSED", "Clôturé"

    vehicle = models.ForeignKey(Vehicle, related_name="technical_accidents", on_delete=models.PROTECT)
    occurred_at = models.DateTimeField(default=timezone.now, db_index=True)
    location = models.CharField(max_length=255, blank=True)
    odometer_km = models.PositiveIntegerField(default=0)
    circumstances = models.TextField(blank=True)
    driver = models.CharField(max_length=180, blank=True, help_text="Conducteur ou utilisateur concerné")
    third_parties = models.TextField(blank=True, help_text="Tiers impliqués")
    third_party_contact = models.CharField(max_length=255, blank=True, help_text="Coordonnées facultatives")
    material_damage = models.TextField(blank=True)
    damage_level = models.CharField(max_length=20, choices=Severity.choices, default=Severity.MINOR, db_index=True)
    estimated_cost = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    actual_cost = models.DecimalField(max_digits=12, decimal_places=2, default=ZERO, validators=[MinValueValidator(ZERO)])
    insurance = models.CharField(max_length=180, blank=True)
    claim_number = models.CharField(max_length=120, blank=True)
    garage = models.CharField(max_length=180, blank=True)
    status = models.CharField(max_length=30, choices=Status.choices, default=Status.DECLARED, db_index=True)
    comment = models.CharField(max_length=500, blank=True)
    created_by = models.ForeignKey(User, null=True, blank=True, on_delete=models.SET_NULL, related_name="technical_accidents_created")

    class Meta:
        ordering = ["-occurred_at", "-id"]

    def __str__(self):
        return f"Accident #{self.pk} - {self.vehicle}"


class AccidentAttachment(TechnicalBase):
    class Kind(models.TextChoices):
        PHOTO_BEFORE = "PHOTO_BEFORE", "Photo avant"
        PHOTO_AFTER = "PHOTO_AFTER", "Photo après"
        DOCUMENT = "DOCUMENT", "Document justificatif"

    accident = models.ForeignKey(Accident, related_name="attachments", on_delete=models.CASCADE)
    file = models.FileField(upload_to="technical_maintenance/accidents/")
    kind = models.CharField(max_length=30, choices=Kind.choices, default=Kind.DOCUMENT)
    caption = models.CharField(max_length=180, blank=True)
    uploaded_by = models.ForeignKey(User, null=True, blank=True, on_delete=models.SET_NULL, related_name="accident_attachments_created")

    class Meta:
        ordering = ["-created_at", "-id"]
