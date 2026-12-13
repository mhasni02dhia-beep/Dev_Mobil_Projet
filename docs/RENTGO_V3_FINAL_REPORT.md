# RentGo V3 — Rapport final

**Date de vérification :** 09/12/2026  
**Plateforme testée :** Windows, Django REST Framework + SQLite, Android Java + XML, émulateur `Small_Phone_API_35` (`emulator-5554`, API 35), backend `127.0.0.1:8000`, Android `http://10.0.2.2:8000/api/`.  
**Mode de livraison :** application + sources + **APK Debug**, aucune release signée, aucun commit, aucune dépendance payante.

---

## 1. Résultat

RentGo V3 est **installé et lancé** sur l’émulateur `Small_Phone_API_35`, avec backend Django disponible. L’APK final reconstruit et réinstallé est :

```text
android/app/build/outputs/apk/debug/app-debug.apk
```

Chemin absolu :

```text
C:\Users\Admin\Downloads\projet_devmobile_rent_ag\android\app\build\outputs\apk\debug\app-debug.apk
```

Package : `com.rentgo.app`.  
Activity de lancement : `com.rentgo.app/.activities.SplashActivity`.  
APK Debug : taille `7901653` octets, SHA-256 `F9D62F79F5A935D2F4C84FDD548396D951D8E24BF881854ECD493C03007A014B`.  
Application laissée ouverte / installée pour test manuel. Backend `python manage.py runserver 0.0.0.0:8000 --noreload` reste disponible dans la session.

**Aucune fonctionnalité, activité, `android:id`, API, donnée, migration existante, backend Django n’a été supprimé.** Aucune donnée réelle ou de démonstration n’a été inventée. Conditions agence uniquement saisies par l’agence. Marché tunisien `DT`, `TND`, `+216`, `JJ/MM/AAAA`, `UiUtils.money`, `TunisiaUtils`.

---

## 2. Phases livrées

### Phases 1–4 — RentGo V3
- **Phase 1** palette Stitch, typographie `Red Hat Text`, `Instrument Sans`, `Source Code Pro`, `@font/*`, `TextAppearance.RentGo.*`, `Widget.RentGo.*`, `dimens`, `themes`, drawables, aliases, RTL.
- **Phase 2** composants : boutons, champs, `Chip.Filter`, `Status`, `BottomNav`, `Card`, `bg_status_*`, `view_loading_state`, `view_empty_state`, `view_error_banner`, `item_vehicle`, `StatusViews`, `StateViews`.
- **Phase 3** client : `SplashActivity`, `LoginActivity`, `RegisterActivity`, `ForgotPasswordActivity`, `PasswordResetConfirmActivity`, `HomeActivity`, `CatalogueActivity`, `VehicleDetailActivity`, `ReservationFormActivity`, `MyReservationsActivity`, `ReservationDetailActivity`, `CalendarActivity`, `ProfileActivity`, `ProfileEditActivity`, recherche / filtres, photos, client + invité, profil, notifications, conditions, réservations, calendrier `[start,end)`, `pickup_time` / `return_time`, `Heure non précisée`, `RG-XXXXXX`, `guest_access_token`, `guestLookup`, `guestCancel`, `SessionManager`.
- **Phase 4** admin : `AdminLoginActivity`, `AdminDashboardActivity`, `AdminCalendarActivity`, `AdminReservationsActivity`, `AdminVehiclesActivity`, `AdminVehicleFormActivity`, `AdminPhotosActivity`, `AdminRentalsActivity`, `AdminClientsActivity`, `AdminLogsActivity`, `AdminSettingsActivity`, `ClientInfoActivity`, véhicules CRUD + archivage + activation, photos, locations, agence, calendrier mois / semaine / jour, filtres, actions, ids conservés.

### Phase 5.1 — Mot de passe oublié
- `ForgotPasswordActivity`, `PasswordResetConfirmActivity`, `rentgo://password-reset`.
- `POST /api/accounts/password-reset/`, `POST /api/accounts/password-reset-confirm/`.
- Token temporaire DRF, min 8, invalidation token, motif non-disclosure, `DEBUG` console link, production `send_mail`.

