from datetime import timedelta
from decimal import Decimal

from django.test import TestCase
from django.utils import timezone
from rest_framework import status
from rest_framework.test import APIClient

from accounts.models import User
from rentals.models import Rental
from vehicles.models import Vehicle

from .models import Reservation


class ReservationFlowTests(TestCase):
    def setUp(self):
        self.admin = User.objects.create_user(
            username="admin.test",
            email="admin.test@rentgo.local",
            password="Admin@1234",
            role=User.Role.ADMIN,
        )
        self.client_user = User.objects.create_user(
            username="client.test",
            email="client.test@rentgo.local",
            password="Client@1234",
        )
        self.other_client = User.objects.create_user(
            username="other.test",
            email="other.test@rentgo.local",
            password="Other@1234",
        )
        self.vehicle = Vehicle.objects.create(
            brand="Peugeot",
            model="208",
            category=Vehicle.Category.ECONOMY,
            daily_price=Decimal("100.00"),
            transmission=Vehicle.Transmission.MANUAL,
            fuel=Vehicle.Fuel.PETROL,
        )
        self.api = APIClient()
        self.today = timezone.localdate()

    def make_reservation(
        self,
        start_offset,
        end_offset,
        status_value=Reservation.Status.CONFIRMED,
        user=None,
        vehicle=None,
        expires_at=None,
    ):
        start = self.today + timedelta(days=start_offset)
        end = self.today + timedelta(days=end_offset)
        vehicle = vehicle or self.vehicle
        return Reservation.objects.create(
            user=user,
            vehicle=vehicle,
            start_date=start,
            end_date=end,
            daily_rate_snapshot=vehicle.daily_price,
            total_price=vehicle.daily_price * (end - start).days,
            status=status_value,
            expires_at=expires_at,
        )

    def as_admin(self):
        self.api.force_authenticate(user=self.admin)

    def as_client(self):
        self.api.force_authenticate(user=self.client_user)

    def test_end_date_must_be_strictly_after_start_date(self):
        self.as_client()
        response = self.api.post(
            "/api/reservations/",
            {
                "vehicle_id": self.vehicle.id,
                "start_date": str(self.today + timedelta(days=1)),
                "end_date": str(self.today + timedelta(days=1)),
            },
            format="json",
        )
        self.assertEqual(response.status_code, status.HTTP_400_BAD_REQUEST)

    def test_confirmed_reservation_blocks_overlapping_request(self):
        self.make_reservation(2, 5, Reservation.Status.CONFIRMED)
        self.as_client()
        response = self.api.post(
            "/api/reservations/",
            {
                "vehicle_id": self.vehicle.id,
                "start_date": str(self.today + timedelta(days=4)),
                "end_date": str(self.today + timedelta(days=7)),
            },
            format="json",
        )
        self.assertEqual(response.status_code, status.HTTP_400_BAD_REQUEST)

    def test_non_overlapping_period_is_allowed(self):
        self.make_reservation(2, 5, Reservation.Status.CONFIRMED)
        self.as_client()
        response = self.api.post(
            "/api/reservations/",
            {
                "vehicle_id": self.vehicle.id,
                "start_date": str(self.today + timedelta(days=5)),
                "end_date": str(self.today + timedelta(days=8)),
            },
            format="json",
        )
        self.assertEqual(response.status_code, status.HTTP_201_CREATED)
        self.assertEqual(response.data["status"], "PENDING")

    def test_pending_request_does_not_block_another_request(self):
        self.make_reservation(2, 5, Reservation.Status.PENDING)
        self.as_client()
        response = self.api.post(
            "/api/reservations/",
            {
                "vehicle_id": self.vehicle.id,
                "start_date": str(self.today + timedelta(days=3)),
                "end_date": str(self.today + timedelta(days=6)),
            },
            format="json",
        )
        self.assertEqual(response.status_code, status.HTTP_201_CREATED)

    def test_accept_rechecks_availability_and_prevents_double_booking(self):
        first = self.make_reservation(3, 6, Reservation.Status.PENDING, user=self.client_user)
        second = self.make_reservation(
            4, 7, Reservation.Status.PENDING, user=self.other_client
        )
        self.as_admin()

        accepted = self.api.post(f"/api/admin/reservations/{first.id}/accept/")
        self.assertEqual(accepted.status_code, status.HTTP_200_OK)
        self.assertEqual(accepted.data["status"], "CONFIRMED")

        rejected = self.api.post(f"/api/admin/reservations/{second.id}/accept/")
        self.assertEqual(rejected.status_code, status.HTTP_400_BAD_REQUEST)
        second.refresh_from_db()
        self.assertEqual(second.status, Reservation.Status.PENDING)

    def test_guest_reservation_stores_contact_without_user(self):
        response = self.api.post(
            "/api/reservations/",
            {
                "vehicle_id": self.vehicle.id,
                "start_date": str(self.today + timedelta(days=1)),
                "end_date": str(self.today + timedelta(days=3)),
                "guest_name": "Invité Test",
                "guest_phone": "+216 99 999 999",
                "guest_email": "invite@rentgo.local",
            },
            format="json",
        )
        self.assertEqual(response.status_code, status.HTTP_201_CREATED)
        reservation = Reservation.objects.get(pk=response.data["id"])
        self.assertIsNone(reservation.user)
        self.assertEqual(reservation.guest_name, "Invité Test")
        self.assertEqual(reservation.guest_email, "invite@rentgo.local")
        self.assertEqual(reservation.total_price, Decimal("200.00"))

    def test_pickup_location_is_optional_and_persisted(self):
        response = self.api.post(
            "/api/reservations/",
            {
                "vehicle_id": self.vehicle.id,
                "start_date": str(self.today + timedelta(days=1)),
                "end_date": str(self.today + timedelta(days=3)),
                "guest_name": "Invité Sfax",
                "guest_phone": "+216 99 999 999",
                "guest_email": "sfax@rentgo.local",
                "pickup_governorate": "Sfax",
                "pickup_city": "Sfax",
            },
            format="json",
        )
        self.assertEqual(response.status_code, status.HTTP_201_CREATED)
        self.assertEqual(response.data["pickup_governorate"], "Sfax")
        self.assertEqual(response.data["pickup_city"], "Sfax")
        reservation = Reservation.objects.get(pk=response.data["id"])
        self.assertEqual(reservation.pickup_governorate, "Sfax")
        self.assertEqual(reservation.pickup_city, "Sfax")
        self.assertEqual(reservation.status, Reservation.Status.PENDING)

    def test_client_only_sees_own_reservations(self):
        mine = self.make_reservation(1, 3, user=self.client_user)
        other = self.make_reservation(4, 6, user=self.other_client)
        self.as_client()

        response = self.api.get("/api/reservations/mine/")
        self.assertEqual(response.status_code, status.HTTP_200_OK)
        ids = [item["id"] for item in response.data]
        self.assertIn(mine.id, ids)
        self.assertNotIn(other.id, ids)

        forbidden = self.api.get(f"/api/reservations/{other.id}/")
        self.assertEqual(forbidden.status_code, status.HTTP_403_FORBIDDEN)

    def test_registration_cannot_set_admin_role(self):
        response = self.api.post(
            "/api/accounts/register/",
            {
                "username": "fake.admin",
                "email": "fake@rentgo.local",
                "password": "Password@123",
                "role": "ADMIN",
            },
            format="json",
        )
        self.assertEqual(response.status_code, status.HTTP_201_CREATED)
        self.assertEqual(response.data["user"]["role"], "CLIENT")

        login = self.api.post(
            "/api/accounts/admin-login/",
            {"username": "fake.admin", "password": "Password@123"},
            format="json",
        )
        self.assertEqual(login.status_code, status.HTTP_403_FORBIDDEN)

    def test_expired_pending_request_cannot_be_accepted(self):
        expired = self.make_reservation(
            2,
            4,
            Reservation.Status.PENDING,
            expires_at=timezone.now() - timedelta(hours=1),
        )
        self.as_admin()
        response = self.api.post(f"/api/admin/reservations/{expired.id}/accept/")
        self.assertEqual(response.status_code, status.HTTP_400_BAD_REQUEST)
        expired.refresh_from_db()
        self.assertEqual(expired.status, Reservation.Status.REJECTED)

    def test_cancel_rules(self):
        cancellable = self.make_reservation(
            2, 4, Reservation.Status.CONFIRMED, user=self.client_user
        )
        too_late = self.make_reservation(
            0, 2, Reservation.Status.CONFIRMED, user=self.client_user
        )
        self.as_client()

        ok = self.api.post(f"/api/reservations/{cancellable.id}/cancel/")
        self.assertEqual(ok.status_code, status.HTTP_200_OK)
        self.assertEqual(ok.data["status"], "CANCELLED")

        failed = self.api.post(f"/api/reservations/{too_late.id}/cancel/")
        self.assertEqual(failed.status_code, status.HTTP_400_BAD_REQUEST)

    def test_start_and_return_rental(self):
        reservation = self.make_reservation(
            1, 4, Reservation.Status.CONFIRMED, user=self.client_user
        )
        self.as_admin()
        started = self.api.post(
            f"/api/admin/reservations/{reservation.id}/start-rental/",
            {"notes": "Remise des clés"},
            format="json",
        )
        self.assertEqual(started.status_code, status.HTTP_201_CREATED)
        reservation.refresh_from_db()
        self.assertEqual(reservation.status, Reservation.Status.IN_PROGRESS)
        rental_id = started.data["id"]

        duplicate = self.api.post(
            f"/api/admin/reservations/{reservation.id}/start-rental/"
        )
        self.assertEqual(duplicate.status_code, status.HTTP_400_BAD_REQUEST)

        returned = self.api.post(
            f"/api/admin/rentals/{rental_id}/return/",
            {"notes": "Retour sans dommage"},
            format="json",
        )
        self.assertEqual(returned.status_code, status.HTTP_200_OK)
        reservation.refresh_from_db()
        self.assertEqual(reservation.status, Reservation.Status.COMPLETED)
        rental = Rental.objects.get(pk=rental_id)
        self.assertEqual(rental.status, Rental.Status.COMPLETED)
        self.assertEqual(rental.return_date, timezone.localdate())

    def test_admin_endpoint_denied_for_client(self):
        self.as_client()
        response = self.api.get("/api/admin/dashboard/")
        self.assertEqual(response.status_code, status.HTTP_403_FORBIDDEN)
