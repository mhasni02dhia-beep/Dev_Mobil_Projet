from django.contrib import admin

from .models import Vehicle, VehicleImage


class VehicleImageInline(admin.TabularInline):
    model = VehicleImage
    extra = 1


@admin.register(Vehicle)
class VehicleAdmin(admin.ModelAdmin):
    list_display = (
        "brand",
        "model",
        "category",
        "daily_price",
        "is_active",
        "is_archived",
    )
    list_filter = ("category", "is_active", "is_archived")
    search_fields = ("brand", "model")
    inlines = [VehicleImageInline]


@admin.register(VehicleImage)
class VehicleImageAdmin(admin.ModelAdmin):
    list_display = ("id", "vehicle", "is_primary", "uploaded_at")
    list_filter = ("is_primary",)
