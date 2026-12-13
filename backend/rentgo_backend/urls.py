from django.conf import settings
from django.conf.urls.static import static
from django.contrib import admin
from django.http import JsonResponse
from django.urls import include, path

from accounts.views import (
    AdminAccountsView,
    AdminClientsView,
    AdminLogsView,
    AdminReactivateAccountView,
    AdminSuspendAccountView,
)


def health(_request):
    """Simple liveness probe for dev harnesses; no application state touched."""
    return JsonResponse({"status": "ok"})


urlpatterns = [
    path("health", health),
    path("admin/", admin.site.urls),
    path("api/accounts/", include("accounts.urls")),
    path("api/admin/accounts/", AdminAccountsView.as_view(), name="admin-accounts"),
    path("api/admin/accounts/<int:pk>/suspend/", AdminSuspendAccountView.as_view(), name="admin-account-suspend"),
    path("api/admin/accounts/<int:pk>/reactivate/", AdminReactivateAccountView.as_view(), name="admin-account-reactivate"),
    path("api/admin/clients/", AdminClientsView.as_view(), name="admin-clients"),
    path("api/admin/logs/", AdminLogsView.as_view(), name="admin-logs"),
    path("api/", include("vehicles.urls")),
    path("api/", include("reservations.urls")),
    path("api/", include("rentals.urls")),
    path("api/", include("notifications.urls")),
    path("api/", include("agency.urls")),
    path("api/", include("technical_maintenance.urls")),
]

if settings.DEBUG:
    urlpatterns += static(settings.MEDIA_URL, document_root=settings.MEDIA_ROOT)