### Phase 5.2 — Contrôle des comptes
- `User.is_active`, `suspended_reason`, `suspended_at`, migration `accounts/0002`.
- `AdminAccountsView`, `AdminSuspendAccountView`, `AdminReactivateAccountView`, `AdminAccountsActivity` / `AdminAccountAdapter`.
- `ALL`, `CLIENT`, `ADMIN`, `SUSPENDED`, `CLIENTS`, `ADMINS`, search, `reason`, `recorded_by` sécurité, token revocation, permissions serveur, self-suspension + last-admin protection.

### Phase 5.3 — Journal d'audit
- `AuditLog`, `record_audit`, migration `accounts/0003`.
- `GET /api/admin/logs/`, `AdminLogsActivity`, `AuditLogAdapter`, `AuditLogSerializer`.
- `action`, `action_prefix`, `actor`, `target`, `ip_address`, `created_at`, `start_date`, `end_date`, `search`.
- Événements réels `reservation.*`, `rental.*`, `account.*`, `vehicle.*`, `photo.*`, `agency.settings`, `transaction.*` (Phase 5.4). Aucun historique inventé.

### Phase 5.4 — Transactions interne
**Scope interne agence uniquement, aucun paiement online.**

Backend `InternalTransaction`, migration `rentals/0002_internaltransaction`, `InternalTransactionSerializer`, `AdminTransactionViewSet`.

- `reservation`, `amount`, `method`, `status`, `note`, `recorded_by`, `created_at`, `updated_at`.
- `amount` `Decimal`, `max_digits=12`, `decimal_places=2`, minimum `0`, pas `float`.
- `reservation_reference`, `customer_name`, `vehicle_name`, `reservation_total`, `reservation_start`, `reservation_end`, `method_display`, `status_display`, `recorded_by`, `recorded_by_name`.
- `method` `CASH`, `TPE`, `PAY_AT_PICKUP`. `CASH` espèces ; `PAY_AT_PICKUP` à régler au départ ; `TPE`.
- `status` `PAID`, `PENDING`, `PARTIAL`, `CANCELLED`.
- `GET /api/admin/transactions/`, `POST /api/admin/transactions/`, `PATCH /api/admin/transactions/{id}/`, permission `IsAdminRole`.
- `POST` `{ reservation, amount, method, status, note }`.
- `PATCH` `amount`, `method`, `status`, `note`; `reservation` reste liée ; `recorded_by` serveur ; `id`, `created_at`, `updated_at` read-only ; `PUT` / `DELETE` non exposés.
- Filtres `method`, `status`, `search`, `start_date`, `end_date`; recherche référence + client + véhicule + note ; dates `[start,end)` inclusives journée selon `created_at`, `[start_date, next_day)`.
- Validation `amount` minimum `0`, méthode connue, statut connu, `note` max 500, réservation existante ; invalid reservation / method / status / amount → `400`; `CLIENT` → `403`.
- Audit `transaction.create`, `transaction.update`.
- Android `InternalTransaction`, `RentGoApi.adminTransactions`, `createTransaction`, `updateTransaction`, `AdminTransactionsActivity`, `AdminTransactionAdapter`, `item_admin_transaction`, `activity_admin_transactions`, `dialog_internal_transaction`, `AdminDashboard.btnAdminTransactions`, Manifest.
- `CASH`, `TPE`, `PAY_AT_PICKUP`; `PAID`, `PENDING`, `PARTIAL`, `CANCELLED`; filters + search + method + status + `note`; `PATCH` status + create `POST`.
- Totaux `PAID`, `PENDING`, `PARTIAL`, `CANCELLED`, montants `DT`, `UiUtils.money`, données réelles uniquement.
- `LocalRentGoApi` **Offline SQLite** implémente transactions + `PATCH` + filtres + suppression locale + audit, aucun total fictif.
- `PARTIAL` n’introduit pas `paid_amount`, `remaining_amount`, split paiement non demandé. Paiement online **hors scope**.

