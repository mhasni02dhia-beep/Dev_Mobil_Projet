from rest_framework import serializers

from .models import AgencySettings


class AgencySettingsSerializer(serializers.ModelSerializer):
    class Meta:
        model = AgencySettings
        fields = [
            "id",
            "name",
            "phone",
            "whatsapp",
            "email",
            "address",
            "governorate",
            "city",
            "region",
            "conditions_text",
            "currency",
            "currency_symbol",
            "updated_at",
        ]
        read_only_fields = ["id", "currency", "currency_symbol", "updated_at"]
