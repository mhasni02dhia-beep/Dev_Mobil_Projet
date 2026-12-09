"""Create fictitious demo data for local development only."""
from datetime import timedelta
from decimal import Decimal
from io import BytesIO

from django.core.files.uploadedfile import SimpleUploadedFile
from django.core.management.base import BaseCommand
from django.utils import timezone
from PIL import Image, ImageDraw

from accounts.models import User
from agency.models import AgencySettings
from notifications.models import Notification
from rentals.models import Rental
from reservations.guest_access import generate_reference, generate_token, hash_token
from reservations.models import Reservation
from vehicles.models import Vehicle, VehicleImage

ADMIN_USERNAME = "admin@gmail.com"
CLIENT_USERNAME = "client@gmail.com"
AGENCE_USERNAME = "agence@gmail.com"
SECOND_CLIENT_USERNAME = "client2.demo"


def migrate_legacy_demo_accounts():
    """Rename local demo accounts without deleting users or historical data."""
    rename_account("admin.rentgo", ADMIN_USERNAME, "admin@gmail.com")
    rename_account("client.demo", CLIENT_USERNAME, "client@gmail.com")
    rename_account("client", CLIENT_USERNAME, "client@gmail.com")


def rename_account(old_username, new_username, new_email):
    old = User.objects.filter(username=old_username).first()
    if old is None or User.objects.filter(username=new_username).exclude(pk=old.pk).exists():
        return
    if User.objects.filter(email__iexact=new_email).exclude(pk=old.pk).exists():
        return
    old.username = new_username
    old.email = new_email
    old.save(update_fields=["username", "email"])


def ensure_agence_account():
    existing = User.objects.filter(username=AGENCE_USERNAME).first()
    if existing is None:
        existing = User.objects.filter(email__iexact=AGENCE_USERNAME).first()
    if existing is not None:
        if existing.role != User.Role.ADMIN:
            existing.role = User.Role.AGENCE
            existing.save(update_fields=["role"])
        return
    User.objects.create_user(
        username=AGENCE_USERNAME,
        email=AGENCE_USERNAME,
        password="Agence@1234",
        first_name="Agence",
        phone="+216 20 000 000",
        role=User.Role.AGENCE,
    )


def prepare_agency_contact():
    agency = AgencySettings.get_instance()
    current_email = (agency.email or "").strip().lower()
    if current_email in {"", "contact@rentgo.local", "contact@rentgo.tn"}:
        agency.email = AGENCE_USERNAME
        agency.save(update_fields=["email"])


def make_photo(vehicle, index):
    colors = [(24, 63, 120), (19, 105, 180), (12, 88, 145), (32, 74, 110)]
    base = colors[index % len(colors)]
    image = Image.new("RGB", (800, 600), base)
    draw = ImageDraw.Draw(image)
    draw.rectangle((0, 430, 800, 600), fill=(245, 247, 250))
    draw.text((40, 480), "RentGo - photo fictive de demonstration", fill=(10, 31, 68))
    draw.text((40, 510), vehicle.full_name, fill=(21, 101, 192))
    buffer = BytesIO()
    image.save(buffer, format="JPEG", quality=85)
    buffer.seek(0)
    return SimpleUploadedFile(
        name=f"vehicle-{vehicle.id}-{index + 1}.jpg",
        content=buffer.read(),
        content_type="image/jpeg",
    )


