from decimal import Decimal, InvalidOperation

from django.db.models import Q
from django.shortcuts import get_object_or_404
from rest_framework import status, viewsets
from rest_framework.decorators import action
from rest_framework.permissions import AllowAny
from rest_framework.response import Response

from accounts.audit import record_audit
from accounts.models import User
from accounts.permissions import IsAdminRole, IsManagerRole
from reservations.models import Reservation

from .models import Vehicle, VehicleImage
from .serializers import VehicleImageSerializer, VehicleSerializer, VehicleWriteSerializer
from .services import parse_period

WRITE_ACTIONS = {
    "create",
    "update",
    "partial_update",
    "destroy",
    "upload_images",
    "delete_image",
}


class VehicleViewSet(viewsets.ModelViewSet):
    queryset = Vehicle.objects.all()
    serializer_class = VehicleSerializer

    def get_permissions(self):
        if self.action in WRITE_ACTIONS:
            return [IsManagerRole()]
        return [AllowAny()]

    def get_serializer_class(self):
        if self.action in {"create", "update", "partial_update"}:
            return VehicleWriteSerializer
        return VehicleSerializer

    def get_serializer_context(self):
        context = super().get_serializer_context()
        context["query_params"] = self.request.query_params
        return context

    def get_queryset(self):
        queryset = Vehicle.objects.prefetch_related("images").all()
        user = self.request.user
        is_admin = bool(user and user.is_authenticated and user.role == User.Role.ADMIN)
        is_agence = bool(user and user.is_authenticated and user.role == User.Role.AGENCE)
        if is_admin:
            pass
        elif is_agence:
            queryset = queryset.filter(owner=user)
        else:
            queryset = queryset.filter(is_active=True, is_archived=False)

        params = self.request.query_params
        search = (params.get("search") or "").strip()
        if search:
            queryset = queryset.filter(
                Q(brand__icontains=search) | Q(model__icontains=search)
            )

        category = params.get("category")
        if category in dict(Vehicle.Category.choices):
            queryset = queryset.filter(category=category)

        for key, lookup in (("min_price", "daily_price__gte"), ("max_price", "daily_price__lte")):
            raw = params.get(key)
            if raw:
                try:
                    queryset = queryset.filter(**{lookup: Decimal(raw)})
                except (InvalidOperation, TypeError):
                    pass

        if params.get("start_date") and params.get("end_date"):
            try:
                start, end = parse_period(params)
            except Exception:
                pass
            else:
                queryset = queryset.exclude(
                    reservations__status__in=Reservation.BLOCKING_STATUSES,
                    reservations__start_date__lt=end,
                    reservations__end_date__gt=start,
                ).distinct()

        return queryset

    def perform_create(self, serializer):
        owner = self.request.user if self.request.user.role == User.Role.AGENCE else None
        instance = serializer.save(owner=owner)
        record_audit(
            self.request,
            "vehicle.create",
            target=f"Véhicule #{instance.id} · {instance.full_name}",
        )

    def perform_update(self, serializer):
        instance = serializer.save()
        record_audit(
            self.request,
            "vehicle.update",
            target=f"Véhicule #{instance.id} · {instance.full_name}",
        )

    def perform_destroy(self, instance):
        target = f"Véhicule #{instance.id} · {instance.full_name}"
        if instance.reservations.exists():
            # Keep history; permanently deleting only history-free vehicles is safe.
            instance.is_archived = True
            instance.save(update_fields=["is_archived", "updated_at"])
            record_audit(self.request, "vehicle.archive", target=target)
            return
        instance.delete()
        record_audit(self.request, "vehicle.delete", target=target)

    @action(detail=True, methods=["post"], url_path="images")
    def upload_images(self, request, pk=None):
        vehicle = self.get_object()
        files = request.FILES.getlist("images") or request.FILES.getlist("image")
        if not files:
            return Response(
                {"detail": "Ajoutez au moins une photo dans le champ 'images'."},
                status=status.HTTP_400_BAD_REQUEST,
            )
        has_primary = vehicle.images.filter(is_primary=True).exists()
        created = []
        for index, uploaded in enumerate(files):
            created.append(
                VehicleImage.objects.create(
                    vehicle=vehicle,
                    image=uploaded,
                    caption=request.data.get("caption", ""),
                    is_primary=bool(request.data.get("is_primary")) or (
                        not has_primary and index == 0
                    ),
                )
            )
        serializer = VehicleImageSerializer(
            created, many=True, context=self.get_serializer_context()
        )
        record_audit(
            request,
            "photo.upload",
            target=f"Véhicule #{vehicle.id} · {len(created)} photo(s)",
        )
        return Response(serializer.data, status=status.HTTP_201_CREATED)

    @action(detail=True, methods=["delete"], url_path=r"images/(?P<image_id>[^/.]+)")
    def delete_image(self, request, pk=None, image_id=None):
        vehicle = self.get_object()
        image = get_object_or_404(VehicleImage, pk=image_id, vehicle=vehicle)
        image.delete()
        record_audit(
            request,
            "photo.delete",
            target=f"Véhicule #{vehicle.id} · photo #{image_id}",
        )
        return Response(status=status.HTTP_204_NO_CONTENT)
