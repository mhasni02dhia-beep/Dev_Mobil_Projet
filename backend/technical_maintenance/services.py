"""Transactional technical-maintenance calculations and alerts."""
from collections import defaultdict
from datetime import timedelta
from decimal import Decimal, ROUND_HALF_UP

from django.core.exceptions import ValidationError
from django.db import transaction
from django.db.models import F, Q, Sum
from django.utils import timezone

from notifications.models import Notification
from reservations.models import Reservation
from vehicles.models import Vehicle

from .models import (
    Accident,
    FuelRecord,
    Repair,
    RepairPart,
    SparePart,
    StockMovement,
    TechnicalInspection,
)

TWO_PLACES = Decimal("0.01")
ZERO = Decimal("0")


def money(value):
    return Decimal(str(value or 0)).quantize(TWO_PLACES, rounding=ROUND_HALF_UP)


def positive_decimal(value, field="quantity"):
    try:
        result = Decimal(str(value))
    except Exception as exc:
        raise ValidationError({field: "Nombre invalide."}) from exc
    if result <= 0:
        raise ValidationError({field: "La valeur doit être strictement positive."})
    return result


def managed_vehicles(user):
    queryset = Vehicle.objects.all()
    if user.role == "ADMIN":
        return queryset
    if user.role == "AGENCE":
        return queryset.filter(owner=user)
    return queryset.none()


def can_manage_vehicle(user, vehicle):
    if not user or not user.is_authenticated or not user.is_active:
        return False
    if user.role == "ADMIN":
        return True
    return bool(user.role == "AGENCE" and vehicle.owner_id == user.pk)


def can_manage_part(user, part):
    if user.role == "ADMIN":
        return user.is_active
    if user.role == "AGENCE":
        return user.is_active and part.owner_id == user.pk
    return False


@transaction.atomic
def stock_in(*, part_id, quantity, user, unit_cost=None, reference="", note="", vehicle_id=None):
    quantity = positive_decimal(quantity)
    part = SparePart.objects.select_for_update().get(pk=part_id)
    if not can_manage_part(user, part):
        raise ValidationError("Pièce non autorisée.")
    vehicle = None
    if vehicle_id:
        vehicle = Vehicle.objects.select_for_update().get(pk=vehicle_id)
        if not can_manage_vehicle(user, vehicle):
            raise ValidationError("Véhicule non autorisé.")
    cost = part.purchase_unit_price if unit_cost in (None, "") else Decimal(str(unit_cost))
    if cost < 0:
        raise ValidationError({"unit_cost": "Coût invalide."})
    SparePart.objects.filter(pk=part.pk).update(
        quantity_available=F("quantity_available") + quantity,
        updated_at=timezone.now(),
    )
    part.refresh_from_db(fields=["quantity_available", "updated_at"])
    movement = StockMovement.objects.create(
        part=part,
        movement_type=StockMovement.MovementType.IN,
        quantity=quantity,
        unit_cost=cost,
        reference=reference,
        note=note,
        vehicle=vehicle,
        created_by=user,
    )
    return movement


@transaction.atomic
def stock_out(
    *,
    part_id,
    quantity,
    user,
    reference="",
    note="",
    vehicle_id=None,
    reservation_id=None,
    repair_id=None,
):
    quantity = positive_decimal(quantity)
    part = SparePart.objects.select_for_update().get(pk=part_id)
    if not can_manage_part(user, part):
        raise ValidationError("Pièce non autorisée.")
    if part.quantity_available < quantity:
        raise ValidationError({"quantity": "Sortie supérieure au stock disponible."})

    vehicle = None
    if vehicle_id:
        vehicle = Vehicle.objects.select_for_update().get(pk=vehicle_id)
        if not can_manage_vehicle(user, vehicle):
            raise ValidationError("Véhicule non autorisé.")
    reservation = None
    if reservation_id:
        reservation = Reservation.objects.select_for_update().get(pk=reservation_id)
        if not can_manage_vehicle(user, reservation.vehicle):
            raise ValidationError("Réservation non autorisée.")
    repair = None
    if repair_id:
        repair = Repair.objects.select_for_update().get(pk=repair_id)
        if not can_manage_vehicle(user, repair.vehicle):
            raise ValidationError("Réparation non autorisée.")

    unit_cost = part.purchase_unit_price
    consumed = SparePart.objects.filter(
        pk=part.pk, quantity_available__gte=quantity,
    ).update(
        quantity_available=F("quantity_available") - quantity,
        updated_at=timezone.now(),
    )
    if consumed != 1:
        raise ValidationError({"quantity": "Sortie supérieure au stock disponible."})
    part.refresh_from_db(fields=["quantity_available", "updated_at"])
    movement = StockMovement.objects.create(
        part=part,
        movement_type=StockMovement.MovementType.OUT,
        quantity=quantity,
        unit_cost=unit_cost,
        reference=reference,
        note=note,
        vehicle=vehicle or (repair.vehicle if repair else None) or (reservation.vehicle if reservation else None),
        reservation=reservation,
        repair=repair,
        created_by=user,
    )
    return movement


