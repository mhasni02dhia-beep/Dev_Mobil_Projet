from django.urls import path

from .views import AgencySettingsView

urlpatterns = [
    path("agency/settings/", AgencySettingsView.as_view(), name="agency-settings"),
]
