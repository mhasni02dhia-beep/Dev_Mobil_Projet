# RentGo V3 — Gestion technique et maintenance

**Branche :** `feature/technical-maintenance`, changements non commités.  
**Date :** 09/12/2026.  
**Ajout pur :** aucune fonctionnalité, donnée, migration antérieure, réservation, location, authentification, transaction, notification, photo, calendrier, agence, compte ou logique existante n'est supprimée ni remplacée. Aucune donnée inventée.

## Six modules

Point d'entrée **AdminDashboard → GESTION TECHNIQUE ET MAINTENANCE**, id `btnAdminTechnical`, activité `AdminTechnicalMaintenanceActivity`.

Formats hérités `DT`, `+216`, `JJ/MM/AAAA`, `RG-XXXXXX`, `PENDING`, `CONFIRMED`, `IN_PROGRESS`, `REJECTED`, `CANCELLED`, `COMPLETED`, `[start_date,end_date)`. API dates `YYYY-MM-DD`. Affichage `JJ/MM/AAAA`. Mode sombre + responsive. 

### 1. Carburant — `AdminFuelActivity`

`FuelRecord` : `vehicle`, `recorded_date`, `odometer_km`, `liters`, `kwh`, `volume`, `unit=LITERS|KWH`, `unit_price`, `amount`, `station`, `is_full`, `note`, `vehicle_name`, `created_by`, `created_by_name`, `created_at`, `updated_at`. Unités **litres ou kWh**, **plein complet / partiel**, kilométrage, prix unitaire, montant, station. `volume * unit_price = amount` si `amount` absent; `amount` explicite prioritaire. Mise à jour partielle : champ absent inchangé; `amount` recalculé si volume, unité ou prix change sans `amount` explicite. CRUD + historique. Filtres `vehicle_id`, `start_date`, `end_date`, `month`, `unit`, `is_full`, `search`. Électrique `KWH`, sinon `LITERS`.

- `GET/POST admin/technical/fuel/`
- `GET/PATCH/PUT/DELETE admin/technical/fuel/{id}/`
- `GET admin/technical/fuel/statistics/`
- `GET admin/technical/fuel/monthly/`

Statistiques `total_amount`, `total_liters`, `total_kwh`, `records`, `volume`, mensuel + par véhicule.

**Consommation fiable.** `calculate_consumption()`, `TechnicalReporting.consumption()`. Uniquement plein complet → plein complet, même véhicule + même unité; pleins partiels accumulés. `distance_km`, `volume`, `consumption_per_100km`, `average_consumption_per_100km`. Kilométrage strictement croissant; `distance>0`; `volume_total>0`. Sinon aucune consommation; jamais `0`, `NaN`, `Infinity`, fausse valeur. Tri chronologique + `id`.

### 2. Visites techniques — `AdminInspectionsActivity`

`TechnicalInspection` : véhicule, `visit_date`, `expiration_date`, `control_center`, `result`, `status`, `cost`, `odometer_km`, `comment`, `alert_days`, `attachments`, `days_remaining`, `effective_status`, `is_valid`, `status_display`. `expiration_date >= visit_date`. CRUD + recherche + filtres + statuts + prochaine expiration + jours restants. `InspectionAttachment` `DOCUMENT`, `PHOTO`, `file`, `kind`, `caption`, `uploaded_by`. Pièces jointes ajouter / lister / supprimer. 

Statuts **exacts** `VALIDE`, `EXPIRE`, `REFUSE`, `A_REVOIR`. `VALIDE` valide seulement si expiration non passée + non refusée; résultat refusé rejeté; **une visite refusée n'est jamais valide**. `VALIDE` expirée `effective_status=EXPIRE`. 

`alert_days`, défaut `[30,15,7]`, **30 / 15 / 7 jours** + seuils configurables, entiers `0..3650`, doublons supprimés. `scan-alerts`, `scan_technical_alerts`, `notify_technical`. `Notification.event_key`, `event_type`, `technical.inspection_expiring`, `technical.inspection_expired`, `technical.low_stock`, déduplication `event_key`.

### 3. Pièces de rechange — `AdminPartsActivity`

