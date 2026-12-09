from django.core.management.base import BaseCommand

from reservations.services import expire_pending_reservations


class Command(BaseCommand):
    help = "Refuse automatiquement les demandes PENDING arrivées à expiration."

    def handle(self, *args, **options):
        count = expire_pending_reservations()
        self.stdout.write(
            self.style.SUCCESS(f"{count} demande(s) expirée(s) traitée(s).")
        )
