from django.db import models

from accounts.models import User
from reservations.models import Reservation


class Notification(models.Model):
    """Simple in-app notification. user=None means the agency admin inbox."""

    user = models.ForeignKey(
        User,
        related_name="notifications",
        on_delete=models.CASCADE,
        null=True,
        blank=True,
    )
    reservation = models.ForeignKey(
        Reservation,
        related_name="notifications",
        on_delete=models.CASCADE,
        null=True,
        blank=True,
    )
    title = models.CharField(max_length=150)
    body = models.TextField(blank=True)
    is_read = models.BooleanField(default=False)
    event_key = models.CharField(max_length=255, null=True, blank=True, unique=True, db_index=True)
    event_type = models.CharField(max_length=80, blank=True, db_index=True)
    created_at = models.DateTimeField(auto_now_add=True)

    class Meta:
        ordering = ["-created_at"]

    def __str__(self):
        target = self.user.display_name if self.user else "Agence"
        return f"{self.title} -> {target}"