`SparePart` : `name`, `reference`, `category`, `description`, `quantity_available`, `quantity_minimum`, `unit_price`, `purchase_price`, `purchase_unit_price`, `supplier`, `purchase_date`, `storage_location`, `owner`, `created_by`, `is_low_stock`, `total_stock_value`. Stock faible `quantity_available <= quantity_minimum`. Valeur `quantity_available * purchase_unit_price`; `purchase_price or unit_price`; `money`, `ROUND_HALF_UP`. CRUD + recherche + catégorie + fournisseur + emplacement + valeur + historique. 

`StockMovement` `IN`, `OUT`, `quantity`, `unit_cost`, `reference`, `note`, `part`, `part_name`, `part_reference`, `vehicle`, `vehicle_name`, `reservation`, `repair`, `created_by`, `created_by_name`. `stock-in`, `stock-out`, `stock-movements`, `low-stock`, `stock-value`. Quantité positive; `quantity_available` jamais négative; **no-overdraw**. `stock-in` `unit_cost`; `stock-out` `vehicle_id`, `reservation_id`, `repair_id`. 

**Traçabilité complète** stock + pièce réparation + réservation + véhicule + utilisateur + réparation. `StockMovement.part`, `StockMovement.repair`, `StockMovement.vehicle`, `StockMovement.reservation`, `StockMovement.created_by`, `RepairPart.part`, `RepairPart.repair`, `RepairPart.recorded_by`. `reservation`, `reservation_id`, `vehicle_id`. Réservation non modifiée. 

### 4. Pannes et réparations — `AdminRepairsActivity`

`Repair` : `vehicle`, `declared_at`, `odometer_km`, `repair_type`, `description`, `severity`, `status`, `garage`, `mechanic`, `estimated_cost`, `actual_cost`, `parts_cost`, `total_cost`, `repair_started_at`, `repair_finished_at`, `comment`, `is_vehicle_immobilized`, `accident`, `parts_used`, `attachments`, `created_by`, `photos`. Sévérité `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`. Type + description + diagnostic + kilométrage + garage + mécanicien + coûts + début/fin + commentaire + pièces jointes + historique. `assign-garage` `garage`, `mechanic`. 

Statuts **exacts** `DECLARED`, `DIAGNOSIS`, `IN_REPAIR`, `WAITING_PARTS`, `REPAIRED`, `CLOSED`. Fin + notification à `REPAIRED`, `CLOSED`. `WAITING_PARTS` + pièce → `IN_REPAIR`. 

**`add-part`.** `part`, `quantity`, `note`, `reservation`, `reservation_id`. `RepairPart`, `StockMovement OUT`, `unit_cost`, `total_cost`, `quantity`. Stock déduit une fois; **coût pièce ajouté automatiquement** à `Repair.parts_cost`, `Repair.actual_cost`, `total_cost`. `estimated_cost`, `actual_cost`, `parts_cost`, `total_cost`. Pas de paiement / transaction interne. `RepairAttachment` `file`, `caption`, `uploaded_by`. 

### 5. Accidents — `AdminAccidentsActivity`

`Accident` : `vehicle`, `occurred_at`, `location`, `odometer_km`, `circumstances`, `material_damage`, `damage_level`, `estimated_cost`, `actual_cost`, `insurance`, `claim_number`, `garage`, `status`, `comment`, `attachments`, `created_by`. Sévérité `MINOR`, `MODERATE`, `MAJOR`, `CRITICAL`. Dégâts + sévérité + coûts + assurance + numéro de déclaration + garage + historique + statut. Statuts **exacts** `DECLARED`, `INSURANCE_PENDING`, `UNDER_REVIEW`, `IN_REPAIR`, `REPAIRED`, `CLOSED`. `Repair.accident`. 

Pièces jointes `PHOTO_BEFORE`, `PHOTO_AFTER`, `DOCUMENT`, `file`, `kind`, `caption`. **Photos avant / après + documents** ajout / liste / suppression. Aucune fausse photo. **Aucune donnée personnelle inutile** : Android ne demande pas `driver`, `third_parties`, `third_party_contact`; champs backend additifs facultatifs non envoyés. Pas d'adresse, contact, secret invité, token, mot de passe. 

### 6. Tableau de bord + rapports — `AdminTechnicalDashboardActivity`

