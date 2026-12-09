from django.contrib import admin

from .models import Reservation


@admin.register(Reservation)
class ReservationAdmin(admin.ModelAdmin):
    list_display = (
        "id",
        "vehicle",
        "customer_name",
        "start_date",
        "end_date",
        "total_price",
        "status",
        "expires_at",
    )
    list_filter = ("status", "start_date")
    search_fields = ("guest_name", "guest_email", "user__username", "vehicle__brand")
    readonly_fields = ("daily_rate_snapshot", "total_price", "created_at", "updated_at")
