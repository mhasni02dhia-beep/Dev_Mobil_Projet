from rest_framework import serializers

from reservations.models import Reservation
from vehicles.models import Vehicle

from .models import InternalTransaction, Rental


class RentalVehicleSerializer(serializers.ModelSerializer):
    full_name = serializers.CharField(read_only=True)

    class Meta:
        model = Vehicle
        fields = ["id", "full_name", "brand", "model"]


class RentalSerializer(serializers.ModelSerializer):
    vehicle = RentalVehicleSerializer(read_only=True)
    status_display = serializers.CharField(source="get_status_display", read_only=True)
    customer_name = serializers.CharField(source="reservation.customer_name", read_only=True)
    customer_phone = serializers.CharField(source="reservation.customer_phone", read_only=True)
    reservation_start = serializers.DateField(source="reservation.start_date", read_only=True)
    reservation_end = serializers.DateField(source="reservation.end_date", read_only=True)

    class Meta:
        model = Rental
        fields = [
            "id",
            "reservation",
            "vehicle",
            "customer_name",
            "customer_phone",
            "reservation_start",
            "reservation_end",
            "pickup_date",
            "return_date",
            "status",
            "status_display",
            "notes",
            "created_at",
            "updated_at",
        ]
        read_only_fields = fields


class InternalTransactionSerializer(serializers.ModelSerializer):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        if self.instance is not None:
            self.fields["reservation"].read_only = True

    reservation_reference = serializers.CharField(source="reservation.reference", read_only=True)
    customer_name = serializers.CharField(source="reservation.customer_name", read_only=True)
    vehicle_name = serializers.CharField(source="reservation.vehicle.full_name", read_only=True)
    reservation_total = serializers.DecimalField(
        source="reservation.total_price", max_digits=12, decimal_places=2, read_only=True
    )
    reservation_start = serializers.DateField(source="reservation.start_date", read_only=True)
    reservation_end = serializers.DateField(source="reservation.end_date", read_only=True)
    method_display = serializers.CharField(source="get_method_display", read_only=True)
    status_display = serializers.CharField(source="get_status_display", read_only=True)
    recorded_by_name = serializers.CharField(source="recorded_by.username", read_only=True, default="")

    class Meta:
        model = InternalTransaction
        fields = [
            "id",
            "reservation",
            "reservation_reference",
            "customer_name",
            "vehicle_name",
            "reservation_total",
            "reservation_start",
            "reservation_end",
            "amount",
            "method",
            "method_display",
            "status",
            "status_display",
            "note",
            "recorded_by",
            "recorded_by_name",
            "created_at",
            "updated_at",
        ]
        read_only_fields = [
            "id", "reservation_reference", "customer_name", "vehicle_name",
            "reservation_total", "reservation_start", "reservation_end",
            "method_display", "status_display", "recorded_by", "recorded_by_name",
            "created_at", "updated_at",
        ]
