# Changelog Design RentGo V3

## Correctif — Connexions ADMIN / AGENCE hors ligne (12/12/2026)

- `LocalRentGoApi.adminLogin` accepte désormais `ADMIN` **et** `AGENCE`, comme le backend `AdminLoginSerializer`, au lieu de `ADMIN` seul.
- `LocalRentGoApi.login` renvoie « Utilisez la connexion administrateur. » quand un compte gestionnaire est saisi dans le formulaire client, au lieu d'un refus ambigu.
- `ApiClient.errorMessage` relaie le message réel des échecs `LocalCall.LocalException` ; les erreurs métier hors ligne (« Identifiants incorrects. », « Accès administrateur refusé. », stock, validations) ne sont plus remplacées par « Une erreur est survenue… ».
- Vérifié sur émulateur hors ligne : `admin@gmail.com` / `Admin@1234` et `agence@gmail.com` / `Agence@1234` ouvrent `AdminDashboardActivity` (sessions `ADMIN` / `AGENCE`), le formulaire client explique le bon chemin, aucun crash `AndroidRuntime`.
- APK Debug taille `7901653` octets, SHA-256 `F9D62F79F5A935D2F4C84FDD548396D951D8E24BF881854ECD493C03007A014B`.

## Add-on — Gestion technique et maintenance

- Backend `technical_maintenance` (`models`, `serializers`, `views`, `services`, `urls`, `tests`, `admin`, migration `0001_initial`), `INSTALLED_APPS`, `rentgo_backend/urls.py`, migrations add causales `notifications/0002`, `vehicles/0002`, `accounts/0004`; `backend/db.sqlite3` conservé, aucun reset.
- Six modules réels **ADMIN + AGENCE** : carburant (litres / kWh, plein complet / partiel, kilométrage, prix unitaire, montant, station, consommation fiable plein → plein seulement) ; visites techniques (`VALIDE`, `EXPIRE`, `REFUSE`, `A_REVOIR`, alertes `30 / 15 / 7` configurables, pièces jointes, refus jamais valide) ; pièces de rechange (`IN` / `OUT` atomiques sans découvert, stock mini, emplacement, valeur, trace mouvement + véhicule + réservation + utilisateur) ; pannes / réparations (`DECLARED`, `DIAGNOSIS`, `IN_REPAIR`, `WAITING_PARTS`, `REPAIRED`, `CLOSED`, `add-part` avec déduction stock + coût automatique) ; accidents (`DECLARED`, `INSURANCE_PENDING`, `UNDER_REVIEW`, `IN_REPAIR`, `REPAIRED`, `CLOSED`, photos avant / après + documents + assurance) ; tableau de bord + rapports (`monthly`, `by_vehicle`, `consumption`, `fuel`, totaux `DT`).
- Permissions serveur : `ADMIN` global, `AGENCE` limité à `Vehicle.owner` / `SparePart.owner`, `CLIENT` `403` sur tous les endpoints techniques ; jamais uniquement côté Android.
- Conflit `CONFIRMED` / `IN_PROGRESS` : `mark-unavailable` `force=false` → `409` + `conflicts`, `force=true` seulement après confirmation administrateur explicite ; `Vehicle.is_active=false` ; aucune réservation créée / modifiée / annulée / déplacée. `is_vehicle_immobilized` ne contourne pas la confirmation.
- Notifications additives `Notification.event_key` / `event_type`, `technical.inspection_expiring`, `technical.inspection_expired`, `technical.low_stock`, déduplication `event_key` ; seuils configurables.
- Android Java + XML : `AdminTechnicalMaintenanceActivity` (hub), `AdminFuelActivity`, `AdminInspectionsActivity`, `AdminPartsActivity`, `AdminRepairsActivity`, `AdminAccidentsActivity`, `AdminTechnicalDashboardActivity`, `TechnicalModels`, `TechnicalReporting`, `TechnicalUi`, `TechnicalCardAdapter`, `TechnicalBarChart`, `AdminDashboard.btnAdminTechnical`, `RentGoApi` ; offline `LocalRentGoApi`, `LocalDatabase`, `LocalRentGoStore` listes additives + `nextTechnicalId`, `AppNotification.event_key` / `event_type`, **`rentgo_local.sqlite` / `rentgo_state` conservés** ; aucune synchro Django revendiquée.
- **52 backend tests OK** (dont 10 techniques), `check` / `makemigrations --check` / `migrate --check` OK, `smoke_api.py` OK, tests JVM 5/5 (`TechnicalReportingTest` 3 + `ApiClientErrorMessageTest` 2), `assembleDebug lint testDebugUnitTest` **BUILD SUCCESSFUL**, lint **0 erreur**, APK Debug taille `7901653` octets SHA-256 `F9D62F79F5A935D2F4C84FDD548396D951D8E24BF881854ECD493C03007A014B`.
- Runtime vérifié : ADMIN + AGENCE offline (hub, six écrans, CRUD pièces, persistance après relance), CLIENT refusé, régressions admin + client, endpoints serveur `200` ADMIN / `403` CLIENT.