@transaction.atomic
def add_repair_part(*, repair_id, part_id, quantity, user, note="", reservation_id=None):
    """Atomically consume real stock and add/extend repair cost."""
    quantity = positive_decimal(quantity)
    repair = Repair.objects.select_for_update().get(pk=repair_id)
    if not can_manage_vehicle(user, repair.vehicle):
        raise ValidationError("Réparation non autorisée.")
    part = SparePart.objects.select_for_update().get(pk=part_id)
    if not can_manage_part(user, part):
        raise ValidationError("Pièce non autorisée.")
    reservation = None
    if reservation_id not in (None, ""):
        try:
            reservation = Reservation.objects.select_for_update().get(pk=reservation_id)
        except (Reservation.DoesNotExist, ValueError, TypeError) as exc:
            raise ValidationError({"reservation": "Réservation introuvable."}) from exc
        if not can_manage_vehicle(user, reservation.vehicle):
            raise ValidationError("Réservation non autorisée.")
        if reservation.vehicle_id != repair.vehicle_id:
            raise ValidationError({"reservation": "La réservation concerne un autre véhicule."})
    if part.quantity_available < quantity:
        raise ValidationError({"quantity": "Sortie supérieure au stock disponible."})

    unit_cost = part.purchase_unit_price
    consumed = SparePart.objects.filter(
        pk=part.pk, quantity_available__gte=quantity,
    ).update(
        quantity_available=F("quantity_available") - quantity,
        updated_at=timezone.now(),
    )
    if consumed != 1:
        raise ValidationError({"quantity": "Sortie supérieure au stock disponible."})
    part.refresh_from_db(fields=["quantity_available", "updated_at"])

    usage = RepairPart.objects.select_for_update().filter(repair=repair, part=part).first()
    added_total = (unit_cost * quantity).quantize(TWO_PLACES, rounding=ROUND_HALF_UP)
    if usage is None:
        usage = RepairPart.objects.create(
            repair=repair,
            part=part,
            quantity=quantity,
            unit_cost=unit_cost,
            total_cost=added_total,
            note=note,
            recorded_by=user,
        )
    else:
        usage.quantity += quantity
        usage.total_cost += added_total
        if note:
            usage.note = note
        usage.save(update_fields=["quantity", "total_cost", "note", "updated_at"])

    repair.parts_cost += added_total
    repair.actual_cost += added_total
    if repair.status == Repair.Status.WAITING_PARTS:
        repair.status = Repair.Status.IN_REPAIR
    repair.save(update_fields=["parts_cost", "actual_cost", "status", "updated_at"])

    StockMovement.objects.create(
        part=part,
        movement_type=StockMovement.MovementType.OUT,
        quantity=quantity,
        unit_cost=unit_cost,
        reference=f"Réparation #{repair.pk}",
        note=note,
        vehicle=repair.vehicle,
        reservation=reservation,
        repair=repair,
        created_by=user,
    )
    return usage


