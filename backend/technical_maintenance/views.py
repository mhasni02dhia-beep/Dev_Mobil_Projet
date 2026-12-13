"""Server-protected ADMIN / AGENCE technical maintenance APIs."""
from datetime import timedelta
from decimal import Decimal

from django.core.exceptions import ValidationError as DjangoValidationError
from django.db.models import Q, Sum
from django.shortcuts import get_object_or_404
from django.utils import timezone
from django.utils.dateparse import parse_date
from rest_framework import status, viewsets
from rest_framework.decorators import action
from rest_framework.exceptions import PermissionDenied, ValidationError
from rest_framework.permissions import IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView

from accounts.audit import record_audit
from accounts.models import User
from accounts.permissions import IsManagerRole
from reservations.models import Reservation
from vehicles.models import Vehicle

from .models import (
    Accident,
    AccidentAttachment,
    FuelRecord,
    InspectionAttachment,
    Repair,
    RepairAttachment,
    SparePart,
    StockMovement,
    TechnicalInspection,
)
from .serializers import (
    AccidentAttachmentSerializer,
    AccidentSerializer,
    FuelRecordSerializer,
    InspectionAttachmentSerializer,
    RepairAttachmentSerializer,
    RepairSerializer,
    SparePartSerializer,
    StockMovementSerializer,
    TechnicalInspectionSerializer,
)
from .services import (
    add_repair_part,
    can_manage_part,
    can_manage_vehicle,
    fuel_summary,
    notify_technical,
    scan_technical_alerts,
    stock_in,
    stock_out,
    technical_dashboard,
)


def to_validation(exc):
    if hasattr(exc, "message_dict"):
        return ValidationError(exc.message_dict)
    if hasattr(exc, "messages"):
        return ValidationError({"detail": exc.messages})
    return ValidationError({"detail": str(exc)})


def audit(request, action_name, target=""):
    record_audit(request, action_name, target=target or "")


def filter_vehicle(queryset, request, relation="vehicle"):
    vehicle_id = (request.query_params.get("vehicle_id") or "").strip()
    if vehicle_id:
        if not vehicle_id.isdigit():
            raise ValidationError({"vehicle_id": "Identifiant véhicule invalide."})
        queryset = queryset.filter(**{f"{relation}_id": int(vehicle_id)})
    return queryset


def filter_dates(queryset, request, field):
    start = request.query_params.get("start_date") or request.query_params.get("start")
    end = request.query_params.get("end_date") or request.query_params.get("end")
    if start:
        value = parse_date(start)
        if value is None:
            raise ValidationError({"start_date": "Date invalide."})
        queryset = queryset.filter(**{f"{field}__date__gte": value}) if field.endswith("_at") else queryset.filter(**{f"{field}__gte": value})
    if end:
        value = parse_date(end)
        if value is None:
            raise ValidationError({"end_date": "Date invalide."})
        queryset = queryset.filter(**{f"{field}__date__lte": value}) if field.endswith("_at") else queryset.filter(**{f"{field}__lte": value})
    return queryset


class ScopedVehicleViewSet(viewsets.ModelViewSet):
    permission_classes = [IsManagerRole]
    relation = "vehicle"
    vehicle_field = "vehicle"
    audit_prefix = "technical"

    def scoped_queryset(self):
        queryset = self.queryset.select_related("vehicle").all() if self.relation == "vehicle" else self.queryset.all()
        return queryset

    def get_queryset(self):
        user = self.request.user
        queryset = self.scoped_queryset()
        if user.role == User.Role.ADMIN:
            return queryset
        if user.role == User.Role.AGENCE:
            relation = self.relation
            return queryset.filter(**{f"{relation}__owner": user})
        return queryset.none()

    def perform_create(self, serializer):
        vehicle = serializer.validated_data.get("vehicle")
        if not vehicle or not can_manage_vehicle(self.request.user, vehicle):
            raise PermissionDenied("Véhicule non autorisé.")
        instance = serializer.save(created_by=self.request.user)
        audit(self.request, f"{self.audit_prefix}.create", self.target(instance))

    def perform_update(self, serializer):
        instance = serializer.save()
        audit(self.request, f"{self.audit_prefix}.update", self.target(instance))

    def perform_destroy(self, instance):
        target = self.target(instance)
        instance.delete()
        audit(self.request, f"{self.audit_prefix}.delete", target)

    def target(self, instance):
        return f"{instance.__class__.__name__} #{instance.pk}"