## Add-on — Compte `AGENCE` scoped à ses véhicules

- `User.Role.AGENCE`, migration `accounts/0004_alter_user_role`, `agence@gmail.com`, `Agence@1234`, connexion `AdminLogin` `ADMIN` + `AGENCE`.
- `Vehicle.owner` nullable FK `User` `related_name=vehicles`, migration `vehicles/0002_vehicle_owner`, `owner_name`; pas de `owner` accepté client ; `AGENCE` `create.owner=request.user`, `ADMIN` `owner=null`, `owner` préservé `PUT` / `PATCH`, données existantes `owner=null`.
- `IsManagerRole`, `can_manage_vehicle`, `can_manage_reservation`, queryset `owner`, object checks + calendar `vehicle__owner`, `AdminReservationViewSet`, `VehicleViewSet`, `AdminRentalViewSet`, `StartRentalView`, `ReturnRentalView`, `AdminDashboardView`, accept / reject + photos + `uploadImages`, `deleteImage`.
- `AGENCE` voit / crée / modifie / patch / `Supprimer` / `Archiver`, photos + réservations + calendrier + locations + demandes **de ses voitures seulement**, `AdminDashboard` scoped ; admin global `ADMIN` inchangé ; client `CLIENT` `403` ; hard-delete sans historique / `Archiver` avec réservations.
- Admin-only `AdminClients`, `AdminLogs`, `AdminTransactions`, `AdminSettings`, `expire-pending`, `IsAdminRole`, `expire`, `accounts`, `agency`, `transactions`, `rentals admin-only`, `AdminLogin` restrictions.
- `DELETE` `VehicleViewSet.perform_destroy` hard-delete sans `reservations`, `Archiver` si historique ; `Supprimer` app ; `vehicle.delete`, `vehicle.archive`, `vehicle.create`, `vehicle.update`, `photo.*`, `reservation.*`, `rental.*`, `AuditLog`.
- Android `ROLE_AGENCE`, `isAgence`, `isManager`, `renderUser`, `Splash`, `AdminLogin`, `Profile`, `AdminDashboard.applyRoleVisibility`, `Vehicle.owner`, `owner_name`, `btnDeleteVehicle` + `btnArchive`, additive no removal.
- Offline SQLite `AGENCE`, `Vehicle.owner`, `listVehicles`, `adminReservations`, `adminRentals`, `canManageReservation`, `createVehicle owner`, `accept/reject/start/return`, `deleteVehicle`, `recordAudit`, `SQLite` snapshot.
- `seed_demo` `ensure_agence_account`, rename `agence@gmail.com`, preserve legacy, `AgencySettings.email`, no fake ownership, existing `owner=null`.
- **42 backend tests OK**, incl `AgenceVehiclePermissionsTests` create + edit + delete + list + calendar + accept + reject + rental + scope + `CLIENT` `403` + `ADMIN` global + login, smoke OK, `assembleDebug` + lint + reinstall OK.

## Add-on — Offline SQLite complet / test téléphone

### ApiClient
- Runtime `offline_sqlite`, **default ON**, `Django REST + SQLite serveur` optionnel.
- `LocalRentGoApi`, `LocalRentGoStore`, `LocalCall`, `LocalDatabase`, `LocalUser`, `LocalPasswordResetToken`, **conservés + activés en mode offline**.
- `Profile` `spinnerDataMode`, reset session + restart, **Profile `Mode données`**.
- Pas de suppression du backend Django REST + SQLite, pas de webview, pas de rebuild app Flutter / autre.
- **Pas de synchronisation** offline ↔ Django, pas de fausses données hors base locale de démo explicite.

### Persistance
- `SQLiteOpenHelper` **`rentgo_local.sqlite`**, table **`rentgo_state`**, snapshot JSON, `synchronized`, `ContentValues`, `CONFLICT_REPLACE`.
- Migration **SharedPreferences `rentgo_local_java_db` `db` JSON → SQLite** si SQLite vide.
- `normalize` lists + ids + agency + `transactions` + `auditLogs` + `passwordResetTokens`, legacy safe.
- Fichiers photos `files/vehicle_images`, `file://`, copie réelle de `MultipartBody`, caption, `is_primary`, `nextImageId`, `Uri`, extension, path-safe delete + promotion.
- Backend Django `db.sqlite3` inchangé.