def calculate_consumption(records, unit=FuelRecord.Unit.LITERS):
    """Full-tank intervals; include partial fills; only reliable increasing odometer."""
    output = []
    accumulated = ZERO
    last_full_odometer = None
    volume_field = "kwh" if unit == FuelRecord.Unit.KWH else "liters"
    ordered = sorted(records, key=lambda r: (r.recorded_date, r.id or 0))
    for record in ordered:
        volume = Decimal(str(getattr(record, volume_field) or 0))
        if record.is_full:
            if last_full_odometer is not None:
                distance = record.odometer_km - last_full_odometer
                total_volume = accumulated + volume
                if distance > 0 and total_volume > 0:
                    consumption = (total_volume / Decimal(distance) * Decimal(100)).quantize(
                        Decimal("0.0001"), rounding=ROUND_HALF_UP
                    )
                    output.append(
                        {
                            "date": record.recorded_date.isoformat(),
                            "distance_km": distance,
                            "volume": float(total_volume),
                            "consumption_per_100km": float(consumption),
                        }
                    )
            accumulated = ZERO
            last_full_odometer = record.odometer_km
        elif last_full_odometer is not None:
            accumulated += volume
    return output


def fuel_summary(vehicle_id=None, *, user=None, month=None):
    queryset = FuelRecord.objects.all().select_related("vehicle")
    if vehicle_id:
        queryset = queryset.filter(vehicle_id=vehicle_id)
    if user is not None and user.role != "ADMIN":
        queryset = queryset.filter(vehicle__owner=user) if user.role == "AGENCE" else queryset.none()
    if month:
        year, month_number = (int(part) for part in month.split("-")[:2])
        queryset = queryset.filter(recorded_date__year=year, recorded_date__month=month_number)

    per_vehicle = {}
    monthly = defaultdict(lambda: {"amount": Decimal(0), "volume": Decimal(0), "records": 0})
    for record in queryset:
        amount = Decimal(str(record.amount or 0))
        key = record.vehicle_id
        if key not in per_vehicle:
            per_vehicle[key] = {
                "vehicle_id": key,
                "vehicle_name": record.vehicle.full_name,
                "amount": Decimal(0),
                "liters": Decimal(0),
                "kwh": Decimal(0),
                "records": 0,
            }
        per_vehicle[key]["amount"] += amount
        per_vehicle[key]["liters"] += Decimal(str(record.liters or 0))
        per_vehicle[key]["kwh"] += Decimal(str(record.kwh or 0))
        per_vehicle[key]["records"] += 1
        month_key = record.recorded_date.strftime("%Y-%m")
        monthly[month_key]["amount"] += amount
        monthly[month_key]["volume"] += Decimal(str(record.volume or 0))
        monthly[month_key]["records"] += 1

    return {
        "total_amount": float(money(queryset.aggregate(total=Sum("amount"))["total"] or 0)),
        "total_liters": float(queryset.aggregate(total=Sum("liters"))["total"] or 0),
        "total_kwh": float(queryset.aggregate(total=Sum("kwh"))["total"] or 0),
        "monthly": [
            {"month": key, "amount": float(money(values["amount"])),
             "volume": float(values["volume"]), "records": values["records"]}
            for key, values in sorted(monthly.items())
        ],
        "per_vehicle": [
            {**values, "amount": float(money(values["amount"])),
             "liters": float(values["liters"]), "kwh": float(values["kwh"])}
            for values in per_vehicle.values()
        ],
    }


def notify_technical(
    *,
    event_key,
    event_type,
    title,
    body,
    vehicle=None,
    user=None,
    reservation=None,
):
    """Create one real in-app notification per event; no duplicate repeat."""
    if user is None and vehicle is not None:
        user = vehicle.owner if vehicle.owner_id else None
    # AGENCE sees its own inbox; ADMIN agency inbox is retained when no owner.
    target_user = user
    if target_user is None:
        target_user = None
    existing = Notification.objects.filter(event_key=event_key).first() if event_key else None
    if existing is not None:
        return existing, False
    notification = Notification.objects.create(
        user=target_user,
        reservation=reservation,
        title=title[:150],
        body=body,
        event_key=event_key,
        event_type=event_type,
    )
    return notification, True