class FuelRecordViewSet(ScopedVehicleViewSet):
    queryset = FuelRecord.objects.all()
    serializer_class = FuelRecordSerializer
    audit_prefix = "fuel"

    def scoped_queryset(self):
        return FuelRecord.objects.select_related("vehicle", "vehicle__owner", "created_by").all()

    def get_queryset(self):
        queryset = super().get_queryset()
        queryset = filter_vehicle(queryset, self.request)
        queryset = filter_dates(queryset, self.request, "recorded_date")
        unit = self.request.query_params.get("unit")
        if unit in dict(FuelRecord.Unit.choices):
            queryset = queryset.filter(unit=unit)
        if self.request.query_params.get("is_full") in ("true", "false"):
            queryset = queryset.filter(is_full=self.request.query_params["is_full"] == "true")
        search = (self.request.query_params.get("search") or "").strip()
        if search:
            queryset = queryset.filter(Q(station__icontains=search) | Q(note__icontains=search))
        month = self.request.query_params.get("month")
        if month:
            try:
                year, month_number = (int(part) for part in month.split("-")[:2])
                queryset = queryset.filter(recorded_date__year=year, recorded_date__month=month_number)
            except (TypeError, ValueError) as exc:
                raise ValidationError({"month": "Format YYYY-MM requis."}) from exc
        return queryset.order_by("-recorded_date", "-id")

    def target(self, instance):
        return f"Carburant #{instance.pk} · {instance.vehicle.full_name} · {instance.amount} DT"

    @action(detail=False, methods=["get"], url_path="statistics")
    def statistics(self, request):
        vehicle_id = request.query_params.get("vehicle_id") or None
        month = request.query_params.get("month") or None
        return Response(fuel_summary(vehicle_id=vehicle_id, user=request.user, month=month))

    @action(detail=False, methods=["get"], url_path="monthly")
    def monthly(self, request):
        return Response(fuel_summary(user=request.user)["monthly"])