`GET admin/technical-dashboard/`, `GET admin/technical-reports/`. `technical_dashboard`, `fuel_summary`, `TechnicalReporting`, `TechnicalBarChart`. 

Champs `vehicles_tracked`, `inspections_expired`, `inspections_expiring`, `repairs_in_progress`, `vehicles_immobilized`, `accidents_open`, `parts_low_stock`, `fuel_expenses`, `repair_expenses`, `accident_expenses`, `technical_expenses_total`, `currency=DT`, `generated_at`. **`monthly`** `month`, `fuel`, `repairs`, `accidents`, `total`. **`by_vehicle`** `vehicle_id`, `vehicle_name`, `fuel`, `repairs`, `accidents`, `total`. **`consumption`**. **`fuel`**. **`expenses`**. Mensuel + par véhicule + carburant + réparation + accident + consommation + totaux. 

## Conflit véhicule + `mark-unavailable`

Réservations `CONFIRMED`, `IN_PROGRESS`. Conflit si réservation chevauche véhicule; `[start_date,end_date)`. Filtre période `start_date`, `end_date` lorsque checkout l'expose. Ne jamais silencieusement modifier réservation. 

- `force=false` + conflit → `409`, `requires_confirmation=true`, `conflicts`, `detail`; véhicule toujours actif. `conflicts` `id`, `reference`, `status`, `start_date`, `end_date`, `customer_name`; pas de secret invité. 
- `force=true` seulement après **confirmation administrateur explicite** Android `Conflit location → Confirmer indisponibilité`. `force` n'élargit pas rôle + propriétaire. Android saving `is_vehicle_immobilized` appelle `mark-unavailable(force=false)`, puis `force=true`. Sans conflit `force=true`. 
- `Vehicle.is_active=false`, pas `is_archived`. `Repair.is_vehicle_immobilized=true`. Aucune réservation n'est créée / modifiée / annulée / déplacée / rejetée / complétée. Statut, dates, véhicule, prix, client, accès invité inchangés. Création / update `is_vehicle_immobilized=true` **ne contourne pas** `mark-unavailable`. 
- Réactivation `is_active=true` explicite distincte; `CLOSED`, `REPAIRED`, suppression ne réactivent pas. Calendrier inchangé. 

## Backend Django REST + SQLite

Application `technical_maintenance`; `INSTALLED_APPS`; `rentgo_backend.urls` inclut `api/`; `technical_maintenance.urls`. Existing `backend/db.sqlite3`; no reset. 

### Migration additive

**`technical_maintenance/migrations/0001_initial.py`.** Modèles `FuelRecord`, `TechnicalInspection`, `InspectionAttachment`, `SparePart`, `StockMovement`, `Repair`, `RepairPart`, `RepairAttachment`, `Accident`, `AccidentAttachment`. Relations `PROTECT` / `CASCADE`; `unique_part_reference_per_owner`, `unique_part_per_repair`. Suppression pièce avec historique refusée. 

Prérequis checkout `notifications.0002_notification_event_key_notification_event_type`, `vehicles.0002_vehicle_owner`, `accounts.0004_alter_user_role`. `event_key`, `event_type`, `event_key unique`, `event_type` indexed. `Vehicle.owner`, `User.Role.AGENCE`, `IsAdminRole`, `IsManagerRole`. `InternalTransaction`. 

### Permissions

**ADMIN** global; **AGENCE** `Vehicle.owner`, `SparePart.owner`. `CLIENT` `403`. Offline + serveur. **CLIENT** appels directs refusés. AGENCE `owner=request.user`. `CLIENT` denied. 

### API + erreurs + attachments

JSON `Authorization: Token <clé>`. `POST`, `GET`, `PATCH`, `PUT`, `DELETE`. `multipart/form-data` `file`, `files`, `photos`, `documents`. DT. Erreurs DRF `detail`, `error`, `message`, `non_field_errors`, lists/objects. `400`, `401`, `403`, `404`, `409`. 

**Services.** `stock_in`, `stock_out`, `add_repair_part`, `calculate_consumption`, `fuel_summary`, `scan_technical_alerts`, `notify_technical`, `technical_dashboard`, `money`. 