### Complément local Phase1–5
- **Accounts** register + login + profile + `is_active`, `suspended_reason`, `suspended_at`, `account.register`, `account.update`, `account.suspend`, `account.reactivate`, `account.password_reset`, self-suspension + last-admin + reason, scope `CLIENT(S)`, `ADMIN(S)`, `SUSPENDED`, search.
- **Password reset** offline `rentgo://password-reset`, `uid`, `token`, `PasswordResetConfirm`, min 8, `expiresAt`, `used`, log `RentGoOffline`, non-disclosure.
- **Vehicles** create + update + patch + `full_name`, `category_display`, `transmission_display`, `fuel_display`, `daily_price`, `seats`, `description`, `is_active`, `is_archived`, validation + admin + `vehicle.*`; `min/max`, availability `[start,end)`, `PENDING` non bloquant, `CONFIRMED` / `IN_PROGRESS`; `deleteVehicle` offline history-free + `vehicle.delete`.
- **Photos** upload + delete + `photo.upload`, `photo.delete`, `Glide` `file://`, placeholder only when no real photo.
- **Reservations** `PENDING`, `CONFIRMED`, `REJECTED`, `CANCELLED`, `IN_PROGRESS`, `COMPLETED`, `[start_date,end_date)`, `end_date>start_date`, `start_date>=today`, `PENDING`, accept recheck, `expires_at` + `expire-pending` local (48 h par défaut), guest `RG-XXXXXX`, SHA-256 + token once, customer + admin + price `daily_rate_snapshot` + `total`, `pickup_time`, `return_time`, location + `Heure non précisée`, cancel rules + `reservation.*`.
- **Rentals** `ACTIVE`, `COMPLETED`, `start`, `return`, admin + `rental.*`, filters `status`, `vehicle_id`, `start_date`, `end_date`.
- **Transactions internes** `InternalTransaction`, **no online payment**, `CASH`, `TPE`, `PAY_AT_PICKUP`, `PAID`, `PENDING`, `PARTIAL`, `CANCELLED`, `BigDecimal`, `amount`, `note`, `reservation`, `recorded_by`, `created_at`, `updated_at`, `reservation_*`, `method_display`, `status_display`, `recorded_by_name`, `GET` + `POST` + `PATCH`, `deleteTransaction` **offline only** + `transaction.*`, filters + real data.
- **AuditLog** real local `AuditLog`, `recordAudit`, `action`, `action_prefix`, `actor`, `target`, `ip_address=offline`, `created_at`, dates, search + recent + `transaction.*` + existing `reservation/rental/account/vehicle/photo/agency`.
- **AgencySettings** + update + `agency.settings`, no invented legal conditions.
- **Notifications** local read, no invented notifications.
- **Local seeded demo** only on empty db: `admin@gmail.com`, `client@gmail.com`, `agence@gmail.com`, `client2.demo`, `Admin@1234`, `Client@1234`, `Agence@1234`, `Client2@1234`, 6 demo vehicles + agency `RentGo Tunisie`, no reservations / rentals / transactions / photos / audit invented.
- Offline UI existing + added buttons **Supprimer** hidden unless `ApiClient.isLocalMode`.

### Build / tests
```text
gradlew assembleDebug BUILD SUCCESSFUL
SQLite rentgo_local.sqlite + rentgo_state created
SQLite snapshot counts checked: 3 users + 6 vehicles + real fields, no secrets output
```
**Remaining**: no full CRUD instrumented test suite for every entity, no offline sync, no permanent delete everywhere, no release.

## Phase 5.5 — Mode sombre

### Android
- Racine `Theme.Material3.DayNight.NoActionBar` (remplace la racine Light, sans supprimer styles / ids / écrans).
- `ThemeManager`
  - modes `system`, `light`, `dark`
  - `AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM`, `MODE_NIGHT_NO`, `MODE_NIGHT_YES`
  - persistance locale `SharedPreferences` `rentgo_theme` / `mode`
  - valeurs sûres `system` ; choix `Système`, `Clair`, `Sombre`
- Initialisation `RentGoApp.onCreate` avec thème sauvegardé.
- `ProfileActivity` section **Mode sombre** + `spinnerTheme`, client + invité + admin + toutes activités partagées.
- `res/values-night/colors.xml` palette Stitch `dark-*`, alias legacy, surfaces / texte / feedback / calendrier remappés.
- `res/values-night/themes.xml` Material3 night, `colorPrimary`, `colorSecondary`, `colorSurface*`, `colorError`, `statusBar`, `navigationBar`, `windowBackground`, styles RentGo conservés.
- Hard-coded `android:tint` corrigés en `app:tint`, `Map.getOrDefault` incompatibles min SDK 23 remplacés, **aucune nouvelle dépendance**.
- Données / API / réservations / transactions inchangées.

### Build / tests
```text
gradlew lint BUILD SUCCESSFUL (warnings only, no errors)
gradlew testDebugUnitTest assembleDebug BUILD SUCCESSFUL (no Android unit tests; NO-SOURCE)
gradlew assembleDebug BUILD SUCCESSFUL
37 backend tests OK
```
Runtime `Small_Phone_API_35` : Profile `Mode sombre`, app restart prefs sans crash cible ; Phase 5.4 runtime admin réelle séparée.

## Phase 5.4 — Transactions interne

