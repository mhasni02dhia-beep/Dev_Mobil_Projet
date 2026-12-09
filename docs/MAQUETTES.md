# RentGo Tunisie — Maquettes des écrans (V2)

> Maquettes fonctionnelles en fil de fer. Elles décrivent **la disposition, la hiérarchie et les états**,
> pas les pixel values (voir `DESIGN_SYSTEM.md`). Format téléphone 360 dp.
> Légende : `[ ... ]` = champ · `〔 ... 〕` = bouton · `→` = navigation.

---

# A. Parcours client

## A1. Splash

```
┌──────────────────────────┐
│                          │
│          ◇               │  marque discrète, bleu marine
│        RentGo            │  28 sp / 700
│   Location auto en Tunisie│  14 sp / gris
│                          │
│      ▰▰▰▰▱▱▱▱▱▱          │  chargement doux
│                          │
└──────────────────────────┘
```
- 900 ms maximum. Redirection : invité → Connexion, client → Accueil, admin → Dashboard admin.

## A2. Connexion

```
┌──────────────────────────┐
│  ←                       │
│  Bon retour              │  22 sp / 600
│  Connectez-vous pour     │
│  suivre vos réservations.│
│                          │
│  Identifiant             │
│  [....................]  │
│  Mot de passe            │
│  [....................]  │
│  ⓘ Identifiant ou mot de passe incorrect → texte rouge
│                          │
│  〔   Se connecter    〕  │  bouton primaire plein
│                          │
│  Pas encore de compte ?  │
│  〔 Créer un compte 〕    │  bouton texte
│                          │
│  Espace agence →          │  lien discret en bas
└──────────────────────────┘
```
- Un seul message d'erreur à la fois, sous le champ concerné si possible.
- « Espace agence » ouvre le formulaire admin dédié (jamais une élévation de rôle).

## A3. Inscription

```
┌──────────────────────────┐
│  ←   Créer un compte     │
│                          │
│  Quelques informations   │
│  pour réserver en quelques secondes.
│                          │
│  Nom complet             │
│  [....................]  │
│  Téléphone               │
│  [+216] [21 111 111 ]    │
│  E-mail                  │
│  [....................]  │
│  Mot de passe            │
│  [....................]  │  8 caractères min.
│                          │
│  〔   Créer mon compte 〕 │
└──────────────────────────┘
```
- 4 champs seulement. Le rôle est forcé à `CLIENT` côté serveur.

## A4. Accueil

```
┌──────────────────────────┐
│  Bonjour, Sami           │  28 sp / 700
│  Une voiture pour vos    │
│  trajets en Tunisie ?    │
│                          │
│ ┌──────────────────────┐ │
│ │ RentGo · Tunis       │ │  fond blue_50, rayon 18
│ │ Agence partenaire    │ │
│ │ 〔📞 Appeler〕〔💬 WhatsApp〕│
│ └──────────────────────┘ │
│                          │
│  Quand ?                 │  18 sp / 600
│ ┌───────────┬──────────┐ │
│ │ Départ    │ Retour   │ │
│ │ 10/12/2026│13/12/2026│ │
│ └───────────┴──────────┘ │
│  Catégorie               │
│  [ Toutes ▾            ] │
│                          │
│  〔 Voir les voitures 〕  │  primaire — transmet dates + catégorie
│                          │
│  Disponibles maintenant  │  18 sp / 600
│                          │  Voir tout →
│ ┌──────────────────────┐ │
│ │  [ photo 16:10 ]     │ │
│ │  Peugeot 208         │ │
│ │  Économique · 5 pl.  │ │
│ │  85,00 DT / jour     │ │
│ └──────────────────────┘ │
│  (carte suivante partiellement visible → indice de scroll)
├──────────────────────────┤
│  ⌂      ▤      ▣      ◯  │  64 dp, navy
│ Accueil Voitures Réserv. Profil │
└──────────────────────────┘
```
- **Invité** : même écran ; le message devient « Découvrez nos voitures » et le bouton profil ouvre la connexion.
- État vide : « Aucune voiture disponible pour ces dates. » + bouton « Modifier les dates ».
- Erreur réseau : bandeau « Serveur indisponible » + « Réessayer ».

