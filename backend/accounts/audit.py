"""Small helper for writing real audit events. Never called with fabricated data."""
from .models import AuditLog


def client_ip(request):
    if request is None:
        return None
    forwarded = request.META.get("HTTP_X_FORWARDED_FOR", "")
    if forwarded:
        ip = forwarded.split(",")[0].strip()
        return ip or None
    return request.META.get("REMOTE_ADDR") or None


def record_audit(request, action, target="", *, actor=None, ip_address=None):
    """Create an `AuditLog`; `target` should describe a real affected object."""
    if actor is None:
        actor = getattr(request, "user", None)
    if not getattr(actor, "is_authenticated", False):
        actor = None
    actor_name = getattr(actor, "username", "") or ""
    return AuditLog.objects.create(
        actor=actor,
        actor_name=actor_name,
        action=action,
        target=target or "",
        ip_address=ip_address if ip_address is not None else client_ip(request),
    )
