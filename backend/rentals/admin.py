from django.contrib import admin

from .models import Rental


@admin.register(Rental)
class RentalAdmin(admin.ModelAdmin):
    list_display = ("id", "vehicle", "reservation", "pickup_date", "return_date", "status")
    list_filter = ("status", "pickup_date")
    readonly_fields = ("created_at", "updated_at")