def scan_technical_alerts(*, user=None, days_ahead=None):
    """Generate deduplicated inspection + low-stock alerts. No invented events."""
    created = []
    inspections = TechnicalInspection.objects.select_related("vehicle", "vehicle__owner").all()
    if user is not None and user.role != "ADMIN":
        inspections = inspections.filter(vehicle__owner=user) if user.role == "AGENCE" else inspections.none()
    today = timezone.localdate()
    for inspection in inspections:
        vehicle = inspection.vehicle
        label = vehicle.full_name
        remaining = (inspection.expiration_date - today).days
        common = {"vehicle": vehicle, "user": vehicle.owner}
        if remaining < 0:
            if inspection.status == TechnicalInspection.Status.VALIDE:
                inspection.status = TechnicalInspection.Status.EXPIRE
                inspection.save(update_fields=["status", "updated_at"])
            notification, was_created = notify_technical(
                event_key=f"inspection:{inspection.pk}:expired",
                event_type="technical.inspection_expired",
                title="Visite technique expirée",
                body=f"{label} — expiration le {inspection.expiration_date:%d/%m/%Y}.",
                **common,
            )
            if was_created:
                created.append(notification)
        elif inspection.status == TechnicalInspection.Status.VALIDE:
            raw_days = inspection.alert_days or [30, 15, 7]
            thresholds = sorted({int(day) for day in raw_days if int(day) >= 0}, reverse=True)
            if days_ahead is not None:
                thresholds = sorted({int(days_ahead)}, reverse=True)
            applicable = [day for day in thresholds if remaining <= day]
            if applicable:
                threshold = min(applicable)
                notification, was_created = notify_technical(
                    event_key=f"inspection:{inspection.pk}:days:{threshold}",
                    event_type="technical.inspection_expiring",
                    title="Visite technique bientôt expirée",
                    body=f"{label} — {remaining} jour(s), expiration le {inspection.expiration_date:%d/%m/%Y} (alerte {threshold} jours).",
                    **common,
                )
                if was_created:
                    created.append(notification)

    parts = SparePart.objects.select_related("owner").all()
    if user is not None and user.role != "ADMIN":
        parts = parts.filter(owner=user) if user.role == "AGENCE" else parts.none()
    for part in parts:
        if part.quantity_available <= part.quantity_minimum:
            notification, was_created = notify_technical(
                event_key=f"part:{part.pk}:low-stock",
                event_type="technical.low_stock",
                title="Stock de pièces faible",
                body=f"{part.name} — disponible {part.quantity_available}, minimum {part.quantity_minimum}.",
                user=part.owner,
            )
            if was_created:
                created.append(notification)
    return created


