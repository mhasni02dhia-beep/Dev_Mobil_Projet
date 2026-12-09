"""Petit contrôle manuel des endpoints (aucun serveur nécessaire)."""
import os

os.environ.setdefault("DJANGO_SETTINGS_MODULE", "rentgo_backend.settings")
import django

django.setup()

from rest_framework.test import APIClient

api = APIClient()

settings = api.get("/api/agency/settings/")
print(
    "GET /api/agency/settings/ ->",
    settings.status_code,
    "devise:",
    settings.data.get("currency"),
    settings.data.get("currency_symbol"),
)

vehicles = api.get("/api/vehicles/")
print("GET /api/vehicles/ ->", vehicles.status_code, "count:", len(vehicles.data))
if vehicles.data:
    print("first image:", vehicles.data[0]["images"][0]["image"])

client_login = api.post(
    "/api/accounts/login/",
    {"username": "client@gmail.com", "password": "Client@1234"},
    format="json",
)
print("POST /api/accounts/login/ ->", client_login.status_code)
client_token = client_login.data.get("token")
api.credentials(HTTP_AUTHORIZATION=f"Token {client_token}")
mine = api.get("/api/reservations/mine/")
print("GET /api/reservations/mine/ ->", mine.status_code, "count:", len(mine.data))

api.credentials()
admin_login = api.post(
    "/api/accounts/admin-login/",
    {"username": "admin@gmail.com", "password": "Admin@1234"},
    format="json",
)
print("POST /api/accounts/admin-login/ ->", admin_login.status_code)
api.credentials(HTTP_AUTHORIZATION=f"Token {admin_login.data.get('token')}")
print("GET /api/admin/dashboard/ ->", api.get("/api/admin/dashboard/").data)
print(
    "GET /api/admin/reservations/?status=PENDING ->",
    api.get("/api/admin/reservations/?status=PENDING").status_code,
)
print("GET /api/admin/rentals/ ->", api.get("/api/admin/rentals/").status_code)
