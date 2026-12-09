from datetime import datetime, time, timedelta

from django.core.exceptions import ValidationError as DjangoValidationError
from django.db.models import Q
from django.shortcuts import get_object_or_404
from django.utils import timezone
from django.utils.dateparse import parse_date
from rest_framework import status, viewsets
from rest_framework.exceptions import PermissionDenied
from rest_framework.permissions import IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView

from accounts.audit import record_audit
from accounts.models import User
from accounts.permissions import (
    IsAdminRole,
    IsManagerRole,
    can_manage_reservation,
    can_manage_vehicle,
)
from reservations.filters import parse_query_date
from reservations.models import Reservation
from reservations.views import to_drf_validation

from .models import InternalTransaction, Rental
from .serializers import InternalTransactionSerializer, RentalSerializer
from .services import return_rental, start_rental


class AdminTransactionViewSet(viewsets.ModelViewSet):
    """Internal agency transactions only; no online payment gateway."""

    serializer_class = InternalTransactionSerializer
    permission_classes = [IsAdminRole]
    http_method_names = ["get", "post", "patch", "head", "options"]

    def get_queryset(self):
        queryset = InternalTransaction.objects.select_related(
            "reservation", "reservation__user", "reservation__vehicle", "recorded_by"
        ).all()
        params = self.request.query_params
        method = params.get("method")
        status_filter = params.get("status")
        if method in dict(InternalTransaction.Method.choices):
            queryset = queryset.filter(method=method)
        if status_filter in dict(InternalTransaction.Status.choices):
            queryset = queryset.filter(status=status_filter)
        search = (params.get("search") or "").strip()
        if search:
            queryset = queryset.filter(
                Q(reservation__reference__icontains=search)
                | Q(reservation__guest_name__icontains=search)
                | Q(reservation__user__username__icontains=search)
                | Q(reservation__user__first_name__icontains=search)
                | Q(reservation__user__last_name__icontains=search)
                | Q(reservation__vehicle__brand__icontains=search)
                | Q(reservation__vehicle__model__icontains=search)
                | Q(note__icontains=search)
            )
        current_tz = timezone.get_current_timezone()
        start_date = (params.get("start_date") or "").strip()
        end_date = (params.get("end_date") or "").strip()
        if start_date:
            day = parse_date(start_date)
            if day is not None:
                queryset = queryset.filter(created_at__gte=timezone.make_aware(
                    datetime.combine(day, time.min), current_tz
                ))
        if end_date:
            day = parse_date(end_date)
            if day is not None:
                queryset = queryset.filter(created_at__lt=timezone.make_aware(
                    datetime.combine(day + timedelta(days=1), time.min), current_tz
                ))
        return queryset

    def perform_create(self, serializer):
        instance = serializer.save(recorded_by=self.request.user)
        record_audit(
            self.request,
            "transaction.create",
            target=(
                f"Transaction #{instance.id} · {instance.amount} TND · "
                f"{instance.get_method_display()} · réservation {instance.reservation.reference}"
            ),
        )

    def perform_update(self, serializer):
        instance = serializer.save()
        record_audit(
            self.request,
            "transaction.update",
            target=(
                f"Transaction #{instance.id} · {instance.amount} TND · "
                f"{instance.get_status_display()} · réservation {instance.reservation.reference}"
            ),
        )


class AdminRentalViewSet(viewsets.ReadOnlyModelViewSet):
    serializer_class = RentalSerializer
    permission_classes = [IsManagerRole]

    def get_queryset(self):
        queryset = Rental.objects.select_related(
            "reservation", "reservation__user", "reservation__vehicle", "vehicle", "vehicle__owner"
        ).all()
        if self.request.user.role == User.Role.AGENCE:
            queryset = queryset.filter(vehicle__owner=self.request.user)
        status_filter = self.request.query_params.get("status")
        if status_filter in dict(Rental.Status.choices):
            queryset = queryset.filter(status=status_filter)

        vehicle_id = (self.request.query_params.get("vehicle_id") or "").strip()
        if vehicle_id:
            if not vehicle_id.isdigit():
                raise to_drf_validation(
                    DjangoValidationError({"vehicle_id": "Identifiant de véhicule invalide."})
                )
            queryset = queryset.filter(vehicle_id=int(vehicle_id))

        # Same half-open [start, end) convention as the reservation calendars.
        try:
            start = parse_query_date(
                self.request.query_params.get("start_date"), "start_date"
            )
            end = parse_query_date(self.request.query_params.get("end_date"), "end_date")
        except DjangoValidationError as exc:
            raise to_drf_validation(exc)
        if start and end:
            if end <= start:
                raise to_drf_validation(
                    DjangoValidationError(
                        {"end_date": "La date de fin doit être après la date de début."}
                    )
                )
            queryset = queryset.filter(
                reservation__start_date__lt=end, reservation__end_date__gt=start
            )
        elif start:
            queryset = queryset.filter(reservation__end_date__gt=start)
        elif end:
            queryset = queryset.filter(reservation__start_date__lt=end)
        return queryset.order_by("pickup_date", "id")


class MyRentalsView(APIView):
    permission_classes = [IsAuthenticated]

    def get(self, request):
        rentals = Rental.objects.select_related(
            "reservation", "reservation__user", "vehicle"
        ).filter(reservation__user=request.user)
        return Response(RentalSerializer(rentals, many=True).data)


class StartRentalView(APIView):
    permission_classes = [IsManagerRole]

    def post(self, request, reservation_id):
        reservation = get_object_or_404(
            Reservation.objects.select_related("vehicle"), pk=reservation_id
        )
        if not can_manage_reservation(request.user, reservation):
            raise PermissionDenied("Cette voiture n'appartient pas à votre agence.")
        try:
            rental = start_rental(reservation_id, request.data.get("notes", ""))
        except DjangoValidationError as exc:
            raise to_drf_validation(exc)
        record_audit(
            request,
            "rental.start",
            target=(
                f"Location #{rental.id} · {rental.vehicle.full_name} · "
                f"client : {rental.reservation.customer_name}"
            ),
        )
        return Response(RentalSerializer(rental).data, status=status.HTTP_201_CREATED)


class ReturnRentalView(APIView):
    permission_classes = [IsManagerRole]

    def post(self, request, rental_id):
        existing = get_object_or_404(
            Rental.objects.select_related("reservation", "vehicle"), pk=rental_id
        )
        if not can_manage_vehicle(request.user, existing.vehicle):
            raise PermissionDenied("Cette voiture n'appartient pas à votre agence.")
        try:
            rental = return_rental(rental_id, request.data.get("notes", ""))
        except DjangoValidationError as exc:
            raise to_drf_validation(exc)
        record_audit(
            request,
            "rental.return",
            target=f"Location #{rental.id} · {rental.vehicle.full_name}",
        )
        return Response(RentalSerializer(rental).data)
