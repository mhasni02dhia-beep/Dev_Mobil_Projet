"""Availability rules. All booking conflicts are decided here, on the server."""
from datetime import date, timedelta

from django.core.exceptions import ValidationError
from django.db import transaction
from django.utils.dateparse import parse_date
from django.utils import timezone

from reservations.models import Reservation

from .models import Vehicle


def parse_period(data):
    """Return (start_date, end_date) or raise ValidationError with French messages."""
    start = data.get("start_date")
    end = data.get("end_date")
    if isinstance(start, str):
        start = parse_date(start)
    if isinstance(end, str):
        end = parse_date(end)
    if not start or not end:
        raise ValidationError({"dates": "Les dates de début et de fin sont obligatoires."})
    if end <= start:
        raise ValidationError(
            {"end_date": "La date de retour doit être strictement après la date de départ."}
        )
    if start < timezone.localdate():
        raise ValidationError({"start_date": "La date de départ ne peut pas être dans le passé."})
    return start, end


def is_vehicle_available(vehicle, start, end, exclude_reservation_id=None):
    """True when no CONFIRMED / IN_PROGRESS reservation overlaps [start, end)."""
    conflicts = Reservation.objects.filter(
        vehicle=vehicle,
        status__in=Reservation.BLOCKING_STATUSES,
        start_date__lt=end,
        end_date__gt=start,
    )
    if exclude_reservation_id is not None:
        conflicts = conflicts.exclude(pk=exclude_reservation_id)
    return not conflicts.exists()


def assert_vehicle_available(vehicle, start, end, exclude_reservation_id=None):
    if not is_vehicle_available(vehicle, start, end, exclude_reservation_id):
        raise ValidationError(
            {
                "vehicle": (
                    "Ce véhicule est déjà réservé sur cette période. "
                    "Choisissez d'autres dates ou un autre véhicule."
                )
            }
        )


@transaction.atomic
def lock_vehicle_and_assert_available(vehicle_id, start, end, exclude_reservation_id=None):
    """Lock the vehicle row before checking conflicts (serialises concurrent accepts)."""
    vehicle = Vehicle.objects.select_for_update().get(pk=vehicle_id)
    conflicts = Reservation.objects.select_for_update().filter(
        vehicle=vehicle,
        status__in=Reservation.BLOCKING_STATUSES,
        start_date__lt=end,
        end_date__gt=start,
    )
    if exclude_reservation_id is not None:
        conflicts = conflicts.exclude(pk=exclude_reservation_id)
    conflicts = list(conflicts)
    if conflicts:
        raise ValidationError(
            {
                "vehicle": (
                    "Ce véhicule vient d'être réservé sur cette période par une autre demande."
                )
            }
        )
    return vehicle


def today_period():
    today = timezone.localdate()
    return today, today + timedelta(days=1)