### Backend
- `InternalTransaction` model
  - `reservation`, `amount`, `method`, `status`, `note`, `recorded_by`, `created_at`, `updated_at`
  - `amount` `Decimal`, minimum `0`, `max_digits=12`, `decimal_places=2`
  - **methods** `CASH` (espèces), `TPE`, `PAY_AT_PICKUP` (à régler au départ)
  - **statuses** `PAID`, `PENDING`, `PARTIAL`, `CANCELLED`
  - **aucun paiement online**, aucune transaction financière externe, aucune donnée inventée
- migration `rentals/0002_internaltransaction`
- `InternalTransactionSerializer`
  - `reservation_reference`, `customer_name`, `vehicle_name`, `reservation_total`, `reservation_start`, `reservation_end`
  - `method_display`, `status_display`, `recorded_by`, `recorded_by_name`, dates
  - `recorded_by` serveur, jamais fourni client
- `GET /api/admin/transactions/`
  - `method`, `status`, `search`, `start_date`, `end_date`
  - recherche référence + client + véhicule + note
- `POST /api/admin/transactions/`
  - `{reservation, amount, method, status, note}`
- `PATCH /api/admin/transactions/{id}/`
  - `amount`, `method`, `status`, `note` ; `reservation` existante ; `recorded_by` non modifié
- `PUT` / `DELETE` **non exposés**
- permission `IsAdminRole`
- audit `transaction.create`, `transaction.update`
- tests `InternalTransactionTests` : empty base, create real reservation + transaction, fields, filters, patch, permissions `CLIENT`, invalid amount / method / reservation.

### Android
- `InternalTransaction`
- `RentGoApi.adminTransactions`, `createTransaction`, `updateTransaction`
- `AdminTransactionsActivity`
- `AdminTransactionAdapter`
- `item_admin_transaction`
- `activity_admin_transactions`
- `dialog_internal_transaction`
- Filtres moyen + statut + recherche
- Totaux réels `PAID`, `PENDING`, `PARTIAL`, `CANCELLED` (sur résultats renvoyés)
- `CASH`, `TPE`, `PAY_AT_PICKUP`
- Ajout transaction avec **réservations réelles** + montant + méthode + statut + note
- Changement statut `PATCH`
- Entry `AdminDashboard.btnAdminTransactions`, Manifest, ids
- `LocalRentGoApi` **Offline SQLite** implémente transactions réelles + `PATCH` + filtres + suppression locale, aucun faux total ; Django online inchangé.

### Build / tests
```text
37 backend tests OK
gradlew assembleDebug BUILD SUCCESSFUL
gradlew lint BUILD SUCCESSFUL
```

### Runtime ADB `Small_Phone_API_35`
- session admin Django réelle + `AdminDashboard`.
- `AdminTransactions` ouvert via `btnAdminTransactions`.
- titre + sous-titre, filters `spinnerTransactionFilterMethod`, `spinnerTransactionFilterStatus`, `editTransactionSearch`.
- totaux `PAID/PENDING/PARTIAL/CANCELLED`, `0,00 DT`, état vide, aucune transaction inventée, aucun `AndroidRuntime` crash.

### Reste
- Création + patch + petit écran + inspection visuelle + rendu sombre par pixel non testés (UI tree + build + runtime sans crash).
- Paiement online **hors scope**.
- `PARTIAL` suivi d’un seul montant ; pas de split paid/remaining (non demandé).

## Phase 5.3 — Journal d'audit

### Backend
- `AuditLog` model
  - `actor` FK `User` nullable + `SET_NULL`, `actor_name`, `action`, `target`, `ip_address`, `created_at`, ordering recent first
- migration `accounts/0003_auditlog`.
- `record_audit(request, action, target, actor=None, ip_address=None)` ; IP `REMOTE_ADDR`, `X-Forwarded-For` première entrée si présent.
- `GET /api/admin/logs/`
  - `IsAdminRole`
  - `action`, `action_prefix`, `actor`, `target`, `search`, `start_date`, `end_date`
  - `search` action + actor + target + IP
  - dates locales inclusives via `[start, next_day)`
  - `400` dates invalides
- Événements **réels** instrumentés :
  - `reservation.create`, `reservation.accept`, `reservation.reject`, `reservation.cancel`
  - `rental.start`, `rental.return`
  - `account.suspend`, `account.reactivate`
  - `vehicle.create`, `vehicle.update`, `vehicle.archive`
  - `photo.upload`, `photo.delete`
  - `agency.settings`
- Aucun `seed_demo`, aucune donnée inventée ; base vide = historique vide.
- Photo, vehicle patch, upload, delete, reservation admin, rental et agency actions branchées sur les actions existantes.
- Tests données réelles, filtres, permissions `CLIENT`, IP, actor/target/action/date, `action_prefix`, no fake events.
- Existing tests `reservations`, `rentals`, `vehicles`, `accounts`, `agency` ré-exécutés.