### Phase 5.5 — Mode sombre
- `ThemeManager` `system`, `light`, `dark`.
- Choix `Système`, `Clair`, `Sombre`, `Profil` section **Mode sombre**, `spinnerTheme`.
- `AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM`, `MODE_NIGHT_NO`, `MODE_NIGHT_YES`.
- Persistance `SharedPreferences` `rentgo_theme` / `mode`, appliqué au démarrage `RentGoApp`.
- Racine `Theme.Material3.DayNight.NoActionBar`, `values-night/colors.xml`, `values-night/themes.xml`, palette Stitch `dark-*`, `colorPrimary`, `colorOnPrimary`, `colorSecondary`, `colorOnSecondary`, `colorSurface*`, `colorError`, `colorOnError`, `statusBar`, `navigationBar`, `windowBackground`, `Widget.RentGo.*`, `TextAppearance.RentGo.*`.
- `@color/white`, `background`, `surface`, `navy`, `navy_*`, `accent`, `blue_*`, `text_*`, `divider`, `success`, `warning`, `info`, `error`, `status_*` remappés en night sans supprimer aliases.
- Corrections `android:tint`→`app:tint`, `Map.getOrDefault`→API 23-safe, lint error cleanup.
- Mode sombre sans nouvelle dépendance, sans modification backend, sans invention donnée.

### Add-on — Gestion technique et maintenance
- Backend Django `technical_maintenance` additif : `FuelRecord`, `TechnicalInspection` + `InspectionAttachment`, `SparePart` + `StockMovement`, `Repair` + `RepairPart` + `RepairAttachment`, `Accident` + `AccidentAttachment`, migration `0001_initial` ; `INSTALLED_APPS` + `rentgo_backend/urls.py` ; `db.sqlite3` et migrations antérieures conservés.
- Carburant litres / kWh, plein complet / partiel, kilométrage, prix unitaire, montant (`volume × prix` si absent), station, filtres, mensuel / par véhicule ; consommation calculée **uniquement** plein complet → plein complet, pleins partiels accumulés, sinon aucune valeur inventée.
- Visites `VALIDE`, `EXPIRE`, `REFUSE`, `A_REVOIR` ; une visite refusée n'est jamais valide ; alertes configurables `30 / 15 / 7` jours ; prochaine expiration ; pièces jointes.
- Pièces `IN` / `OUT` atomiques (`F()` + `UPDATE` conditionnel) sans découvert, stock mini, emplacement, valeur, historique mouvement + véhicule + réservation + réparation + utilisateur ; `add-part` déduit le stock et ajoute automatiquement le coût à la réparation.
- Réparations `DECLARED`, `DIAGNOSIS`, `IN_REPAIR`, `WAITING_PARTS`, `REPAIRED`, `CLOSED`, garage / mécanicien / coûts / pièces / pièces jointes ; accidents `DECLARED`, `INSURANCE_PENDING`, `UNDER_REVIEW`, `IN_REPAIR`, `REPAIRED`, `CLOSED`, dégâts / sévérité / assurance / constat / garage / photos avant / après / documents.
- `mark-unavailable` : `force=false` + réservation `CONFIRMED` / `IN_PROGRESS` → `409` + `conflicts` ; `force=true` seulement après confirmation explicite ; `Vehicle.is_active=false` ; aucune réservation modifiée silencieusement. `is_vehicle_immobilized` ne contourne pas le conflit.
- Permissions : `ADMIN` global, `AGENCE` scoped `owner`, `CLIENT` `403` ; notifications `event_key` / `event_type` (`technical.inspection_expiring`, `technical.inspection_expired`, `technical.low_stock`) dédupliquées.
- Android : hub + six activités, `TechnicalModels`, `TechnicalReporting`, `TechnicalUi`, `TechnicalCardAdapter`, `TechnicalBarChart`, dashboard / rapports réels ; offline `LocalRentGoApi` / `LocalDatabase` / `LocalRentGoStore`, `rentgo_local.sqlite` + `rentgo_state` conservés, aucun sync Django revendiqué.
- Détail complet : `docs/RENTGO_TECHNICAL_MAINTENANCE.md`.