class TechnicalInspectionViewSet(ScopedVehicleViewSet):
    queryset = TechnicalInspection.objects.all()
    serializer_class = TechnicalInspectionSerializer
    audit_prefix = "inspection"

    def scoped_queryset(self):
        return TechnicalInspection.objects.select_related("vehicle", "vehicle__owner", "created_by").prefetch_related("attachments").all()

    def get_queryset(self):
        queryset = super().get_queryset()
        queryset = filter_vehicle(queryset, self.request)
        queryset = filter_dates(queryset, self.request, "visit_date")
        status_filter = self.request.query_params.get("status")
        if status_filter:
            queryset = queryset.filter(status=status_filter)
        search = (self.request.query_params.get("search") or "").strip()
        if search:
            queryset = queryset.filter(
                Q(vehicle__brand__icontains=search)
                | Q(vehicle__model__icontains=search)
                | Q(control_center__icontains=search)
                | Q(comment__icontains=search)
                | Q(result__icontains=search)
            )
        expiring_days = self.request.query_params.get("expiring_days")
        if expiring_days:
            if not expiring_days.isdigit():
                raise ValidationError({"expiring_days": "Nombre de jours invalide."})
            today = timezone.localdate()
            queryset = queryset.filter(expiration_date__gte=today, expiration_date__lte=today + timedelta(days=int(expiring_days)))
        return queryset.order_by("expiration_date", "-id")

    def target(self, instance):
        return f"Visite technique #{instance.pk} · {instance.vehicle.full_name} · {instance.expiration_date}"

    @action(detail=False, methods=["post"], url_path="scan-alerts")
    def scan_alerts(self, request):
        created = scan_technical_alerts(user=request.user, days_ahead=request.data.get("days_ahead"))
        return Response({"created": len(created), "notifications": [n.pk for n in created]})

    @action(detail=True, methods=["post"], url_path="attachments")
    def upload_attachment(self, request, pk=None):
        inspection = self.get_object()
        files = request.FILES.getlist("files") or request.FILES.getlist("file") or request.FILES.getlist("documents") or request.FILES.getlist("photos")
        if not files:
            return Response({"detail": "Ajoutez au moins un document ou une photo."}, status=400)
        kind = request.data.get("kind") or InspectionAttachment.Kind.DOCUMENT
        if kind not in dict(InspectionAttachment.Kind.choices):
            return Response({"kind": "Type de pièce jointe invalide."}, status=400)
        created = []
        for uploaded in files:
            created.append(InspectionAttachment.objects.create(
                inspection=inspection,
                file=uploaded,
                kind=kind,
                caption=request.data.get("caption", ""),
                uploaded_by=request.user,
            ))
        audit(request, "inspection.attachment_upload", f"Visite #{inspection.pk} · {len(created)} pièce(s)")
        return Response(InspectionAttachmentSerializer(created, many=True, context={"request": request}).data, status=201)

    @action(detail=True, methods=["delete"], url_path=r"attachments/(?P<attachment_id>[^/.]+)")
    def delete_attachment(self, request, pk=None, attachment_id=None):
        inspection = self.get_object()
        attachment = get_object_or_404(InspectionAttachment, pk=attachment_id, inspection=inspection)
        attachment.delete()
        audit(request, "inspection.attachment_delete", f"Visite #{inspection.pk} · pièce #{attachment_id}")
        return Response(status=204)