### Android
- `AuditLog` DTO
- `RentGoApi.adminLogs`
- `AdminLogsActivity`
- `AuditLogAdapter`
- `item_admin_log.xml`
- `activity_admin_logs`
  - recherche `editLogSearch`
  - filtre action `spinnerLogAction`
  - scope `ALL`, `RESERVATIONS`, `ACCOUNTS`, `VEHICLES`, `RENTALS`, `AGENCY`, `PHOTOS`
  - `textLogStartDate`, `textLogEndDate`, `btnLogResetDates`
  - `loadingState`, `emptyState`, `errorBanner`, `recyclerAdminLogs`
- Chaque événement affiche action réelle, date, acteur, cible, IP.
- Entry `AdminDashboard.btnAdminLogs`, `Manifest`, `AdminClients`, etc inchangés.
- `LocalRentGoApi.adminLogs` renvoie **uniquement les événements réels Offline SQLite**, aucun log local inventé.

### Build / tests
```text
gradlew assembleDebug BUILD SUCCESSFUL
35 backend tests OK
migration accounts 0003 applied
```

### Reste
- Test visuelle + création réelle + filtre + permissions + IP + petit écran non testé ADB.
- `X-Forwarded-For` n'est pas validé sans proxy `trusted_proxies` ; production avec reverse proxy doit contrôler cet en-tête.
- Only Phase 5.3 validated ; Phase 5.4 `Transactions interne` non commencée.

## Phase 5.2 — Contrôle des comptes

### Backend
- `User.suspended_reason`, `User.suspended_at` + migration `accounts/0002_user_suspended_at_user_suspended_reason`.
- `UserSerializer` expose `is_active`, `suspended_reason`, `suspended_at`.
- `GET /api/admin/accounts/`
  - `scope=ALL|CLIENT|ADMIN|SUSPENDED` (+ `CLIENTS` / `ADMINS` legacy serveur)
  - `search` username / e-mail / prénom / nom / téléphone
  - `IsAdminRole`, aucune confiance frontend
  - rôles réels `CLIENT` / `ADMIN`, aucun `is_staff`, `is_superuser`, `role` modifiable.
- `POST /api/admin/accounts/{id}/suspend/`
  - `{ "reason": "..." }`, motif obligatoire max 500
  - `is_active=false`, `suspended_reason`, `suspended_at`
  - révoquer DRF `Token`
  - refuser auto-suspension ; protéger le dernier administrateur actif si applicable
  - `404`, `400`, `403`.
- `POST /api/admin/accounts/{id}/reactivate/`
  - `is_active=true`, `suspended_reason=""`, `suspended_at=null`
  - session à reconnecter ; nouvelle connexion permise.
- `LoginSerializer` + `AdminLoginSerializer` refusent `is_active=false`.
- `AdminClientsView` conservée ; nouveaux endpoints ajoutés sans suppression.
- Tests `AccountControlTests` : directory, filters, search, permissions, reason, suspension + reactivation + token revocation + login refusal + auto-lock protection.

### Android
- `AdminClientsActivity` transformée / étendue en **Contrôle des comptes** sans supprimer contact `Appeler`, `WhatsApp`, `ClientInfo`, `Calendrier`, etc.
- `AdminAccountAdapter` + `item_admin_account.xml`
  - avatar initiales
  - nom + username
  - `CLIENT` / `ADMIN`
  - `Actif` / `Suspendu`
  - téléphone / email / motif
  - `btnAccountCall`, `btnAccountWhatsApp`, `btnAccountSuspend`, `btnAccountReactivate`
- `activity_admin_clients`
  - recherche `editAccountSearch`
  - chips `chipAccountsAll`, `chipAccountsClients`, `chipAccountsAdmins`, `chipAccountsSuspended`
  - `loadingState`, `emptyState`, `errorBanner`, `recyclerAdminClients`
  - ids conservés
- `dialog_suspend_account` motif obligatoire max 500
- `User.is_active`, `suspended_reason`, `suspended_at`
- `RentGoApi.adminAccounts`, `suspendAccount`, `reactivateAccount`
- `LocalRentGoApi` implémentations compatibles.
- Entry point existant `btnAdminClients`, title updated.

### Build / tests
```text
gradlew assembleDebug BUILD SUCCESSFUL
34/34 backend tests OK
```

### Reste
- Test visuelle + appels réels non effectués ADB.
- Only Phase 5.2 validated ; Phase 5.3 `Journal d'audit` non commencée.

## Phase 5.1 — Mot de passe oublié

### Backend
- `POST /api/accounts/password-reset/`
  - accepts `{ "email": "client@example.tn" }`
  - generic response for known + unknown e-mails (no account enumeration)
  - `PasswordResetTokenGenerator` + `urlsafe_base64_encode(user.pk)`
  - temporary `rentgo://password-reset?uid=...&token=...`
  - `DEBUG=True`: prints reset link in Django console
  - production: `send_mail(..., fail_silently=True)`, `DEFAULT_FROM_EMAIL`