---

## 3. Validation exécutée

### Backend
```powershell
python manage.py check
# System check identified no issues (0 silenced).

python manage.py makemigrations --check --dry-run
# No changes detected

python manage.py migrate
# No migrations to apply (rentals.0002 + existing migrations applied)

python manage.py test agency reservations accounts rentals vehicles notifications technical_maintenance --verbosity 1
# Found 52 test(s). Ran 52 tests in 215.654s ... OK

python smoke_api.py
# OK
```
- **52 backend tests OK** (dont **10 `technical_maintenance`**), `smoke_api.py OK`.
- `GET /health` `200`, `GET /api/agency/settings/` `200`, `GET /api/vehicles/` `200`, `POST /api/accounts/login/` `200`, `POST /api/accounts/admin-login/` `200`, admin + rentals + reservations smoke.
- `GET /api/admin/technical/fuel/`, `/parts/`, `/technical-dashboard/`, `/technical-reports/` **`200`** avec token `ADMIN` réel ; même appels `403` avec `CLIENT` (tests).
- `TechnicalMaintenanceTests` : carburant litres / kWh + montant + mensuel, consommation pleins complets uniquement, cycle visite + refus jamais valide + alertes, stock atomique sans découvert + coûts pièces, réparation + conflit sans mutation de réservation, accident + pièces jointes, `PATCH` carburant, `is_vehicle_immobilized`, dashboard / rapports, scope `ADMIN` / `AGENCE` / `CLIENT`.
- `migration rentals 0002 applied`, `migration accounts 0003`, `migration accounts 0002`, `migration reservations 0003`, `migration notifications 0002`, `migration vehicles 0002`, `migration accounts 0004`, `migration technical_maintenance 0001`, all existing migrations.
- `InternalTransactionTests`: empty real base, real `Reservation`, real `Vehicle`, real `User`, `CASH`, `PAID`, `PARTIAL`, `TPE`, create + list + filter + search + patch + `CLIENT` `403`, invalid amount + method + reservation. `transaction.create` + `transaction.update`.
- `smoke_api.py` doesn’t test Phase 5.4 write flow; Phase 5.4 covered by `InternalTransactionTests` + runtime admin read + rebuild, runtime create / patch / filter **not** performed.