## A5. Catalogue — Voitures

```
┌──────────────────────────┐
│  Voitures                │  AppBar
│  [🔍 Marque ou modèle ]  │  56 dp
│  〔Toutes〕〔Éco〕〔SUV〕〔+〕│  chips horizontalement scrollables
│                          │
│  6 voitures              │  14 sp / gris
│                          │
│ ┌──────────────────────┐ │
│ │ [ photo 16:10 ]      │ │
│ │ Peugeot 208          │ │
│ │ Économique · 5 places│ │
│ │ Manuelle · Essence   │ │
│ │ ────────────────────  │ │
│ │ 85,00 DT / jour      │ │
│ │ 〔 Voir les détails →〕│ │  bouton texte, pas une carte-bouton
│ └──────────────────────┘ │
│  ...                     │
├──────────────────────────┤
│  ⌂      ▤      ▣      ◯  │  onglet Voitures actif (blue_500)
└──────────────────────────┘
```
- **Filtres** (bouton « + ») → bottom sheet :
```
┌──────────────────────────┐
│  Filtrer      〔Fermer〕 │  poignée en haut
│  Catégorie                 │
│  〔Toutes〕〔Économique〕  │
│  〔Compacte〕〔SUV〕       │
│  〔Luxe〕〔Utilitaire〕    │
│  Prix par jour             │
│  [ min DT ] — [ max DT ]   │
│  Dates (si non définies)   │
│  [ Départ ] [ Retour ]     │
│  〔  Appliquer les filtres 〕│
└──────────────────────────┘
```
- État vide : illustrations + « Aucune voiture ne correspond. » + « Effacer les filtres ».

## A6. Détail du véhicule

```
┌──────────────────────────┐
│  ←                    ♡  │  (pas de cœur si pas de favoris en V2 → retirer)
│  [      photo 1/4      ] │  ViewPager2, hauteur ~240 dp
│  ‹            1 / 4    › │
│                          │
│  Peugeot 208             │  22 sp / 600
│  Économique · 5 places   │
│  85,00 DT / jour         │  18 sp / 600 navy
│                          │
│  Caractéristiques        │  18 sp / 600
│  🚗 5 places   ⚙ Manuelle│
│  ⛽ Essence    📍 Tunis   │
│                          │
│  Description             │
│  Texte simple fourni par l'agence, une phrase courte.
│                          │
│  Conditions de location  │
│  Texte saisi par l'agence dans ses paramètres.
│  Si vide : « Aucune condition renseignée par l'agence. »
│                          │
│  Estimation              │
│  3 jours × 85,00 DT      │
│  Total : 255,00 DT       │
├──────────────────────────┤
│  〔 Réserver cette voiture 〕│  primaire, fixe en bas
└──────────────────────────┘
```
- Si l'utilisateur vient de l'accueil avec des dates, l'estimation est calculée ; sinon : « Sélectionnez vos dates à l'étape suivante ».
- Galerie : pics gauche/droite + pastilles ; pas de miniatures répétées (écran sobre).

## A7. Réservation — formulaire progressif

```
Étape 1 / 3                    ● ● ○
┌──────────────────────────┐
│  ←   Réserver             │
│  Peugeot 208 · 85,00 DT/j │
│                          │
│  Vos dates                │
│  Départ                   │
│  [ 10/12/2026 ] [08:00 ▾] │
│  Retour                   │
│  [ 13/12/2026 ] [18:00 ▾] │
│  ⓘ Le retour doit être après le départ.
│                          │
│  Lieu de prise en charge (facultatif)
│  [ Gouvernorat ▾ ]        │
│  [ Ville ▾ ]              │
│                          │
│  〔 Continuer 〕           │
└──────────────────────────┘
```
```
Étape 2 / 3                    ○ ● ○
┌──────────────────────────┐
│  ←   Vos coordonnées     │
│                          │
│  Ces informations permettent à l'agence de vous répondre.
│                          │
│  Nom et prénom            │
│  [....................]  │
│  Téléphone                │
│  [+216] [.............]   │
│  E-mail                   │
│  [....................]  │
│  Note (facultative)       │
│  [....................]  │
│                          │
│  〔 Continuer 〕           │
└──────────────────────────┘
```
```
Étape 3 / 3                    ○ ○ ●
┌──────────────────────────┐
│  ←   Récapitulatif       │
│                          │
│  Peugeot 208             │
│  10/12/2026 → 13/12/2026 │
│  3 jours × 85,00 DT      │
│  ─────────────────────── │
│  Total estimé            │
│  255,00 DT               │
│                          │
│  ⓘ Votre demande reste en attente jusqu'à validation par l'agence.
│                          │
│  〔 Envoyer ma demande 〕  │
└──────────────────────────┘
```
- Client connecté : coordonnées préremplies, étape 2 réduite à une vérification.
- Invité : les 3 étapes restent, avec un lien « Déjà client ? Connectez-vous ».
- Validation inline : téléphone +216, e-mail, dates, au moment de « Continuer ».
- Après envoi : dialog « Demande envoyée » + bouton « Suivre ma demande ».

