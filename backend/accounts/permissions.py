from rest_framework.permissions import BasePermission

from .models import User


class IsAdminRole(BasePermission):
    """Server-side role check. The mobile client never sends its role."""

    message = "Accès réservé à l'administrateur de l'agence."

    def has_permission(self, request, view):
        user = request.user
        return bool(
            user
            and user.is_authenticated
            and user.is_active
            and user.role == User.Role.ADMIN
        )


class IsManagerRole(BasePermission):
    """Admin + agency access; object-level ownership is checked per vehicle."""

    message = "Accès réservé à l'administration de l'agence."

    def has_permission(self, request, view):
        user = request.user
        return bool(
            user
            and user.is_authenticated
            and user.is_active
            and user.role in (User.Role.ADMIN, User.Role.AGENCE)
        )


def can_manage_vehicle(user, vehicle):
    if not user or not user.is_authenticated or not user.is_active:
        return False
    if user.role == User.Role.ADMIN:
        return True
    return bool(user.role == User.Role.AGENCE and vehicle.owner_id == user.pk)


def can_manage_reservation(user, reservation):
    return can_manage_vehicle(user, reservation.vehicle)
