from django.contrib.auth.models import AbstractUser
from django.db import models


class AuditLog(models.Model):
    """Real administrative / reservation event; never seeded with fake history."""

    actor = models.ForeignKey(
        "User",
        null=True,
        blank=True,
        on_delete=models.SET_NULL,
        related_name="audit_logs",
    )
    actor_name = models.CharField(max_length=150, blank=True)
    action = models.CharField(max_length=80, db_index=True)
    target = models.CharField(max_length=500, blank=True)
    ip_address = models.GenericIPAddressField(null=True, blank=True)
    created_at = models.DateTimeField(auto_now_add=True, db_index=True)

    class Meta:
        ordering = ["-created_at", "-id"]

    def __str__(self):
        return f"{self.created_at:%Y-%m-%d %H:%M} {self.actor_name} {self.action}"


class User(AbstractUser):
    """Application user. The role is never accepted from mobile clients."""

    class Role(models.TextChoices):
        CLIENT = "CLIENT", "Client"
        ADMIN = "ADMIN", "Administrateur"
        AGENCE = "AGENCE", "Agence"

    role = models.CharField(
        max_length=10,
        choices=Role.choices,
        default=Role.CLIENT,
        db_index=True,
    )
    email = models.EmailField(unique=True)
    phone = models.CharField(max_length=30, blank=True)
    suspended_reason = models.CharField(max_length=500, blank=True)
    suspended_at = models.DateTimeField(null=True, blank=True)
    created_at = models.DateTimeField(auto_now_add=True)
    updated_at = models.DateTimeField(auto_now=True)

    @property
    def display_name(self):
        return (self.get_full_name() or self.username).strip()

    def __str__(self):
        return f"{self.username} ({self.get_role_display()})"