## A8. Mes réservations

```
┌──────────────────────────┐
│  Mes réservations        │
│  〔Toutes〕〔En cours〕〔Passées〕│
│                          │
│ ┌──────────────────────┐ │
│ │ Peugeot 208          │ │
│ │ 10/12 → 13/12/2026   │ │
│ │ 〔En attente〕        │ │  chip ambre
│ │ 255,00 DT            │ │
│ │ 〔 Voir le détail →〕 │ │
│ └──────────────────────┘ │
│  ...                     │
├──────────────────────────┤
│ navigation basse         │
└──────────────────────────┘
```
- État vide : « Vous n'avez pas encore de réservation. » + « Découvrir les voitures ».
- Pull-to-refresh conservé, avec squelettes au premier chargement.

## A9. Détail d'une réservation

```
┌──────────────────────────┐
│  ←  Réservation #12      │
│                          │
│ ┌──────────────────────┐ │
│ │ 〔En attente〕        │ │
│ │ Votre demande est     │ │
│ │ transmise à l'agence. │ │
│ │ Elle ne confirme pas  │ │
│ │ encore la location.   │ │
│ └──────────────────────┘ │
│                          │
│  ○ Demande envoyée       │  timeline verticale, 6 statuts
│  ○ Réponse de l'agence   │
│  ○ Location en cours     │
│  ○ Terminée              │
│                          │
│  Détails                 │
│  Véhicule      Peugeot 208│
│  Période       10/12 → 13/12│
│  Tarif/jour    85,00 DT  │
│  Total         255,00 DT │
│  Note agence   (si fournie)│
│                          │
│  〔 Annuler ma demande 〕  │  visible seulement si can_cancel
│  〔 Contacter l'agence 〕  │  Appel + WhatsApp
└──────────────────────────┘
```
- Messages par statut : simples, sans jargon technique.
- Confirmation d'annulation explicite avant appel API.

## A10. Profil

```
┌──────────────────────────┐
│  Mon profil              │
│                          │
│  ┌────┐  Sami Benali     │  initiales sur fond navy
│  │ SB │  Client RentGo   │
│  └────┘                  │
│                          │
│  Téléphone    +216 21 111 111 │
│  E-mail       sami@exemple.tn │
│                          │
│  Langue       Français   │  « Arabe — bientôt » (non cliquable)
│  Contact agence           │
│  〔📞 Appeler〕〔💬 WhatsApp〕│
│                          │
│  〔 Se déconnecter 〕      │  bouton secondaire, en bas
├──────────────────────────┤
│ navigation basse         │
└──────────────────────────┘
```
- Invité : « Connectez-vous » à la place des infos personnelles.

---

# B. Administration

## B1. Connexion agence

```
┌──────────────────────────┐
│  Espace agence           │
│  Accès réservé à l'équipe RentGo.
│                          │
│  Identifiant             │
│  [....................]  │
│  Mot de passe            │
│  [....................]  │
│  ⓘ Accès refusé côté serveur si le compte n'est pas ADMIN.
│                          │
│  〔 Accéder au tableau de bord 〕
│  ← Retour à l'espace client
└──────────────────────────┘
```

## B2. Tableau de bord

