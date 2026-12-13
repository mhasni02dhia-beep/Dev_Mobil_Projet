"""Serializers for technical maintenance; no client-controlled ownership/role."""
from decimal import Decimal

from rest_framework import serializers

from vehicles.models import Vehicle

from .models import (
    Accident,
    AccidentAttachment,
    FuelRecord,
    InspectionAttachment,
    Repair,
    RepairAttachment,
    RepairPart,
    SparePart,
    StockMovement,
    TechnicalInspection,
)


class VehicleNameMixin(serializers.Serializer):
    vehicle_name = serializers.CharField(source="vehicle.full_name", read_only=True, default="")


class FuelRecordSerializer(VehicleNameMixin, serializers.ModelSerializer):
    recorded_date = serializers.DateField(format="%Y-%m-%d")
    volume = serializers.DecimalField(required=False, max_digits=12, decimal_places=2, write_only=True, min_value=Decimal("0"))
    amount = serializers.DecimalField(required=False, max_digits=12, decimal_places=2, min_value=Decimal("0"))
    unit = serializers.ChoiceField(choices=FuelRecord.Unit.choices, required=False)
    created_by_name = serializers.CharField(source="created_by.username", read_only=True, default="")

    class Meta:
        model = FuelRecord
        fields = [
            "id", "vehicle", "vehicle_name", "recorded_date", "odometer_km",
            "liters", "kwh", "volume", "unit", "unit_price", "amount",
            "station", "is_full", "note", "created_by", "created_by_name",
            "created_at", "updated_at",
        ]
        read_only_fields = ["id", "created_by", "created_at", "updated_at", "vehicle_name", "created_by_name"]

    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        self.fields["liters"].required = False
        self.fields["kwh"].required = False

    def validate_vehicle(self, value):
        request = self.context.get("request")
        if request and request.user.role == "AGENCE" and value.owner_id != request.user.pk:
            raise serializers.ValidationError("Véhicule non autorisé.")
        return value

    def validate(self, attrs):
        attrs = super().validate(attrs)
        instance = self.instance
        vehicle = attrs.get("vehicle") or getattr(instance, "vehicle", None)
        unit = attrs.get("unit") or getattr(instance, "unit", None)
        if not unit:
            unit = FuelRecord.Unit.KWH if vehicle and vehicle.fuel == Vehicle.Fuel.ELECTRIC else FuelRecord.Unit.LITERS
            attrs["unit"] = unit

        if "volume" in attrs:
            volume = attrs.pop("volume")
            if unit == FuelRecord.Unit.KWH:
                attrs["kwh"] = volume
                attrs["liters"] = Decimal("0")
            else:
                attrs["liters"] = volume
                attrs["kwh"] = Decimal("0")

        if instance is None:
            attrs.setdefault("liters", Decimal("0"))
            attrs.setdefault("kwh", Decimal("0"))

        if "amount" not in attrs:
            recalculate = instance is None or any(
                key in attrs for key in ("volume", "liters", "kwh", "unit", "unit_price")
            )
            # ``volume`` has been normalized above; check the original payload too.
            recalculate = recalculate or bool(instance and getattr(instance, "unit", None) != unit)
            if recalculate:
                if unit == FuelRecord.Unit.KWH:
                    volume = attrs.get("kwh", getattr(instance, "kwh", Decimal("0")) or Decimal("0"))
                else:
                    volume = attrs.get("liters", getattr(instance, "liters", Decimal("0")) or Decimal("0"))
                price = attrs.get("unit_price", getattr(instance, "unit_price", Decimal("0")) or Decimal("0"))
                attrs["amount"] = (volume * price).quantize(Decimal("0.01"))
        return attrs


class InspectionAttachmentSerializer(serializers.ModelSerializer):
    class Meta:
        model = InspectionAttachment
        fields = ["id", "inspection", "file", "kind", "caption", "uploaded_by", "created_at"]
        read_only_fields = ["id", "uploaded_by", "created_at"]


