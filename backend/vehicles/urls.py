from django.urls import path
from rest_framework.routers import DefaultRouter

from .views import VehicleViewSet

router = DefaultRouter()
router.register("vehicles", VehicleViewSet, basename="vehicle")

# Explicit admin namespace used by the Android application (same viewset,
# permissions are still enforced server-side by IsAdminRole).
admin_vehicle_list = VehicleViewSet.as_view({"post": "create"})
admin_vehicle_detail = VehicleViewSet.as_view(
    {
        "get": "retrieve",
        "put": "update",
        "patch": "partial_update",
        "delete": "destroy",
    }
)
admin_vehicle_images = VehicleViewSet.as_view({"post": "upload_images"})
admin_vehicle_image_detail = VehicleViewSet.as_view({"delete": "delete_image"})

urlpatterns = router.urls + [
    path("admin/vehicles/", admin_vehicle_list, name="admin-vehicle-list"),
    path("admin/vehicles/<int:pk>/", admin_vehicle_detail, name="admin-vehicle-detail"),
    path(
        "admin/vehicles/<int:pk>/images/",
        admin_vehicle_images,
        name="admin-vehicle-images",
    ),
    path(
        "admin/vehicles/<int:pk>/images/<int:image_id>/",
        admin_vehicle_image_detail,
        name="admin-vehicle-image-detail",
    ),
]
