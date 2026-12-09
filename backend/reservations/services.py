"""Business rules for reservation requests."""
from datetime import timedelta

from django.conf import settings
from django.core.exceptions import ValidationError
from django.db import transaction
from django.utils import timezone

from notifications.models import Notification
from vehicles.models import Vehicle
from vehicles.services import assert_vehicle_available, lock_vehicle_and_assert_available, parse_period

from .guest_access import generate_reference, generate_token, hash_token
from .models import Reservation


def notify(reservation, title, body, to_client=True):
    return Notification.objects.create(
        user=reservation.user if to_client and reservation.user_id else None,
        reservation=reservation,
        title=title,
        body=body,
    )


@transaction.atomic
def create_reservation(
    *,
    vehicle,
    start,
    end,
    user=None,
    guest_name="",
    guest_phone="",
    guest_email="",
    customer_note="",
    pickup_governorate="",
    pickup_city="",
    pickup_time=None,
    return_time=None,
):
    """Create a PENDING request with a frozen daily rate and an expiry date.

    Every request gets a public reference. Guests additionally get a one-time
    secret token (only its hash is stored) required to consult their calendar.
    """
    locked_vehicle = Vehicle.objects.select_for_update().get(pk=vehicle.pk)
    if not locked_vehicle.is_active or locked_vehicle.is_archived:
        raise ValidationError({"vehicle": "Ce véhicule n'est pas disponible à la location."})

    start, end = parse_period({"start_date": start, "end_date": end})
    assert_vehicle_available(locked_vehicle, start, end)

    days = (end - start).days
    total = locked_vehicle.daily_price * days

    reference = generate_reference()
    while Reservation.objects.filter(reference=reference).exists():
        reference = generate_reference()
    guest_token = generate_token() if user is None else None

    reservation = Reservation.objects.create(
        user=user,
        guest_name="" if user else guest_name,
        guest_phone="" if user else guest_phone,
        guest_email="" if user else guest_email,
        vehicle=locked_vehicle,
        start_date=start,
        end_date=end,
        pickup_time=pickup_time,
        return_time=return_time,
        daily_rate_snapshot=locked_vehicle.daily_price,
        total_price=total,
        status=Reservation.Status.PENDING,
        customer_note=customer_note,
        pickup_governorate=pickup_governorate,
        pickup_city=pickup_city,
        reference=reference,
        guest_token_hash=hash_token(guest_token) if guest_token else "",
        expires_at=timezone.now() + timedelta(hours=settings.PENDING_EXPIRY_HOURS),
    )
    if guest_token:
        # Plaintext is returned once in the creation response only.
        reservation._guest_access_token = guest_token
    notify(
        reservation,
        "Nouvelle demande de réservation",
        f"{reservation.customer_name} souhaite louer {locked_vehicle.full_name}.",
        to_client=False,
    )
    return reservation


def accept_reservation(reservation_id):
    """Reject expired requests outside the transaction, then confirm safely."""
    reservation = Reservation.objects.select_related("vehicle").get(pk=reservation_id)
    if reservation.expires_at and reservation.expires_at <= timezone.now():
        _expire_one(reservation)
        raise ValidationError({"status": "Cette demande a expiré et a été refusée."})
    return _accept_pending_locked(reservation_id)


@transaction.atomic
def _expire_one(reservation):
    locked = Reservation.objects.select_for_update().get(pk=reservation.pk)
    locked.status = Reservation.Status.REJECTED
    locked.admin_note = "Demande expirée automatiquement."
    locked.save(update_fields=["status", "admin_note", "updated_at"])
    notify(locked, "Demande expirée", "Votre demande a expiré et a été refusée.")


@transaction.atomic
def _accept_pending_locked(reservation_id):
    """Re-check availability inside a locked transaction before confirming."""
    reservation = Reservation.objects.select_for_update().select_related("vehicle").get(
        pk=reservation_id
    )
    if reservation.status != Reservation.Status.PENDING:
        raise ValidationError(
            {"status": "Seules les demandes en attente peuvent être acceptées."}
        )
    if reservation.expires_at and reservation.expires_at <= timezone.now():
        raise ValidationError({"status": "Cette demande a expiré et a été refusée."})

    lock_vehicle_and_assert_available(
        reservation.vehicle_id,
        reservation.start_date,
        reservation.end_date,
        exclude_reservation_id=reservation.pk,
    )

    reservation.status = Reservation.Status.CONFIRMED
    reservation.save(update_fields=["status", "updated_at"])
    notify(
        reservation,
        "Réservation confirmée",
        f"Votre demande pour {reservation.vehicle.full_name} a été acceptée.",
    )
    return reservation


@transaction.atomic
def reject_reservation(reservation_id, note=""):
    reservation = Reservation.objects.select_for_update().get(pk=reservation_id)
    if reservation.status != Reservation.Status.PENDING:
        raise ValidationError(
            {"status": "Seules les demandes en attente peuvent être refusées."}
        )
    reservation.status = Reservation.Status.REJECTED
    reservation.admin_note = note or "Demande refusée par l'agence."
    reservation.save(update_fields=["status", "admin_note", "updated_at"])
    notify(
        reservation,
        "Demande refusée",
        reservation.admin_note,
    )
    return reservation


@transaction.atomic
def cancel_reservation(reservation):
    if reservation.status not in (
        Reservation.Status.PENDING,
        Reservation.Status.CONFIRMED,
    ):
        raise ValidationError(
            {"status": "Cette réservation ne peut plus être annulée."}
        )
    if (
        reservation.status == Reservation.Status.CONFIRMED
        and (reservation.start_date - timezone.localdate()).days < 1
    ):
        raise ValidationError(
            {"status": "Une réservation confirmée doit être annulée au moins 24 h avant."}
        )
    reservation.status = Reservation.Status.CANCELLED
    reservation.save(update_fields=["status", "updated_at"])
    notify(reservation, "Réservation annulée", "La réservation a été annulée.")
    return reservation


@transaction.atomic
def expire_pending_reservations():
    """Mark expired PENDING requests as REJECTED. Returns the number processed."""
    now = timezone.now()
    expired = list(
        Reservation.objects.select_for_update().filter(
            status=Reservation.Status.PENDING, expires_at__lt=now
        )
    )
    for reservation in expired:
        reservation.status = Reservation.Status.REJECTED
        reservation.admin_note = "Demande expirée automatiquement."
        reservation.save(update_fields=["status", "admin_note", "updated_at"])
        notify(reservation, "Demande expirée", "Votre demande a expiré et a été refusée.")
    return len(expired)
