# RentGo V3 — Location de voitures (une seule agence, Tunisie)

Application Android **Java + XML** connectée à un backend **Django REST Framework**.  
MVP volontairement limité : pas de paiement en ligne, pas de marketplace multi-agences, pas de GPS.

**Adaptation tunisienne** : devise `TND / DT`, téléphones `+216`, dates affichées `JJ/MM/AAAA`, gouvernorats / villes / régions de Tunisie, contact agence (appel + WhatsApp), conditions de location configurables par l'agence uniquement.  
**Interface V3** : design system revu et maquettes Stitch appliquées, analyse dans [`docs/RENTGO_V3_ANALYSIS.md`](docs/RENTGO_V3_ANALYSIS.md). Bases conservées : [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md), [`docs/MAQUETTES.md`](docs/MAQUETTES.md), [`docs/MAQUETTES_CALENDAR.md`](docs/MAQUETTES_CALENDAR.md). Navigation basse à 4 onglets côté client et 3 onglets côté admin, avec accès dédié aux calendriers, clients et réservations.

---

## 1. Architecture

### Backend (`backend/`)

- Django 5 + DRF, SQLite, `TokenAuthentication`.
- Applications : `accounts`, `vehicles`, `reservations`, `rentals`, `notifications`, `agency`.
- `agency` : enregistrement singleton `AgencySettings` (contact, gouvernorat/ville/région, conditions en texte libre), lecture publique et écriture admin via `/api/agency/settings/`.
- `reservations` : `reference` publique et accès invité par `SHA-256(code secret)` (jamais de secret en clair ni dans une réponse de lecture), filtres calendrier partagés client/admin (`start_date`, `end_date`, `vehicle_id`, `status`) et endpoint de disponibilité.
- Le rôle admin est stocké dans `accounts.User.role` et vérifié par `IsAdminRole` côté serveur.
- Les conflits de réservation sont résolus dans `reservations/services.py` et `vehicles/services.py` :
  transaction `atomic()` + `select_for_update()` sur la voiture et la réservation avant acceptation.
- Le prix journalier est figé dans `Reservation.daily_rate_snapshot` ; le total est calculé côté serveur.
- Durée d'expiration des demandes en attente configurable via `PENDING_EXPIRY_HOURS` (défaut 48 h).

### Android (`android/`)

Packages sous `com.rentgo.app` :

- `activities` : écrans client V2 (accueil, catalogue, fiche, réservation progressive, mes réservations, profil) et calendrier client (grille, période, fiche détail, accès invité) ;
- `admin` : connexion agence, tableau de bord, véhicules, formulaire véhicule, photos, demandes, détail demande, locations, paramètres agence et calendrier des réservations (mois/semaine/jour, filtres, actions) ;
- `models` : POJO Gson (User, Vehicle, Reservation, Rental, AgencySettings, DTO…) ;
- `adapters` : RecyclerView (véhicules, demandes, locations, photos) ;
- `api` : Retrofit, intercepteur de token, gestion d'erreurs ;
- `utils` : session, dates `JJ/MM/AAAA`, devise `DT`, téléphones `+216`, validation, UI, navigation basse, constantes.

Material 3, palette Stitch V3, toolbar, BottomNav, listes avec états vides / chargement / erreurs, fiches avec galerie et estimation `DT`. **Mode sombre** `Système / Clair / Sombre`, palette `values-night`, persistance locale, thème `DayNight`, partagé client / admin / invité. Préparation RTL (`start/end`, `autoMirrored`, strings externalisées) sans traduction arabe.

---

## 2. Arborescence