- `POST /api/accounts/password-reset-confirm/`
  - accepts `{ "uid": "...", "token": "...", "password": "New@1234" }`
  - `min_length=8`, verifies user + `default_token_generator.check_token`, `user.set_password`, invalidate DRF `Token`
  - invalid/expired uid/token → `400`
- `PasswordResetRequestSerializer`, `PasswordResetConfirmSerializer`
- Tests: known/unknown request, console print, non-disclosure, reset + replay rejection, invalid uid/token, short password, old token revocation.

### Android
- `ForgotPasswordActivity` remplace le simple contact agence par **demande réelle `requestPasswordReset`**.
- `activity_forgot_password.xml` : `editResetEmail`, `btnSendReset`, `textResetInfo`, `btnContactAgency`, `btnBackLogin`, `btnBackLoginBottom`.
- `PasswordResetConfirmActivity` + `activity_password_reset_confirm.xml`
  - `editResetUid`, `editResetToken`, `editResetPassword`, `editResetPasswordConfirm`, `btnResetPassword`, `btnBackLogin`
  - `rentgo://password-reset?uid=...&token=...` deep link
  - `applyLink`, uid/token extraction, password `min 8`, confirmation match, API `confirmPasswordReset`, login redirect
- `RentGoApi` ajoute `requestPasswordReset`, `confirmPasswordReset`
- DTO `PasswordResetRequest`, `PasswordResetConfirmRequest`
- `LocalRentGoApi` implémentations locales no-op pour satisfaire l'interface, sans impact Django.
- Manifest `PasswordResetConfirmActivity` + `VIEW/BROWSABLE` + scheme `rentgo`, host `password-reset`.
- `btnContactAgency` reste une alternative, **ne prétend pas** que le reset a été envoyé.

### Build / tests
```text
gradlew assembleDebug → BUILD SUCCESSFUL
python manage.py test agency reservations accounts → 30/30 OK
smoke_api.py → OK
```

### Reste
- Test visuelle / e-mail SMTP / deep link non testé sur appareil ADB.
- Production nécessite `DEFAULT_FROM_EMAIL`, serveur SMTP, `ALLOWED_HOSTS`, HTTPS / app links si reset e-mail web.
- Seul **Mot de passe oublié** validé ; Phase 5.2 non commencée.

## Phase 4 — Espace agence et administration

Ordre appliqué : **Connexion admin → Dashboard → Calendrier admin → Demandes → Véhicules / Disponibilités → Locations → Clients → Paramètres agence**.

- `activity_admin_login.xml`
  - `Widget.RentGo.TextInputLayout`, `ic_profile`, `ic_lock`, `ic_visibility`, password toggle
  - hints clairs, bouton `btnAdminSignIn`, `btnBackClient`, ids conservés
- `activity_admin_dashboard.xml`
  - `Material3` + tokens V3, compteurs réels conservés
  - `btnSeeRequests`, `btnViewAllRequests`, `btnAdminCalendar`, `btnAdminClients`, `btnAdminSettings`, `btnAddVehicle`, `btnActiveRentals`, `btnExpirePending`, `btnAdminLogout`
  - aucun compteur fictif ; no `Libres` calculé sans API
  - ids conservés + `btnAdminCalendar`, `btnAdminClients`, `btnAdminSettings`
- `AdminDashboardActivity`
  - action calendrier + clients déjà présentes
  - ajout `btnAdminSettings` vers `AdminSettingsActivity`
- `activity_admin_calendar.xml`
  - `Mois`, `Semaine`, `Jour`, `‹ / ›`, `Décembre 2026`, filtres véhicule + statut
  - grille `CalendarDayAdapter`, légende `En attente`, `Confirmée`, `En cours`, `Terminée`
  - `Accepter`, `Refuser`, `Démarrer`, `Retour`, `Client`
  - `Locations en cours` + `Prochain retour`, ids conservés
- `activity_admin_reservations.xml`
  - `Widget.RentGo.Chip.Filter`, `btnAdminOpenCalendar`, `ic_reservations`
  - `AdminReservationAdapter`, filtres pending/confirmed/all, accept/reject, start/return, client info, ids conservés
- `item_admin_reservation.xml`
  - stroke + `V3` tokens, ids conservés
  - client, véhicule, dates, statut, prix `DT`, actions conditionnées par statut backend
- `activity_admin_vehicles.xml` + `item_admin_vehicle.xml`
  - recherche `ic_search`, cartes `outline`, états `Disponible/Loué/Archivé/Inactif`
  - `Créer`, `Modifier`, `Photos`, `Désactiver`, `Archiver`, `fabAddVehicle`
  - `AdminVehicleFormActivity`, `AdminPhotosActivity`, `patchVehicle`, `deleteImage`, `uploadImages` inchangés
  - `Disponibilités` via `AdminCalendarActivity` / `AdminRentalsActivity`, aucune donnée inventée
