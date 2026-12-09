from django.db import models


class AgencySettings(models.Model):
    """Single editable record holding the agency's public information.

    Conditions are free text supplied by the agency: the application never
    invents legal or commercial terms.
    """

    name = models.CharField(max_length=120, default="RentGo")
    phone = models.CharField(max_length=30, blank=True)
    whatsapp = models.CharField(max_length=30, blank=True)
    email = models.EmailField(blank=True)
    address = models.CharField(max_length=250, blank=True)
    governorate = models.CharField(max_length=80, blank=True)
    city = models.CharField(max_length=80, blank=True)
    region = models.CharField(max_length=80, blank=True)
    conditions_text = models.TextField(blank=True)

    # The Tunisian dinar is fixed for this project; exposed to clients for display.
    currency = models.CharField(max_length=3, default="TND", editable=False)
    currency_symbol = models.CharField(max_length=4, default="DT", editable=False)

    updated_at = models.DateTimeField(auto_now=True)

    class Meta:
        verbose_name = "Paramètres de l'agence"
        verbose_name_plural = "Paramètres de l'agence"

    def __str__(self):
        return f"Paramètres de l'agence — {self.name}"

    @classmethod
    def get_instance(cls):
        """Always return the singleton row (pk=1)."""
        instance, _ = cls.objects.get_or_create(pk=1, defaults={"name": "RentGo"})
        return instance
