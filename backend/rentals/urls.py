from django.urls import path
from rest_framework.routers import DefaultRouter

from .views import (
    AdminRentalViewSet,
    AdminTransactionViewSet,
    MyRentalsView,
    ReturnRentalView,
    StartRentalView,
)

router = DefaultRouter()
router.register("admin/rentals", AdminRentalViewSet, basename="admin-rental")
router.register("admin/transactions", AdminTransactionViewSet, basename="admin-transaction")

urlpatterns = [
    path(
        "admin/reservations/<int:reservation_id>/start-rental/",
        StartRentalView.as_view(),
        name="start-rental",
    ),
    path(
        "admin/rentals/<int:rental_id>/return/",
        ReturnRentalView.as_view(),
        name="return-rental",
    ),
    path("rentals/mine/", MyRentalsView.as_view(), name="my-rentals"),
] + router.urls