- `activity_admin_rentals.xml` + `item_rental.xml`
  - chips `En cours`, `Terminées`, `V3`, stroke
  - `Enregistrer le retour`, `Démarrer` via réservations confirmées, `RentalAdapter`
- `activity_admin_clients.xml` + `item_admin_client.xml`
  - `GET admin/clients`, liste des clients réels, recherche/contact selon API, `btnAdminClientCall`, `btnAdminClientWhatsApp`
  - `ClientInfoActivity`, `btnAcceptClient`, `btnRejectClient`
  - `Ajout rapide client`, `Permis vérifié`, `Vérifié`, `À confirmer`, `4 locations`, logs, transactions **non inventés**
- `activity_admin_settings.xml`
  - sections `Agence`, `Contact`, `Localisation`, `Conditions`, `Wording`
  - `editAgencyName`, `editAgencyAddress`, `editAgencyPhone`, `editAgencyWhatsapp`, `editAgencyEmail`, `spinnerAgencyGovernorate`, `spinnerAgencyCity`, `spinnerAgencyRegion`, `editConditions`, `btnSaveAgency`
  - conditions restent **texte libre agence**, aucune condition inventée
- `activity_client_info.xml`
  - `Contact`, `Réservation`, `Décision`, statut, `app:icon`, ids conservés

### Absent API / non implémenté sans invention
- `Ajout rapide client` / création admin client
- `Permis vérifié` / `driving_license`
- `N° plaque`, `2024`, `Clim & GPS`, `photo véhicule` si non fournie
- `Contrôle des comptes`, `suspension`, `reset`, `is_active`, `AuditLog`, `Transactions`
- `Maintenance` si backend ne renvoie que `is_active`, `is_archived`, `status`
- `Rendez-vous du jour` / `Rendez-vous` données inventées non ajoutées.

### Build
```text
gradlew assembleDebug → BUILD SUCCESSFUL
```

### Reste Phase 4
- Vérification visuelle + rôle admin + acceptation + refus + démarrage + retour + upload photos **non testée** : ADB aucun appareil.
- Phase 5 non commencée.

## Phase 3 — Espace client

Ordre appliqué : **Login → Register → Catalogue → Détail véhicule → Réservation → Mes réservations → Calendrier → Profil → Accueil**.

- `activity_login.xml`
  - logo voiture, `ic_directions_car`
  - `Connexion RentGo`, sous-titre
  - champs `ic_mail`, `ic_lock`, mot de passe `password_toggle`
  - `ic_visibility`, bouton `Mot de passe oublié ?`, `Créer un compte`, admin, pied `RentGo Tunisie · Agence Tunis Centre`
  - ids conservés + ajout `btnForgotPassword`, `btnBackCatalogue`
- `activity_register.xml`
  - structure Prénom / Nom sur 2 colonnes
  - username, téléphone `+216`, email, mot de passe
  - icônes `ic_profile`, `ic_mail`, `ic_lock`, `ic_phone`, password toggle
  - ids conservés
- `activity_catalogue.xml`
  - `Voitures disponibles`, sous-titre, `ic_search`
  - `Widget.RentGo.Chip.Filter`, `Widget.RentGo.TextInputLayout`
  - `item_vehicle` V3
- `activity_vehicle_detail.xml`
  - conservation galerie `ViewPager2`
  - badge disponibilité, nom, catégorie, prix, statut
  - grille `2×2` specs : transmission / carburant / capacité / équipement (`—` si API ne fournit rien)
  - description, conditions, `Simulate reservation`, `btnReserve`
  - ids conservés + `textDetailTransmission`, `textDetailFuel`, `textDetailCapacity`, `textDetailEquipment`
- `activity_reservation_form.xml`
  - `Widget.RentGo.TextInputLayout`
  - cartes / champs / boutons V3
  - ids + logique reservation inchangés
- `activity_my_reservations.xml`
  - chips `Widget.RentGo.Chip.Filter`
  - `btnOpenCalendar`
  - ids conservés
- `item_reservation.xml` style modernisé, ids conservés
- `activity_client_calendar.xml` / `item_calendar_*` déjà alignés V3, ids conservés
- `activity_profile.xml` / `activity_profile_edit.xml` conservés, ids + `btnEditProfile`, `btnLoginFromProfile`, etc.
- `activity_home.xml` conservé + entrées `btnHomeCalendar`, `btnHomeSearch`, `btnCatalog`, recherche + accueil V3 tokens

### Champs demandés absents API
- Plaque `238 TUN 1042`, année `2024`, `Clim & GPS`, badge `Permis vérifié`, photo profil upload, `Libre dès`, précision `TND` vs `DT` : **non inventés**.
- `textDetailEquipment` rend `—` tant que le backend / `Vehicle` n’expose pas ce champ.

### Build
```text
gradlew assembleDebug → BUILD SUCCESSFUL
```

### Reste Phase 3
- Vérification visuelle non effectuée : ADB aucun appareil.
- Pixel-perfect complet non garanti ; données Stitch exemples non injectées.
- Phase 4 admin non commencée.