### Android
```powershell
cd android
$env:JAVA_HOME='C:\Users\Admin\AppData\Local\Temp\opencode\jdk21\jdk-21.0.13.1+2'
$env:ANDROID_HOME='C:\Users\Admin\AppData\Local\Android\Sdk'
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon --console=plain
# BUILD SUCCESSFUL; tests JVM 5/5 OK

.\gradlew.bat lint --no-daemon --console=plain
# BUILD SUCCESSFUL; 0 errors, 318 warnings
```
- Lint report `android/app/build/reports/lint-results-debug.html`, text report `android/app/build/intermediates/lint_intermediate_text_report/debug/lintReportDebug/lint-results-debug.txt`.
- **Warnings restants**, pas erreurs : `DefaultLocale`, `UnusedAttribute`, `UnusedResources`, `HardcodedText`, `Overdraw`, `CustomSplashScreen`, `OldTargetApi`, `InflateParams`, autres warnings lint. Aucune nouvelle erreur `getOrDefault`, `UseAppTint`, `NewApi`.
- `TechnicalReportingTest` JVM (3) : consommation plein → plein, accumulation partiels, rapport mensuel / par véhicule ; `ApiClientErrorMessageTest` JVM (2) : messages d'échec hors ligne conservés ; `assembleDebug` produit `android/app/build/outputs/apk/debug/app-debug.apk`.
- **APK Debug** : taille `7901653` octets, SHA-256 `F9D62F79F5A935D2F4C84FDD548396D951D8E24BF881854ECD493C03007A014B` ; copie `C:\Users\Admin\AppData\Local\Temp\opencode\app-debug-technical.apk` (même hash).
- Instrumented `connectedDebugAndroidTest` **non exécuté** (pas d'instrumentation complète) ; `testDebugUnitTest` n'est plus `NO-SOURCE`.

### Runtime ADB
- `adb install -r android/app/build/outputs/apk/debug/app-debug.apk` **Success**.
- `adb shell am start -n com.rentgo.app/.activities.SplashActivity` **Starting intent**, app started no `AndroidRuntime` crash.
- `Catalogue` réel `6 voitures`, statuts, navigation basse, recherche, filtres; no fake data.
- **Authentification admin Django réelle** `POST /api/accounts/admin-login/`, `admin@gmail.com`, session `ADMIN`, `is_active=true`; session injectée sur l’émulateur pour tester les pages admin. Connexion via formulaire `AdminLoginActivity` non revérifiée dans ce runtime final.
- **Admin regression runtime** `AdminDashboard` + `AdminTransactions`; `btnAdminTransactions`.
- `AdminDashboard` `2 pending`, `1 confirmed`, `6 vehicles`, `0 active`, real `09/12/2026`.
- `AdminTransactions` title `Transactions internes`, subtitle no online payment, `Tous les moyens`, `Tous les statuts`, `editTransactionSearch`, `spinnerTransactionFilterMethod`, `spinnerTransactionFilterStatus`, `btnAddTransaction`, totals `0,00 DT`, `Aucune transaction.`; no invented transactions.
- `AdminTransactions` creation dialog not opened in saved runtime test; creation / patch / filter selection not runtime-tested.
- **Authentification client Django réelle** `POST /api/accounts/login/`, `client@gmail.com`, session `CLIENT`, `Profil`, **Mode sombre** + `Système/Clair/Sombre`; session injectée sur l’émulateur. Connexion via formulaire `LoginActivity` non revérifiée dans ce runtime final.
- `rentgo_theme.mode=dark`, system night forced off, restart app, `Sombre` selected in `spinnerTheme`, no crash. Pixel-level rendering inspection unavailable to this model; screenshot generated but not visually read.
- **Add-on technique — ADMIN offline** : `AdminDashboard → GESTION TECHNIQUE ET MAINTENANCE` → les six modules (`AdminFuelActivity`, `AdminInspectionsActivity`, `AdminPartsActivity`, `AdminRepairsActivity`, `AdminAccidentsActivity`, `AdminTechnicalDashboardActivity`) s'ouvrent et reviennent sans `AndroidRuntime` error.
- **Add-on technique — pièces offline** : ajout `5 × 12,50 = 62,50 DT`, édition du nom, `OUT 999` refusé (dialogue reste), `OUT 2` → stock `3` / `37,50 DT`, `IN 4` → stock `7` / `87,50 DT`, force-stop + relance → pièce + quantités + valeur persistées, suppression → liste vide / `0 DT`.
- **Add-on technique — serveur Django** : `GET` carburant / pièces / dashboard / rapports `200` avec token `ADMIN` ; ajout carburant `Mercedes Classe A`, `40 L × 2,5000 = 100,00 DT`, `Plein complet`, `Station Test`, vérifié via `GET /api/admin/technical/fuel/` ; suppression via l'UI → `[]`.
- **Add-on technique — AGENCE offline** : session `AGENCE` routée vers `AdminDashboardActivity`, hub + pièces accessibles, listes scoped vides (`0` véhicule / `0 DT`), pas de crash. Scope `owner` aussi couvert par `TechnicalMaintenanceTests` (dont `CLIENT` `403` sur chaque endpoint).
- **CLIENT** : session `CLIENT` → `HomeActivity` « Bonjour, Sami Benali » ; aucun bouton / écran admin ou technique accessible ; appels directs `403` (tests).
- **Régressions admin** : `AdminDashboard` (2 en attente, 6 véhicules) + `AdminVehicles` + `AdminReservations` + `AdminTransactions` + `AdminLogs` + `AdminClients` + `AdminCalendar` + `AdminSettings` ouverts sans crash ; actions rapides accessibles après scroll (les boutons du bas restent partiellement sous la barre de navigation).
- **Régressions client** : `HomeActivity` → `CatalogueActivity` (`6 voitures`, recherche, filtres, `Tous / Économique / Compact / SUV`) → `VehicleDetailActivity` (`Mercedes Classe A`, `320,00 DT /jour`) → `ReservationFormActivity` étape `1 / 3` (dates `09/12/2026` → `10/12/2026`, validation « Le retour doit être après le départ. »), **aucune réservation soumise** (données préservées).
- ANR émulateur : `RentGo isn't responding` sur `SplashActivity` (`Input dispatching timed out`, `Waited 5137ms for FocusEvent`), aucune `FATAL EXCEPTION` ; après fermeture / relance lente, `HomeActivity` et `AdminDashboardActivity` s'affichent. EGL `app_time_stats` jusqu'à plusieurs secondes par frame ; `hide_error_dialogs=1` utilisé pour finir les vérifications.
- Small-screen 360dp + large fonts + RTL visual checks **not** completed; current test `720x1280`, small phone AVD.
- Physical device **not** tested; emulator visual **not** pixel-tested; no screenshot image inspection; no SMTP production reset e-mail test; no `X-Forwarded-For` trusted proxy test; no release build; no lint baseline hiding errors.

### Regression checklist provided / targeted
- **Client** `Connexion → Accueil → Catalogue → Détail → Réservation` : runtime final `HomeActivity` + `CatalogueActivity` (`6 voitures`) + `VehicleDetailActivity` + `ReservationFormActivity` étape `1 / 3` vérifiés ; **soumission de réservation, « Mes réservations » et `Profil` non rejoués** dans ce runtime final (tests backend + runtime antérieur préservés). Aucune donnée de réservation créée.
- **Admin** `Dashboard → Véhicules → Réservations → Calendrier → Clients → Logs → Paramètres → Transactions` : tous ouverts via l'UI dans ce runtime final, sans `AndroidRuntime` error ; `AdminRentalsActivity` et gestion de comptes non rouverts dans ce runtime.
- **Add-on technique** : six écrans ADMIN offline, CRUD pièces offline + persistance, endpoints serveur ADMIN `200` + ajout / suppression carburant, AGENCE offline scope vide, CLIENT refusé ; création / édition / suppression des cinq autres modules vérifiées par tests backend + ouverture runtime, pas par CRUD UI complet.
- **Phase5.5** tested `Profil → Mode sombre → Sombre`, restart; `Clair` / `Système` selection not runtime-persistence tested.
- No repository changes outside RentGo reverted; no user changes reverted; no commits / pushes.

---

## 4. Compte de démonstration local (uniquement)

```text
Admin   admin@gmail.com     Admin@1234
Client  client@gmail.com      Client@1234
Agence  agence@gmail.com      Agence@1234
Client2 client2.demo     Client2@1234
```

Base `backend/db.sqlite3`, `python manage.py seed_demo` si données de démonstration nécessaires. `python manage.py migrate`. Conditions agence vides sauf saisies agence.

---

## 5. Comment tester l’application

### Application déjà installée + backend + émulateur actif
1. Vérifier backend `http://127.0.0.1:8000/health`.
2. Ouvrir `Small_Phone_API_35` ou `adb device`.
3. App `RentGo`, ou :
```powershell
$adb="$env:ANDROID_HOME\platform-tools\adb.exe"
& $adb shell am start -n com.rentgo.app/.activities.SplashActivity
```

### Repartir proprement
```powershell
# Terminal 1
cd C:\Users\Admin\Downloads\projet_devmobile_rent_ag\backend
python manage.py migrate
python manage.py runserver 0.0.0.0:8000 --noreload
```
```powershell
# Terminal 2
cd C:\Users\Admin\Downloads\projet_devmobile_rent_ag\android
$env:JAVA_HOME='C:\Users\Admin\AppData\Local\Temp\opencode\jdk21\jdk-21.0.13.1+2'
$env:ANDROID_HOME='C:\Users\Admin\AppData\Local\Android\Sdk'
.\gradlew.bat assembleDebug --no-daemon --console=plain
& "$env:ANDROID_HOME\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
& "$env:ANDROID_HOME\platform-tools\adb.exe" shell am start -n com.rentgo.app/.activities.SplashActivity
```
Ouvrir Android Studio + `Run app`, émulateur `http://10.0.2.2:8000/api/`. Téléphone physique : `Constants.BASE_URL` vers `http://IP_DU_PC:8000/api/`, `ALLOWED_HOSTS`, `network_security_config.xml`, réseau local. Ne pas pointer vers `127.0.0.1` depuis le téléphone.

### Scénarios Phase 5.4
1. Connexion admin / session admin + `Transactions internes`.
2. Vérifier base vide `0,00 DT`, `Aucune transaction`.
3. Choisir **une réservation réelle existante**, montant + moyen + statut + note + ajouter.
4. Vérifier `reservation_reference`, `customer_name`, `vehicle_name`, `reservation_total`, `reservation_start`, `reservation_end`, `recorded_by`, `created_at`, `updated_at`, `DT`.
5. Filtrer `CASH` / `TPE` / `PAY_AT_PICKUP`, `PAID` / `PENDING` / `PARTIAL` / `CANCELLED`, search + method + status.
6. `PATCH` statut + `amount` + `method` + `note`, vérifier `transaction.update`, `transaction.create`, `reservation` inchangée, `recorded_by` inchangé.
7. **Aucun paiement online.**

### Scénario Phase 5.5
- `Profil` → `Mode sombre` → `Sombre` / `Clair` / `Système`, restart app, petit écran, grosses polices, admin + invité, contrastes / textes tronqués.

### Scénario `Transactions interne` offline `LocalRentGoApi`
- Application active `ApiClient` **Offline SQLite par défaut**, `LocalRentGoApi` transactions internes implémentées ; Django `ApiClient.setLocalMode(..., false)` reste disponible ; aucune transaction inventée.

---

## 6. Limites connues
- Production `DEBUG=True`, SMTP non configuré / non testé, `ALLOWED_HOSTS`, secrets dev ; production reverse proxy + `trusted_proxies` pour `X-Forwarded-For`, `SECRET_KEY`, SMTP, PostgreSQL `select_for_update`, static/media production requis.
- ADB runtime `Failed to find ColorBuffer`, emulator warnings non bloquants vus ; `System UI isn't responding` historique checkpoint ; `Failed to find ColorBuffer` peut apparaître sans crash app `AndroidRuntime`.
- Ce runtime final ne prouve pas pixel rendering, layout 360dp + grosses polices, contraste exhaustif, physical device, instrumented tests complets, petit écran, sombre pixel, SMTP.
- Add-on technique : CRUD UI runtime uniquement pièces (offline) et carburant (serveur ajout / suppression) ; visites, réparations, accidents et `add-part` / `mark-unavailable` vérifiés par tests backend, pas par parcours UI complet ; pièces jointes réelles non téléversées dans ce runtime ; AGENCE testée offline avec base sans véhicule propriétaire (scope vide) et par tests backend.
- `RentGo isn't responding` (émulateur lent, `SplashActivity` input timeout) observé pendant les relances ; aucune `FATAL EXCEPTION`; accélération non garantie sur appareil physique.
- `DATETIME_FORMAT` global `Y-m-d H:i:s` (déjà présent dans `settings.py` avant cet add-on) rend les horodatages API bruts ; non modifié pour ne pas changer les réponses existantes.
- No online payment, no marketplace, no GPS, no hidden release signing, no paid dependency.
- No commits.
