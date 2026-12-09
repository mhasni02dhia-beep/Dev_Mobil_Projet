from django.contrib.auth.tokens import default_token_generator
from django.test import TestCase, override_settings
from django.utils import timezone
from django.utils.encoding import force_bytes
from django.utils.http import urlsafe_base64_encode
from rest_framework import status
from rest_framework.authtoken.models import Token
from rest_framework.test import APIClient

from .models import AuditLog, User


class PasswordResetTests(TestCase):
    def test_request_is_non_revealing_and_prints_reset_link_in_debug(self):
        user = User.objects.create_user(
            username="reset.client",
            email="reset.client@rentgo.local",
            password="Old@1234",
            role=User.Role.CLIENT,
        )
        api = APIClient()

        # Unknown addresses get exactly the same response.
        unknown = api.post(
            "/api/accounts/password-reset/",
            {"email": "nobody@rentgo.local"},
            format="json",
        )
        self.assertEqual(unknown.status_code, status.HTTP_200_OK)

        with override_settings(DEBUG=True):
            from io import StringIO
            from contextlib import redirect_stdout

            output = StringIO()
            with redirect_stdout(output):
                response = api.post(
                    "/api/accounts/password-reset/",
                    {"email": user.email},
                    format="json",
                )
            self.assertEqual(response.status_code, status.HTTP_200_OK)
            printed = output.getvalue()
            self.assertIn("rentgo://password-reset?uid=", printed)
            self.assertIn("token=", printed)
            self.assertNotIn("Old@1234", printed)
            self.assertNotIn("nobody@rentgo.local", printed)

    def test_confirm_sets_new_password_and_revokes_existing_token(self):
        user = User.objects.create_user(
            username="reset.confirm",
            email="reset.confirm@rentgo.local",
            password="Old@1234",
            role=User.Role.CLIENT,
        )
        token, _ = Token.objects.get_or_create(user=user)
        uid = urlsafe_base64_encode(force_bytes(user.pk))
        reset_token = default_token_generator.make_token(user)
        api = APIClient()

        response = api.post(
            "/api/accounts/password-reset-confirm/",
            {"uid": uid, "token": reset_token, "password": "New@1234"},
            format="json",
        )
        self.assertEqual(response.status_code, status.HTTP_200_OK)
        user.refresh_from_db()
        self.assertTrue(user.check_password("New@1234"))
        self.assertFalse(Token.objects.filter(pk=token.pk).exists())

        replay = api.post(
            "/api/accounts/password-reset-confirm/",
            {"uid": uid, "token": reset_token, "password": "Again@1234"},
            format="json",
        )
        self.assertEqual(replay.status_code, status.HTTP_400_BAD_REQUEST)

    def test_confirm_rejects_invalid_token_short_password_and_bad_uid(self):
        user = User.objects.create_user(
            username="reset.invalid", email="reset.invalid@rentgo.local", password="Old@1234"
        )
        uid = urlsafe_base64_encode(force_bytes(user.pk))
        api = APIClient()
        for payload in [
            {"uid": uid, "token": "wrong", "password": "New@1234"},
            {"uid": uid, "token": "wrong", "password": "short"},
            {"uid": "not-valid", "token": "wrong", "password": "New@1234"},
        ]:
            response = api.post("/api/accounts/password-reset-confirm/", payload, format="json")
            self.assertEqual(response.status_code, status.HTTP_400_BAD_REQUEST)