class TechnicalInspectionSerializer(VehicleNameMixin, serializers.ModelSerializer):
    visit_date = serializers.DateField(format="%Y-%m-%d")
    expiration_date = serializers.DateField(format="%Y-%m-%d")
    attachments = InspectionAttachmentSerializer(many=True, read_only=True)
    status_display = serializers.CharField(source="get_status_display", read_only=True)
    effective_status = serializers.CharField(read_only=True)
    is_valid = serializers.BooleanField(read_only=True)
    days_remaining = serializers.IntegerField(read_only=True)
    created_by_name = serializers.CharField(source="created_by.username", read_only=True, default="")

    class Meta:
        model = TechnicalInspection
        fields = [
            "id", "vehicle", "vehicle_name", "visit_date", "expiration_date",
            "control_center", "result", "status", "status_display", "effective_status",
            "is_valid", "days_remaining", "cost", "odometer_km", "comment",
            "alert_days", "attachments", "created_by", "created_by_name",
            "created_at", "updated_at",
        ]
        read_only_fields = ["id", "created_by", "created_at", "updated_at", "vehicle_name", "created_by_name"]

    def validate_vehicle(self, value):
        request = self.context.get("request")
        if request and request.user.role == "AGENCE" and value.owner_id != request.user.pk:
            raise serializers.ValidationError("Véhicule non autorisé.")
        return value

    def validate_alert_days(self, value):
        if value in (None, ""):
            return [30, 15, 7]
        if not isinstance(value, list):
            raise serializers.ValidationError("Liste de jours requise.")
        result = []
        for item in value:
            try:
                day = int(item)
            except (TypeError, ValueError) as exc:
                raise serializers.ValidationError("Jours d'alerte invalides.") from exc
            if day < 0 or day > 3650:
                raise serializers.ValidationError("Jours d'alerte hors limite.")
            result.append(day)
        return sorted(set(result), reverse=True)

    def validate(self, attrs):
        attrs = super().validate(attrs)
        visit_date = attrs.get("visit_date") or getattr(self.instance, "visit_date", None)
        expiration = attrs.get("expiration_date") or getattr(self.instance, "expiration_date", None)
        if visit_date and expiration and expiration < visit_date:
            raise serializers.ValidationError({"expiration_date": "La date d'expiration doit suivre la date de visite."})
        status = attrs.get("status") or getattr(self.instance, "status", None)
        if status == TechnicalInspection.Status.VALIDE:
            result = attrs.get("result", getattr(self.instance, "result", ""))
            if result and any(token in result.upper() for token in ("REFUSE", "REFUSÉ", "REFUSÉE", "REFUSEE")):
                raise serializers.ValidationError({"status": "Une visite refusée ne peut pas être considérée comme valide."})
        return attrs


class SparePartSerializer(serializers.ModelSerializer):
    purchase_date = serializers.DateField(format="%Y-%m-%d", required=False, allow_null=True)
    is_low_stock = serializers.BooleanField(read_only=True)
    total_stock_value = serializers.DecimalField(max_digits=20, decimal_places=2, read_only=True)
    purchase_unit_price = serializers.DecimalField(max_digits=12, decimal_places=2, read_only=True)
    owner_name = serializers.CharField(source="owner.username", read_only=True, default="")
    created_by_name = serializers.CharField(source="created_by.username", read_only=True, default="")

    class Meta:
        model = SparePart
        fields = [
            "id", "name", "reference", "category", "description",
            "quantity_available", "quantity_minimum", "unit_price", "purchase_price",
            "purchase_unit_price", "supplier", "purchase_date", "storage_location",
            "owner", "owner_name", "created_by", "created_by_name",
            "is_low_stock", "total_stock_value", "created_at", "updated_at",
        ]
        read_only_fields = ["id", "owner", "created_by", "created_at", "updated_at"]

    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        self.fields["unit_price"].required = False
        self.fields["purchase_price"].required = False

    def validate_reference(self, value):
        return (value or "").strip()

    def validate(self, attrs):
        attrs = super().validate(attrs)
        if not attrs.get("purchase_price") and attrs.get("unit_price"):
            attrs["purchase_price"] = attrs["unit_price"]
        elif not attrs.get("unit_price") and attrs.get("purchase_price"):
            attrs["unit_price"] = attrs["purchase_price"]
        return attrs


class StockMovementSerializer(serializers.ModelSerializer):
    part_name = serializers.CharField(source="part.name", read_only=True)
    part_reference = serializers.CharField(source="part.reference", read_only=True, default="")
    vehicle_name = serializers.CharField(source="vehicle.full_name", read_only=True, default="")
    created_by_name = serializers.CharField(source="created_by.username", read_only=True, default="")
    movement_type_display = serializers.CharField(source="get_movement_type_display", read_only=True)

    class Meta:
        model = StockMovement
        fields = [
            "id", "part", "part_name", "part_reference", "movement_type", "movement_type_display",
            "quantity", "unit_cost", "reference", "note", "vehicle", "vehicle_name",
            "reservation", "repair", "created_by", "created_by_name", "created_at", "updated_at",
        ]
        read_only_fields = fields