## Phase 2 — Composants partagés

- Boutons
  - conservation `Widget.RentGo.Button`, `.Outlined`, `.Text` ;
  - hauteur `52dp`, libellés `14sp`, icônes Material, `cornerRadius=12dp`, `textAllCaps=false`.
- Champs avec icône
  - base `Widget.RentGo.TextInputLayout`
  - ajout `Widget.RentGo.TextInputLayout.Icon`, `.Password`
  - icônes créées : `ic_mail`, `ic_lock`, `ic_visibility`, `ic_chevron_left`, `ic_check_circle`, `ic_cancel`, `ic_settings`.
- Chips
  - `Widget.RentGo.Chip.Filter`, sélection simple, pastilles `999dp`, fond clair / bordure `divider`, hauteur `32dp`.
- Badges de statut
  - drawables `bg_status_*` conservés, couleurs remappées vers `warning_container`, `info_container`, `success_container`, `error_container`, on-container.
  - `StatusViews` ajoute petit point coloré + on-container + espacement.
  - `view_status_badge.xml` reusable.
- Barre de navigation basse
  - style `Widget.RentGo.BottomNav` conservé / appliqué, fond clair, icône + libellé, actif bleu, hauteur `72dp`, shadow `8dp`.
- États
  - `view_loading_state.xml` : squelettes gris clairs.
  - `view_empty_state.xml` : icône + message + action `btnEmptyAction`, ids conservés.
  - `view_error_banner.xml` : icône erreur + message + `btnRetry`, ids conservés.
- `item_vehicle.xml`
  - grande image en haut `180dp`
  - badge disponibilité superposé
  - nom + catégorie + specs
  - prix + détail
  - bordure `outline-variant`, shadow légère `2dp`, rayon `16dp`
  - tous ids existants conservés.
- Drawables
  - `ic_chevron_left`, `ic_check_circle`, `ic_cancel`, `ic_mail`, `ic_lock`, `ic_visibility`, `ic_settings`.
- RTL : `start/end`, `drawableStart/End`, `layout_marginStart/End`.

### Build
```text
gradlew assembleDebug → BUILD SUCCESSFUL
```

### Non modifié
- Backend Django.
- `RentGoApi`, `LocalRentGoApi`, `LocalRentGoStore`.
- Manifest.
- Navigation.
- Logique métier.

### Reste
- Test visuelle non effectuée : ADB aucun appareil / `unauthorized`.
- Phases 3+ non commencées.

## Phase 1 — Fondations du thème

- `android/app/src/main/res/values/colors.xml`
  - palette Stitch `brand_navy`, `brand_blue`, `light_*`, `success`, `warning`, `info`, `error` ;
  - alias legacy conservés : `navy`, `navy_900`, `navy_800`, `navy_dark`, `navy_700`, `accent`, `accent_light`, `blue_500`, `blue_100`, `blue_50`, `surface`, `surface_alt`, `text_primary`, `text_secondary`, `text_hint`, `divider`, `accent_amber`, etc. ;
  - statuts remappés vers warning/info/success/error containers.
- `themes.xml`
  - `Theme.RentGo` Material3 ajusté aux couleurs Stitch, surfaces `colorSurfaceContainer*`, outline, tertiary, error, `fontFamily`.
- `styles.xml`
  - polices `@font/red_hat_text`, `@font/instrument_sans`, `@font/source_code_pro` ;
  - `TextAppearance.RentGo.*` renforcées ; `TextAppearance.RentGo.Mono` ajouté ;
  - boutons, champs, cartes conservés avec rayons `12dp`, `16dp`, hauteur `52dp`.
- `dimens.xml`
  - dimensions recherchées `screen_margin`, `card_margin`, `card_padding`, `space_*`, `radius_*`, `button_min_height`, `field_min_height`, `icon_size`, `avatar_size` ;
  - alias Stitch `gutter_*`, `page_margin`, `section`, `button_height`, `radius_full`.
- `res/font/`
  - `instrument_sans_400`, `_500`, `_600`, `_700`
  - `red_hat_text_500`, `_600`, `_700`
  - `source_code_pro_500`
  - `@font/instrument_sans`, `@font/red_hat_text`, `@font/source_code_pro`.
- `docs/DESIGN_SYSTEM.md`
  - palette, typographie, rayons, ombres, navigation V3, alias legacy.
- Référence Stitch extraite sous `stitch_rentgo_car_rental_app/`.

### Non modifié
- Backend Django / DRF.
- `RentGoApi`, `LocalRentGoApi`, `LocalRentGoStore`.
- Navigation Android.
- Manifest.
- Logique métier / appels réseau / validation / session.
- Aucun écran redesign au-delà des fondations Phase 1.

### Build
```text
gradlew assembleDebug → BUILD SUCCESSFUL
```

### Capture démarrage
Non capturé : ADB `unauthorized` / `offline`, screenshot impossible sur émulateur courant. Build OK.
