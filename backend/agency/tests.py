from django.test import TestCase
from rest_framework import status
from rest_framework.test import APIClient

from accounts.models import User

from .models import AgencySettings


class AgencySettingsTests(TestCase):
    def setUp(self):
        self.api = APIClient()
        self.settings = AgencySettings.get_instance()

    def test_public_read_returns_empty_conditions_and_tnd(self):
        response = self.api.get("/api/agency/settings/")
        self.assertEqual(response.status_code, status.HTTP_200_OK)
        self.assertEqual(response.data["conditions_text"], "")
        self.assertEqual(response.data["currency"], "TND")
        self.assertEqual(response.data["currency_symbol"], "DT")

    def test_client_cannot_edit_settings(self):
        client = User.objects.create_user(
            username="client.agency",
            email="client.agency@rentgo.local",
            password="Client@1234",
        )
        self.api.force_authenticate(client)
        response = self.api.patch(
            "/api/agency/settings/",
            {"conditions_text": "Conditions du client"},
            format="json",
        )
        self.assertEqual(response.status_code, status.HTTP_403_FORBIDDEN)

    def test_admin_can_edit_settings(self):
        admin = User.objects.create_user(
            username="admin.agency",
            email="admin.agency@rentgo.local",
            password="Admin@1234",
            role=User.Role.ADMIN,
        )
        self.api.force_authenticate(admin)
        response = self.api.patch(
            "/api/agency/settings/",
            {
                "name": "Agence Test",
                "phone": "+216 21 111 111",
                "whatsapp": "+216 21 111 111",
                "governorate": "Sfax",
                "city": "Sfax",
                "conditions_text": "Texte saisi par l'agence.",
            },
            format="json",
        )
        self.assertEqual(response.status_code, status.HTTP_200_OK)
        self.settings.refresh_from_db()
        self.assertEqual(self.settings.name, "Agence Test")
        self.assertEqual(self.settings.conditions_text, "Texte saisi par l'agence.")
