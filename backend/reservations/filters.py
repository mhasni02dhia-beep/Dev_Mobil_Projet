"""Shared query filters for the client and admin reservation calendars."""
from django.core.exceptions import ValidationError
from django.utils.dateparse import parse_date

from .models import Reservation


def parse_query_date(value, field):
    """Parse an ISO calendar date from a query parameter."""
    if value in (None, ""):
        return None
    parsed = parse_date(value)
    if parsed is None:
        raise ValidationError({field: "Date invalide (format AAAA-MM-JJ)."})
    return parsed


def apply_calendar_filters(queryset, params):
    """Filter by vehicle, status and an overlapping period.

    Periods use the half-open convention [start_date, end_date): a reservation
    intersects the requested range when it starts before the requested end and
    ends after the requested start. This allows a return and a new departure on
    the same day.
    """
    vehicle_id = (params.get("vehicle_id") or "").strip()
    if vehicle_id:
        if not vehicle_id.isdigit():
            raise ValidationError({"vehicle_id": "Identifiant de véhicule invalide."})
        queryset = queryset.filter(vehicle_id=int(vehicle_id))

    status = params.get("status")
    if status in dict(Reservation.Status.choices):
        queryset = queryset.filter(status=status)

    start = parse_query_date(params.get("start_date"), "start_date")
    end = parse_query_date(params.get("end_date"), "end_date")
    if start and end:
        if end <= start:
            raise ValidationError(
                {"end_date": "La date de fin doit être strictement après la date de début."}
            )
        queryset = queryset.filter(start_date__lt=end, end_date__gt=start)
    elif start:
        queryset = queryset.filter(end_date__gt=start)
    elif end:
        queryset = queryset.filter(start_date__lt=end)
    return queryset