class SparePartViewSet(viewsets.ModelViewSet):
    queryset = SparePart.objects.all()
    serializer_class = SparePartSerializer
    permission_classes = [IsManagerRole]

    def get_queryset(self):
        user = self.request.user
        queryset = SparePart.objects.select_related("owner", "created_by").all()
        if user.role == User.Role.ADMIN:
            scoped = queryset
        elif user.role == User.Role.AGENCE:
            scoped = queryset.filter(owner=user)
        else:
            return queryset.none()
        queryset = scoped
        search = (self.request.query_params.get("search") or "").strip()
        if search:
            queryset = queryset.filter(
                Q(name__icontains=search) | Q(reference__icontains=search)
                | Q(category__icontains=search) | Q(description__icontains=search)
                | Q(supplier__icontains=search)
            )
        category = self.request.query_params.get("category")
        if category:
            queryset = queryset.filter(category__icontains=category)
        if self.request.query_params.get("low_stock") in ("true", "1", "yes"):
            # Field-to-field comparisons are evaluated by `is_low_stock` after real DB read;
            # SQLite filter uses a Q only when available; result filtering preserves exact rule.
            pass
        return queryset.order_by("name", "reference")

    def list(self, request, *args, **kwargs):
        queryset = self.filter_queryset(self.get_queryset())
        low_stock = request.query_params.get("low_stock") in ("true", "1", "yes")
        if low_stock:
            queryset = [part for part in queryset if part.is_low_stock]
            serializer = self.get_serializer(queryset, many=True)
            return Response(serializer.data)
        page = self.paginate_queryset(queryset)
        if page is not None:
            serializer = self.get_serializer(page, many=True)
            return self.get_paginated_response(serializer.data)
        serializer = self.get_serializer(queryset, many=True)
        return Response(serializer.data)

    def perform_create(self, serializer):
        owner = self.request.user if self.request.user.role == User.Role.AGENCE else None
        # AGENCE stock always belongs to the agency; ADMIN can create global parts.
        instance = serializer.save(owner=owner, created_by=self.request.user)
        audit(self.request, "part.create", f"Pièce #{instance.pk} · {instance.name}")
        self.notify_low_stock(instance)

    def perform_update(self, serializer):
        instance = serializer.save()
        audit(self.request, "part.update", f"Pièce #{instance.pk} · {instance.name}")
        self.notify_low_stock(instance)

    def perform_destroy(self, instance):
        target = f"Pièce #{instance.pk} · {instance.name}"
        instance.delete()
        audit(self.request, "part.delete", target)

    def notify_low_stock(self, part):
        if part.is_low_stock:
            notify_technical(
                event_key=f"part:{part.pk}:low-stock",
                event_type="technical.low_stock",
                title="Stock de pièces faible",
                body=f"{part.name} — disponible {part.quantity_available}, minimum {part.quantity_minimum}.",
                user=part.owner,
            )

    @action(detail=True, methods=["post"], url_path="stock-in")
    def stock_in_action(self, request, pk=None):
        part = self.get_object()
        try:
            movement = stock_in(
                part_id=part.pk,
                quantity=request.data.get("quantity"),
                user=request.user,
                unit_cost=request.data.get("unit_cost"),
                reference=request.data.get("reference", ""),
                note=request.data.get("note", ""),
                vehicle_id=request.data.get("vehicle_id"),
            )
        except (DjangoValidationError, ValueError) as exc:
            raise to_validation(exc) from exc
        audit(request, "stock.in", f"Pièce #{part.pk} · +{movement.quantity} · {part.name}")
        return Response(StockMovementSerializer(movement, context={"request": request}).data, status=201)

    @action(detail=True, methods=["post"], url_path="stock-out")
    def stock_out_action(self, request, pk=None):
        part = self.get_object()
        try:
            movement = stock_out(
                part_id=part.pk,
                quantity=request.data.get("quantity"),
                user=request.user,
                reference=request.data.get("reference", ""),
                note=request.data.get("note", ""),
                vehicle_id=request.data.get("vehicle_id"),
                reservation_id=request.data.get("reservation_id"),
                repair_id=request.data.get("repair_id"),
            )
        except (DjangoValidationError, ValueError) as exc:
            raise to_validation(exc) from exc
        audit(request, "stock.out", f"Pièce #{part.pk} · -{movement.quantity} · {part.name}")
        return Response(StockMovementSerializer(movement, context={"request": request}).data, status=201)

    @action(detail=False, methods=["get"], url_path="stock-movements")
    def stock_movements(self, request):
        movements = StockMovement.objects.select_related("part", "vehicle", "created_by", "repair", "reservation").all()
        if request.user.role == User.Role.AGENCE:
            movements = movements.filter(part__owner=request.user)
        elif request.user.role != User.Role.ADMIN:
            return Response([])
        movements = filter_dates(movements, request, "created_at")
        movement_type = request.query_params.get("movement_type")
        if movement_type in dict(StockMovement.MovementType.choices):
            movements = movements.filter(movement_type=movement_type)
        part_id = request.query_params.get("part_id")
        if part_id and part_id.isdigit():
            movements = movements.filter(part_id=int(part_id))
        return Response(StockMovementSerializer(movements, many=True, context={"request": request}).data)

    @action(detail=False, methods=["get"], url_path="low-stock")
    def low_stock(self, request):
        parts = self.get_queryset()
        data = [part for part in parts if part.is_low_stock]
        return Response(SparePartSerializer(data, many=True, context={"request": request}).data)

    @action(detail=False, methods=["get"], url_path="stock-value")
    def stock_value(self, request):
        queryset = self.get_queryset()
        total = sum((part.total_stock_value for part in queryset), Decimal("0.00"))
        return Response({"total_stock_value": str(total.quantize(Decimal("0.01"))), "currency": "DT"})


