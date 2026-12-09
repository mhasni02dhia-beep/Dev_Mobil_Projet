from datetime import timedelta

from django.utils import timezone
from rest_framework import status
from rest_framework.test import APIClient
from rest_framework.test import APITestCase

from accounts.models import User
from reservations.models import Reservation

from .models import Vehicle


class AgenceVehiclePermissionsTests(APITestCase):
    def setUp(self):
        self.agence = User.objects.create_user(
            username="agence@gmail.com",
            email="agence@gmail.com",
            password="Agence@1234",
            role=User.Role.AGENCE,
        )
        self.other_agence = User.objects.create_user(
            username="other.agence@gmail.com",
            email="other.agence@gmail.com",
            password="Agence@1234",
            role=User.Role.AGENCE,
        )
        self.admin = User.objects.create_superuser(
            username="admin@gmail.com",
            email="admin@gmail.com",
            password="Admin@1234",
            role=User.Role.ADMIN,
        )
        self.client_user = User.objects.create_user(
            username="client@gmail.com",
            email="client@gmail.com",
            password="Client@1234",
            role=User.Role.CLIENT,
        )
        self.owned = self.make_vehicle("Agence", "Car", self.agence, "OWNED")
        self.other = self.make_vehicle("Other", "Car", self.other_agence, "OTHER")
        self.api = APIClient()
        self.api.force_authenticate(user=self.agence)

    def make_vehicle(self, brand, model, owner, marker):
        return Vehicle.objects.create(
            brand=brand,
            model=model + marker,
            category=Vehicle.Category.ECONOMY,
            daily_price="85.00",
            transmission=Vehicle.Transmission.MANUAL,
            fuel=Vehicle.Fuel.PETROL,
            seats=5,
            owner=owner,
            is_active=True,
        )

    def vehicle_payload(self, model="AgenceTest"):
        return {
            "brand": "RentGo",
            "model": model,
            "category": Vehicle.Category.ECONOMY,
            "daily_price": "95.00",
            "transmission": Vehicle.Transmission.MANUAL,
            "fuel": Vehicle.Fuel.PETROL,
            "seats": 5,
            "description": "Test agence",
            "is_active": True,
            "is_archived": False,
        }

    def reservation_for(self, vehicle, reference, day_offset=3):
        start = timezone.localdate() + timedelta(days=day_offset)
        return Reservation.objects.create(
            vehicle=vehicle,
            start_date=start,
            end_date=start + timedelta(days=1),
            daily_rate_snapshot=vehicle.daily_price,
            total_price=vehicle.daily_price,
            status=Reservation.Status.PENDING,
            reference=reference,
            guest_name="Client test",
            guest_phone="+216 20 000 000",
            guest_email="client@gmail.com",
        )

    def test_agence_create_edit_delete_own_vehicle_and_cannot_touch_other(self):
        created_response = self.api.post(
            "/api/admin/vehicles/", self.vehicle_payload(), format="json"
        )
        self.assertEqual(created_response.status_code, status.HTTP_201_CREATED)
        created = Vehicle.objects.get(brand="RentGo", model="AgenceTest")
        self.assertEqual(created.owner, self.agence)

        update_response = self.api.put(
            f"/api/admin/vehicles/{created.id}/",
            {**self.vehicle_payload("Modified"), "daily_price": "110.00"},
            format="json",
        )
        self.assertEqual(update_response.status_code, status.HTTP_200_OK)
        created.refresh_from_db()
        self.assertEqual(str(created.daily_price), "110.00")
        self.assertEqual(created.owner, self.agence)

        patch_response = self.api.patch(
            f"/api/admin/vehicles/{created.id}/", {"description": "Modifié"}, format="json"
        )
        self.assertEqual(patch_response.status_code, status.HTTP_200_OK)

        other_put = self.api.put(
            f"/api/admin/vehicles/{self.other.id}/", self.vehicle_payload("Stolen"), format="json"
        )
        self.assertEqual(other_put.status_code, status.HTTP_404_NOT_FOUND)
        other_patch = self.api.patch(
            f"/api/admin/vehicles/{self.other.id}/", {"daily_price": "1.00"}, format="json"
        )
        self.assertEqual(other_patch.status_code, status.HTTP_404_NOT_FOUND)
        other_delete = self.api.delete(f"/api/admin/vehicles/{self.other.id}/")
        self.assertEqual(other_delete.status_code, status.HTTP_404_NOT_FOUND)

        delete_response = self.api.delete(f"/api/admin/vehicles/{created.id}/")
        self.assertEqual(delete_response.status_code, status.HTTP_204_NO_CONTENT)
        self.assertFalse(Vehicle.objects.filter(pk=created.id).exists())

    def test_agence_lists_and_calendar_only_own_vehicles_and_reservations(self):
        owned_reservation = self.reservation_for(self.owned, "RG-OWN001")
        other_reservation = self.reservation_for(self.other, "RG-OTH001", day_offset=4)

        vehicles_response = self.api.get("/api/vehicles/")
        ids = {item["id"] for item in vehicles_response.data}
        self.assertIn(self.owned.id, ids)
        self.assertNotIn(self.other.id, ids)

        reservations_response = self.api.get("/api/admin/reservations/")
        reservation_ids = {item["id"] for item in reservations_response.data}
        self.assertIn(owned_reservation.id, reservation_ids)
        self.assertNotIn(other_reservation.id, reservation_ids)

        owned_detail = self.api.get(f"/api/admin/reservations/{owned_reservation.id}/")
        self.assertEqual(owned_detail.status_code, status.HTTP_200_OK)
        other_detail = self.api.get(f"/api/admin/reservations/{other_reservation.id}/")
        self.assertEqual(other_detail.status_code, status.HTTP_404_NOT_FOUND)

        filtered = self.api.get(
            "/api/admin/reservations/", {"vehicle_id": self.other.id}
        )
        self.assertEqual(filtered.data, [])

        calendar_start = timezone.localdate().isoformat()
        calendar_end = (timezone.localdate() + timedelta(days=30)).isoformat()
        calendar = self.api.get(
            "/api/admin/reservations/",
            {"start_date": calendar_start, "end_date": calendar_end},
        )
        calendar_ids = {item["id"] for item in calendar.data}
        self.assertIn(owned_reservation.id, calendar_ids)
        self.assertNotIn(other_reservation.id, calendar_ids)

    def test_agence_accept_reject_rental_scope_and_client_forbidden(self):
        reservation = self.reservation_for(self.owned, "RG-ACC001")
        accept = self.api.post(f"/api/admin/reservations/{reservation.id}/accept/", {}, format="json")
        self.assertEqual(accept.status_code, status.HTTP_200_OK)
        reservation.refresh_from_db()
        self.assertEqual(reservation.status, Reservation.Status.CONFIRMED)

        start = self.api.post(f"/api/admin/reservations/{reservation.id}/start-rental/", {}, format="json")
        self.assertEqual(start.status_code, status.HTTP_201_CREATED)
        rental_id = start.data["id"]

        rentals = self.api.get("/api/admin/rentals/")
        self.assertIn(rental_id, {item["id"] for item in rentals.data})
        returned = self.api.post(f"/api/admin/rentals/{rental_id}/return/", {}, format="json")
        self.assertEqual(returned.status_code, status.HTTP_200_OK)

        rejectable = self.reservation_for(self.owned, "RG-REJ001", day_offset=10)
        rejected = self.api.post(
            f"/api/admin/reservations/{rejectable.id}/reject/", {"note": "test"}, format="json"
        )
        self.assertEqual(rejected.status_code, status.HTTP_200_OK)

        other_reservation = self.reservation_for(self.other, "RG-OTH002", day_offset=12)
        other_accept = self.api.post(
            f"/api/admin/reservations/{other_reservation.id}/accept/", {}, format="json"
        )
        self.assertEqual(other_accept.status_code, status.HTTP_404_NOT_FOUND)

        client_api = APIClient()
        client_api.force_authenticate(user=self.client_user)
        self.assertEqual(client_api.get("/api/admin/reservations/").status_code, status.HTTP_403_FORBIDDEN)
        self.assertEqual(
            client_api.post("/api/admin/vehicles/", self.vehicle_payload(), format="json").status_code,
            status.HTTP_403_FORBIDDEN,
        )

    def test_agence_can_login_with_agence_role(self):
        response = self.client.post(
            "/api/accounts/admin-login/",
            {"username": "agence@gmail.com", "password": "Agence@1234"},
            format="json",
        )
        self.assertEqual(response.status_code, status.HTTP_200_OK)
        self.assertEqual(response.data["user"]["role"], User.Role.AGENCE)
        self.assertEqual(response.data["user"]["username"], "agence@gmail.com")

    def test_admin_still_global(self):
        admin_api = APIClient()
        admin_api.force_authenticate(user=self.admin)
        response = admin_api.get("/api/admin/reservations/")
        self.assertEqual(response.status_code, status.HTTP_200_OK)
        vehicle_response = admin_api.get("/api/vehicles/")
        ids = {item["id"] for item in vehicle_response.data}
        self.assertIn(self.owned.id, ids)
        self.assertIn(self.other.id, ids)
