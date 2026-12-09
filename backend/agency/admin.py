from django.contrib import admin

from .models import AgencySettings


@admin.register(AgencySettings)
class AgencySettingsAdmin(admin.ModelAdmin):
    list_display = ("name", "city", "governorate", "phone", "updated_at")
    readonly_fields = ("currency", "currency_symbol", "updated_at")
    fieldsets = (
        ("Agence", {"fields": ("name", "address", "phone", "whatsapp", "email")}),
        ("Localisation", {"fields": ("governorate", "city", "region")}),
        ("Conditions", {"fields": ("conditions_text",)}),
        ("Devise", {"fields": ("currency", "currency_symbol", "updated_at")}),
    )

    def has_add_permission(self, request):
        return not AgencySettings.objects.exists()

    def has_delete_permission(self, request, obj=None):
        return False
