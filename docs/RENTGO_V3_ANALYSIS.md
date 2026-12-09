# RentGo V3 — Analyse complète et plan de transformation

## 1. Sources analysées

- Projet original : `projet_devmobile_rent_ag.zip` (extraction vérifiée).
- Projet actif : `projet_devmobile_rent_ag/`.
- Référence graphique : `stitch_rentgo_car_rental_app (1).zip`.
- 14 écrans Stitch HTML/Tailwind :

| Écran Stitch | Correspondance Android RentGo | Statut V3 |
|---|---|---|
| `rentgo_connexion` | `LoginActivity`, `activity_login.xml` | Layout reproduit, login Django |
| `rentgo_inscription` | `RegisterActivity`, `activity_register.xml` | Style V3, inscription Django |
| `rentgo_mot_de_passe_oubli` | `ForgotPasswordActivity`, `activity_forgot_password.xml` | Natif ajouté, mais backend reset absent ; honnête aide agence |
| Splash absent explicitement dans Stitch | `SplashActivity`, `activity_splash.xml` | Conservé + apport V3 |
| `rentgo_dashboard_client` | `HomeActivity`, `activity_home.xml` | Conservé, accueil invité `CatalogueActivity`, tokens V3 |
| `rentgo_catalogue_voitures` | `CatalogueActivity`, `CatalogueActivity`, `item_vehicle.xml` | Recherche/filtres, cartes V3 |
| `rentgo_d_tail_v_hicule` | `VehicleDetailActivity`, `ImagePagerAdapter`, `activity_vehicle_detail.xml` | Correctif `ViewPager2`, images si fournies, contenu API |
| Formulaire de réservation (hors liste Stitch) | `ReservationFormActivity`, `activity_reservation_form.xml` | Conservé complet, invité + client, réservation login non requise |
| `rentgo_client_mes_r_servations` | `MyReservationsActivity`, `ReservationAdapter`, `ReservationDetailActivity`, `CalendarActivity` | Liste + détail + calendrier conservés |
| `rentgo_client_mon_profil` | `ProfileActivity`, `activity_profile.xml`, `ProfileEditActivity` | Profil + édition backend `PATCH accounts/me/` |
| `rentgo_dashboard_agence` | `AdminDashboardActivity`, `activity_admin_dashboard.xml` | Stats API réelles, accès véhicules/clients/réservations/calendrier |
| `rentgo_agence_clients` | `AdminClientsActivity`, `AdminClientAdapter`, `ClientInfoActivity` | `GET admin/clients`, appel/WhatsApp, client info conservé |
| `rentgo_agence_disponibilit_s` | `AdminCalendarActivity`, `AdminReservationsActivity`, `AdminRentalsActivity`, `CalendarActivity` | Mois/semaine/jour + filtres + disponibilité backend |
| `rentgo_admin_transactions` | Aucun endpoint transaction existant | Non implémenté ; aucune donnée financière fictive |
| `rentgo_admin_logs_historique` | Aucun audit log backend existant | Non implémenté ; aucun log simulé |
| `rentgo_admin_contr_le_des_comptes` | `AdminClientsActivity`, permissions serveur | Lecture clients + appels ; suspension/reset tokens/admins non implémentés |
| Gestion véhicules Stitch | `AdminVehiclesActivity`, `AdminVehicleFormActivity`, `AdminPhotosActivity`, `AdminVehicleAdapter`, `PhotoAdapter` | CRUD/archivage + photos + activation + patch conservés |
| Paramètres agence | `AdminSettingsActivity` | Champs agence + conditions conservés |

## 2. Architecture Android conservée

- Java + XML natif, Gradle Android Studio ; pas de WebView ; pas de nouvelle app ; pas de changement package/signature.
- Activities existantes conservées ; nouvelles activities ajoutées sans supprimer les anciennes.
- `RentGoApi` + Retrofit + OkHttp + `AuthInterceptor` + Gson ; `SimpleCallback`, `ApiClient`, `SessionManager`.
- RecyclerView adapters : véhicules, réservations, calendrier, photos, locations, admin, nouveaux clients.
- ViewPager2 pour les photos véhicules avec `item_image_page` `match_parent` ; page photos admin conservée.
- États chargement / vide / erreur ; recherche/filtres ; navigation client 4 onglets ; admin 3 onglets + accès calendrier/clients.
- Composants XML réutilisables `view_*`, `include_*`, `item_*`, styles `Widget.RentGo.*`, `TextAppearance.RentGo.*`.
- Bottom nav et navigation `NavigationHelper` inchangés.
- `CalendarUtils` : convention `[start_date, end_date)`, mois/semaine/jour ; statuts.
- Flux reservation invité + client + `RG-XXXXXX` / secret invité conservés ; `guest_access_token` jamais renvoyé par les endpoints de lecture.