class RepairViewSet(ScopedVehicleViewSet):
    queryset = Repair.objects.all()
    serializer_class = RepairSerializer
    audit_prefix = "repair"

    def scoped_queryset(self):
        return Repair.objects.select_related("vehicle", "vehicle__owner", "accident", "created_by").prefetch_related("parts_used__part", "attachments").all()

    def get_queryset(self):
        queryset = super().get_queryset()
        queryset = filter_vehicle(queryset, self.request)
        queryset = filter_dates(queryset, self.request, "declared_at")
        status_filter = self.request.query_params.get("status")
        if status_filter:
            queryset = queryset.filter(status=status_filter)
        severity = self.request.query_params.get("severity")
        if severity:
            queryset = queryset.filter(severity=severity)
        if self.request.query_params.get("is_vehicle_immobilized") in ("true", "1", "yes"):
            queryset = queryset.filter(is_vehicle_immobilized=True)
        search = (self.request.query_params.get("search") or "").strip()
        if search:
            queryset = queryset.filter(
                Q(vehicle__brand__icontains=search) | Q(vehicle__model__icontains=search)
                | Q(repair_type__icontains=search) | Q(description__icontains=search)
                | Q(garage__icontains=search) | Q(mechanic__icontains=search)
            )
        return queryset.order_by("-declared_at", "-id")

    def target(self, instance):
        return f"Panne / réparation #{instance.pk} · {instance.vehicle.full_name} · {instance.repair_type}"

    def perform_create(self, serializer):
        vehicle = serializer.validated_data.get("vehicle")
        if not vehicle or not can_manage_vehicle(self.request.user, vehicle):
            raise PermissionDenied("Véhicule non autorisé.")
        instance = serializer.save(created_by=self.request.user)
        audit(self.request, "repair.create", self.target(instance))
        notify_technical(
            event_key=f"repair:{instance.pk}:created",
            event_type="technical.repair_created",
            title="Nouveau dossier de panne",
            body=f"{instance.vehicle.full_name} — {instance.repair_type or instance.description[:80]}.",
            vehicle=instance.vehicle,
            user=instance.vehicle.owner,
        )
    def perform_update(self, serializer):
        previous_status = serializer.instance.status if serializer.instance else None
        instance = serializer.save()
        audit(self.request, "repair.update", self.target(instance))
        if instance.status in (Repair.Status.REPAIRED, Repair.Status.CLOSED) and previous_status not in (Repair.Status.REPAIRED, Repair.Status.CLOSED):
            instance.repair_finished_at = instance.repair_finished_at or timezone.localdate()
            instance.save(update_fields=["repair_finished_at", "updated_at"])
            notify_technical(
                event_key=f"repair:{instance.pk}:repaired",
                event_type="technical.repair_completed",
                title="Réparation terminée",
                body=f"{instance.vehicle.full_name} — {instance.repair_type or 'Panne'} terminée.",
                vehicle=instance.vehicle,
                user=instance.vehicle.owner,
            )
    @action(detail=True, methods=["post"], url_path="add-part")
    def add_part(self, request, pk=None):
        repair = self.get_object()
        reservation_id = request.data.get("reservation") or request.data.get("reservation_id")
        try:
            usage = add_repair_part(
                repair_id=repair.pk,
                part_id=request.data.get("part"),
                quantity=request.data.get("quantity"),
                user=request.user,
                note=request.data.get("note", ""),
                reservation_id=reservation_id,
            )
        except (DjangoValidationError, ValueError) as exc:
            raise to_validation(exc) from exc
        audit(request, "repair.part_add", f"Réparation #{repair.pk} · pièce {usage.part.name} +{usage.quantity}")
        return Response(RepairSerializer(usage.repair, context={"request": request}).data)

    @action(detail=True, methods=["post"], url_path="assign-garage")
    def assign_garage(self, request, pk=None):
        repair = self.get_object()
        repair.garage = request.data.get("garage", repair.garage)
        repair.mechanic = request.data.get("mechanic", repair.mechanic)
        repair.save(update_fields=["garage", "mechanic", "updated_at"])
        audit(request, "repair.assign_garage", f"Réparation #{repair.pk} · {repair.garage} · {repair.mechanic}")
        return Response(RepairSerializer(repair, context={"request": request}).data)

    def reservation_conflicts(self, vehicle):
        reservations = Reservation.objects.filter(
            vehicle=vehicle,
            status__in=Reservation.BLOCKING_STATUSES,
        ).order_by("start_date", "id")
        start = self.request.query_params.get("start_date")
        end = self.request.query_params.get("end_date")
        if start and end:
            reservations = reservations.filter(start_date__lt=end, end_date__gt=start)
        return [
            {
                "id": reservation.id,
                "reference": reservation.reference,
                "start_date": reservation.start_date.isoformat(),
                "end_date": reservation.end_date.isoformat(),
                "status": reservation.status,
                "customer_name": reservation.customer_name,
            }
            for reservation in reservations
        ]

    def mark_vehicle_unavailable(self, repair, *, force=False, already_conflicts=False, save_repair=True):
        conflicts = [] if already_conflicts else self.reservation_conflicts(repair.vehicle)
        if conflicts and not force:
            return Response(
                {
                    "detail": "Conflit avec une location confirmée ou en cours. Confirmation administrateur requise.",
                    "requires_confirmation": True,
                    "conflicts": conflicts,
                },
                status=status.HTTP_409_CONFLICT,
            )
        vehicle = repair.vehicle
        vehicle.is_active = False
        vehicle.save(update_fields=["is_active", "updated_at"])
        repair.is_vehicle_immobilized = True
        if save_repair:
            repair.save(update_fields=["is_vehicle_immobilized", "updated_at"])
        audit(
            self.request if hasattr(self, "request") else None,
            "vehicle.immobilized",
            f"Véhicule #{vehicle.id} · {vehicle.full_name} · réparation #{repair.pk}",
        )
        notify_technical(
            event_key=f"vehicle:{vehicle.pk}:immobilized",
            event_type="technical.vehicle_immobilized",
            title="Véhicule immobilisé",
            body=f"{vehicle.full_name} indisponible à la location.",
            vehicle=vehicle,
            user=vehicle.owner,
        )
        return Response(RepairSerializer(repair, context={"request": self.request}).data)

    @action(detail=True, methods=["post"], url_path="mark-unavailable")
    def mark_unavailable(self, request, pk=None):
        repair = self.get_object()
        force = request.data.get("force") is True or request.data.get("force") == "true"
        return self.mark_vehicle_unavailable(repair, force=force)

    @action(detail=True, methods=["post"], url_path="attachments")
    def upload_attachment(self, request, pk=None):
        repair = self.get_object()
        files = request.FILES.getlist("files") or request.FILES.getlist("file") or request.FILES.getlist("photos") or request.FILES.getlist("documents")
        if not files:
            return Response({"detail": "Ajoutez au moins une photo ou un document."}, status=400)
        created = []
        for uploaded in files:
            created.append(RepairAttachment.objects.create(
                repair=repair,
                file=uploaded,
                caption=request.data.get("caption", ""),
                uploaded_by=request.user,
            ))
        audit(request, "repair.attachment_upload", f"Réparation #{repair.pk} · {len(created)} pièce(s)")
        return Response(RepairAttachmentSerializer(created, many=True, context={"request": request}).data, status=201)

    @action(detail=True, methods=["delete"], url_path=r"attachments/(?P<attachment_id>[^/.]+)")
    def delete_attachment(self, request, pk=None, attachment_id=None):
        repair = self.get_object()
        attachment = get_object_or_404(RepairAttachment, pk=attachment_id, repair=repair)
        attachment.delete()
        audit(request, "repair.attachment_delete", f"Réparation #{repair.pk} · pièce #{attachment_id}")
        return Response(status=204)


