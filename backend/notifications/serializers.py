from rest_framework import serializers

from .models import Notification


class NotificationSerializer(serializers.ModelSerializer):
    reservation_id = serializers.IntegerField(source="reservation.id", read_only=True)

    class Meta:
        model = Notification
        fields = ["id", "title", "body", "is_read", "reservation_id", "created_at"]
        read_only_fields = fields