```text
RentGo/
├── backend/
│   ├── manage.py
│   ├── requirements.txt
│   ├── smoke_api.py
│   ├── API.md
│   ├── rentgo_backend/         (settings, urls, wsgi, asgi)
│   ├── accounts/               (models, serializers, views, urls, permissions, tests…)
│   ├── vehicles/               (models, services, serializers, views, urls, seed_demo…)
│   ├── reservations/           (models, services, serializers, views, urls, tests…)
│   ├── rentals/                (models, services, serializers, views, urls…)
│   ├── notifications/          (models, serializers, views, urls…)
│   ├── agency/                 (AgencySettings, serializer, vue, urls, tests)
│   ├── media/vehicles/         (photos générées par seed_demo)
│   └── db.sqlite3              (généré par migrate)
├── android/
│   ├── settings.gradle, build.gradle, gradle.properties, gradlew(.bat)
│   └── app/
│       ├── build.gradle, proguard-rules.pro
│       └── src/main/
│           ├── AndroidManifest.xml
│           ├── java/com/rentgo/app/{activities,admin,models,adapters,api,utils}
│           └── res/{layout,values,drawable,xml,menu}
├── docs/
│   ├── DESIGN_SYSTEM.md        (palette, typographie, composants, RTL)
│   ├── MAQUETTES.md            (écrans client A1–A10 et admin B1–B9)
│   ├── MAQUETTES_CALENDAR.md   (calendriers C1/C2/C3 et D1)
│   ├── INSTALLATION_WINDOWS.md
│   ├── COMPTES_DEMO.md
│   └── TESTS.md
└── README.md
```

---

## 3. Démarrage rapide

### Backend

```powershell
cd backend
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
python manage.py migrate
python manage.py seed_demo
python manage.py runserver 0.0.0.0:8000
```

### Android

Ouvrir le dossier `android` dans Android Studio, synchroniser Gradle, puis `Run 'app'`.

Émulateur : `http://10.0.2.2:8000/api/` (défaut).  
Téléphone physique : remplacer l'IP dans `utils/Constants.java` et ajouter l'IP dans `ALLOWED_HOSTS`.

Procédure complète : [`docs/INSTALLATION_WINDOWS.md`](docs/INSTALLATION_WINDOWS.md).

### Mode hors ligne SQLite sur téléphone

Aucun PC, Django ou réseau n’est nécessaire. Le mode **Offline SQLite téléphone** est **activé par défaut**.

1. Installer `android/app/build/outputs/apk/debug/app-debug.apk`.
2. Ouvrir `RentGo` → `Profil` → **Mode données**.
3. Choisir `Offline SQLite téléphone` ; `Django REST + SQLite serveur` reste disponible.
4. Se connecter avec les comptes locaux créés sur le téléphone, ou utiliser `admin@gmail.com` / `Admin@1234` si la base locale vient d’être créée.

- **Base** `databases/rentgo_local.sqlite`, table `rentgo_state`, snapshot JSON ; données persistées après relance.
- Migration automatique de l’ancien `SharedPreferences` JSON `rentgo_local_java_db` si présent.
- Les comptes + véhicules + agence **démo** sont créés uniquement sur une base locale vide. **Aucune transaction, réservation, photo, location, condition agence, paiement ou historique n’est inventé.** Véhicules de démo restent sans photo tant que vous n’ajoutez pas vos vraies images.
- Créer / modifier / archiver / supprimer sans historique véhicules ; ajouter / supprimer photos ; réserver ; annulation ; acceptation / refus ; démarrer / retour ; profil ; agence ; notifications ; calendrier ; transactions internes `CASH`, `TPE`, `PAY_AT_PICKUP`, `PAID`, `PENDING`, `PARTIAL`, `CANCELLED`, `PATCH`, filtres + `AuditLog`.
- Compte client créé par inscription ; admin local initial `admin@gmail.com` + `Admin@1234`, client démo local `client@gmail.com` + `Client@1234`, `agence@gmail.com` + `Agence@1234`. Connexion par `username` ou `email`. **Offline et Django `seed_demo` utilisent `client@gmail.com`, pas `client`.**
- Comptes : profil + connexion + inscription + reset password local `rentgo://password-reset`, suspension / réactivation admin + protections + `account.*`. Pas de suppression physique universelle de tous les comptes.
- Suppression locale véhicule **uniquement si aucun historique**, sinon `Archiver`; transaction interne locale `Supprimer`; photo `Supprimer`; réservation `Annuler`, refus `REJECTED`, annulation `CANCELLED`, véhicule `Archiver` pour préserver historique.
- **Pas de synchronisation** entre Offline SQLite et Django ; les données serveur restent dans `backend/db.sqlite3`. Pas de paiement online.
- Reset local sans toucher aux données projet : Android Studio `Clear data`, ou `adb shell pm clear com.rentgo.app` (efface aussi sessions + thème + données locales du test).

---

## 4. Comptes de démonstration (local uniquement)

