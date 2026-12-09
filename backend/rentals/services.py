"""Rental lifecycle: start a confirmed booking, then record the return."""
from django.core.exceptions import ValidationError
from django.db import transaction
from django.utils import timezone

from notifications.models import Notification
from reservations.models import Reservation
from reservations.services import notify
from vehicles.models import Vehicle

from .models import Rental


@transaction.atomic
def start_rental(reservation_id, notes=""):
    reservation = (
        Reservation.objects.select_for_update().select_related("vehicle").get(pk=reservation_id)
    )
    if reservation.status != Reservation.Status.CONFIRMED:
        raise ValidationError(
            {"status": "Seule une réservation confirmée peut démarrer une location."}
        )
    if Rental.objects.filter(reservation=reservation).exists():
        raise ValidationError({"status": "Une location existe déjà pour cette réservation."})

    vehicle = Vehicle.objects.select_for_update().get(pk=reservation.vehicle_id)
    active_rental = Rental.objects.select_for_update().filter(
        vehicle=vehicle, status=Rental.Status.ACTIVE
    ).exists()
    if active_rental:
        raise ValidationError(
            {"vehicle": "Ce véhicule est déjà en cours de location."}
        )

    rental = Rental.objects.create(
        reservation=reservation,
        vehicle=vehicle,
        pickup_date=timezone.localdate(),
        notes=notes,
    )
    reservation.status = Reservation.Status.IN_PROGRESS
    reservation.save(update_fields=["status", "updated_at"])
    notify(
        reservation,
        "Location démarrée",
        f"Votre location de {vehicle.full_name} a démarré.",
    )
    return rental


@transaction.atomic
def return_rental(rental_id, notes=""):
    rental = (
        Rental.objects.select_for_update()
        .select_related("reservation", "vehicle")
        .get(pk=rental_id)
    )
    if rental.status != Rental.Status.ACTIVE:
        raise ValidationError({"status": "Cette location est déjà terminée."})

    rental.status = Rental.Status.COMPLETED
    rental.return_date = timezone.localdate()
    if notes:
        rental.notes = f"{rental.notes}\n{notes}".strip()
    rental.save(update_fields=["status", "return_date", "notes", "updated_at"])

    reservation = rental.reservation
    reservation.status = Reservation.Status.COMPLETED
    reservation.save(update_fields=["status", "updated_at"])
    notify(reservation, "Véhicule restitué", "Merci, la location est terminée.")
    return rental


def unread_admin_notifications():
    return Notification.objects.filter(user__isnull=True, is_read=False).count()
