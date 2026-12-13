# API REST RentGo V2 (marché tunisien)

Base URL (émulateur Android) : `http://10.0.2.2:8000/api/`
Base URL (PC) : `http://127.0.0.1:8000/api/`

Format : JSON (`multipart/form-data` pour les photos).  
Devise : **TND / DT** (devise et symbole exposés par `/api/agency/settings/`, non modifiables).  
Authentification : `Authorization: Token <clé>` (DRF TokenAuthentication).  
Rôle administrateur : **jamais** lu depuis le corps de requête ; vérifié côté serveur via `IsAdminRole`.  
Téléphones : format tunisien `+216` (8 chiffres après l'indicatif). Dates : `YYYY-MM-DD` côté API, affichées `JJ/MM/AAAA` dans l'application.

## Réponses d'erreur

```json
{"detail": "Accès réservé à l'administrateur de l'agence."}
```

ou, pour les champs :

```json
{"end_date": ["La date de retour doit être strictement après la date de départ."]}
```

Codes : `200`, `201`, `204`, `400` (validation), `401` (token manquant/invalide), `403` (rôle), `404`.

---

## Comptes — `/api/accounts/`

| Méthode | Endpoint | Auth | Description |
|---|---|---|---|
| POST | `register/` | Non | Crée un compte **CLIENT**. Le champ `role` est ignoré. |
| POST | `login/` | Non | Connexion client. Refuse un compte admin. |
| POST | `admin-login/` | Non | Connexion admin. Refuse un compte client. |
| POST | `logout/` | Oui | Supprime le token courant. |
| GET | `me/` | Oui | Profile du token courant. |
| PATCH / PUT | `me/` | Oui | Modifier `email`, `first_name`, `last_name`, `phone`. `role`, `is_staff`, `is_superuser` sont ignorés/refusés. |
| POST | `password-reset/` | Non | Demander un lien de reset e-mail. Réponse générique ; lien `rentgo://password-reset?uid=...&token=...`. En `DEBUG`, impression console ; sinon e-mail. |
| POST | `password-reset-confirm/` | Non | `{uid, token, password}` ; `password` minimum 8 ; renouvelle `password`, invalide le token DRF après reset. |

`POST register/` :

```json
{
  "username": "sami",
  "email": "sami@exemple.tn",
  "password": "MotDePasse@123",
  "first_name": "Sami",
  "last_name": "Benali",
  "phone": "+216 21 111 111"
}
```

Réponse (login / register) :

```json
{
  "token": "99b1...",
  "user": {
    "id": 2,
    "username": "sami",
    "email": "sami@exemple.tn",
    "role": "CLIENT",
    "display_name": "Sami Benali"
  }
}
```

---

## Véhicules — `/api/vehicles/`

| Méthode | Endpoint | Auth | Description |
|---|---|---|---|
| GET | `vehicles/` | Non | Catalogue (actifs, non archivés). Admin voit tout. |
| GET | `vehicles/{id}/` | Non | Fiche détaillée + photos. |
| POST | `vehicles/` | Admin | Créer un véhicule. |
| PUT/PATCH | `vehicles/{id}/` | Admin | Modifier le véhicule. |
| DELETE | `vehicles/{id}/` | Admin | **Archive** (pas de suppression définitive). |
| POST | `vehicles/{id}/images/` | Admin | Ajouter une ou plusieurs photos. |
| DELETE | `vehicles/{id}/images/{image_id}/` | Admin | Supprimer une photo. |

Alias explicites pour l'application Android : `admin/vehicles/`, `admin/vehicles/{id}/`, `admin/vehicles/{id}/images/...` (mêmes permissions).

Filtres `GET /vehicles/` : `search` (marque/modèle), `category` (`ECONOMY|COMPACT|SUV|LUXURY|VAN`), `min_price`, `max_price`, `start_date`, `end_date` (exclut les véhicules occupés sur la période).

Exemple de véhicule :

```json
{
  "id": 1,
  "full_name": "Peugeot 208",
  "category": "ECONOMY",
  "category_display": "Économique",
  "daily_price": "85.00",
  "transmission_display": "Manuelle",
  "fuel_display": "Essence",
  "seats": 5,
  "is_available_now": true,
  "available_for_period": null,
  "images": [
    {"id": 1, "image": "http://10.0.2.2:8000/media/vehicles/1/photo.jpg", "is_primary": true}
  ]
}
```

Upload de photos (`multipart/form-data`) : champ répété `images`.

---

## Réservations — `/api/reservations/`

| Méthode | Endpoint | Auth | Description |
|---|---|---|---|
| POST | `reservations/` | Facultative | Demande invitée ou connectée. |
| GET | `reservations/mine/` | Oui | Uniquement les réservations du token courant (filtres calendrier). |
| GET | `reservations/{id}/` | Oui | Détail (propriétaire ou admin uniquement). |
| POST | `reservations/{id}/cancel/` | Oui | Annulation selon les règles. |
| POST | `reservations/guest/lookup/` | Non | Retrouver une réservation invitée avec référence + code secret. |
| POST | `reservations/guest/cancel/` | Non | Annuler une réservation invitée avec les mêmes identifiants. |
| GET | `reservations/availability/` | Non | Disponibilité d'un véhicule sur une période (aucune donnée client). |

Création :

```json
{
  "vehicle_id": 1,
  "start_date": "2026-12-10",
  "end_date": "2026-12-13",
  "guest_name": "Invité RentGo",
  "guest_phone": "+216 23 333 333",
  "guest_email": "invite@rentgo.local",
  "customer_note": "Vol voiture",
  "pickup_governorate": "Tunis",
  "pickup_city": "Tunis",
  "pickup_time": "08:00",
  "return_time": "11:00"
}
```

`pickup_governorate` et `pickup_city` sont **facultatifs** (chaînes vides par défaut) : lieu de prise en charge souhaité par le client. `pickup_time` / `return_time` sont des heures **indicatives facultatives** (`null` si absentes) ; l'affichage mobile indique alors « Heure non précisée ». La disponibilité reste calculée par jour.  
Les coordonnées invitées ne sont requises que sans token. Avec token, elles sont ignorées et le `User` est enregistré.  
Le serveur calcule `duration_days`, fige `daily_rate_snapshot`, calcule `total_price`, fixe `expires_at`, attribue une `reference` publique et crée le statut `PENDING`.

Réponse de création (extrait) :

```json
{
  "id": 12,
  "reference": "RG-AB12CD",
  "guest_access_token": "7dGf...",
  "start_date": "2026-12-10",
  "end_date": "2026-12-13",
  "pickup_time": "08:00:00",
  "return_time": "11:00:00"
}
```

`guest_access_token` est **renvoyé une seule fois**, uniquement pour une demande invitée, et n'apparaît dans aucun endpoint de lecture. Le serveur ne stocke que `SHA-256(token)` (`guest_token_hash`, jamais exposé). L'accès invité exige le couple `reference` + `access_token` ; un couple erroné répond `403`.

Convention de période (calendriers client et admin) : **départ inclus, retour exclu `[start_date, end_date)`**. Une réservation qui se termine le 13 et une autre qui commence le 13 ne se chevauchent pas.

Filtres partagés `GET /api/reservations/mine/` et `GET /api/admin/reservations/` :

| Paramètre | Exemple | Effet |
|---|---|---|
| `start_date` | `2026-11-01` | Réservations qui se terminent après cette date. |
| `end_date` | `2026-12-01` | Réservations qui commencent avant cette date. |
| `vehicle_id` | `3` | Uniquement ce véhicule. |
| `status` | `PENDING` | Uniquement ce statut. |

Les deux bornes peuvent être utilisées ensemble ou séparément ; `end_date` doit être strictement après `start_date` (sinon `400`). Le filtrage est appliqué côté serveur : le client Android n'est jamais la seule protection.

`GET /api/reservations/availability/?vehicle_id=1&start_date=2026-12-10&end_date=2026-12-13&exclude_id=5` répond :

```json
{"vehicle_id": 1, "start_date": "2026-12-10", "end_date": "2026-12-13", "available": true}
```

`exclude_id` permet d'ignorer la réservation courante lors d'une modification. Seuls `CONFIRMED` et `IN_PROGRESS` bloquent ; `PENDING`, `REJECTED`, `CANCELLED` et `COMPLETED` libèrent le véhicule.

Règles : `end_date > start_date`, `start_date >= aujourd'hui`, pas de conflit avec `CONFIRMED`/`IN_PROGRESS`. `PENDING` ne bloque pas.

Annulation : `PENDING` toujours ; `CONFIRMED` au moins 24 h avant le début ; sinon `400`.

---

## Administration — `/api/admin/`

| Méthode | Endpoint | Description |
|---|---|---|
| GET | `dashboard/` | Compteurs véhicules / en attente / confirmées / locations actives. |
| GET | `clients/` | Liste des clients (`role=CLIENT`). Le endpoint réellement exposé est `/api/admin/clients/`, admin uniquement. |
| GET | `accounts/` | `/api/admin/accounts/`, admin. `scope=ALL|CLIENT|ADMIN|SUSPENDED`, `search`. |
| GET | `logs/` | `/api/admin/logs/`, admin. `action`, `action_prefix`, `actor`, `target`, `search`, `start_date`, `end_date`. |
| POST | `accounts/{id}/suspend/` | `/api/admin/accounts/{id}/suspend/`, admin. `reason` obligatoire ; `is_active=false`, motif/date, révocation token. |
| POST | `accounts/{id}/reactivate/` | `/api/admin/accounts/{id}/reactivate/`, admin. `is_active=true`, motif/date remis à vide. |
| GET | `reservations/?status=PENDING` | File de demandes (filtres `start_date`, `end_date`, `vehicle_id`, `status`, `search`). Alimente le calendrier admin. |
| GET | `reservations/{id}/` | Détail + coordonnées client. |
| POST | `reservations/{id}/accept/` | Re-vérifie la disponibilité sous transaction + verrou. |
| POST | `reservations/{id}/reject/` | Refuse une demande en attente (`note` optionnel). |
| POST | `reservations/expire-pending/` | Refuse les demandes expirées. |
| GET | `rentals/` | Locations (filtres `status=ACTIVE|COMPLETED`, `vehicle_id`, `start_date`, `end_date` sur la réservation associée). |
| POST | `reservations/{id}/start-rental/` | Crée une location depuis une réservation confirmée. |
| POST | `rentals/{id}/return/` | Enregistre le retour et termine la location. |
| GET | `transactions/` | `/api/admin/transactions/`, admin. `method`, `status`, `search`, `start_date`, `end_date`. Suivi interne espèces/TPE/à régler, pas paiement online. |
| POST | `transactions/` | `/api/admin/transactions/`, admin. `{reservation, amount, method, status, note}` ; `method=CASH|TPE|PAY_AT_PICKUP`, `status=PAID|PENDING|PARTIAL|CANCELLED`. |
| PATCH | `transactions/{id}/` | `/api/admin/transactions/{id}/`, admin. Modifier `amount`, `method`, `status`, `note`. |

Tous ces endpoints exigent le rôle `ADMIN` côté serveur.

Dashboard :

```json
{
  "vehicles": 6,
  "pending_reservations": 3,
  "confirmed_reservations": 1,
  "active_rentals": 1
}
```

Conflit à l'acceptation :

```json
{"vehicle": ["Ce véhicule vient d'être réservé sur cette période par une autre demande."]}
```

---

## Paramètres de l'agence — `/api/agency/settings/`

Enregistrement singleton (`pk=1`) contenant les informations publiques de l'agence.  
Lecture publique (clients), écriture réservée au rôle `ADMIN`.  
Les champs `conditions_text` sont un **texte libre saisi par l'agence** : l'application n'invente aucune condition légale ou commerciale et affiche « Aucune condition renseignée par l'agence. » quand le texte est vide.

| Méthode | Endpoint | Auth | Description |
|---|---|---|---|
| GET | `agency/settings/` | Non | Informations publiques de l'agence. |
| PUT | `agency/settings/` | Admin | Remplacement complet des champs modifiables. |
| PATCH | `agency/settings/` | Admin | Mise à jour partielle. |

Champs modifiables : `name`, `phone`, `whatsapp`, `email`, `address`, `governorate`, `city`, `region`, `conditions_text`.  
Champs en lecture seule : `id`, `currency` (`TND`), `currency_symbol` (`DT`), `updated_at`.

Exemple de réponse :

```json
{
  "id": 1,
  "name": "RentGo Tunisie",
  "phone": "+216 20 000 000",
  "whatsapp": "+216 20 000 000",
  "email": "contact@rentgo.tn",
  "address": "Tunis, Tunisie",
  "governorate": "Tunis",
  "city": "Tunis",
  "region": "Grand Tunis",
  "conditions_text": "",
  "currency": "TND",
  "currency_symbol": "DT",
  "updated_at": "2026-11-29T10:00:00Z"
}
```

---

## Locations et notifications

| Méthode | Endpoint | Auth | Description |
|---|---|---|---|
| GET | `rentals/mine/` | Oui | Locations du client connecté. |
| GET | `notifications/` | Oui | Notifications client (ou admin). |
| POST | `notifications/{id}/read/` | Oui | Marquer comme lue. |
| POST | `notifications/read-all/` | Oui | Tout marquer comme lu. |

## Expiration

Durée configurable par la variable d'environnement `PENDING_EXPIRY_HOURS` (défaut : `48`).  
Commande : `python manage.py expire_pending`.

---

## Gestion technique et maintenance

Base authentifiée `/api/`, rôles **ADMIN** global + **AGENCE** `Vehicle.owner` / `SparePart.owner`; `CLIENT` `403`. Endpoints additifs `admin/technical/`, `admin/technical-dashboard/`, `admin/technical-reports/`. Fichier complet [`docs/RENTGO_TECHNICAL_MAINTENANCE.md`](../docs/RENTGO_TECHNICAL_MAINTENANCE.md). 

- `fuel/`, `fuel/{id}/`, `fuel/statistics/`, `fuel/monthly/`
- `inspections/`, `inspections/{id}/`, `inspections/{id}/attachments/`, `inspections/{id}/attachments/{attachment_id}/`, `inspections/scan-alerts/`
- `parts/`, `parts/{id}/`, `parts/{id}/stock-in/`, `parts/{id}/stock-out/`, `parts/stock-movements/`, `parts/low-stock/`, `parts/stock-value/`
- `repairs/`, `repairs/{id}/`, `repairs/{id}/add-part/`, `repairs/{id}/assign-garage/`, `repairs/{id}/mark-unavailable/`, `repairs/{id}/attachments/`, `repairs/{id}/attachments/{attachment_id}/`
- `accidents/`, `accidents/{id}/`, `accidents/{id}/attachments/`, `accidents/{id}/attachments/{attachment_id}/`

Préfixe complet pour les routers `admin/technical/`. CRUD `GET`, `POST`, `PATCH`, `PUT`, `DELETE`; attachments `multipart/form-data`. Erreurs DRF `detail`, `error`, `message`, `non_field_errors`, lists/objects; `400`, `403`, `404`, `409`. 

Carburant `unit=LITERS|KWH`, `is_full`, `odometer_km`, `unit_price`, `amount`, `station`, `volume`. Inspection `VALIDE`, `EXPIRE`, `REFUSE`, `A_REVOIR`, `alert_days`, `expiration_date`. Pièces `reference`, `category`, `supplier`, `quantity_minimum`, `storage_location`, `total_stock_value`, `IN`, `OUT`, `unit_cost`, `reservation`, `vehicle`, `repair`, `created_by`. Réparation `DECLARED`, `DIAGNOSIS`, `IN_REPAIR`, `WAITING_PARTS`, `REPAIRED`, `CLOSED`, `parts_cost`, `actual_cost`, `total_cost`. Accident `DECLARED`, `INSURANCE_PENDING`, `UNDER_REVIEW`, `IN_REPAIR`, `REPAIRED`, `CLOSED`, `damage_level`, `estimated_cost`, `actual_cost`, `insurance`, `claim_number`, `garage`, `PHOTO_BEFORE`, `PHOTO_AFTER`, `DOCUMENT`. 

Stock + `add_repair_part`, `stock_in`, `stock_out`. `@transaction.atomic`, `select_for_update`, no-overdraw, `WHERE quantity_available >= quantity`, `F`. 

Conflit `CONFIRMED`, `IN_PROGRESS`, `[start_date,end_date)`, `mark-unavailable`, `force`, `409`, `requires_confirmation`, `conflicts`. Sans confirmation explicite pas de `force=true`; `force` ne permet pas un autre propriétaire / rôle. Aucune réservation n'est modifiée. Success `Vehicle.is_active=false`. 

Migration `technical_maintenance.0001_initial`; `notifications.0002_notification_event_key_notification_event_type`; `event_key`, `event_type`.