```
┌──────────────────────────┐
│  Tableau de bord         │  AppBar navy
│  Aujourd'hui · 12/11/2026│
│                          │
│ ┌───────────┬───────────┐│
│ │ Demandes  │ Confirmées││  2 grandes cartes (priorité)
│ │     3     │     1     ││  chiffres 28 sp navy
│ └───────────┴───────────┘│
│ ┌───────────┬───────────┐│
│ │ Voitures  │ Locations ││  2 cartes secondaires (blue_50)
│ │     6     │     1     ││
│ └───────────┴───────────┘│
│                          │
│  Actions rapides         │
│  〔Voir les demandes〕    │
│  〔Ajouter une voiture〕  │
│                          │
│  Dernières demandes       │  Voir tout →
│  Client · Véhicule · date │
│  〔En attente〕           │
│  ...                     │
├──────────────────────────┤
│  ⌂ Tableau  ▤ Voitures   │  barre basse admin (3 onglets)
│  ▣ Demandes              │
└──────────────────────────┘
```

## B3. Gestion des voitures

```
┌──────────────────────────┐
│  Voitures                │
│  [🔍 Rechercher une voiture]
│                          │
│ ┌──────────────────────┐ │
│ │ [mini] Peugeot 208   │ │
│ │ 85,00 DT/jour        │ │
│ │ 〔Actif〕  ⋮          │ │  menu: Modifier · Photos ·
│ └──────────────────────┘ │  Activer/Désactiver · Archiver
│  ...                     │
│                          │
│                       ⊕  │  FAB: ajouter une voiture
├──────────────────────────┤
│ navigation admin         │
└──────────────────────────┘
```
- Archivage : dialog « Archiver cette voiture ? Elle ne sera plus visible par les clients. »
- Aucune suppression définitive.

## B4. Formulaire véhicule

```
┌──────────────────────────┐
│  ←  Nouvelle voiture     │
│                          │
│  Informations            │
│  Marque      [........]  │
│  Modèle      [........]  │
│  Catégorie   [ Toutes ▾] │
│                          │
│  Tarif & caractéristiques│
│  Prix / jour [.....] DT  │
│  Places      [........]  │
│  Transmission[ Manuelle▾]│
│  Carburant   [ Essence ▾]│
│  Description [........]  │
│                          │
│  〔 x 〕 Visible pour les clients
│                          │
│  〔 Enregistrer 〕        │
└──────────────────────────┘
```
- Validation inline, footer discret « Le prix est figé lors de la réservation. »

## B5. Photos du véhicule

```
┌──────────────────────────┐
│  ←  Photos · Peugeot 208 │
│  Ajoutez jusqu'à 8 photos.│  limite affichée seulement si définie côté serveur
│                          │
│ ┌────────┐ ┌────────┐    │
│ │ photo  │ │ photo  │    │
│ │   [x]  │ │   [x]  │    │  suppression avec confirmation
│ └────────┘ └────────┘    │
│                          │
│  Belle photo recommandée : vue 3/4, lumière naturelle.
│                          │
│                       ⊕  │  FAB: ajouter (multi-sélection)
└──────────────────────────┘
```

## B6. Demandes de réservation

```
┌──────────────────────────┐
│  Demandes                │
│  〔En attente〕〔Confirmées〕〔Toutes〕│
│                          │
│ ┌──────────────────────┐ │
│ │ Sami Benali          │ │
│ │ Peugeot 208          │ │
│ │ 10/12 → 13/12/2026   │ │
│ │ 3 jours · 255,00 DT  │ │
│ │ 〔En attente〕        │ │
│ │ 〔Accepter〕〔Refuser〕│ │  actions lisibles, pas d'icônes seules
│ │ 〔 Voir le client →〕 │ │
│ └──────────────────────┘ │
│  ...                     │
├──────────────────────────┤
│ navigation admin         │
└──────────────────────────┘
```
- **Accepter** : « Accepter cette demande ? Le véhicule sera bloqué sur ces dates. »
- Si conflit : erreur claire « Ce véhicule vient d'être réservé sur cette période. »
- **Refuser** : dialog avec champ note optionnel + « Confirmer le refus ».

## B7. Fiche client / demande

