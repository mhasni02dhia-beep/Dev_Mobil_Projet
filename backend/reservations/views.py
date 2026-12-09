from django.core.exceptions import ValidationError as DjangoValidationError
from django.db.models import Q
from rest_framework import mixins, status, viewsets
from rest_framework.decorators import action
from rest_framework.exceptions import PermissionDenied, ValidationError
from rest_framework.permissions import AllowAny, IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView

from accounts.audit import record_audit
from accounts.models import User
from accounts.permissions import IsAdminRole, IsManagerRole, can_manage_vehicle
from rentals.models import Rental
from vehicles.models import Vehicle
from vehicles.services import is_vehicle_available, parse_period

from .filters import apply_calendar_filters, parse_query_date
from .guest_access import tokens_match
from .models import Reservation
from .serializers import (
    GuestAccessSerializer,
    ReservationCreateSerializer,
    ReservationSerializer,
)
from .services import (
    accept_reservation,
    cancel_reservation,
    expire_pending_reservations,
    reject_reservation,
)


def to_drf_validation(exc):
    return ValidationError(getattr(exc, "message_dict", {"detail": str(exc)}))


class ReservationViewSet(mixins.CreateModelMixin, viewsets.GenericViewSet):
    """Public create + authenticated client self-service actions.

    Guest calendar access uses a public reference plus a one-time secret token;
    it is explicitly allowed only for the two ``guest_*`` actions.
    """

    queryset = Reservation.objects.select_related("vehicle", "user").all()

    def get_serializer_class(self):
        if self.action == "create":
            return ReservationCreateSerializer
        if self.action in ("guest_lookup", "guest_cancel"):
            return GuestAccessSerializer
        return ReservationSerializer

    def get_permissions(self):
        if self.action in ("create", "guest_lookup", "guest_cancel", "availability"):
            return [AllowAny()]
        return [IsAuthenticated()]

    def _assert_owner(self, reservation, request):
        is_admin = (
            request.user.is_authenticated and request.user.role == User.Role.ADMIN
        )
        if not is_admin and reservation.user_id != request.user.pk:
            raise PermissionDenied("Vous ne pouvez consulter que vos propres réservations.")

    def _guest_reservation(self, reference, access_token):
        """Resolve a guest reservation only when reference AND token both match."""
        reservation = Reservation.objects.select_related("vehicle", "user").filter(
            reference=reference.strip().upper(), guest_token_hash__gt=""
        ).first()
        if not reservation or not tokens_match(
            access_token.strip(), reservation.guest_token_hash
        ):
            raise PermissionDenied("Identifiants de réservation incorrects.")
        return reservation

    def create(self, request, *args, **kwargs):
        serializer = self.get_serializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        reservation = serializer.save()
        record_audit(
            request,
            "reservation.create",
            target=(
                f"Réservation {reservation.reference or reservation.id} · "
                f"{reservation.vehicle.full_name if reservation.vehicle else reservation.vehicle_id} · "
                f"{reservation.start_date} → {reservation.end_date}"
            ),
        )
        data = dict(
            ReservationSerializer(reservation, context=self.get_serializer_context()).data
        )
        # One-time disclosure: never returned by any read endpoint.
        token = getattr(reservation, "_guest_access_token", None)
        if token:
            data["guest_access_token"] = token
        return Response(data, status=status.HTTP_201_CREATED)

    def retrieve(self, request, *args, **kwargs):
        reservation = self.get_object()
        self._assert_owner(reservation, request)
        return Response(
            ReservationSerializer(reservation, context=self.get_serializer_context()).data
        )

    @action(detail=False, methods=["get"], url_path="mine")
    def mine(self, request):
        reservations = self.get_queryset().filter(user=request.user)
        try:
            reservations = apply_calendar_filters(reservations, request.query_params)
        except DjangoValidationError as exc:
            raise to_drf_validation(exc)
        reservations = reservations.order_by("start_date", "id")
        page = self.paginate_queryset(reservations)
        serializer = ReservationSerializer(
            page or reservations, many=True, context=self.get_serializer_context()
        )
        return (
            self.get_paginated_response(serializer.data)
            if page is not None
            else Response(serializer.data)
        )

    @action(detail=True, methods=["post"], url_path="cancel")
    def cancel(self, request, pk=None):
        reservation = self.get_object()
        self._assert_owner(reservation, request)
        result = self._cancel(reservation)
        record_audit(
            request,
            "reservation.cancel",
            target=f"Réservation {reservation.reference or reservation.id}",
        )
        return result

    def _cancel(self, reservation):
        try:
            reservation = cancel_reservation(reservation)
        except DjangoValidationError as exc:
            raise to_drf_validation(exc)
        return Response(
            ReservationSerializer(reservation, context=self.get_serializer_context()).data
        )

    @action(detail=False, methods=["post"], url_path="guest/lookup")
    def guest_lookup(self, request):
        serializer = self.get_serializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        reservation = self._guest_reservation(
            serializer.validated_data["reference"],
            serializer.validated_data["access_token"],
        )
        return Response(
            ReservationSerializer(reservation, context=self.get_serializer_context()).data
        )

    @action(detail=False, methods=["post"], url_path="guest/cancel")
    def guest_cancel(self, request):
        serializer = self.get_serializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        reservation = self._guest_reservation(
            serializer.validated_data["reference"],
            serializer.validated_data["access_token"],
        )
        result = self._cancel(reservation)
        record_audit(
            request,
            "reservation.cancel",
            target=f"Réservation {reservation.reference or reservation.id}",
        )
        return result

    @action(detail=False, methods=["get"], url_path="availability")
    def availability(self, request):
        """Public availability check for [start_date, end_date)."""
        vehicle_id = (request.query_params.get("vehicle_id") or "").strip()
        if not vehicle_id.isdigit():
            raise ValidationError({"vehicle_id": "Identifiant de véhicule invalide."})
        vehicle = Vehicle.objects.filter(
            pk=int(vehicle_id), is_active=True, is_archived=False
        ).first()
        if not vehicle:
            return Response(
                {"detail": "Véhicule introuvable ou indisponible."},
                status=status.HTTP_404_NOT_FOUND,
            )
        try:
            start = parse_query_date(request.query_params.get("start_date"), "start_date")
            end = parse_query_date(request.query_params.get("end_date"), "end_date")
            start, end = parse_period({"start_date": start, "end_date": end})
        except DjangoValidationError as exc:
            raise to_drf_validation(exc)

        exclude_id = request.query_params.get("exclude_id")
        if exclude_id and exclude_id.isdigit():
            exclude_id = int(exclude_id)
        else:
            exclude_id = None
        available = is_vehicle_available(
            vehicle, start, end, exclude_reservation_id=exclude_id
        )
        return Response(
            {
                "vehicle_id": vehicle.id,
                "start_date": start,
                "end_date": end,
                "available": available,
            }
        )