| Rôle | Identifiant | Mot de passe |
|---|---|---|
| Admin | `admin@gmail.com` | `Admin@1234` |
| Client | `client@gmail.com` | `Client@1234` |
| Agence (`AGENCE`) | `agence@gmail.com` | `Agence@1234` |
| Client 2 | `client2.demo` | `Client2@1234` |

Détails : [`docs/COMPTES_DEMO.md`](docs/COMPTES_DEMO.md).

---

## 5. Fonctionnalités livrées

**Client / invité**

- accueil avec recherche, dates, voitures disponibles et contact agence ;
- catalogue filtrable (marque/modèle, prix, catégorie), grande galerie sur la fiche ;
- réservation progressive en 3 étapes (dates, lieu de prise en charge, coordonnées) avec estimation `DT` et rappel que `PENDING` attend validation de l'agence ;
- client connecté : mes réservations, statuts compréhensibles, détail, annulation selon règles, profil, déconnexion ;
- invité : réservation avec nom/téléphone/e-mail `+216`, sans compte ;
- **« Mon calendrier »** : grille mensuelle, navigation, pastilles par statut, sélection d'une période de départ/retour pour lancer une demande, fiche détail en un clic ;
- **accès invité sécurisé** : référence `RG-XXXXXX` + code secret affichés une seule fois et conservés localement, sans voir les données des autres clients ;
- affichage des conditions saisies par l'agence (ou message explicite si aucune) ;
- **Mode sombre** : choix `Système`, `Clair`, `Sombre`, appliqué à toute l'application et sauvegardé localement.

**Administrateur**

- tableau de bord : 4 compteurs, actions rapides, dernières demandes ;
- ajout / modification / activation / désactivation / archivage de véhicules avec confirmation ;
- ajout multiple et suppression de photos avec confirmation ;
- file des demandes filtrable (en attente / confirmées / toutes), accepter / refuser avec note optionnelle et confirmations explicites ;
- fiche détail de la demande : coordonnées client, appel / WhatsApp, décision ;
- locations en cours / terminées, démarrage et enregistrement du retour avec confirmation ;
- paramètres agence : nom, adresse, contact `+216`, gouvernorat / ville / région, conditions en texte libre ;
- expiration manuelle des demandes en attente ;
- **calendrier des réservations** : vues mois / semaine / jour, navigation, filtres véhicule et statut côté serveur, créneaux avec heures indicatives, accepter / refuser / démarrer / terminer depuis le calendrier, résumé des locations en cours et du prochain retour ;
- **transactions internes** (`AdminTransactionsActivity`) : `CASH` espèces / `TPE` / `PAY_AT_PICKUP` à régler au départ ; statuts `PAID`, `PENDING`, `PARTIAL`, `CANCELLED` ; montant + note + réservation réelle + horodatage ; filtres + recherche + totaux ; audit `transaction.create` / `transaction.update` ; **aucun paiement online**.

---

## 6. Règles métier

- `PENDING` n'est **pas** une réservation confirmée et ne bloque pas le véhicule.
- Conflit interdit uniquement entre `CONFIRMED` / `IN_PROGRESS` sur des périodes qui se chevauchent.
- Périodes semi-ouvertes `[start_date, end_date)` : départ inclus, retour exclu ; retour et nouveau départ le même jour sont autorisés.
- Les heures de départ/retour sont indicatives et facultatives : leur absence est affichée « Heure non précisée ».
- `end_date > start_date`, `start_date >= aujourd'hui`.
- Prix total = tarif journalier figé × nombre de jours, affiché en `DT` ;
- Le lieu de prise en charge (`pickup_governorate` / `pickup_city`) est facultatif et n'influe pas sur le prix ;
- Les conditions de location sont **uniquement** le texte saisi par l'agence : aucune condition légale ou commerciale n'est inventée par l'application.
- Disponibilité vérifiée côté backend, jamais uniquement dans l'application.
- Acceptation protégée par transaction + verrou : pas de double réservation concurrente.
- Rôle admin vérifié serveur ; le mobile ne l'envoie jamais.
- Un client ne voit que ses réservations ; un invité uniquement celles liées à sa référence et à son code secret (hashé côté serveur).
- Annulation : en attente toujours ; confirmée au moins 24 h avant le début.

---

## 7. Tests et documentation

