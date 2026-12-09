from django.core.exceptions import ValidationError as DjangoValidationError
from rest_framework import serializers

from accounts.models import User
from vehicles.models import Vehicle
from vehicles.services import assert_vehicle_available, parse_period

from .models import Reservation
from .services import create_reservation


class VehicleSummarySerializer(serializers.ModelSerializer):
    full_name = serializers.CharField(read_only=True)
    image = serializers.SerializerMethodField()

    class Meta:
        model = Vehicle
        fields = ["id", "full_name", "brand", "model", "daily_price", "image"]

    def get_image(self, obj):
        image = obj.images.first()
        if not image or not image.image:
            return None
        request = self.context.get("request")
        return request.build_absolute_uri(image.image.url) if request else image.image.url


class ReservationSerializer(serializers.ModelSerializer):
    vehicle = VehicleSummarySerializer(read_only=True)
    vehicle_id = serializers.IntegerField(source="vehicle.id", read_only=True)
    status_display = serializers.CharField(source="get_status_display", read_only=True)
    duration_days = serializers.IntegerField(read_only=True)
    customer_name = serializers.CharField(read_only=True)
    customer_phone = serializers.CharField(read_only=True)
    customer_email = serializers.CharField(read_only=True)
    can_cancel = serializers.SerializerMethodField()
    rental_id = serializers.SerializerMethodField()

    class Meta:
        model = Reservation
        fields = [
            "id",
            "vehicle",
            "vehicle_id",
            "start_date",
            "end_date",
            "pickup_time",
            "return_time",
            "duration_days",
            "daily_rate_snapshot",
            "total_price",
            "status",
            "status_display",
            "customer_name",
            "customer_phone",
            "customer_email",
            "pickup_governorate",
            "pickup_city",
            "reference",
            "admin_note",
            "customer_note",
            "expires_at",
            "can_cancel",
            "rental_id",
            "created_at",
            "updated_at",
        ]
        read_only_fields = fields

    def get_rental_id(self, obj):
        rental = getattr(obj, "rental", None)
        return rental.id if rental else None

    def get_can_cancel(self, obj):
        from django.utils import timezone

        if obj.status not in (Reservation.Status.PENDING, Reservation.Status.CONFIRMED):
            return False
        if obj.status == Reservation.Status.CONFIRMED:
            return (obj.start_date - timezone.localdate()).days >= 1
        return True


class ReservationCreateSerializer(serializers.Serializer):
    vehicle_id = serializers.IntegerField()
    start_date = serializers.DateField()
    end_date = serializers.DateField()
    guest_name = serializers.CharField(max_length=120, required=False, allow_blank=True)
    guest_phone = serializers.CharField(max_length=30, required=False, allow_blank=True)
    guest_email = serializers.EmailField(required=False, allow_blank=True)
    customer_note = serializers.CharField(required=False, allow_blank=True, default="")
    pickup_governorate = serializers.CharField(
        max_length=80, required=False, allow_blank=True, default=""
    )
    pickup_city = serializers.CharField(
        max_length=80, required=False, allow_blank=True, default=""
    )
    pickup_time = serializers.TimeField(required=False, allow_null=True)
    return_time = serializers.TimeField(required=False, allow_null=True)

    def validate(self, attrs):
        try:
            start, end = parse_period(
                {"start_date": attrs["start_date"], "end_date": attrs["end_date"]}
            )
        except DjangoValidationError as exc:
            raise serializers.ValidationError(exc.message_dict)
        attrs["start_date"] = start
        attrs["end_date"] = end

        vehicle = Vehicle.objects.filter(
            pk=attrs["vehicle_id"], is_active=True, is_archived=False
        ).first()
        if not vehicle:
            raise serializers.ValidationError(
                {"vehicle_id": "Véhicule introuvable ou indisponible."}
            )
        attrs["vehicle"] = vehicle

        request = self.context.get("request")
        user = request.user if request and request.user.is_authenticated else None
        if not user:
            if not (attrs.get("guest_name") or "").strip():
                raise serializers.ValidationError(
                    {"guest_name": "Le nom est obligatoire pour une demande invitée."}
                )
            if not (attrs.get("guest_phone") or "").strip():
                raise serializers.ValidationError(
                    {"guest_phone": "Le téléphone est obligatoire pour une demande invitée."}
                )
            if not (attrs.get("guest_email") or "").strip():
                raise serializers.ValidationError(
                    {"guest_email": "L'email est obligatoire pour une demande invitée."}
                )
        attrs["user"] = user

        try:
            assert_vehicle_available(vehicle, start, end)
        except DjangoValidationError as exc:
            raise serializers.ValidationError(exc.message_dict)
        return attrs

    def create(self, validated_data):
        return create_reservation(
            vehicle=validated_data["vehicle"],
            start=validated_data["start_date"],
            end=validated_data["end_date"],
            user=validated_data["user"],
            guest_name=validated_data.get("guest_name", ""),
            guest_phone=validated_data.get("guest_phone", ""),
            guest_email=validated_data.get("guest_email", ""),
            customer_note=validated_data.get("customer_note", ""),
            pickup_governorate=validated_data.get("pickup_governorate", ""),
            pickup_city=validated_data.get("pickup_city", ""),
            pickup_time=validated_data.get("pickup_time"),
            return_time=validated_data.get("return_time"),
        )


class GuestAccessSerializer(serializers.Serializer):
    """Credentials required to read or cancel a reservation without an account."""

    reference = serializers.CharField(max_length=16)
    access_token = serializers.CharField(max_length=200)