**Code hors-ligne précédent** `local.LocalRentGoApi`, `LocalRentGoStore`, `LocalCall`, `LocalDatabase`, `LocalUser` n’est plus câblé : `ApiClient` utilise `Retrofit`, `Constants.BASE_URL = http://10.0.2.2:8000/api/`. Le code local reste présent pour compatibilité mais n’est pas la version livrée V3.

## 3. Backend Django conservé et complété

- Django + DRF + SQLite dev ; base et données non resettées ; migrations conservées ; seed `seed_demo`.
- Authentification token ; roles `CLIENT` / `ADMIN` vérifiés côté serveur ; inscription ne peut pas créer admin.
- `accounts` : register, login, admin-login, logout, me GET/PATCH/PUT, admin-clients.
- `vehicles` : liste/fiche, recherche/filtres, disponibilité période, CRUD admin, archivage, photos, prix.
- `reservations` : création invitée/client, `mine`, détail owner/admin, cancel, calendar filters `start_date`, `end_date`, `vehicle_id`, `status`, availability, guest lookup/cancel, accept, reject, expire-pending, references/heures/guest secure.
- `rentals` : mes locations, admin locations + filtres, start, return.
- `agency` : settings public read, admin write, champs contact + conditions agence.
- `notifications`.
- Disponibilité backend `CONFIRMED`/`IN_PROGRESS` + `[start,end)`, `PENDING` ne bloque pas, acceptation revalidée sous verrou, rejected/cancelled/completed libère, conflits confirmés interdits.

## 4. Design System RentGo V3

- Palette alignée Stitch : marine `#0F294A`, bleu `#2563EB` / `#0051D5`, fonds `#FAF9FC`, surfaces blanc/gris clair, texte `#1B1B1E` / `#44474E`, bordures `#C4C6CF`, amber `#B45309`, success `#15803D`, error `#BA1A1A`.
- Rayons `12dp` / `16dp`, cartes bordées/ombrées discrètes, boutons `52dp`, espacements `4/8/16/24/32dp`.
- `dimens.xml`, `colors.xml`, `styles.xml`, `themes.xml`, drawables/icônes réutilisables ; aucune dépendance graphique nouvelle.
- Catalogue titre + sous-titre, cartes image + nom + catégorie + caractéristiques + prix + statut + détail ; login redesign Stitch ; formulaire profil/auth avec `TextInputLayout`.
- RTL existant conservé (`start/end`, `autoMirrored`, strings externalisées).
- Typographie Android système lisible ; polices Stitch non incluses dans le ZIP, aucun téléchargement externe inventé.

## 5. Plan d’exécution

1. Analyse projets + Stitch (fait).
2. Sauvegarde source `projet_devmobile_rent_ag_v3_backup_20261208` (fait).
3. Reconnecter Android au backend Django (fait).
4. Design System V3 (fait initial).
5. Authentification : login, inscription, forgot natif, forgot backend conditionnel, sessions, rôle.
6. Espace client : accueil, catalogue, fiche, réservation, mes réservations, détail, calendrier, profil + édition.
7. Espace admin : dashboard, véhicules, photos, réservations, calendrier, clients, locations, paramètres.
8. API + tests backend ; build Android ; tests Gradle si présents ; smoke ; APK Debug.
9. Vérification `Small_Phone_API_35`, émulateur autre taille si disponible ; parcours client/admin ; no fake data.
10. Documentation et livraison honnête.

## 6. Fonctionnalités manquantes ou non implémentables sans nouveau backend produit

- **Transactions** : aucun paiement / ledger transaction / statut encaissement en backend. Ne pas simuler.
- **Logs & Historique** : aucun audit log. Ne pas recycler `Notification`.
- **Contrôle des comptes** : pas de suspension `is_active`, reset token admin, admin roles UI, suppression compte. Permissions admin/client existantes uniquement.
- **Mot de passe oublié** : aucun endpoint reset + email. L’écran dirige vers l’agence ; il ne prétend pas envoyer un mail.
- **Gestion des clients** : liste + contact ajoutée ; pas de création admin client ni détails réservations agrégées si non exposés ; `ClientInfoActivity` accès par réservation conservé.
- **Photos** : upload réel si backend media accepte les fichiers ; placeholders uniquement si aucune image réelle.
- **Release signing** : debug APK seulement ; clés de production non modifiées.
- **Conditions RentGo** : uniquement texte agence ; aucune condition inventée.
- **Données fictives Stitch** : les noms/montants/transactions/logs des maquettes ne sont pas injectés.
