from django.urls import path
from rest_framework.routers import DefaultRouter

from .views import AdminDashboardView, AdminReservationViewSet, ReservationViewSet

router = DefaultRouter()
router.register("reservations", ReservationViewSet, basename="reservation")
router.register(
    "admin/reservations", AdminReservationViewSet, basename="admin-reservation"
)

urlpatterns = router.urls + [
    path("admin/dashboard/", AdminDashboardView.as_view(), name="admin-dashboard"),
]