**Atomicité.** `@transaction.atomic`, `select_for_update`. `stock_in` `F +`; `stock_out` `F -`; `stock_out` `WHERE quantity_available >= quantity`; `add_repair_part`. Stock + `StockMovement` + `RepairPart` + coûts rollback. SQLite sérialisation + `UPDATE` conditionnel; PostgreSQL `select_for_update`. Concurrent output no-overdraw. 

## Android + Offline SQLite

Java Android + XML, pas Flutter / WebView. `RentGoApi`, `SimpleCallback`, `ApiClient`, `LocalRentGoApi`, `LocalCall`, `TechnicalModels`, `TechnicalUi`, `TechnicalCardAdapter`, `TechnicalBarChart`, `TechnicalReporting`. 

### Persistence

`LocalRentGoStore`, `LocalDatabase`, `SQLiteOpenHelper`, **`rentgo_local.sqlite`**, **`rentgo_state`** `(id,json)`, `Gson`, `normalize`, `save`, Table `id=1`, `CONFLICT_REPLACE`. Snapshot JSON existant préservé; migration SharedPreferences `rentgo_local_java_db`, key `db`, si SQLite vide. 

Listes additives `technicalFuel`, `technicalInspections`, `technicalParts`, `stockMovements`, `repairParts`, `technicalRepairs`, `technicalAccidents`, `inspectionAttachments`, `repairAttachments`, `accidentAttachments`, `nextTechnicalId`. `AppNotification.event_key`, `event_type`. 

Attachments `copyTechnicalPart`, `File`, `Uri`, `MultipartBody`, `FileUtils.fromUri`, `file://`, extension, No fake. 

**Aucune synchronisation Django ↔ Offline.** Offline + serveur séparés; `ApiClient.setLocalMode(...,false)`. Transactions internes héritées inchangées; données techniques offline non sync. 

### Comptes

`client@gmail.com`, `agence@gmail.com`, `admin@gmail.com`, `client2.demo`, `Client@1234`, `Agence@1234`, `Admin@1234`, `Client2@1234`, `ADMIN`, `AGENCE`, `CLIENT`. Legacy `admin.rentgo`, `client`, `client.demo`, `client@rentgo.local`, `admin@rentgo.local`, `contact@rentgo.local`, `contact@rentgo.tn`, `test@rentgo.tn`. `agence@gmail.com`. Login username ou email. 

## Commandes

### Backend

```powershell
cd backend
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
python manage.py migrate
python manage.py check
python manage.py makemigrations --check --dry-run
python manage.py test agency reservations accounts rentals vehicles notifications technical_maintenance --verbosity 1
python manage.py test --verbosity 1
python smoke_api.py
```

### Android

```powershell
cd android
$env:JAVA_HOME='C:\Users\Admin\AppData\Local\Temp\opencode\jdk21\jdk-21.0.13.1+2' # JDK 17+ / Android Studio JDK
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat testDebugUnitTest assembleDebug lint --no-daemon --console=plain
```

**APK Debug** `android/app/build/outputs/apk/debug/app-debug.apk`. Absolu `C:\Users\Admin\Downloads\projet_devmobile_rent_ag\android\app\build\outputs\apk\debug\app-debug.apk`. Copie `C:\Users\Admin\AppData\Local\Temp\opencode\app-debug-technical.apk`. SHA-256 + taille. Pas de release signing. No commit / push. 

```powershell
& "$env:ANDROID_HOME\platform-tools\adb.exe" install -r android\app\build\outputs\apk\debug\app-debug.apk
& "$env:ANDROID_HOME\platform-tools\adb.exe" logcat -d AndroidRuntime:E '*:S'
```

## Nouveaux fichiers source

Backend `technical_maintenance/{models,serializers,views,services,urls,tests,admin,apps}.py`, `migrations/0001_initial.py`. Android `AdminTechnicalMaintenanceActivity`, `AdminFuelActivity`, `AdminInspectionsActivity`, `AdminPartsActivity`, `AdminRepairsActivity`, `AdminAccidentsActivity`, `AdminTechnicalDashboardActivity`, `TechnicalModels`, `TechnicalReporting`, `TechnicalUi`, `TechnicalCardAdapter`, `TechnicalBarChart`, layouts `activity_admin_technical_maintenance`, `activity_admin_technical_list`, `item_technical_card`, `activity_admin_technical_dashboard`. Tests `TechnicalReportingTest`. 

