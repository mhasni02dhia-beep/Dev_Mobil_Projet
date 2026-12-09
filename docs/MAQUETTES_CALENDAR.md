# Maquettes — Calendrier des réservations (RentGo V2)

Ce document précise les écrans avant développement. Le calendrier client et le calendrier administrateur sont développés et testés **séparément**, puis connectés au même système de réservation.

**État : implémenté et vérifié** (25 tests backend, `smoke_api.py`, `gradlew assembleDebug`). Les calendriers sont accessibles depuis l'accueil / « Mes réservations » côté client et depuis le tableau de bord / « Demandes » côté admin ; la navigation basse V2 reste inchangée (4 onglets client, 3 onglets admin).

## Conventions de période (obligatoire partout)

- **Départ inclus, retour exclu** : `[start_date, end_date)`.
- Une réservation qui se termine le 13 et une qui commence le 13 **ne se chevauchent pas** (retour puis nouveau départ le même jour).
- Le calcul de disponibilité est fait **côté backend** avec `start < other.end AND end > other.start`.
- `PENDING` n'est **pas** un blocage définitif ; l'acceptation re-valide la disponibilité sous verrou.

Palette (cf. `DESIGN_SYSTEM.md`) : marine `#0B2545`, blanc, bleu clair `#E7F1FB`, accent `#B9792F`.
Légende des statuts : en attente = accent ambre, confirmée = marine, en cours = bleu clair soutenu, terminée/refusée/annulée = gris discret.

---

## C1 — « Mon calendrier » (client connecté)

```
┌──────────────────────────────────────┐
│  ←  Mon calendrier               │  toolbar claire, titre 20 sp
├──────────────────────────────────────┤
│        ‹      Novembre 2026     ›    │  navigation mois
├──────────────────────────────────────┤
│  L   M   M   J   V   S   D           │  en-têtes 14 sp, gris
│                                      │
│  27  28  29  30  31  1   2           │
│   3   4   5   6   7   8   9           │
│  10  11  12 [13] 14  15  16           │  jour sélectionné = cercle marine
│  17  18  19  20  21  22  23           │  pastilles de statut sous le numéro
│  24  25  26  27  28  29  30           │  (1 à 3 pastilles max + « +N »)
├──────────────────────────────────────┤
│  ● En attente  ● Confirmée           │  légende compacte
│  ● En cours    ● Terminée            │
├──────────────────────────────────────┤
│  13 nov. — 2 réservation(s)          │
│  ┌────────────────────────────────┐  │
│  │ Peugeot 208        ● CONFIRMÉE │  │
│  │ 13/11 → 16/11 · 3 j · 255,00 DT│  │
│  └────────────────────────────────┘  │
│  ┌────────────────────────────────┐  │
│  │ Renault Clio       ● EN ATTENTE │  │
│  │ 13/11 → 14/11 · 1 j · 85,00 DT │  │
│  └────────────────────────────────┘  │
│  [ Réserver 13 → 16 nov. ]           │  action principale (1 seule)
├──────────────────────────────────────┤
│ Accueil │ Voitures │ Calendrier │ Profil │  BottomNav 4 onglets
└──────────────────────────────────────┘
```

- Aucune donnée d'un autre client n'est demandée ni affichée : l'endpoint filtre par `request.user`.
- Les mois passés restent navigables (réservations terminées/annulées consultables).
- Clic sur une carte → **C2** fiche détail.
- Le bouton « Réserver … » pré-remplit A7 avec les dates sélectionnées.

## C2 — Fiche détail réservation (depuis le calendrier)

```
┌──────────────────────────────────────┐
│  ←  Détail réservation               │
├──────────────────────────────────────┤
│  Peugeot 208                         │  grande image
│  Confirmée                           │  pastille colorée
│  Du 13/11/2026 au 16/11/2026         │
│  3 jours × 85,00 DT                  │
│  Total 255,00 DT                     │  texte prix mis en avant
│  Lieu : Tunis, Tunis                 │  si renseigné
│  Note : …                            │  si renseignée
│  Référence : RG-AB12CD                │  (client invité uniquement)
│  [ Annuler la demande ]              │  si règles le permettent
└──────────────────────────────────────┘
```