```
┌──────────────────────────┐
│  ←  Détail de la demande │
│                          │
│  Sami Benali  〔En attente〕
│                          │
│  Coordonnées             │
│  Téléphone  +216 21 111 111 │
│  E-mail     sami@exemple.tn│
│  〔📞 Appeler〕〔💬 WhatsApp〕│
│                          │
│  Réservation             │
│  Véhicule   Peugeot 208  │
│  Période    10/12 → 13/12│
│  Total      255,00 DT    │
│  Note client (facultative)│
│                          │
│  Décision                │
│  〔 Accepter 〕 〔 Refuser 〕│
└──────────────────────────┘
```
- Invité : même écran avec mention « Réservation sans compte » et coordonnées saisies.

## B8. Locations en cours

```
┌──────────────────────────┐
│  Locations               │
│  〔En cours〕〔Terminées〕 │
│                          │
│ ┌──────────────────────┐ │
│ │ Peugeot 208          │ │
│ │ Client : Sami Benali │ │
│ │ Retour prévu 13/12   │ │
│ │ 〔En cours〕          │ │
│ │ 〔 Enregistrer le retour 〕│
│ └──────────────────────┘ │
│                          │
│  État vide : « Aucune location en cours. »
├──────────────────────────┤
│ navigation admin         │
└──────────────────────────┘
```
- Retour : confirmation « Confirmer le retour du véhicule ? » puis statut `COMPLETED`.

## B9. Paramètres de l'agence (nouveau)

```
┌──────────────────────────┐
│  ←  Paramètres agence   │
│                          │
│  Informations            │
│  Nom de l'agence [......]│
│  Adresse      [.........] │
│                          │
│  Contact                 │
│  Téléphone    [+216][...] │
│  WhatsApp     [+216][...] │
│  E-mail       [.........] │
│                          │
│  Localisation            │
│  Gouvernorat  [ Tunis ▾ ]│
│  Ville        [ Tunis ▾ ]│
│  Région       [Grand Tunis▾]│
│                          │
│  Conditions de location  │
│  [ Zone de texte libre   ]│
│  [ saisisseurs par l'    ]│
│  [ agence uniquement     ]│
│  ⓘ Ce texte est affiché tel quel aux clients. L'application
│    n'ajoute aucune condition légale ou commerciale.
│                          │
│  〔 Enregistrer 〕        │
└──────────────────────────┘
```
- Valeur initiale vide → côté client : « Aucune condition renseignée par l'agence. »
- Un seul enregistrement (singleton) ; pas de création multiple.

---

## C. Matrice des états (à appliquer à chaque écran)

| Écran | Chargement | Vide | Erreur |
|---|---|---|---|
| Accueil | Squelette 3 cartes | « Aucune voiture disponible » + modifier dates | Bandeau + Réessayer |
| Catalogue | Squelette liste | « Aucun résultat » + effacer filtres | Bandeau + Réessayer |
| Détail | Squelette image + texte | — | Retour + message |
| Réservation | Bouton en chargement | — | Erreur sous le champ / récap |
| Mes réservations | Squelette 3 lignes | « Pas encore de réservation » + Voir voitures | Bandeau + Réessayer |
| Dashboard | Squelette compteurs | — | Bandeau + Réessayer |
| Voitures admin | Squelette liste | « Aucune voiture » + Ajouter | Bandeau + Réessayer |
| Demandes | Squelette liste | « Aucune demande » | Bandeau + Réessayer |
| Locations | Squelette liste | « Aucune location en cours » | Bandeau + Réessayer |

---

## D. Ordre de développement convenu

1. Socle : couleurs, typographie, composants, BottomNav, AppBar, empty/loading/error.
2. Accueil → Catalogue → Détail → Réservation → Suivi → Profil (test écran par écran).
3. Admin : connexion → Dashboard → Voitures → Photos → Demandes → Locations → Paramètres.
4. Backend d'accompagnement : `AgencySettings`, `pickup_location`, formats TND/téléphone, endpoints.
5. Vérification : `assembleDebug` + tests backend + scénarios manuels documentés.

> Le code V2 n'est pas encore écrit : cette étape valide d'abord la direction visuelle et fonctionnelle.
