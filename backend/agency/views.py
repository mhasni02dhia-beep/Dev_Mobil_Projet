from rest_framework.permissions import AllowAny
from rest_framework.response import Response
from rest_framework.views import APIView

from accounts.audit import record_audit
from accounts.permissions import IsAdminRole

from .models import AgencySettings
from .serializers import AgencySettingsSerializer


class AgencySettingsView(APIView):
    """Public read for clients, admin-only write for the agency."""

    def get_permissions(self):
        if self.request.method in ("PUT", "PATCH"):
            return [IsAdminRole()]
        return [AllowAny()]

    def get(self, request):
        return Response(AgencySettingsSerializer(AgencySettings.get_instance()).data)

    def put(self, request):
        return self._update(request, partial=False)

    def patch(self, request):
        return self._update(request, partial=True)

    def _update(self, request, partial):
        instance = AgencySettings.get_instance()
        serializer = AgencySettingsSerializer(
            instance, data=request.data, partial=partial
        )
        serializer.is_valid(raise_exception=True)
        serializer.save()
        record_audit(request, "agency.settings", target=instance.name)
        return Response(serializer.data)