def technical_dashboard(user):
    vehicles = managed_vehicles(user)
    vehicle_ids = list(vehicles.values_list("id", flat=True))
    inspections = TechnicalInspection.objects.filter(vehicle_id__in=vehicle_ids)
    parts = SparePart.objects.all() if user.role == "ADMIN" else SparePart.objects.filter(owner=user)
    repairs = Repair.objects.filter(vehicle_id__in=vehicle_ids)
    accidents = Accident.objects.filter(vehicle_id__in=vehicle_ids)
    fuel = FuelRecord.objects.filter(vehicle_id__in=vehicle_ids)
    today = timezone.localdate()

    active_repair_statuses = [
        Repair.Status.DECLARED,
        Repair.Status.DIAGNOSIS,
        Repair.Status.IN_REPAIR,
        Repair.Status.WAITING_PARTS,
    ]
    accident_open_statuses = [status for status in Accident.Status.values if status != Accident.Status.CLOSED]
    monthly = defaultdict(lambda: {"fuel": Decimal(0), "repairs": Decimal(0), "accidents": Decimal(0)})
    per_vehicle = defaultdict(lambda: {"fuel": Decimal(0), "repairs": Decimal(0), "accidents": Decimal(0), "total": Decimal(0)})

    def vehicle_name(vehicle_id):
        vehicle = vehicles.filter(pk=vehicle_id).first()
        return vehicle.full_name if vehicle else f"Véhicule #{vehicle_id}"

    def vehicle_labels(vehicle_id):
        return vehicle_name(vehicle_id)

    for record in fuel:
        month = record.recorded_date.strftime("%Y-%m")
        amount = Decimal(str(record.amount or 0))
        monthly[month]["fuel"] += amount
        per_vehicle[record.vehicle_id]["fuel"] += amount
    for repair in repairs:
        month = (repair.repair_finished_at or repair.declared_at.date()).strftime("%Y-%m")
        amount = Decimal(str(repair.actual_cost or 0))
        monthly[month]["repairs"] += amount
        per_vehicle[repair.vehicle_id]["repairs"] += amount
    for accident in accidents:
        month = accident.occurred_at.date().strftime("%Y-%m")
        amount = Decimal(str(accident.actual_cost or accident.estimated_cost or 0))
        monthly[month]["accidents"] += amount
        per_vehicle[accident.vehicle_id]["accidents"] += amount

    for value in per_vehicle.values():
        value["total"] = value["fuel"] + value["repairs"] + value["accidents"]

    consumption = []
    for vehicle in vehicles:
        records = list(fuel.filter(vehicle=vehicle, unit=FuelRecord.Unit.KWH)) if vehicle.fuel == Vehicle.Fuel.ELECTRIC else list(
            fuel.filter(vehicle=vehicle, unit=FuelRecord.Unit.LITERS)
        )
        unit = FuelRecord.Unit.KWH if vehicle.fuel == Vehicle.Fuel.ELECTRIC else FuelRecord.Unit.LITERS
        rows = calculate_consumption(records, unit)
        consumption.append({
            "vehicle_id": vehicle.id,
            "vehicle_name": vehicle.full_name,
            "unit": unit,
            "average_consumption_per_100km": (
                float((sum(Decimal(str(row["distance_km"])) for row in []) or 0))
                if not rows else round(
                    sum(Decimal(str(row["volume"])) * Decimal(str(row["distance_km"])) for row in []) /
                    max(1, sum(row["distance_km"] for row in rows)) * 100, 4
                )
            ),
            "rows": rows,
        })
    # Recompute reliable weighted average from valid intervals.
    for row in consumption:
        valid = row["rows"]
        total_distance = sum(item["distance_km"] for item in valid)
        total_volume = sum(Decimal(str(item["volume"])) for item in valid)
        row["average_consumption_per_100km"] = (
            float((total_volume / Decimal(total_distance) * Decimal(100)).quantize(Decimal("0.0001")))
            if total_distance > 0 else None
        )

    fuel_total = Decimal(str(fuel.aggregate(total=Sum("amount"))["total"] or 0))
    repair_total = Decimal(str(repairs.aggregate(total=Sum("actual_cost"))["total"] or 0))
    accident_cost = sum(
        Decimal(str(accident.actual_cost or accident.estimated_cost or 0)) for accident in accidents
    )

    return {
        "vehicles_tracked": len(vehicle_ids),
        "inspections_expired": inspections.filter(Q(status=TechnicalInspection.Status.EXPIRE) | Q(expiration_date__lt=today, status=TechnicalInspection.Status.VALIDE)).count(),
        "inspections_expiring": inspections.filter(
            status=TechnicalInspection.Status.VALIDE,
            expiration_date__gte=today,
            expiration_date__lte=today + timedelta(days=30),
        ).count(),
        "repairs_in_progress": repairs.filter(status__in=active_repair_statuses).count(),
        "vehicles_immobilized": repairs.filter(is_vehicle_immobilized=True).exclude(status=Repair.Status.CLOSED).count(),
        "accidents_open": accidents.exclude(status=Accident.Status.CLOSED).count(),
        "parts_low_stock": sum(1 for part in parts if part.is_low_stock),
        "fuel_expenses": float(money(fuel_total)),
        "repair_expenses": float(money(repair_total)),
        "accident_expenses": float(money(accident_cost)),
        "technical_expenses_total": float(money(fuel_total + repair_total + accident_cost)),
        "monthly": [
            {"month": key, "fuel": float(money(values["fuel"])),
             "repairs": float(money(values["repairs"])),
             "accidents": float(money(values["accidents"])),
             "total": float(money(values["fuel"] + values["repairs"] + values["accidents"]))}
            for key, values in sorted(monthly.items())
        ],
        "by_vehicle": [
            {"vehicle_id": key, "vehicle_name": vehicle_labels(key),
             **{name: float(money(value)) for name, value in values.items()}}
            for key, values in per_vehicle.items()
        ],
        "consumption": consumption,
        "fuel": fuel_summary(user=user),
        "currency": "DT",
        "untested_note": "Données réelles uniquement; aucune valeur fictive.",
    }
