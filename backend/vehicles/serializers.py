from django.core.exceptions import ValidationError as DjangoValidationError
from rest_framework import serializers

from .models import Vehicle, VehicleImage
from .services import is_vehicle_available, parse_period, today_period


class VehicleImageSerializer(serializers.ModelSerializer):
    image = serializers.SerializerMethodField()

    class Meta:
        model = VehicleImage
        fields = ["id", "image", "caption", "is_primary", "uploaded_at"]

    def get_image(self, obj):
        if not obj.image:
            return None
        request = self.context.get("request")
        url = obj.image.url
        return request.build_absolute_uri(url) if request else url


class VehicleSerializer(serializers.ModelSerializer):
    images = VehicleImageSerializer(many=True, read_only=True)
    full_name = serializers.CharField(read_only=True)
    category_display = serializers.CharField(source="get_category_display", read_only=True)
    transmission_display = serializers.CharField(
        source="get_transmission_display", read_only=True
    )
    fuel_display = serializers.CharField(source="get_fuel_display", read_only=True)
    is_available_now = serializers.SerializerMethodField()
    available_for_period = serializers.SerializerMethodField()
    owner = serializers.PrimaryKeyRelatedField(read_only=True)
    owner_name = serializers.CharField(source="owner.username", read_only=True, default="")

    class Meta:
        model = Vehicle
        fields = [
            "id",
            "brand",
            "model",
            "full_name",
            "category",
            "category_display",
            "daily_price",
            "transmission",
            "transmission_display",
            "fuel",
            "fuel_display",
            "seats",
            "description",
            "is_active",
            "is_archived",
            "images",
            "owner",
            "owner_name",
            "is_available_now",
            "available_for_period",
            "created_at",
        ]

    def get_is_available_now(self, obj):
        start, end = today_period()
        return is_vehicle_available(obj, start, end)

    def get_available_for_period(self, obj):
        data = self.context.get("query_params") or {}
        if not data.get("start_date") or not data.get("end_date"):
            return None
        try:
            start, end = parse_period(data)
        except (DjangoValidationError, serializers.ValidationError):
            return None
        return is_vehicle_available(obj, start, end)


class VehicleWriteSerializer(serializers.ModelSerializer):
    class Meta:
        model = Vehicle
        fields = [
            "brand",
            "model",
            "category",
            "daily_price",
            "transmission",
            "fuel",
            "seats",
            "description",
            "is_active",
            "is_archived",
        ]

    def validate_daily_price(self, value):
        if value <= 0:
            raise serializers.ValidationError("Le tarif journalier doit être supérieur à 0.")
        return value

    def validate_seats(self, value):
        if not 2 <= value <= 9:
            raise serializers.ValidationError("Le nombre de places doit être entre 2 et 9.")
        return value