class Command(BaseCommand):
    help = "Remplit la base locale avec des données fictives (véhicules, comptes, réservations)."

    def handle(self, *args, **options):
        migrate_legacy_demo_accounts()
        ensure_agence_account()
        prepare_agency_contact()
        if User.objects.filter(username=ADMIN_USERNAME).exists():
            # Databases seeded before the calendar feature have guest rows without
            # credentials: backfill them so the guest calendar can be demonstrated.
            for obj in Reservation.objects.filter(
                user__isnull=True, guest_name__gt="", reference__isnull=True
            ):
                reference = generate_reference()
                while Reservation.objects.filter(reference=reference).exists():
                    reference = generate_reference()
                token = generate_token()
                obj.reference = reference
                obj.guest_token_hash = hash_token(token)
                obj.save(update_fields=["reference", "guest_token_hash"])
                self.stdout.write(
                    f"  Invité  : {reference} / {token} ({obj.guest_name})"
                )
            self.stdout.write(
                self.style.WARNING("Données de démonstration déjà présentes. Rien à faire.")
            )
            return

        admin = User.objects.create_superuser(
            username=ADMIN_USERNAME,
            email=ADMIN_USERNAME,
            password="Admin@1234",
            role=User.Role.ADMIN,
            phone="+216 20 000 000",
            first_name="Agence",
            last_name="RentGo",
        )
        client = User.objects.create_user(
            username=CLIENT_USERNAME,
            email=CLIENT_USERNAME,
            password="Client@1234",
            first_name="Sami",
            last_name="Benali",
            phone="+216 21 111 111",
        )
        client2 = User.objects.create_user(
            username=SECOND_CLIENT_USERNAME,
            email="client2@rentgo.local",
            password="Client2@1234",
            first_name="Ines",
            last_name="Trabelsi",
            phone="+216 22 222 222",
        )

        # Conditions are intentionally left empty: the agency fills them in.
        AgencySettings.get_instance()
        AgencySettings.objects.filter(pk=1).update(
            name="RentGo Tunisie",
            phone="+216 20 000 000",
            whatsapp="+216 20 000 000",
            email=AGENCE_USERNAME,
            address="Tunis, Tunisie",
            governorate="Tunis",
            city="Tunis",
            region="Grand Tunis",
            conditions_text="",
        )

        vehicles_data = [
            ("Peugeot", "208", "ECONOMY", "85.00", "MANUAL", "PETROL", 5),
            ("Renault", "Clio", "ECONOMY", "90.00", "AUTOMATIC", "PETROL", 5),
            ("Volkswagen", "Golf", "COMPACT", "120.00", "MANUAL", "DIESEL", 5),
            ("Toyota", "RAV4", "SUV", "210.00", "AUTOMATIC", "HYBRID", 5),
            ("Mercedes", "Classe A", "LUXURY", "320.00", "AUTOMATIC", "PETROL", 5),
            ("Renault", "Trafic", "VAN", "180.00", "MANUAL", "DIESEL", 9),
        ]
        vehicles = []
        for brand, model, category, price, transmission, fuel, seats in vehicles_data:
            vehicle = Vehicle.objects.create(
                brand=brand,
                model=model,
                category=category,
                daily_price=price,
                transmission=transmission,
                fuel=fuel,
                seats=seats,
                description=(
                    f"{brand} {model} confortable et entretenue régulièrement, "
                    "climatisation. Contactez l'agence pour toute information."
                ),
            )
            for index in range(2):
                VehicleImage.objects.create(
                    vehicle=vehicle,
                    image=make_photo(vehicle, index),
                    caption=f"Vue {index + 1}",
                    is_primary=index == 0,
                )
            vehicles.append(vehicle)

        today = timezone.localdate()

        guest_demo_credentials = []

        def reservation(vehicle, user, start, end, status, guest=None, expiry=None):
            days = (end - start).days
            price = Decimal(str(vehicle.daily_price))
            guest = guest or {}
            reference = generate_reference()
            while Reservation.objects.filter(reference=reference).exists():
                reference = generate_reference()
            guest_token = generate_token() if user is None and guest else None
            obj = Reservation.objects.create(
                user=user,
                guest_name=guest.get("name", ""),
                guest_phone=guest.get("phone", ""),
                guest_email=guest.get("email", ""),
                vehicle=vehicle,
                start_date=start,
                end_date=end,
                daily_rate_snapshot=price,
                total_price=price * days,
                status=status,
                customer_note="Démonstration locale.",
                reference=reference,
                guest_token_hash=hash_token(guest_token) if guest_token else "",
                expires_at=expiry,
            )
            if guest_token:
                guest_demo_credentials.append(
                    (reference, guest_token, guest.get("name", "Invité"))
                )
            return obj

        reservation(
            vehicles[0], client, today + timedelta(days=3), today + timedelta(days=6),
            Reservation.Status.PENDING,
        )
        reservation(
            vehicles[1], None, today + timedelta(days=1), today + timedelta(days=4),
            Reservation.Status.PENDING,
            guest={"name": "Guest RentGo", "phone": "+216 23 333 333", "email": "guest@rentgo.local"},
        )
        confirmed = reservation(
            vehicles[2], client, today + timedelta(days=2), today + timedelta(days=5),
            Reservation.Status.CONFIRMED,
        )
        in_progress = reservation(
            vehicles[3], client, today - timedelta(days=1), today + timedelta(days=3),
            Reservation.Status.IN_PROGRESS,
        )
        completed = reservation(
            vehicles[4], client2, today - timedelta(days=10), today - timedelta(days=7),
            Reservation.Status.COMPLETED,
        )
        reservation(
            vehicles[5], client2, today + timedelta(days=5), today + timedelta(days=8),
            Reservation.Status.REJECTED,
        )
        reservation(
            vehicles[0], None, today + timedelta(days=10), today + timedelta(days=12),
            Reservation.Status.CANCELLED,
            guest={"name": "Annulation Test", "phone": "+216 24 444 444", "email": "cancel@rentgo.local"},
        )
        reservation(
            vehicles[1], None, today + timedelta(days=7), today + timedelta(days=9),
            Reservation.Status.PENDING,
            guest={"name": "Demande Expirée", "phone": "+216 25 555 555", "email": "expired@rentgo.local"},
            expiry=timezone.now() - timedelta(hours=1),
        )

        Rental.objects.create(
            reservation=in_progress,
            vehicle=vehicles[3],
            pickup_date=today - timedelta(days=1),
            status=Rental.Status.ACTIVE,
        )
        Rental.objects.create(
            reservation=completed,
            vehicle=vehicles[4],
            pickup_date=today - timedelta(days=10),
            return_date=today - timedelta(days=7),
            status=Rental.Status.COMPLETED,
        )
        Notification.objects.create(
            user=None,
            title="Bienvenue sur RentGo",
            body="Les données de démonstration sont prêtes.",
        )
        Notification.objects.create(
            user=client,
            reservation=confirmed,
            title="Réservation confirmée",
            body="Votre réservation de démonstration est confirmée.",
        )

        self.stdout.write(
            self.style.SUCCESS(
                "Données fictives créées.\n"
                f"  Admin   : {ADMIN_USERNAME} / Admin@1234\n"
                f"  Client  : {CLIENT_USERNAME} / Client@1234\n"
                f"  Client2 : {SECOND_CLIENT_USERNAME} / Client2@1234"
            )
        )
        for reference, token, name in guest_demo_credentials:
            self.stdout.write(
                f"  Invité  : {reference} / {token} ({name})"
            )