class AuditLogTests(TestCase):
    def test_admin_logs_filter_and_permissions_with_real_events_only(self):
        admin = User.objects.create_user(
            username="audit.admin", email="audit.admin@rentgo.local",
            password="Admin@1234", role=User.Role.ADMIN
        )
        client = User.objects.create_user(
            username="audit.client", email="audit.client@rentgo.local", password="Client@1234"
        )
        self.assertEqual(AuditLog.objects.count(), 0)

        from .audit import record_audit

        record_audit(None, "account.suspend", target="client X", actor=admin, ip_address="127.0.0.1")
        record_audit(None, "rental.return", target="Location 1", actor=admin, ip_address="127.0.0.1")
        record_audit(None, "reservation.accept", target="RG-123", actor=client, ip_address="192.0.2.1")

        api = APIClient(); api.force_authenticate(user=admin)
        response = api.get("/api/admin/logs/")
        self.assertEqual(response.status_code, status.HTTP_200_OK)
        self.assertEqual(len(response.data), 3)

        response = api.get("/api/admin/logs/", {"action": "account.suspend"})
        self.assertEqual(len(response.data), 1)
        event = response.data[0]
        self.assertEqual(event["action"], "account.suspend")
        self.assertEqual(event["actor"], admin.id)
        self.assertEqual(event["actor_name"], admin.username)
        self.assertEqual(event["target"], "client X")
        self.assertEqual(event["ip_address"], "127.0.0.1")
        self.assertIsNotNone(event["created_at"])

        response = api.get("/api/admin/logs/", {"actor": "audit.client"})
        self.assertEqual(len(response.data), 1)
        response = api.get("/api/admin/logs/", {"target": "Location"})
        self.assertEqual(len(response.data), 1)
        response = api.get("/api/admin/logs/", {"search": "RG-123"})
        self.assertEqual(len(response.data), 1)

        today = timezone.localdate().isoformat()
        response = api.get("/api/admin/logs/", {"start_date": today, "end_date": today})
        self.assertEqual(len(response.data), 3)
        response = api.get("/api/admin/logs/", {"start_date": "2999-01-01"})
        self.assertEqual(response.data, [])

        api.force_authenticate(user=client)
        self.assertEqual(api.get("/api/admin/logs/").status_code, status.HTTP_403_FORBIDDEN)


class AccountControlTests(TestCase):
    def setUp(self):
        self.admin = User.objects.create_user(
            username="account.admin", email="account.admin@rentgo.local",
            password="Admin@1234", role=User.Role.ADMIN
        )
        self.second_admin = User.objects.create_user(
            username="second.admin", email="second.admin@rentgo.local",
            password="Admin@1234", role=User.Role.ADMIN
        )
        self.client_user = User.objects.create_user(
            username="account.client", email="account.client@rentgo.local",
            password="Client@1234", role=User.Role.CLIENT
        )
        self.api = APIClient()
        self.api.force_authenticate(user=self.admin)

    def test_directory_filters_and_search_require_admin(self):
        suspended = User.objects.create_user(
            username="suspended.user", email="suspended@rentgo.local", password="x",
            role=User.Role.CLIENT, is_active=False, suspended_reason="Test"
        )
        response = self.api.get("/api/admin/accounts/")
        self.assertEqual(response.status_code, status.HTTP_200_OK)
        usernames = [u["username"] for u in response.data]
        self.assertIn(self.admin.username, usernames)
        self.assertIn(self.client_user.username, usernames)
        self.assertIn("suspended.user", usernames)

        response = self.api.get("/api/admin/accounts/", {"scope": "SUSPENDED"})
        self.assertEqual([u["username"] for u in response.data], ["suspended.user"])
        response = self.api.get("/api/admin/accounts/", {"scope": "ADMIN"})
        self.assertTrue(all(u["role"] == User.Role.ADMIN for u in response.data))
        response = self.api.get("/api/admin/accounts/", {"scope": "CLIENT"})
        self.assertTrue(all(u["role"] == User.Role.CLIENT for u in response.data))
        response = self.api.get("/api/admin/accounts/", {"search": suspended.email})
        self.assertTrue(any(u["id"] == suspended.id for u in response.data))

        client_api = APIClient()
        client_api.force_authenticate(user=self.client_user)
        self.assertEqual(client_api.get("/api/admin/accounts/").status_code, status.HTTP_403_FORBIDDEN)

    def test_suspend_requires_reason_revokes_token_and_reactivate(self):
        token, _ = Token.objects.get_or_create(user=self.client_user)
        url = f"/api/admin/accounts/{self.client_user.id}/suspend/"

        denied = self.api.post(url, {}, format="json")
        self.assertEqual(denied.status_code, status.HTTP_400_BAD_REQUEST)
        self.assertIn("motif", denied.data["detail"])

        response = self.api.post(url, {"reason": "Compte inactif"}, format="json")
        self.assertEqual(response.status_code, status.HTTP_200_OK)
        self.client_user.refresh_from_db()
        self.assertFalse(self.client_user.is_active)
        self.assertEqual(self.client_user.suspended_reason, "Compte inactif")
        self.assertIsNotNone(self.client_user.suspended_at)
        self.assertFalse(Token.objects.filter(pk=token.pk).exists())

        login = APIClient().post(
            "/api/accounts/login/",
            {"username": self.client_user.username, "password": "Client@1234"},
            format="json",
        )
        self.assertEqual(login.status_code, status.HTTP_400_BAD_REQUEST)

        reactivated = self.api.post(
            f"/api/admin/accounts/{self.client_user.id}/reactivate/", {}, format="json"
        )
        self.assertEqual(reactivated.status_code, status.HTTP_200_OK)
        self.client_user.refresh_from_db()
        self.assertTrue(self.client_user.is_active)
        self.assertEqual(self.client_user.suspended_reason, "")
        self.assertIsNone(self.client_user.suspended_at)

    def test_cannot_suspend_self(self):
        self_lock = self.api.post(
            f"/api/admin/accounts/{self.admin.id}/suspend/",
            {"reason": "No"}, format="json",
        )
        self.assertEqual(self_lock.status_code, status.HTTP_400_BAD_REQUEST)
        self.assertIn("propre compte", self_lock.data["detail"])

    def test_client_cannot_suspend_or_reactivate(self):
        api = APIClient(); api.force_authenticate(user=self.client_user)
        self.assertEqual(
            api.post(f"/api/admin/accounts/{self.admin.id}/suspend/", {"reason": "x"}, format="json").status_code,
            status.HTTP_403_FORBIDDEN,
        )
        self.assertEqual(
            api.post(f"/api/admin/accounts/{self.admin.id}/reactivate/", {}, format="json").status_code,
            status.HTTP_403_FORBIDDEN,
        )