- Tests backend : `python manage.py test agency reservations accounts rentals vehicles notifications technical_maintenance --verbosity 1` (**52 tests OK**, dont 10 techniques).
- Tests JVM Android : `cd android; .\gradlew.bat testDebugUnitTest --no-daemon --console=plain` (`TechnicalReportingTest` 3 + `ApiClientErrorMessageTest` 2, 5/5).
- Contrôle API : `python smoke_api.py`.
- Build Android : `cd android; .\gradlew.bat assembleDebug --no-daemon --console=plain`.
- Lint Android : `cd android; .\gradlew.bat lint --no-daemon --console=plain` (aucune erreur ; warnings de qualité restants).
- Rapport final : [`docs/RENTGO_V3_FINAL_REPORT.md`](docs/RENTGO_V3_FINAL_REPORT.md).
- Endpoints : [`backend/API.md`](backend/API.md).
- Scénarios : [`docs/TESTS.md`](docs/TESTS.md).
- Design : [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md), maquettes : [`docs/MAQUETTES.md`](docs/MAQUETTES.md) et [`docs/MAQUETTES_CALENDAR.md`](docs/MAQUETTES_CALENDAR.md).

Résultats vérifiés lors du développement V3 : **52/52 tests backend OK** (dont 10 techniques), **build Android `assembleDebug` OK**, **`testDebugUnitTest` 5/5**, **lint Android OK (0 erreur, 318 warnings)**, `smoke_api.py` OK, installation debug APK + lancement + runtime admin / AGENCE / client / Mode sombre sur `Small_Phone_API_35`. Inspection par pixels, petits écrans, téléphone physique et SMTP production restent non vérifiés. APK debug `7901653` octets, SHA-256 `F9D62F79F5A935D2F4C84FDD548396D951D8E24BF881854ECD493C03007A014B`.

---

## 8. Limites connues du MVP

- SQLite est adapté au développement ; pour la production, PostgreSQL est recommandé pour un verrouillage de ligne réel avec `select_for_update()`.
- Les photos de démonstration sont générées automatiquement et doivent être remplacées par de vraies photos de l'agence.
- Les notifications sont exposées par API mais pas affichées dans un écran dédié côté Android (les actions métier affichent des messages).
- `ALLOWED_HOSTS` et `DEBUG=True` sont configurés pour le développement local uniquement.

---

## Gestion technique et maintenance (ajout RentGo V3)

Six sous-modules **ADMIN + AGENCE** : carburant Litres/kWh + plein/partiel + coûts + statistiques + consommation plein complet, visites `VALIDE` / `EXPIRE` / `REFUSE` / `A_REVOIR` + expiration + alertes 30/15/7 + pièces jointes, pièces + stock `IN` / `OUT` + no-overdraw + traçabilité, pannes `DECLARED` / `DIAGNOSIS` / `IN_REPAIR` / `WAITING_PARTS` / `REPAIRED` / `CLOSED` + pièces + garage + coûts + `mark-unavailable`, accidents `DECLARED` / `INSURANCE_PENDING` / `UNDER_REVIEW` / `IN_REPAIR` / `REPAIRED` / `CLOSED` + assurance + dégâts + photos avant/après + documents, dashboard + rapports. `CLIENT` refusé; `AGENCE` `Vehicle.owner` + `SparePart.owner`. 

Point d'entrée `btnAdminTechnical`. Backend `technical_maintenance`, migration `technical_maintenance.0001_initial`, `python manage.py migrate`. Offline SQLite `rentgo_local.sqlite` / `rentgo_state` ajouts `technicalFuel`, `technicalInspections`, `technicalParts`, `stockMovements`, `repairParts`, `technicalRepairs`, `technicalAccidents`, `inspectionAttachments`, `repairAttachments`, `accidentAttachments`, `nextTechnicalId`, `event_key`, `event_type`; **aucune synchronisation Django ↔ Offline**. 

Commandes + endpoints + statuts + tested / pending + APK : [`docs/RENTGO_TECHNICAL_MAINTENANCE.md`](docs/RENTGO_TECHNICAL_MAINTENANCE.md). APK debug `android/app/build/outputs/apk/debug/app-debug.apk`. `DT`, `JJ/MM/AAAA`, `+216`, `RG-XXXXXX`, `[start_date,end_date)`. Conflits `CONFIRMED` / `IN_PROGRESS` : `409` + confirmation explicite `force=true`; aucune réservation modifiée; explicit unavailable `Vehicle.is_active=false`. Aucune donnée inventée.
