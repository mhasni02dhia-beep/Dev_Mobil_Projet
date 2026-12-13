# Tests RentGo V2 (marché tunisien)

## 1. Tests automatisés backend

Depuis `backend/` :

```powershell
python manage.py test agency reservations accounts rentals vehicles notifications technical_maintenance --verbosity 1
# Ran 52 tests ... OK
```

52 tests, dont **10 pour `technical_maintenance`** (section 7) et 42 pour l'existant. Les tests antérieurs couvrent :

1. refus d'une date de retour égale ou antérieure au départ ;
2. blocage d'une demande qui chevauche une réservation `CONFIRMED` ;
3. acceptation d'une période adjacente (fin = début) ;
4. une demande `PENDING` ne bloque pas une autre demande ;
5. **double réservation empêchée** : deux demandes en attente se chevauchant, la première est acceptée, la deuxième est refusée par le re-contrôle sous verrou ;
6. réservation invitée sans `User`, coordonnées conservées ;
7. un client ne voit que ses réservations (liste + détail) ;
8. le champ `role` envoyé par le mobile est ignoré à l'inscription ;
9. demande expirée automatiquement refusée à l'acceptation ;
10. règles d'annulation (24 h pour une réservation confirmée) ;
11. démarrage puis retour d'une location (statuts + `Rental`) ;
12. refus `403` d'un appel admin avec un token client ;
13. lecture publique des paramètres agence (singleton, devise `TND`/`DT`) ;
14. mise à jour admin des paramètres agence (`PUT`/`PATCH`) ;
15. refus `403` de modification des paramètres avec un token client ;
16. enregistrement des champs facultatifs `pickup_governorate` / `pickup_city` sur une demande ;
17. filtrage `mine` par période, statut et véhicule : un client ne voit jamais les réservations d'un autre ;
18. convention `[start_date, end_date)` : une réservation finissant le 13 n'apparaît pas dans une période commençant le 13 ;
19. calendrier admin : filtres combinés période + véhicule + statut, et refus `403` pour un token client ;
20. filtres de dates sur les locations (`admin/rentals/`) ;
21. disponibilité : seuls `CONFIRMED` / `IN_PROGRESS` bloquent, `PENDING` / `REJECTED` / `COMPLETED` libèrent, retour et nouveau départ le même jour autorisés, `exclude_id` pris en charge ;
22. validation des paramètres de disponibilité (`400` sur période inversée, `404` sur véhicule inconnu) ;
23. accès invité : référence + code secret affichés une seule fois, hash SHA-256 non exposé, code erroné ou référence d'un autre invité → `403` ;
24. annulation invité avec les identifiants, refus d'une seconde annulation (`400`), heures indicatives facultatives persistées ;
25. demande connectée : `reference` présente, aucun secret généré ni renvoyé ;
26. profil client modifiable (`PATCH` / `PUT accounts/me/`) sur champs sûrs, sans élévation `role` / `is_staff` / `is_superuser` ;
27. annuaire `admin/clients` : clients réels uniquement, accès `ADMIN`, aucun mot de passe, refus client `403`.

## 2. Contrôle manuel des endpoints

```powershell
python smoke_api.py
```

Ce script affiche les codes et compteurs des endpoints principaux avec les comptes de démonstration.

## 3. Scénarios manuels Android

### Client

