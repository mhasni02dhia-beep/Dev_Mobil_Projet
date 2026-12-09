from django.contrib import admin
from django.contrib.auth.admin import UserAdmin

from .models import User


@admin.register(User)
class RentGoUserAdmin(UserAdmin):
    fieldsets = UserAdmin.fieldsets + (
        ("RentGo", {"fields": ("role", "phone")}),
    )
    list_display = ("username", "email", "role", "phone", "is_active")
    list_filter = ("role", "is_active")