class AdminReservationViewSet(viewsets.ReadOnlyModelViewSet):
    """Admin + agence moderation; agence only sees reservations for its vehicles."""

    serializer_class = ReservationSerializer
    permission_classes = [IsManagerRole]

    def get_queryset(self):
        queryset = Reservation.objects.select_related("vehicle", "vehicle__owner", "user").all()
        if self.request.user.role == User.Role.AGENCE:
            queryset = queryset.filter(vehicle__owner=self.request.user)
        try:
            queryset = apply_calendar_filters(queryset, self.request.query_params)
        except DjangoValidationError as exc:
            raise to_drf_validation(exc)

        search = (self.request.query_params.get("search") or "").strip()
        if search:
            queryset = queryset.filter(
                Q(guest_name__icontains=search)
                | Q(guest_email__icontains=search)
                | Q(user__username__icontains=search)
                | Q(vehicle__brand__icontains=search)
                | Q(vehicle__model__icontains=search)
            )
        return queryset.order_by("start_date", "id")

    @action(detail=True, methods=["post"], url_path="accept")
    def accept(self, request, pk=None):
        existing = self.get_object()
        if not can_manage_vehicle(request.user, existing.vehicle):
            raise PermissionDenied("Cette voiture n'appartient pas à votre agence.")
        try:
            reservation = accept_reservation(existing.pk)
        except DjangoValidationError as exc:
            raise to_drf_validation(exc)
        record_audit(
            request,
            "reservation.accept",
            target=f"Réservation {reservation.reference or reservation.id} · {reservation.vehicle.full_name}",
        )
        return Response(
            ReservationSerializer(
                reservation, context=self.get_serializer_context()
            ).data
        )

    @action(detail=True, methods=["post"], url_path="reject")
    def reject(self, request, pk=None):
        existing = self.get_object()
        if not can_manage_vehicle(request.user, existing.vehicle):
            raise PermissionDenied("Cette voiture n'appartient pas à votre agence.")
        try:
            reservation = reject_reservation(existing.pk, request.data.get("note", ""))
        except DjangoValidationError as exc:
            raise to_drf_validation(exc)
        note = str(request.data.get("note", "") or "").strip()
        record_audit(
            request,
            "reservation.reject",
            target=(
                f"Réservation {reservation.reference or reservation.id}"
                + (f" · motif : {note}" if note else "")
            ),
        )
        return Response(
            ReservationSerializer(
                reservation, context=self.get_serializer_context()
            ).data
        )

    @action(detail=False, methods=["post"], url_path="expire-pending")
    def expire_pending(self, request):
        if request.user.role != User.Role.ADMIN:
            raise PermissionDenied("Seul l'administrateur peut expirer toutes les demandes.")
        count = expire_pending_reservations()
        return Response({"expired": count})


class AdminDashboardView(APIView):
    permission_classes = [IsManagerRole]

    def get(self, request):
        vehicles = Vehicle.objects.all()
        reservations = Reservation.objects.all()
        rentals = Rental.objects.all()
        if request.user.role == User.Role.AGENCE:
            vehicles = vehicles.filter(owner=request.user)
            reservations = reservations.filter(vehicle__owner=request.user)
            rentals = rentals.filter(vehicle__owner=request.user)
        return Response(
            {
                "vehicles": vehicles.filter(is_active=True, is_archived=False).count(),
                "pending_reservations": reservations.filter(
                    status=Reservation.Status.PENDING
                ).count(),
                "confirmed_reservations": reservations.filter(
                    status=Reservation.Status.CONFIRMED
                ).count(),
                "active_rentals": rentals.filter(status=Rental.Status.ACTIVE).count(),
            }
        )