class ProfileAndAdminClientsTests(TestCase):
    def test_client_can_update_safe_profile_fields_but_not_role(self):
        user = User.objects.create_user(
            username="client.profile",
            email="client.profile@rentgo.local",
            password="Client@1234",
            role=User.Role.CLIENT,
        )
        api = APIClient()
        api.force_authenticate(user=user)

        response = api.patch(
            "/api/accounts/me/",
            {
                "first_name": "Sami",
                "last_name": "Benali",
                "email": "sami@example.tn",
                "phone": "+216 21 111 111",
                "role": User.Role.ADMIN,
                "is_staff": True,
            },
            format="json",
        )

        self.assertEqual(response.status_code, status.HTTP_200_OK)
        user.refresh_from_db()
        self.assertEqual(user.first_name, "Sami")
        self.assertEqual(user.last_name, "Benali")
        self.assertEqual(user.email, "sami@example.tn")
        self.assertEqual(user.phone, "+216 21 111 111")
        self.assertEqual(user.role, User.Role.CLIENT)
        self.assertFalse(user.is_staff)

    def test_admin_clients_requires_admin_and_lists_only_clients(self):
        admin = User.objects.create_user(
            username="admin.clients",
            email="admin.clients@rentgo.local",
            password="Admin@1234",
            role=User.Role.ADMIN,
        )
        client = User.objects.create_user(
            username="client.list",
            email="client.list@rentgo.local",
            password="Client@1234",
            role=User.Role.CLIENT,
        )
        api = APIClient()
        api.force_authenticate(user=client)
        self.assertEqual(api.get("/api/admin/clients/").status_code, status.HTTP_403_FORBIDDEN)

        api.force_authenticate(user=admin)
        response = api.get("/api/admin/clients/")
        self.assertEqual(response.status_code, status.HTTP_200_OK)
        usernames = [item["username"] for item in response.data]
        self.assertIn(client.username, usernames)
        self.assertNotIn(admin.username, usernames)
        self.assertNotIn("password", response.data[0])