## Résultat + limites honnêtes

### Vérifié (09/12/2026)

- Backend : `python manage.py check` **no issues**, `makemigrations --check --dry-run` **No changes detected**, `migrate --check` **aucune migration en attente**, `test agency reservations accounts rentals vehicles notifications technical_maintenance` **52 tests OK** dont **10 `technical_maintenance`**, `smoke_api.py` **OK**.
- Android : `testDebugUnitTest` **5/5** (`TechnicalReportingTest` 3 + `ApiClientErrorMessageTest` 2), `assembleDebug` **BUILD SUCCESSFUL**, `lint` **BUILD SUCCESSFUL, 0 erreur, 318 warnings**, minSdk 23 / API23 guards, aucune baseline lint.
- API serveur : carburant / pièces / dashboard / rapports **`200`** avec token `ADMIN` réel ; `403` `CLIENT` sur tous les endpoints (tests) ; ajout puis suppression d'un ravitaillement via l'UI serveur (`40 L × 2,5000 = 100,00 DT`), `GET` confirmé puis `[]`.
- Runtime **ADMIN offline** : `AdminDashboard → GESTION TECHNIQUE ET MAINTENANCE`, les six modules s'ouvrent et reviennent ; pièces ajout / édition / `OUT 999` refusé / `OUT 2` / `IN 4` / persistance après force-stop / suppression vérifiés avec les montants `62,50 DT`, `37,50 DT`, `87,50 DT`, `0 DT`.
- Runtime **AGENCE offline** : session routée `AdminDashboardActivity`, hub + pièces accessibles, listes scoped vides (`0` véhicule / `0 DT`), pas de crash.
- Runtime **CLIENT** : session routée `HomeActivity` (« Bonjour, Sami Benali »), aucun accès admin / technique ; endpoints `403` (tests).
- Régressions runtime : admin dashboard + véhicules + demandes + transactions + journal + clients + calendrier + paramètres ; client accueil + catalogue `6 voitures` + fiche `Mercedes Classe A` + formulaire `1 / 3`, aucune réservation soumise, aucun `AndroidRuntime` error.
- `backend/db.sqlite3` conservé ; tables techniques contrôlées **vides de données de test** après vérification.
- **APK Debug** : `C:\Users\Admin\Downloads\projet_devmobile_rent_ag\android\app\build\outputs\apk\debug\app-debug.apk`, taille **`7901653`** octets, SHA-256 **`F9D62F79F5A935D2F4C84FDD548396D951D8E24BF881854ECD493C03007A014B`** ; copie `C:\Users\Admin\AppData\Local\Temp\opencode\app-debug-technical.apk` (même hash).
- `RentGo isn't responding` observé sur `SplashActivity` (émulateur lent, `Input dispatching timed out`) puis relance OK ; **aucune `FATAL EXCEPTION`** ni erreur `AndroidRuntime` applicative.

### Runtime scenario

Couvert : hub + six écrans ADMIN offline ; CRUD pièces offline complet avec stock / valeur / persistance ; carburant serveur ajout / suppression ; AGENCE scope vide ; CLIENT refusé ; régressions admin + client listées ci-dessus.  
Non couvert en UI : CRUD complet visites / réparations / accidents / `add-part` / `mark-unavailable` (couverts par tests backend), téléversement réel de pièces jointes, AGENCE avec véhicule propriétaire réel, flux complet de réservation client.

### Pending

Screenshots + pixel rendering + **360dp** + grandes polices + sombre + contraste + RTL + physical phone + API23 / API35 hors émulateur + `connectedDebugAndroidTest`. Production SMTP, SSL, `DEBUG`, `SECRET_KEY`, `ALLOWED_HOSTS`, `CSRF`, `CORS`, backups, `MEDIA_ROOT`, release signing. PostgreSQL + `select_for_update`, multi-worker concurrency. Django sync. **Pas de pixel rendering vérifié** ; pas de screenshots inventées ; le modèle ne peut pas lire les images.

No online payment. No marketplace. No GPS. No reservation/rental/auth/transaction modifications. **No commit / push / merge.** 