class RepairPartSerializer(serializers.ModelSerializer):
    part_name = serializers.CharField(source="part.name", read_only=True)
    part_reference = serializers.CharField(source="part.reference", read_only=True, default="")
    vehicle = serializers.IntegerField(source="repair.vehicle_id", read_only=True)
    reservation = serializers.IntegerField(required=False, read_only=True)

    class Meta:
        model = RepairPart
        fields = [
            "id", "repair", "part", "part_name", "part_reference", "vehicle",
            "reservation", "quantity", "unit_cost", "total_cost", "note",
            "recorded_by", "created_at", "updated_at",
        ]
        read_only_fields = fields


class RepairAttachmentSerializer(serializers.ModelSerializer):
    class Meta:
        model = RepairAttachment
        fields = ["id", "repair", "file", "caption", "uploaded_by", "created_at"]
        read_only_fields = ["id", "uploaded_by", "created_at"]


class RepairSerializer(VehicleNameMixin, serializers.ModelSerializer):
    repair_started_at = serializers.DateField(format="%Y-%m-%d", required=False, allow_null=True)
    repair_finished_at = serializers.DateField(format="%Y-%m-%d", required=False, allow_null=True)
    parts_used = RepairPartSerializer(many=True, read_only=True)
    attachments = RepairAttachmentSerializer(many=True, read_only=True)
    status_display = serializers.CharField(source="get_status_display", read_only=True)
    severity_display = serializers.CharField(source="get_severity_display", read_only=True)
    created_by_name = serializers.CharField(source="created_by.username", read_only=True, default="")
    total_cost = serializers.DecimalField(source="actual_cost", max_digits=12, decimal_places=2, read_only=True)

    class Meta:
        model = Repair
        fields = [
            "id", "vehicle", "vehicle_name", "declared_at", "odometer_km",
            "repair_type", "description", "severity", "severity_display", "status",
            "status_display", "photos", "garage", "mechanic", "estimated_cost",
            "actual_cost", "parts_cost", "total_cost", "repair_started_at",
            "repair_finished_at", "comment", "is_vehicle_immobilized", "accident",
            "parts_used", "attachments", "created_by", "created_by_name",
            "created_at", "updated_at",
        ]
        read_only_fields = ["id", "parts_cost", "created_by", "created_at", "updated_at", "vehicle_name", "created_by_name"]

    def validate_vehicle(self, value):
        request = self.context.get("request")
        if request and request.user.role == "AGENCE" and value.owner_id != request.user.pk:
            raise serializers.ValidationError("Véhicule non autorisé.")
        return value

    def validate(self, attrs):
        attrs = super().validate(attrs)
        started = attrs.get("repair_started_at") or getattr(self.instance, "repair_started_at", None)
        finished = attrs.get("repair_finished_at") or getattr(self.instance, "repair_finished_at", None)
        if started and finished and finished < started:
            raise serializers.ValidationError({"repair_finished_at": "La fin doit suivre le début."})
        return attrs


class AccidentAttachmentSerializer(serializers.ModelSerializer):
    class Meta:
        model = AccidentAttachment
        fields = ["id", "accident", "file", "kind", "caption", "uploaded_by", "created_at"]
        read_only_fields = ["id", "uploaded_by", "created_at"]


class AccidentSerializer(VehicleNameMixin, serializers.ModelSerializer):
    attachments = AccidentAttachmentSerializer(many=True, read_only=True)
    status_display = serializers.CharField(source="get_status_display", read_only=True)
    damage_level_display = serializers.CharField(source="get_damage_level_display", read_only=True)
    created_by_name = serializers.CharField(source="created_by.username", read_only=True, default="")

    class Meta:
        model = Accident
        fields = [
            "id", "vehicle", "vehicle_name", "occurred_at", "location", "odometer_km",
            "circumstances", "driver", "third_parties", "third_party_contact",
            "material_damage", "damage_level", "damage_level_display", "estimated_cost",
            "actual_cost", "insurance", "claim_number", "garage", "status",
            "status_display", "comment", "attachments", "created_by", "created_by_name",
            "created_at", "updated_at",
        ]
        read_only_fields = ["id", "created_by", "created_at", "updated_at", "vehicle_name", "created_by_name"]

    def validate_vehicle(self, value):
        request = self.context.get("request")
        if request and request.user.role == "AGENCE" and value.owner_id != request.user.pk:
            raise serializers.ValidationError("Véhicule non autorisé.")
        return value
