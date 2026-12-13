"""Real-data tests for technical maintenance; no fixtures invented for production."""
from datetime import timedelta
from decimal import Decimal

from django.core.exceptions import ValidationError
from django.core.files.uploadedfile import SimpleUploadedFile
from django.test import TestCase
from django.utils import timezone
from rest_framework import status
from rest_framework.test import APIClient

from accounts.models import AuditLog, User
from notifications.models import Notification
from reservations.models import Reservation
from vehicles.models import Vehicle

from .models import (
    Accident,
    FuelRecord,
    InspectionAttachment,
    Repair,
    RepairPart,
    SparePart,
    StockMovement,
    TechnicalInspection,
)
from .services import add_repair_part, calculate_consumption, scan_technical_alerts, stock_in, stock_out


class TechnicalMaintenanceTests(TestCase):
    def setUp(self):
        self.admin = User.objects.create_superuser(
            username="technical.admin", email="technical.admin@rentgo.local",
            password="Admin@1234", role=User.Role.ADMIN,
        )
        self.agence = User.objects.create_user(
            username="technical.agence", email="technical.agence@rentgo.local",
            password="Agence@1234", role=User.Role.AGENCE,
        )
        self.other_agence = User.objects.create_user(
            username="other.agence", email="other.agence@rentgo.local",
            password="Agence@1234", role=User.Role.AGENCE,
        )
        self.client_user = User.objects.create_user(
            username="technical.client", email="technical.client@rentgo.local",
            password="Client@1234", role=User.Role.CLIENT,
        )
        self.vehicle = self.make_vehicle("Technical", "Car", self.agence, "OWNED")
        self.other_vehicle = self.make_vehicle("Other", "Car", self.other_agence, "OTHER")
        self.api = APIClient(); self.api.force_authenticate(user=self.agence)
        self.admin_api = APIClient(); self.admin_api.force_authenticate(user=self.admin)
        self.client_api = APIClient(); self.client_api.force_authenticate(user=self.client_user)

    def make_vehicle(self, brand, model, owner, marker, fuel=Vehicle.Fuel.PETROL):
        return Vehicle.objects.create(
            brand=brand, model=model + marker, category=Vehicle.Category.ECONOMY,
            daily_price=Decimal("85.00"), transmission=Vehicle.Transmission.MANUAL,
            fuel=fuel, seats=5, owner=owner, is_active=True,
        )

    def test_fuel_records_electric_amount_monthly_and_permissions(self):
        today = timezone.localdate()
        response = self.api.post("/api/admin/technical/fuel/", {
            "vehicle": self.vehicle.id,
            "recorded_date": today.isoformat(),
            "odometer_km": 1200,
            "volume": "32.5",
            "unit": "KWH" if self.vehicle.fuel == Vehicle.Fuel.ELECTRIC else "LITERS",
            "unit_price": "1.50",
            "station": "Station agence",
            "is_full": True,
        }, format="json")
        self.assertEqual(response.status_code, status.HTTP_201_CREATED, response.data)
        self.assertEqual(response.data["recorded_date"], today.isoformat())
        record = FuelRecord.objects.get(pk=response.data["id"])
        self.assertEqual(record.amount, Decimal("48.75") if record.unit == FuelRecord.Unit.KWH else Decimal("48.75"))
        self.assertEqual(record.created_by, self.agence)

        filtered = self.api.get("/api/admin/technical/fuel/", {"month": today.strftime("%Y-%m"), "vehicle_id": self.vehicle.id})
        self.assertEqual(len(filtered.data["results"] if isinstance(filtered.data, dict) else filtered.data), 1)
        statistics = self.api.get("/api/admin/technical/fuel/statistics/")
        self.assertGreater(statistics.data["total_amount"], 0)

        other = self.api.post("/api/admin/technical/fuel/", {
            "vehicle": self.other_vehicle.id, "recorded_date": today.isoformat(),
            "odometer_km": 1, "liters": "1", "unit": "LITERS", "amount": "1",
        }, format="json")
        self.assertIn(other.status_code, (400, 403))
        self.assertEqual(self.client_api.get("/api/admin/technical/fuel/").status_code, 403)
        self.assertEqual(self.client_api.post("/api/admin/technical/fuel/", {}, format="json").status_code, 403)

    def test_electric_kwh_and_reliable_consumption_full_partial_full(self):
        electric = self.make_vehicle("Electric", "Car", self.agence, "EV", Vehicle.Fuel.ELECTRIC)
        response = self.api.post("/api/admin/technical/fuel/", {
            "vehicle": electric.id, "recorded_date": timezone.localdate().isoformat(),
            "odometer_km": 1, "volume": "20", "unit_price": "0.3", "unit": "KWH", "is_full": True,
        }, format="json")
        self.assertEqual(response.status_code, 201, response.data)
        created = FuelRecord.objects.get(pk=response.data["id"])
        self.assertEqual(created.kwh, Decimal("20.00"))
        self.assertEqual(created.liters, Decimal("0.00"))
        created.delete()

        today = timezone.localdate()
        records = [
            FuelRecord(id=1, vehicle=self.vehicle, recorded_date=today, odometer_km=1000, liters=Decimal("50"), kwh=Decimal("0"), unit=FuelRecord.Unit.LITERS, is_full=True),
            FuelRecord(id=2, vehicle=self.vehicle, recorded_date=today + timedelta(days=1), odometer_km=1050, liters=Decimal("10"), kwh=Decimal("0"), unit=FuelRecord.Unit.LITERS, is_full=False),
            FuelRecord(id=3, vehicle=self.vehicle, recorded_date=today + timedelta(days=2), odometer_km=1100, liters=Decimal("50"), kwh=Decimal("0"), unit=FuelRecord.Unit.LITERS, is_full=True),
        ]
        intervals = calculate_consumption(records, FuelRecord.Unit.LITERS)
        self.assertEqual(len(intervals), 1)
        self.assertEqual(intervals[0]["distance_km"], 100)
        self.assertEqual(intervals[0]["volume"], 60.0)
        self.assertEqual(intervals[0]["consumption_per_100km"], 60.0)

        unreliable = calculate_consumption(records[:1] + [records[2]], FuelRecord.Unit.LITERS)
        self.assertEqual(unreliable[0]["consumption_per_100km"], 50.0)

    def test_inspection_lifecycle_alerts_attachment_and_refusal_rule(self):
        today = timezone.localdate()
        payload = {
            "vehicle": self.vehicle.id,
            "visit_date": today.isoformat(),
            "expiration_date": (today + timedelta(days=15)).isoformat(),
            "control_center": "Contrôle Tunis",
            "result": "OK",
            "status": TechnicalInspection.Status.VALIDE,
            "cost": "120.00",
            "odometer_km": 5000,
            "comment": "Contrôle test",
            "alert_days": [30, 15, 7],
        }
        response = self.api.post("/api/admin/technical/inspections/", payload, format="json")
        self.assertEqual(response.status_code, 201, response.data)
        inspection = TechnicalInspection.objects.get(pk=response.data["id"])
        self.assertTrue(inspection.is_valid)
        self.assertEqual(inspection.days_remaining, 15)
        self.assertEqual(response.data["expiration_date"], inspection.expiration_date.isoformat())

        created_alerts = scan_technical_alerts(user=self.admin)
        self.assertTrue(any(n.event_type == "technical.inspection_expiring" and n.event_key == f"inspection:{inspection.pk}:days:15" for n in created_alerts))
        self.assertEqual(scan_technical_alerts(user=self.admin), [])
        self.assertEqual(Notification.objects.filter(event_key=f"inspection:{inspection.pk}:days:15").count(), 1)

        patch = self.api.patch(f"/api/admin/technical/inspections/{inspection.pk}/", {"comment": "Modifié"}, format="json")
        self.assertEqual(patch.status_code, 200)
        self.assertEqual(patch.data["comment"], "Modifié")

        upload = self.api.post(
            f"/api/admin/technical/inspections/{inspection.pk}/attachments/",
            {"file": SimpleUploadedFile("control.pdf", b"document", content_type="application/pdf"), "kind": "DOCUMENT"},
            format="multipart",
        )
        self.assertEqual(upload.status_code, 201, upload.data)
        self.assertEqual(InspectionAttachment.objects.filter(inspection=inspection).count(), 1)
        attachment_id = upload.data[0]["id"]
        removed = self.api.delete(f"/api/admin/technical/inspections/{inspection.pk}/attachments/{attachment_id}/")
        self.assertEqual(removed.status_code, 204)

        for inspection_status in [TechnicalInspection.Status.VALIDE, TechnicalInspection.Status.EXPIRE, TechnicalInspection.Status.REFUSE, TechnicalInspection.Status.A_REVOIR]:
            inspection.status = inspection_status
            inspection.save()
            if inspection_status == TechnicalInspection.Status.REFUSE:
                self.assertFalse(inspection.is_valid)
        inspection.status = TechnicalInspection.Status.VALIDE
        inspection.expiration_date = today - timedelta(days=1)
        inspection.save()
        self.assertEqual(inspection.effective_status, TechnicalInspection.Status.EXPIRE)
        self.assertFalse(inspection.is_valid)

        invalid = self.api.patch(f"/api/admin/technical/inspections/{inspection.pk}/", {"status": "VALIDE", "result": "REFUSE"}, format="json")
        self.assertEqual(invalid.status_code, 400)

    def test_stock_in_out_atomic_capacity_trace_and_repair_part_costs(self):
        part = SparePart.objects.create(
            name="Plaquettes", reference="PAD-1", category="Freinage",
            quantity_available=Decimal("0"), quantity_minimum=Decimal("2"),
            purchase_price=Decimal("35.00"), unit_price=Decimal("35.00"),
            supplier="Pièces Tunisie", owner=self.agence, created_by=self.agence,
        )
        low_alerts = scan_technical_alerts(user=self.admin)
        self.assertTrue(any(n.event_key == f"part:{part.pk}:low-stock" for n in low_alerts))

        api_part = self.api.post("/api/admin/technical/parts/", {
            "name": "Filtre", "reference": "FIL-1", "category": "Moteur",
            "quantity_available": "0", "quantity_minimum": "1", "purchase_price": "12.00",
        }, format="json")
        self.assertEqual(api_part.status_code, 201, api_part.data)
        part_id = api_part.data["id"]
        incoming = self.api.post(f"/api/admin/technical/parts/{part_id}/stock-in/", {"quantity": "4", "unit_cost": "12"}, format="json")
        self.assertEqual(incoming.status_code, 201, incoming.data)
        outgoing = self.api.post(f"/api/admin/technical/parts/{part_id}/stock-out/", {"quantity": "1", "note": "Test"}, format="json")
        self.assertEqual(outgoing.status_code, 201, outgoing.data)
        current = SparePart.objects.get(pk=part_id)
        self.assertEqual(current.quantity_available, Decimal("3"))
        self.assertEqual(StockMovement.objects.filter(part=current, movement_type="IN").count(), 1)
        self.assertEqual(StockMovement.objects.filter(part=current, movement_type="OUT").count(), 1)

        with self.assertRaises(ValidationError):
            stock_out(part_id=current.pk, quantity=999, user=self.agence)
        current.refresh_from_db(); self.assertEqual(current.quantity_available, Decimal("3"))
        denied = self.api.post(f"/api/admin/technical/parts/{part_id}/stock-out/", {"quantity": "999"}, format="json")
        self.assertEqual(denied.status_code, 400)

        stock_in(part_id=part.pk, quantity=3, user=self.agence)
        repair = Repair.objects.create(
            vehicle=self.vehicle, description="Pads", repair_type="Freinage",
            severity=Repair.Severity.MEDIUM, status=Repair.Status.IN_REPAIR,
            created_by=self.agence,
        )
        usage = add_repair_part(repair_id=repair.pk, part_id=part.pk, quantity=1, user=self.agence, note="Changer pads")
        repair.refresh_from_db(); part.refresh_from_db()
        self.assertEqual(usage.total_cost, Decimal("35.00"))
        self.assertEqual(repair.parts_cost, Decimal("35.00"))
        self.assertEqual(repair.actual_cost, Decimal("35.00"))
        self.assertEqual(part.quantity_available, Decimal("2.00"))
        self.assertTrue(StockMovement.objects.filter(repair=repair, vehicle=self.vehicle, part=part).exists())
        self.assertEqual(RepairPart.objects.filter(repair=repair, part=part, quantity=1).count(), 1)
        with self.assertRaises(ValidationError):
            add_repair_part(repair_id=repair.pk, part_id=part.pk, quantity=999, user=self.agence)

    def test_repairs_vehicle_history_and_mark_unavailable_conflict_no_reservation_mutation(self):
        response = self.api.post("/api/admin/technical/repairs/", {
            "vehicle": self.vehicle.id,
            "repair_type": "Moteur",
            "description": "Bruit moteur",
            "severity": "HIGH",
            "odometer_km": 15000,
            "garage": "Garage Central",
            "mechanic": "Sami",
            "estimated_cost": "500.00",
            "actual_cost": "0.00",
            "repair_started_at": timezone.localdate().isoformat(),
            "is_vehicle_immobilized": False,
        }, format="json")
        self.assertEqual(response.status_code, 201, response.data)
        repair = Repair.objects.get(pk=response.data["id"])
        self.assertEqual(repair.status, Repair.Status.DECLARED)
        self.assertEqual(Notification.objects.filter(event_key=f"repair:{repair.pk}:created").count(), 1)

        upload = self.api.post(
            f"/api/admin/technical/repairs/{repair.pk}/attachments/",
            {"file": SimpleUploadedFile("photo.jpg", b"jpg", content_type="image/jpeg")},
            format="multipart",
        )
        self.assertEqual(upload.status_code, 201, upload.data)

        patched = self.api.patch(f"/api/admin/technical/repairs/{repair.pk}/", {"status": "DIAGNOSIS", "comment": "Diagnostic"}, format="json")
        self.assertEqual(patched.status_code, 200, patched.data)
        history = self.api.get("/api/admin/technical/repairs/", {"vehicle_id": self.vehicle.id, "search": "Moteur"})
        rows = history.data["results"] if isinstance(history.data, dict) else history.data
        self.assertIn(repair.pk, {row["id"] for row in rows})

        start = timezone.localdate() + timedelta(days=3)
        reservation = Reservation.objects.create(
            vehicle=self.vehicle, start_date=start, end_date=start + timedelta(days=2),
            daily_rate_snapshot=Decimal("85"), total_price=Decimal("170"), status=Reservation.Status.CONFIRMED,
            reference="RG-TECH1", guest_name="Client test",
        )
        before = {field: getattr(reservation, field) for field in ["status", "start_date", "end_date", "vehicle_id", "total_price"]}
        conflict = self.api.post(f"/api/admin/technical/repairs/{repair.pk}/mark-unavailable/", {}, format="json")
        self.assertEqual(conflict.status_code, 409, conflict.data)
        self.assertTrue(conflict.data["requires_confirmation"])
        self.assertTrue(conflict.data["conflicts"])
        self.vehicle.refresh_from_db(); self.assertTrue(self.vehicle.is_active)

        forced = self.api.post(f"/api/admin/technical/repairs/{repair.pk}/mark-unavailable/", {"force": True}, format="json")
        self.assertEqual(forced.status_code, 200, forced.data)
        self.vehicle.refresh_from_db(); self.assertFalse(self.vehicle.is_active)
        reservation.refresh_from_db()
        after = {field: getattr(reservation, field) for field in before}
        self.assertEqual(before, after)
        self.assertTrue(Notification.objects.filter(event_key=f"vehicle:{self.vehicle.pk}:immobilized").exists())
        self.assertTrue(AuditLog.objects.filter(action="vehicle.immobilized").exists())

    def test_accident_dossier_attachments_costs_status_scope_and_admin_global(self):
        occurred = timezone.now() - timedelta(hours=2)
        payload = {
            "vehicle": self.vehicle.id,
            "occurred_at": occurred.isoformat(),
            "location": "Tunis",
            "odometer_km": 10000,
            "circumstances": "Choc stationnement",
            "driver": "Conducteur test",
            "third_parties": "Tiers test",
            "third_party_contact": "",
            "material_damage": "Aile",
            "damage_level": "MODERATE",
            "estimated_cost": "300.00",
            "actual_cost": "0.00",
            "insurance": "Assurance",
            "claim_number": "SIN-1",
            "garage": "Garage",
            "status": "DECLARED",
        }
        response = self.api.post("/api/admin/technical/accidents/", payload, format="json")
        self.assertEqual(response.status_code, 201, response.data)
        accident = Accident.objects.get(pk=response.data["id"])
        self.assertEqual(Notification.objects.filter(event_key=f"accident:{accident.pk}:declared").count(), 1)

        upload = self.api.post(
            f"/api/admin/technical/accidents/{accident.pk}/attachments/",
            {"file": SimpleUploadedFile("before.jpg", b"x", content_type="image/jpeg"), "kind": "PHOTO_BEFORE"},
            format="multipart",
        )
        self.assertEqual(upload.status_code, 201, upload.data)
        patched = self.api.patch(f"/api/admin/technical/accidents/{accident.pk}/", {"status": "IN_REPAIR", "actual_cost": "250.00"}, format="json")
        self.assertEqual(patched.status_code, 200, patched.data)

        scoped = self.api.get("/api/admin/technical/accidents/")
        scoped_rows = scoped.data["results"] if isinstance(scoped.data, dict) else scoped.data
        self.assertIn(accident.pk, {row["id"] for row in scoped_rows})
        self.assertNotIn(self.other_vehicle.id, {row["vehicle"] for row in scoped_rows})

        admin_rows = self.admin_api.get("/api/admin/technical/accidents/").data
        admin_rows = admin_rows["results"] if isinstance(admin_rows, dict) else admin_rows
        self.assertIn(accident.pk, {row["id"] for row in admin_rows})

    def test_fuel_partial_patch_recalculation_and_explicit_amount(self):
        response = self.api.post("/api/admin/technical/fuel/", {
            "vehicle": self.vehicle.id,
            "recorded_date": timezone.localdate().isoformat(),
            "odometer_km": 1000,
            "volume": "10", "unit": "LITERS", "unit_price": "2.00", "is_full": True,
        }, format="json")
        self.assertEqual(response.status_code, 201, response.data)
        self.assertEqual(Decimal(response.data["amount"]), Decimal("20.00"))
        pk = response.data["id"]
        url = f"/api/admin/technical/fuel/{pk}/"

        unchanged = self.api.patch(url, {"note": "Observation"}, format="json")
        self.assertEqual(Decimal(unchanged.data["amount"]), Decimal("20.00"))
        repriced = self.api.patch(url, {"unit_price": "3.00"}, format="json")
        self.assertEqual(Decimal(repriced.data["amount"]), Decimal("30.00"))
        refilled = self.api.patch(url, {"volume": "5"}, format="json")
        self.assertEqual(Decimal(refilled.data["liters"]), Decimal("5.00"))
        self.assertEqual(Decimal(refilled.data["amount"]), Decimal("15.00"))
        explicit = self.api.patch(url, {"amount": "99.00"}, format="json")
        self.assertEqual(Decimal(explicit.data["amount"]), Decimal("99.00"))

    def test_immobilized_flag_does_not_bypass_explicit_conflict_confirmation(self):
        repair = Repair.objects.create(
            vehicle=self.vehicle, description="Contrôle", repair_type="Moteur", created_by=self.agence,
        )
        start = timezone.localdate() + timedelta(days=1)
        Reservation.objects.create(
            vehicle=self.vehicle, start_date=start, end_date=start + timedelta(days=1),
            daily_rate_snapshot=Decimal("85"), total_price=Decimal("85"),
            status=Reservation.Status.IN_PROGRESS, reference="RG-CONF1", guest_name="Test",
        )
        saved = self.api.patch(
            f"/api/admin/technical/repairs/{repair.pk}/", {"is_vehicle_immobilized": True}, format="json",
        )
        self.assertEqual(saved.status_code, 200, saved.data)
        self.vehicle.refresh_from_db(); self.assertTrue(self.vehicle.is_active)

        conflict = self.api.post(f"/api/admin/technical/repairs/{repair.pk}/mark-unavailable/", {}, format="json")
        self.assertEqual(conflict.status_code, 409, conflict.data)
        self.vehicle.refresh_from_db(); self.assertTrue(self.vehicle.is_active)

    def test_dashboard_and_reports_real_totals_monthly_per_vehicle_consumption(self):
        today = timezone.localdate()
        FuelRecord.objects.create(vehicle=self.vehicle, recorded_date=today, odometer_km=1000, liters=Decimal("30"), unit=FuelRecord.Unit.LITERS, amount=Decimal("45"), created_by=self.agence)
        Repair.objects.create(vehicle=self.vehicle, description="Réparation", actual_cost=Decimal("100"), estimated_cost=Decimal("90"), status=Repair.Status.REPAIRED, created_by=self.agence)
        Accident.objects.create(vehicle=self.vehicle, actual_cost=Decimal("200"), estimated_cost=Decimal("150"), created_by=self.agence)
        TechnicalInspection.objects.create(vehicle=self.vehicle, visit_date=today, expiration_date=today + timedelta(days=7), status=TechnicalInspection.Status.VALIDE, created_by=self.agence)

        dashboard_response = self.api.get("/api/admin/technical-dashboard/")
        self.assertEqual(dashboard_response.status_code, 200, dashboard_response.data)
        data = dashboard_response.data
        self.assertEqual(data["fuel_expenses"], 45.0)
        self.assertEqual(data["repair_expenses"], 100.0)
        self.assertEqual(data["accident_expenses"], 200.0)
        self.assertEqual(data["technical_expenses_total"], 345.0)
        self.assertEqual(data["vehicles_tracked"], 1)
        self.assertEqual(data["inspections_expiring"], 1)
        self.assertTrue(data["monthly"])
        self.assertTrue(data["by_vehicle"])
        self.assertTrue(data["consumption"])

        reports = self.api.get("/api/admin/technical-reports/")
        self.assertEqual(reports.status_code, 200)
        self.assertEqual(reports.data["expenses"]["total"], 345.0)
        self.assertTrue(reports.data["monthly"])
        self.assertTrue(reports.data["by_vehicle"])

    def test_existing_admin_agence_client_scope_and_no_client_access(self):
        # Existing admin + agence roles remain intact; clients never see internal data.
        self.assertEqual(self.admin.role, User.Role.ADMIN)
        self.assertEqual(self.agence.role, User.Role.AGENCE)
        self.assertEqual(self.client_user.role, User.Role.CLIENT)
        self.assertEqual(self.client_api.get("/api/admin/technical-dashboard/").status_code, 403)
        self.assertEqual(self.client_api.get("/api/admin/technical-reports/").status_code, 403)
        self.assertEqual(self.client_api.get("/api/admin/technical/parts/").status_code, 403)
        self.assertEqual(self.client_api.get("/api/admin/technical/inspections/").status_code, 403)
        self.assertEqual(self.client_api.get("/api/admin/technical/repairs/").status_code, 403)
        self.assertEqual(self.client_api.get("/api/admin/technical/accidents/").status_code, 403)
