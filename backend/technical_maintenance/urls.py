from django.urls import path
from rest_framework.routers import DefaultRouter

from .views import (
    AccidentViewSet,
    FuelRecordViewSet,
    RepairViewSet,
    SparePartViewSet,
    TechnicalDashboardView,
    TechnicalInspectionViewSet,
    TechnicalReportsView,
)

router = DefaultRouter()
router.register("admin/technical/fuel", FuelRecordViewSet, basename="technical-fuel")
router.register("admin/technical/inspections", TechnicalInspectionViewSet, basename="technical-inspection")
router.register("admin/technical/parts", SparePartViewSet, basename="technical-part")
router.register("admin/technical/repairs", RepairViewSet, basename="technical-repair")
router.register("admin/technical/accidents", AccidentViewSet, basename="technical-accident")

urlpatterns = [
    path("admin/technical-dashboard/", TechnicalDashboardView.as_view(), name="technical-dashboard"),
    path("admin/technical-reports/", TechnicalReportsView.as_view(), name="technical-reports"),
] + router.urls
