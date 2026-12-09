from decimal import Decimal

from django.test import TestCase
from rest_framework import status
from rest_framework.test import APIClient

from accounts.models import User
from reservations.models import Reservation
from vehicles.models import Vehicle

from .models import InternalTransaction


class InternalTransactionTests(TestCase):
    def setUp(self):
        self.admin = User.objects.create_user(
            username="transaction.admin", email="transaction.admin@rentgo.local",
            password="Admin@1234", role=User.Role.ADMIN
        )
        self.client_user = User.objects.create_user(
            username="transaction.client", email="transaction.client@rentgo.local",
            password="Client@1234", role=User.Role.CLIENT
        )
        self.vehicle = Vehicle.objects.create(
            brand="Peugeot", model="208", category=Vehicle.Category.ECONOMY,
            daily_price=Decimal("85.00"), transmission=Vehicle.Transmission.MANUAL,
            fuel=Vehicle.Fuel.PETROL
        )
        self.reservation = Reservation.objects.create(
            user=self.client_user,
            vehicle=self.vehicle,
            start_date="2026-12-10",
            end_date="2026-12-12",
            daily_rate_snapshot=Decimal("85.00"),
            total_price=Decimal("170.00"),
            status=Reservation.Status.CONFIRMED,
            reference="RG-TX1234",
        )
        self.api = APIClient(); self.api.force_authenticate(user=self.admin)

    def test_create_filter_patch_and_permissions_with_real_data(self):
        self.assertEqual(InternalTransaction.objects.count(), 0)
        response = self.api.post(
            "/api/admin/transactions/",
            {
                "reservation": self.reservation.id,
                "amount": "85.00",
                "method": InternalTransaction.Method.CASH,
                "status": InternalTransaction.Status.PAID,
                "note": "Acompte espèces",
            },
            format="json",
        )
        self.assertEqual(response.status_code, status.HTTP_201_CREATED)
        self.assertEqual(response.data["reservation_reference"], "RG-TX1234")
        self.assertEqual(response.data["customer_name"], "transaction.client")
        self.assertEqual(response.data["vehicle_name"], "Peugeot 208")
        self.assertEqual(response.data["reservation_total"], "170.00")
        self.assertEqual(response.data["recorded_by_name"], "transaction.admin")
        self.assertEqual(Decimal(response.data["amount"]), Decimal("85.00"))

        response = self.api.get("/api/admin/transactions/", {"method": "CASH"})
        self.assertEqual(len(response.data["results"] if isinstance(response.data, dict) else response.data), 1)
        response = self.api.get("/api/admin/transactions/", {"method": "TPE"})
        data = response.data["results"] if isinstance(response.data, dict) else response.data
        self.assertEqual(len(data), 0)
        response = self.api.get("/api/admin/transactions/", {"search": "RG-TX1234"})
        data = response.data["results"] if isinstance(response.data, dict) else response.data
        self.assertEqual(len(data), 1)

        pk = response.data["results"][0]["id"] if isinstance(response.data, dict) else response.data[0]["id"]
        patched = self.api.patch(
            f"/api/admin/transactions/{pk}/", {"status": InternalTransaction.Status.PARTIAL},
            format="json",
        )
        self.assertEqual(patched.status_code, status.HTTP_200_OK)
        self.assertEqual(patched.data["status"], InternalTransaction.Status.PARTIAL)

        client_api = APIClient(); client_api.force_authenticate(user=self.client_user)
        self.assertEqual(client_api.get("/api/admin/transactions/").status_code, status.HTTP_403_FORBIDDEN)
        self.assertEqual(
            client_api.post("/api/admin/transactions/", {}, format="json").status_code,
            status.HTTP_403_FORBIDDEN,
        )

    def test_validation_rejects_negative_amount_unknown_method_and_unknown_reservation(self):
        base = {"reservation": self.reservation.id, "amount": "10.00"}
        self.assertEqual(self.api.post("/api/admin/transactions/", {**base, "amount": "-1"}, format="json").status_code, status.HTTP_400_BAD_REQUEST)
        self.assertEqual(self.api.post("/api/admin/transactions/", {**base, "method": "ONLINE"}, format="json").status_code, status.HTTP_400_BAD_REQUEST)
        self.assertEqual(self.api.post("/api/admin/transactions/", {**base, "reservation": 99999}, format="json").status_code, status.HTTP_400_BAD_REQUEST)