## C3 — Client invité : retrouver ses réservations

```
┌──────────────────────────────────────┐
│  ←  Retrouver ma réservation         │
├──────────────────────────────────────┤
│  Ces identifiants sont affichés      │
│  lors de votre demande.              │
│  Référence (RG-XXXXXX)               │
│  Code secret                         │
│  [ Afficher mon calendrier ]         │
│  Erreur : identifiants incorrects.   │
└──────────────────────────────────────┘
```

- Le code secret n'est **jamais** stocké en clair côté serveur (hash SHA-256), jamais renvoyé par une API de lecture.
- Le client invité ne voit que la/les réservation(s) liée(s) au couple référence + code secret.
- Le secret est affiché **une seule fois** à la création et conservé localement dans l'app.

---

## D1 — « Calendrier des réservations » (administrateur)

```
┌──────────────────────────────────────┐
│  ←  Calendrier                       │
├──────────────────────────────────────┤
│  [ Mois ] [ Semaine ] [ Jour ]       │  segmentation, 1 sélection
│        ‹  13 nov. 2026  ›            │  navigation période
├──────────────────────────────────────┤
│  Véhicule [Tous ▾]  Statut [Tous ▾]  │  filtres compacts
├──────────────────────────────────────┤
│  L   M   M   J   V   S   D           │
│  ... grille mensuelle identique C1   │
│  (pastilles par statut, +N)          │
├──────────────────────────────────────┤
│  Légende : ●Attente ●Confirmée       │
│            ●En cours ●Terminée       │
├──────────────────────────────────────┤
│  Ven 13 nov. — 3 élément(s)          │
│  ┌────────────────────────────────┐  │
│  │ 08:00 → 11:00  Peugeot 208     │  │
│  │ Sami Benali · +216 21 111 111  │  │
│  │ Confirmée · 255,00 DT          │  │
│  └────────────────────────────────┘  │
│  ┌────────────────────────────────┐  │
│  │ 14:00 → 16:00  Renault Clio    │  │
│  │ Invité RentGo · +216 23 33..   │  │
│  │ En attente  [Accepter] [Refuser]│ │
│  └────────────────────────────────┘  │
│  Location en cours : 1 · Retour prévu│
│  16/11                               │
├──────────────────────────────────────┤
│ Tableau de bord │ Véhicules │ Calendrier │ Demandes │
└──────────────────────────────────────┘
```

- **Semaine** : 7 colonnes, même pastilles, détail des jours sous la grille.
- **Jour** : liste chronologique des créneaux avec heures, client, statut, actions.
- Heures absentes → « Heure non précisée » (jamais « 00:00 »).
- Accepter / Refuser uniquement pour `PENDING`, avec confirmation et re-contrôle disponibilité côté backend.
- Les filtres sont appliqués **aussi côté backend** (permissions + filtrage serveur).

---

## Matrice des états (calendrier)

| État | Couleur | Bloque le véhicule ? | Visible client | Visible admin |
|---|---|---|---|---|
| `PENDING` | ambre | Non (concurrence possible) | Oui (ses demandes) | Oui (toutes) |
| `CONFIRMED` | marine | Oui | Oui | Oui |
| `IN_PROGRESS` / location active | bleu | Oui (indisponible) | Oui | Oui |
| `COMPLETED` / `REJECTED` / `CANCELLED` | gris | Non | Oui (passées) | Oui |
| Aucune réservation sur le jour | fond neutre | — | — | — |

États d'interface : chargement (squelette léger), vide (« Aucune réservation ce mois-ci » + action « Explorer les voitures » / « Nouvelle demande »), erreur (« Impossible de charger le calendrier » + « Réessayer »), identifiants invités invalides.

## Ordre de développement

1. Backend : endpoints calendrier, permissions, filtres, disponibilité, accès invité sécurisé + tests.
2. Client C1/C2/C3 : grille mensuelle, navigation, détails, réservation depuis période → **compiler et tester**.
3. Admin D1 : vues mois/semaine/jour, filtres, actions, locations → **compiler et tester**.
4. Connexion des deux écrans au même contrat API, documentation et validation finale.