1. Connexion `client@gmail.com` / `Client@1234`.
2. Accueil : recherche, dates et voitures disponibles ; vérifier le contact agence et le format `+216`.
3. Catalogue → recherche « Peugeot », filtre « Économique » ; prix affiché en `DT`.
4. Fiche véhicule : grande galerie,Transmission/carburant/places, estimation `DT`.
5. Réservation en 3 étapes : dates `JJ/MM/AAAA`, lieu de prise en charge (facultatif), coordonnées.
6. Vérifier le rappel « `PENDING` attend validation de l'agence » avant d'envoyer.
7. Envoyer → confirmation → « Mes réservations » → statut compréhensible `PENDING`.
8. Ouvrir le détail, annuler une demande en attente ; consulter les conditions (ou « Aucune condition renseignée par l'agence. »).

### Invité

1. Depuis l'accueil, ouvrir le catalogue sans connexion.
2. Réserver avec nom / téléphone `+216` / e-mail.
3. Vérifier dans l'espace admin que la demande contient bien les coordonnées invitées.

### Administrateur

1. Connexion agence `admin@gmail.com` / `Admin@1234` ( BottomNav 3 onglets : Véhicules, Demandes, Tableau de bord ).
2. Tableau de bord : 4 compteurs, actions rapides, dernières demandes, dates `JJ/MM/AAAA`.
3. Véhicules : recherche, modifier le prix, désactiver, archiver (confirmation), ajouter/supprimer des photos (confirmation).
4. Demandes : filtrer (en attente / confirmées / toutes), accepter (confirmation + re-contrôle disponibilité), refuser avec note optionnelle ; vérifier le refus d'une demande chevauchante.
5. Fiche demande : coordonnées client, appel / WhatsApp, accepter / refuser.
6. Démarrer une location sur une réservation confirmée → elle passe `IN_PROGRESS`.
7. Locations : filtrer en cours / terminées, enregistrer le retour (confirmation) → elle passe `COMPLETED`.
8. Paramètres agence : modifier nom/contact/gouvernorat/ville/région, saisir les conditions (texte libre) puis vérifier l'affichage côté client.
9. « Expirer les en attente » traite la demande expirée générée par `seed_demo`.

### Connexions ADMIN / AGENCE (hors ligne)

1. Formulaire client (`Se connecter`) avec `admin@gmail.com` / `Admin@1234` → message **« Utilisez la connexion administrateur. »**, aucune session créée.
2. `Espace administrateur` avec `agence@gmail.com` / `Agence@1234` → `AdminDashboardActivity`, session `AGENCE`, tableau de bord et module technique accessibles, données limitées à l'agence.
3. Déconnexion puis `Espace administrateur` avec `admin@gmail.com` / `Admin@1234` → `AdminDashboardActivity`, session `ADMIN` globale.
4. Mauvais mot de passe → message explicite (« Accès administrateur refusé. »), plus de message générique, aucun crash.
5. Vérifié le 12/12/2026 après correctif `LocalRentGoApi.adminLogin` / `ApiClient.errorMessage`.

## 4. Phase 5.4 — Transactions interne

1. Connexion admin + `Transactions internes` depuis le tableau de bord.
2. Base sans transaction : totaux `0,00 DT`, état vide, **aucune donnée inventée**.
3. Ajouter une transaction avec **réservation réelle** + montant + `CASH` espèces / `TPE` / `PAY_AT_PICKUP` + `PAID` / `PENDING` / `PARTIAL` / `CANCELLED` + note.
4. `recorded_by` serveur + `created_at` + `updated_at` + `reservation` + `amount` + `method` + `status` + `note`.
5. `PATCH` `amount` / `method` / `status` / `note` ; `reservation` reste liée ; `recorded_by` non modifiable ; `PUT` / `DELETE` non exposés.
6. Filtrer `method`, `status`, `search` ; recherche référence + client + véhicule + note ; `start_date`, `end_date`, `search`, `method`, `status`.
7. Totaux `PAID`, `PENDING`, `PARTIAL`, `CANCELLED`, montant `DT`, `reservation_total`, référence `reservation_reference`.
8. `GET` / `POST` / `PATCH /api/admin/transactions/` avec `IsAdminRole` serveur ; token `CLIENT` → `403` ; montant négatif / invalide → `400` ; méthode inconnue → `400` ; réservation inconnue → `400`.
9. Journal `transaction.create`, `transaction.update`.
10. **Aucun paiement online**, aucun `CASH`→payé automatique, aucun `PARTIAL` restant dû inventé.

## 5. Phase 5.5 — Mode sombre

1. `Profil` → **Mode sombre**.
2. `Système`, `Clair`, `Sombre`.
3. Persistance `rentgo_theme` / `mode`, redémarrage.
4. Client + invité + admin + toutes pages, `DayNight`, `values-night` Stitch `dark-*`, alias legacy, `colorSurface*`, `colorPrimary`, `colorSecondary`, `colorError`, `statusBar`, `navigationBar`.
5. Aucune API / donnée / id / feature retirée, aucune nouvelle dépendance.

## 6. Scénarios manuels — Calendrier (C1/C2/C3 et D1)

### Client connecté

1. Depuis l'accueil ou « Mes réservations », ouvrir « Mon calendrier ».
2. Naviguer au mois précédent/suivant : seules ses propres réservations sont affichées, avec pastilles par statut.
3. Toucher une date puis une date postérieure : le libellé « Du … au … » s'affiche et le bouton « Réserver cette période » s'active.
4. Toucher le détail d'une carte : fiche avec statut, durée, prix en `DT`, lieu, note, référence et annulation si autorisée.
5. « Réserver cette période » ouvre le formulaire pré-rempli avec les dates (ou le catalogue si aucune véhicule sur le jour).

### Client invité

1. Créer une demande sans compte : le dialogue affiche une seule fois `RG-XXXXXX` et le code secret, enregistrés localement.
2. Ouvrir « Mon calendrier » : la référence et le code sont pré-remplis ; une seule réservation est affichée.
3. Saisir volontairement un code erroné → message « Référence ou code secret incorrect. »
4. « Oublier ces identifiants » vide l'accès local ; la re-saisie est nécessaire.
5. Vérifier qu'aucune donnée d'un autre invité n'est visible.

### Administrateur

1. Depuis le tableau de bord ou « Demandes », ouvrir « Calendrier des réservations ».
2. Basculer Mois / Semaine / Jour et naviguer : les mêmes réservations sont représentées avec les conventions `[start, end)`.
3. Filtrer par véhicule et par statut : le rechargement est bien effectué côté serveur.
4. Toucher un jour : créneaux avec heures (`Heure non précisée` si absentes), client autorisé, statut et prix `DT`.
5. Sur une demande en attente : accepter (re-contrôle disponibilité) ou refuser avec note ; vérifier le rejet d'un chevauchement avec une réservation confirmée.
6. Démarrer une location sur une réservation confirmée, enregistrer le retour ; le résumé « Locations en cours / Prochain retour » se met à jour.

## 5. Test de concurrence

Le test automatisé n°5 simule le cas critique : deux administrateurs (ou deux requêtes) acceptant deux demandes différentes pour le même véhicule. La transaction avec `select_for_update()` sur le véhicule et la ligne de réservation garantit qu'un seul `CONFIRMED` est possible.

> SQLite sérialise les écritures au niveau base de données (timeout 20 s dans `settings.py`). Pour une mise en production, basculer sur PostgreSQL conserve exactement la même logique `select_for_update()` avec un verrouillage de ligne réel.

## 7. Add-on — Gestion technique et maintenance

### Automatisé backend

```powershell
python manage.py test agency reservations accounts rentals vehicles notifications technical_maintenance --verbosity 1
# Found 52 test(s). Ran 52 tests ... OK
```

- `TechnicalMaintenanceTests` (**10 tests**) couvre : carburant litres / kWh, montant calculé ou explicite, statistiques mensuelles, `CLIENT` `403` ; consommation fiable uniquement plein complet → plein complet (pleins partiels accumulés, distance / volume nuls ignorés) ; cycle visite `VALIDE` / `EXPIRE` / `REFUSE` / `A_REVOIR`, alertes `30 / 15 / 7`, pièce jointe, **refus jamais valide** ; stock `IN` / `OUT` atomique sans découvert, trace mouvement, pièce de réparation et coûts ; réparations + historique + `mark-unavailable` avec conflit **sans mutation de réservation** ; dossier accident + pièces jointes + coûts + statuts ; recalcul `PATCH` carburant ; `is_vehicle_immobilized` qui ne contourne pas la confirmation de conflit ; dashboard / rapports réels (`monthly`, `by_vehicle`, `consumption`, `fuel`) ; scope `ADMIN` global, `AGENCE` limité à `owner`, `CLIENT` `403` sur **tous** les endpoints techniques.
- `TechnicalReportingTest` (JVM Android, **3 tests**) : consommation plein → plein, accumulation des partiels, rapport mensuel / par véhicule.
- `ApiClientErrorMessageTest` (JVM Android, **2 tests**) : les messages d'échec `LocalCall.LocalException` (connexion, permissions) sont affichés tels quels ; une erreur inconnue garde le message générique.

### Contrôle manuel des endpoints

```powershell
$headers=@{Authorization='Token <token-admin>'}
Invoke-WebRequest 'http://127.0.0.1:8000/api/admin/technical/fuel/' -Headers $headers
Invoke-WebRequest 'http://127.0.0.1:8000/api/admin/technical-dashboard/' -Headers $headers
Invoke-WebRequest 'http://127.0.0.1:8000/api/admin/technical-reports/' -Headers $headers
# 200 ; CLIENT -> 403
```

### Scénarios manuels Android (émulateur `Small_Phone_API_35`)

1. **ADMIN** : `AdminDashboard → GESTION TECHNIQUE ET MAINTENANCE` → les six modules s'ouvrent et reviennent sans `AndroidRuntime` error.
2. **Carburant** : ajouter `40 L × 2,500 DT = 100,00 DT`, modifier, supprimer ; relancer l'app → aucune donnée fantôme.
3. **Pièces** : ajouter `5 × 12,50 = 62,50 DT`, renommer ; `OUT 999` refusé (dialogue reste), `OUT 2` → stock `3` / `37,50 DT`, `IN 4` → stock `7` / `87,50 DT` ; force-stop + relance → quantités et valeur persistées ; supprimer → liste vide / `0 DT`.
4. **AGENCE** : hub + pièces accessibles, listes limitées à ses véhicules (base de démo sans propriétaire → `0` véhicule / `0 DT`), pas de crash.
5. **CLIENT** : session client → `HomeActivity`, aucun accès admin / technique ; les endpoints renvoient `403` (tests backend).
6. **Régressions** : admin dashboard + véhicules + demandes + transactions + journal + clients + calendrier + paramètres ; client accueil + catalogue (`6 voitures`) + fiche + formulaire de réservation (étape `1 / 3`), sans créer de réservation.
7. **Serveur Django** : `GET` carburant / pièces / dashboard / rapports `200` ADMIN ; création + édition + suppression carburant via l'UI serveur ; après suppression, liste `[]`.

> Émulateur parfois lent : `RentGo isn't responding` sur `SplashActivity` (Input dispatching timeout), aucune `FATAL EXCEPTION`, l'app atteint ensuite `HomeActivity` / `AdminDashboardActivity`. Voir la section « Limites » de `docs/RENTGO_TECHNICAL_MAINTENANCE.md`.

### Rapport de test complet

```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleDebug lint --no-daemon --console=plain
# BUILD SUCCESSFUL ; tests JVM 5/5 ; lint 0 error
```