class AccidentViewSet(ScopedVehicleViewSet):
    queryset = Accident.objects.all()
    serializer_class = AccidentSerializer
    audit_prefix = "accident"

    def scoped_queryset(self):
        return Accident.objects.select_related("vehicle", "vehicle__owner", "created_by").prefetch_related("attachments", "repairs").all()

    def get_queryset(self):
        queryset = super().get_queryset()
        queryset = filter_dates(queryset, self.request, "occurred_at")
        queryset = filter_vehicle(queryset, self.request)
        status_filter = self.request.query_params.get("status")
        if status_filter:
            queryset = queryset.filter(status=status_filter)
        severity = self.request.query_params.get("severity") or self.request.query_params.get("damage_level")
        if severity:
            queryset = queryset.filter(damage_level=severity)
        search = (self.request.query_params.get("search") or "").strip()
        if search:
            queryset = queryset.filter(
                Q(vehicle__brand__icontains=search) | Q(vehicle__model__icontains=search)
                | Q(location__icontains=search) | Q(circumstances__icontains=search)
                | Q(driver__icontains=search) | Q(third_parties__icontains=search)
                | Q(insurance__icontains=search) | Q(claim_number__icontains=search)
            )
        return queryset.order_by("-occurred_at", "-id")

    def target(self, instance):
        return f"Accident #{instance.pk} · {instance.vehicle.full_name} · {instance.location}"

    def perform_create(self, serializer):
        vehicle = serializer.validated_data.get("vehicle")
        if not vehicle or not can_manage_vehicle(self.request.user, vehicle):
            raise PermissionDenied("Véhicule non autorisé.")
        instance = serializer.save(created_by=self.request.user)
        audit(self.request, "accident.create", self.target(instance))
        notify_technical(
            event_key=f"accident:{instance.pk}:declared",
            event_type="technical.accident_declared",
            title="Accident déclaré",
            body=f"{instance.vehicle.full_name} — {instance.location or 'lieu non renseigné'}.",
            vehicle=instance.vehicle,
            user=instance.vehicle.owner,
        )

    def perform_update(self, serializer):
        instance = serializer.save()
        audit(self.request, "accident.update", self.target(instance))

    @action(detail=True, methods=["post"], url_path="attachments")
    def upload_attachment(self, request, pk=None):
        accident = self.get_object()
        files = request.FILES.getlist("files") or request.FILES.getlist("file") or request.FILES.getlist("photos") or request.FILES.getlist("documents")
        if not files:
            return Response({"detail": "Ajoutez au moins une photo ou un document."}, status=400)
        kind = request.data.get("kind") or AccidentAttachment.Kind.DOCUMENT
        if kind not in dict(AccidentAttachment.Kind.choices):
            return Response({"kind": "Type de pièce jointe invalide."}, status=400)
        created = []
        for uploaded in files:
            created.append(AccidentAttachment.objects.create(
                accident=accident,
                file=uploaded,
                kind=kind,
                caption=request.data.get("caption", ""),
                uploaded_by=request.user,
            ))
        audit(request, "accident.attachment_upload", f"Accident #{accident.pk} · {len(created)} pièce(s)")
        return Response(AccidentAttachmentSerializer(created, many=True, context={"request": request}).data, status=201)

    @action(detail=True, methods=["delete"], url_path=r"attachments/(?P<attachment_id>[^/.]+)")
    def delete_attachment(self, request, pk=None, attachment_id=None):
        accident = self.get_object()
        attachment = get_object_or_404(AccidentAttachment, pk=attachment_id, accident=accident)
        attachment.delete()
        audit(request, "accident.attachment_delete", f"Accident #{accident.pk} · pièce #{attachment_id}")
        return Response(status=204)


class TechnicalDashboardView(APIView):
    permission_classes = [IsManagerRole]

    def get(self, request):
        return Response(technical_dashboard(request.user))


class TechnicalReportsView(APIView):
    permission_classes = [IsManagerRole]

    def get(self, request):
        data = technical_dashboard(request.user)
        return Response(
            {
                "currency": "DT",
                "generated_at": timezone.now().isoformat(),
                "monthly": data["monthly"],
                "by_vehicle": data["by_vehicle"],
                "fuel": data["fuel"],
                "consumption": data["consumption"],
                "expenses": {
                    "fuel": data["fuel_expenses"],
                    "repairs": data["repair_expenses"],
                    "accidents": data["accident_expenses"],
                    "total": data["technical_expenses_total"],
                },
                "inspection_alerts": data["inspections_expired"] + data["inspections_expiring"],
                "parts_low_stock": data["parts_low_stock"],
                "accidents_open": data["accidents_open"],
                "repairs_in_progress": data["repairs_in_progress"],
            }
        )
