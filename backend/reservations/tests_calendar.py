"""Backend coverage for the client/admin reservation calendars.

Permissions and date filters are tested at the API level: the Android UI must
never be the only thing protecting another client's data.
"""
from datetime import timedelta
from decimal import Decimal

from django.test import TestCase
from django.utils import timezone
from rest_framework import status
from rest_framework.test import APIClient

from accounts.models import User
from vehicles.models import Vehicle

from .models import Reservation


class ReservationCalendarTests(TestCase):
    def setUp(self):
        self.admin = User.objects.create_user(
            username="calendar.admin",
            email="calendar.admin@rentgo.local",
            password="Admin@1234",
            role=User.Role.ADMIN,
        )
        self.client_user = User.objects.create_user(
            username="calendar.client",
            email="calendar.client@rentgo.local",
            password="Client@1234",
        )
        self.other_client = User.objects.create_user(
            username="calendar.other",
            email="calendar.other@rentgo.local",
            password="Other@1234",
        )
        self.vehicle = self.make_vehicle("Peugeot", "208")
        self.second_vehicle = self.make_vehicle("Renault", "Clio")
        self.api = APIClient()
        self.today = timezone.localdate()

    def make_vehicle(self, brand, model):
        return Vehicle.objects.create(
            brand=brand,
            model=model,
            category=Vehicle.Category.ECONOMY,
            daily_price=Decimal("100.00"),
            transmission=Vehicle.Transmission.MANUAL,
            fuel=Vehicle.Fuel.PETROL,
        )

    def make_reservation(
        self, start_offset, end_offset, status_value=Reservation.Status.CONFIRMED,
        user=None, vehicle=None
    ):
        vehicle = vehicle or self.vehicle
        start = self.today + timedelta(days=start_offset)
        end = self.today + timedelta(days=end_offset)
        return Reservation.objects.create(
            user=user,
            vehicle=vehicle,
            start_date=start,
            end_date=end,
            daily_rate_snapshot=vehicle.daily_price,
            total_price=vehicle.daily_price * (end - start).days,
            status=status_value,
        )

    def day(self, offset):
        return (self.today + timedelta(days=offset)).isoformat()

    def as_client(self):
        self.api.force_authenticate(user=self.client_user)

    def as_admin(self):
        self.api.force_authenticate(user=self.admin)

    def guest_payload(self, **extra):
        payload = {
            "vehicle_id": self.vehicle.id,
            "start_date": self.day(3),
            "end_date": self.day(5),
            "guest_name": "Invité Calendrier",
            "guest_phone": "+216 21 111 111",
            "guest_email": "invite.calendar@rentgo.local",
        }
        payload.update(extra)
        return payload

    # --- Client calendar -------------------------------------------------

    def test_client_mine_filters_by_period_status_and_vehicle(self):
        mine_first = self.make_reservation(2, 5, user=self.client_user)
        mine_second = self.make_reservation(
            10, 12, status_value=Reservation.Status.PENDING,
            user=self.client_user, vehicle=self.second_vehicle,
        )
        other = self.make_reservation(3, 6, user=self.other_client)
        self.as_client()

        response = self.api.get(
            "/api/reservations/mine/",
            {"start_date": self.day(1), "end_date": self.day(7)},
        )
        self.assertEqual(response.status_code, status.HTTP_200_OK)
        ids = [item["id"] for item in response.data]
        self.assertIn(mine_first.id, ids)
        self.assertNotIn(other.id, ids)

        response = self.api.get("/api/reservations/mine/", {"status": "PENDING"})
        self.assertEqual([item["id"] for item in response.data], [mine_second.id])

        response = self.api.get(
            "/api/reservations/mine/", {"vehicle_id": self.second_vehicle.id}
        )
        self.assertEqual([item["id"] for item in response.data], [mine_second.id])

    def test_period_filter_uses_half_open_convention(self):
        # [2, 5) must not be returned for a period starting exactly at day 5.
        reservation = self.make_reservation(2, 5, user=self.client_user)
        self.as_client()
        response = self.api.get(
            "/api/reservations/mine/",
            {"start_date": self.day(5), "end_date": self.day(8)},
        )
        self.assertEqual(response.data, [])
        response = self.api.get(
            "/api/reservations/mine/",
            {"start_date": self.day(4), "end_date": self.day(6)},
        )
        self.assertEqual([item["id"] for item in response.data], [reservation.id])

    # --- Admin calendar --------------------------------------------------

    def test_admin_calendar_filters_and_permissions(self):
        early = self.make_reservation(2, 5)
        spanning = self.make_reservation(4, 8)
        adjacent = self.make_reservation(8, 10, vehicle=self.second_vehicle)
        rejected = self.make_reservation(
            3, 6, status_value=Reservation.Status.REJECTED
        )
        self.as_admin()
        response = self.api.get(
            "/api/admin/reservations/",
            {"start_date": self.day(6), "end_date": self.day(9)},
        )
        self.assertEqual(response.status_code, status.HTTP_200_OK)
        ids = [item["id"] for item in response.data]
        self.assertIn(spanning.id, ids)
        self.assertIn(adjacent.id, ids)
        self.assertNotIn(early.id, ids)

        response = self.api.get(
            "/api/admin/reservations/",
            {
                "start_date": self.day(1), "end_date": self.day(11),
                "vehicle_id": self.second_vehicle.id, "status": "CONFIRMED",
            },
        )
        ids = [item["id"] for item in response.data]
        self.assertEqual(ids, [adjacent.id])
        self.assertNotIn(rejected.id, ids)

        self.as_client()
        self.assertEqual(
            self.api.get("/api/admin/reservations/").status_code,
            status.HTTP_403_FORBIDDEN,
        )

    def test_admin_rentals_accept_date_range(self):
        reservation = self.make_reservation(2, 5, user=self.client_user)
        self.as_admin()
        started = self.api.post(
            f"/api/admin/reservations/{reservation.id}/start-rental/",
            {"notes": "Début"}, format="json",
        )
        self.assertEqual(started.status_code, status.HTTP_201_CREATED)

        response = self.api.get(
            "/api/admin/rentals/",
            {"start_date": self.day(1), "end_date": self.day(6)},
        )
        self.assertEqual([item["id"] for item in response.data], [started.data["id"]])
        response = self.api.get(
            "/api/admin/rentals/",
            {"start_date": self.day(7), "end_date": self.day(9)},
        )
        self.assertEqual(response.data, [])

    # --- Availability ----------------------------------------------------

    def test_availability_blocks_only_confirmed_and_active_rentals(self):
        confirmed = self.make_reservation(2, 5)
        self.make_reservation(
            3, 4, status_value=Reservation.Status.PENDING,
            vehicle=self.second_vehicle,
        )
        self.make_reservation(
            6, 8, status_value=Reservation.Status.REJECTED,
            vehicle=self.second_vehicle,
        )

        def available(start_offset, end_offset, exclude=None):
            params = {
                "vehicle_id": self.vehicle.id,
                "start_date": self.day(start_offset),
                "end_date": self.day(end_offset),
            }
            if exclude:
                params["exclude_id"] = exclude
            return self.api.get("/api/reservations/availability/", params).data["available"]

        # Anonymous access is allowed: no customer data is returned.
        self.assertFalse(available(2, 5))
        self.assertTrue(available(5, 7))       # return and new departure same day
        self.assertTrue(available(1, 2))       # adjacent before
        self.assertTrue(available(2, 5, confirmed.id))
        self.assertTrue(available(6, 8))       # rejected period is free

        active = self.make_reservation(
            10, 12, status_value=Reservation.Status.IN_PROGRESS
        )
        self.assertFalse(available(11, 13))
        self.assertTrue(available(12, 13))

        self.make_reservation(
            14, 16, status_value=Reservation.Status.COMPLETED
        )
        self.assertTrue(available(14, 16))
        self.assertIsNotNone(active)

    def test_availability_validates_inputs(self):
        response = self.api.get(
            "/api/reservations/availability/",
            {
                "vehicle_id": self.vehicle.id,
                "start_date": self.day(4),
                "end_date": self.day(2),
            },
        )
        self.assertEqual(response.status_code, status.HTTP_400_BAD_REQUEST)
        response = self.api.get(
            "/api/reservations/availability/", {"vehicle_id": 9999,
                "start_date": self.day(1), "end_date": self.day(2)}
        )
        self.assertEqual(response.status_code, status.HTTP_404_NOT_FOUND)

    # --- Guest secure access ---------------------------------------------

    def test_guest_reference_and_token_are_one_time_and_isolated(self):
        created = self.api.post(
            "/api/reservations/", self.guest_payload(), format="json"
        )
        self.assertEqual(created.status_code, status.HTTP_201_CREATED)
        reference = created.data["reference"]
        token = created.data["guest_access_token"]
        self.assertTrue(reference.startswith("RG-"))
        self.assertNotIn("guest_token_hash", created.data)

        self.as_admin()
        detail = self.api.get(f"/api/admin/reservations/{created.data['id']}/")
        self.assertNotIn("guest_token_hash", detail.data)
        self.api.force_authenticate(user=None)

        lookup = self.api.post(
            "/api/reservations/guest/lookup/",
            {"reference": reference, "access_token": token}, format="json",
        )
        self.assertEqual(lookup.status_code, status.HTTP_200_OK)
        self.assertEqual(lookup.data["id"], created.data["id"])
        self.assertNotIn("guest_access_token", lookup.data)
        self.assertNotIn("guest_token_hash", lookup.data)

        wrong = self.api.post(
            "/api/reservations/guest/lookup/",
            {"reference": reference, "access_token": "not-the-secret"}, format="json",
        )
        self.assertEqual(wrong.status_code, status.HTTP_403_FORBIDDEN)

        other = self.api.post(
            "/api/reservations/",
            self.guest_payload(guest_email="autre@rentgo.local"), format="json",
        )
        self.assertEqual(other.status_code, status.HTTP_201_CREATED)
        self.assertNotEqual(other.data["guest_access_token"], token)
        cross = self.api.post(
            "/api/reservations/guest/lookup/",
            {"reference": other.data["reference"], "access_token": token},
            format="json",
        )
        self.assertEqual(cross.status_code, status.HTTP_403_FORBIDDEN)

        unknown = self.api.post(
            "/api/reservations/guest/lookup/",
            {"reference": "RG-ZZZZZZ", "access_token": token}, format="json",
        )
        self.assertEqual(unknown.status_code, status.HTTP_403_FORBIDDEN)

    def test_guest_can_cancel_with_credentials(self):
        created = self.api.post(
            "/api/reservations/",
            self.guest_payload(pickup_time="08:00", return_time="11:00"),
            format="json",
        )
        self.assertEqual(created.status_code, status.HTTP_201_CREATED)
        self.assertTrue(created.data["pickup_time"].startswith("08:00"))
        self.assertTrue(created.data["return_time"].startswith("11:00"))
        reservation = Reservation.objects.get(pk=created.data["id"])
        self.assertEqual(reservation.pickup_time.hour, 8)

        credentials = {
            "reference": created.data["reference"],
            "access_token": created.data["guest_access_token"],
        }
        cancelled = self.api.post(
            "/api/reservations/guest/cancel/", credentials, format="json"
        )
        self.assertEqual(cancelled.status_code, status.HTTP_200_OK)
        self.assertEqual(cancelled.data["status"], Reservation.Status.CANCELLED)

        again = self.api.post(
            "/api/reservations/guest/cancel/", credentials, format="json"
        )
        self.assertEqual(again.status_code, status.HTTP_400_BAD_REQUEST)

    def test_authenticated_request_has_reference_but_no_secret(self):
        self.as_client()
        created = self.api.post(
            "/api/reservations/",
            {
                "vehicle_id": self.second_vehicle.id,
                "start_date": self.day(3),
                "end_date": self.day(5),
            },
            format="json",
        )
        self.assertEqual(created.status_code, status.HTTP_201_CREATED)
        self.assertTrue(created.data["reference"].startswith("RG-"))
        self.assertNotIn("guest_access_token", created.data)
        reservation = Reservation.objects.get(pk=created.data["id"])
        self.assertEqual(reservation.guest_token_hash, "")
