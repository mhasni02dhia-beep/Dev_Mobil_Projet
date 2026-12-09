# RentGo Tunisie — Identité visuelle & système de design (V3)

> Document de référence pour le développement Android (Java/XML).
> Ce système est appliqué à l'ensemble des écrans client et admin. Il est pensé « mobile first », lisible et sobre.

---

## 1. Positionnement

RentGo est l'application d'**une seule agence tunisienne**. Elle doit donner l'impression d'un service local, clair et fiable — pas d'un catalogue générique.

Principes directeurs :

1. **Une seule action principale par écran.**
2. **Hiérarchie visuelle nette** : titre → information essentielle → action.
3. **Beaucoup d'espace blanc**, peu de cartes, jamais de grille de cartes identiques sans raison.
4. **Texte lisible** : 16 sp pour le corps, jamais en dessous de 14 sp.
5. **Couleurs peu nombreuses** : marine + blanc + bleu clair + un accent unique.
6. **Arme à double tranchant** : les couleurs vives sont réservées aux statuts et aux erreurs.

---

## 2. Palette de couleurs — RentGo V3 / Stitch

### Couleurs fondamentales

| Rôle | Nom | Hex | Usage |
|---|---|---|---|
| Marque marine | `brand_navy` / `navy` | `#0F294A` | Boutons principaux, éléments de marque |
| Marque bleu | `brand_blue` | `#2563EB` | Accent Stitch / info |
| Primary | `light_primary` | `#00142F` | Texte sur marine / marque foncée |
| Primary container | `light_primary_container` | `#0F294A` | Fond marine |
| On primary container | `light_on_primary_container` | `#D5E3FF` | Texte clair sur marine |
| Secondary | `blue_500` / `light_secondary` | `#0051D5` | Liens, icônes actives, actions secondaires |
| Secondary container | `blue_100` / `light_secondary_container` | `#DBE1FF` | Badges, sélection discrète |
| On secondary container | `light_on_secondary_container` | `#00174B` | Texte sur conteneur secondaire |
| Tertiary container | `light_tertiary_container` | `#FFDCC0` | Accent chaud |
| On tertiary container | `light_on_tertiary_container` | `#492904` | Texte accent chaud |
| Background / Surface | `background` / `surface` | `#FAF9FC` / `#FFFFFF` | Fonds et cartes |
| Surface containers | `light_surface_container_low` → `highest` | `#F5F3F6` → `#E3E2E5` | Niveaux de surface |

### Texte et traits

| Rôle | Hex |
|---|---|
| `text_primary` | `#1B1B1E` |
| `text_secondary` | `#44474E` |
| `text_hint` | `#74777F` |
| `divider` | `#C4C6CF` |

### Sémantique (statuts + messages)

| Rôle | Couleur | Container | On container |
|---|---|---|---|
| En attente / Avertissement | `warning` `#B45309` | `warning_container` `#FEF3C7` | `on_warning_container` `#78350F` |
| Confirmée / Info | `info` `#1D4ED8` | `info_container` `#DBEAFE` | `on_info_container` `#1E3A8A` |
| Terminée / Succès | `success` `#15803D` | `success_container` `#DCFCE7` | `on_success_container` `#14532D` |
| Refusée / Annulée / Erreur | `error` `#BA1A1A` | `error_container` `#FFDAD6` | `on_error_container` `#93000A` |

**Anciens noms conservés** : `navy`, `navy_900`, `navy_800`, `navy_dark`, `navy_700`, `accent`, `accent_light`, `accent_amber`, `accent_amber_light`, `blue_500`, `blue_100`, `blue_50`, `surface_alt`, `text_primary`, `text_secondary`, `text_hint`, `divider`, `white`, `background`, `surface`, `error`, `success`, `warning`. Ils sont des alias pour ne rien casser.

> Règle : aucune couleur sémantique dans la décoration. Un bandeau ambre signifie « en attente / avertissement », jamais « joli ».

---

## 3. Typographie

**RentGo V3** utilise les polices Stitch, incluses dans `android/app/src/main/res/font/` (licence Google Fonts / OFL, pas de CDN runtime) :

| Rôle | Police | Graisses |
|---|---|---|
| Titres / chiffres / prix | **Red Hat Text** (`@font/red_hat_text`) | 500, 600, 700 |
| Corps / libellés | **Instrument Sans** (`@font/instrument_sans`) | 400, 500, 600, 700 |
| Immatriculations / références | **Source Code Pro** (`@font/source_code_pro`) | 500 |

`Theme.RentGo` applique Instrument Sans globalement. `TextAppearance.RentGo.Display`, `Headline`, `Title`, `Section`, `Price` utilisent Red Hat Text. `TextAppearance.RentGo.Mono` est disponible pour `238 TUN 1042`, `#RG-2041`, etc.

Échelle conservée :

| Style | Taille | Interligne | Graisse | Usage |
|---|---|---|---|---|
| Display | 28 sp | 34 sp | 500–700 | Salutation accueil, splash |
| Headline | 22 sp | 28 sp | 500–600 | Titres d'écran |
| Title | 18 sp | 24 sp | 500–600 | Titres de section, nom véhicule |
| Body | 16 sp | 22 sp | 400 | Texte courant, champs, boutons |
| Label | 14 sp | 20 sp | 500–600 | Libellés de champs, chips |
| Caption | 14 sp | 20 sp | 400 | Métadonnées, aides (minimum absolu ; badges 12sp exception) |

Chiffres : alignement stable pour prix, compteurs et durées.

---

## 4. Rythme, formes, ombres

- **Grille de base** : 4 dp. Valeurs autorisées : 8, 12, 16, 20, 24, 32, 40 dp.
- **Marges écran** : 20 dp gauche/droite (24 dp sur tablette).
- **Espacement entre sections** : 24 dp. Entre éléments d'une même section : 12 dp.
- **Rayons** : bouton 12 dp · champ 12 dp · carte 16 dp · image 12/16 dp · chip 999 dp · bottom sheet 24 dp (haut).
- **Ombres** : cartes légères 2 dp + bordure `outline-variant`, barre inférieure 8 dp, FAB 6 dp. Pas d'ombre lourde ni d'ombre sur les champs.
- **Bordures** : 1 dp `divider` pour les champs et cartes calmes ; aucune bordure sur les boutons pleins.

---

## 5. Composants réutilisables

| Composant | Variantes | Règle |
|---|---|---|
| `PrimaryButton` | plein / désactivé / chargement | 52 dp de haut, texte 16 sp 600, rayon 14. Un seul par écran. |
| `SecondaryButton` | contour navy/bleu | Même hauteur, fond transparent, bord 1,5 dp. |
| `TextButton` | lien | Utilisé pour « Voir tout », « Modifier ». |
| `RentGoTextField` | texte / numérique / mot de passe | Libellé au-dessus, aide en dessous, message d'erreur rouge sous la ligne. Hauteur 56 dp. |
| `PhoneField` | préfixe `+216` fixe | Saisie `21 111 111`, normalisée `+21621111111` avant envoi. |
| `DateField` |aller / retour | Affiche `JJ/MM/AAAA`, ouvre le DatePicker, pas de clavier. |
| `VehicleCard` | image 16:10, nom, catégorie, prix, 3 infos | Pas de bouton dedans : toute la carte est cliquable. |
| `PriceSummary` | `85,00 DT/jour` · `3 jours` · `255,00 DT` | Total en 18 sp 600 navy, le reste en 14 sp. |
| `StatusChip` | 6 statuts | Icône 16 dp + texte 14 sp 600, fond sémantique, rayon 999. |
| `InfoRow` | icône + libellé + valeur | Valeur alignée à `end` (RTL-ready). |
| `SectionHeader` | titre + action optionnelle | 18 sp 600, marge haute 24 dp. |
| `EmptyState` | icône + phrase + bouton | Toujours avec une action (« Voir les voitures »). |
| `LoadingState` | squelette gris clair | 3 lignes de carte, pas de spinner plein écran après le 1er chargement. |
| `ErrorBanner` | texte + « Réessayer » | Remplace la liste, ne la masque pas. |
| `BottomNav` | 4 onglets | Accueil · Voitures · Réservations · Profil. Fond clair, icône + libellé, actif bleu, hauteur 72 dp + safe area. |
| `AppBar` | avec/sans retour | Fond blanc, titre 18 sp, pas d'ombre au repos. |
| `AgencyContactBar` | Appel + WhatsApp | Deux boutons secondaires, jamais un seul « Contact ». |
| `StepIndicator` | 3 étapes | Points + libellé court, pour le formulaire de réservation. |

---

## 6. Accessibilité & lisibilité

- Zones tactiles **min 48 × 48 dp** (boutons 52 dp).
- Contraste texte/fond ≥ 4.5:1 (vérifié pour chaque paire ci-dessus).
- Chaque champ a un `labelFor` et un `contentDescription` pertinent.
- `importantForAccessibility="no"` sur les décorations (images de fond).
- Messages d'erreur **textuels**, jamais seulement une bordure rouge.
- `android:textSize` en `sp` uniquement ; jamais de `dp` pour le texte.
- Aucune information importante n'est portée uniquement par une image.

## 7. Internationalisation / RTL (préparation, pas d'implémentation maintenant)

- Toutes les chaînes dans `strings.xml` — aucune chaîne littérale dans les layouts/code.
- Utiliser `android:layout_marginStart/end`, `paddingStart/end`, `drawableStart/end` — **jamais** left/right.
- Icônes directionnelles avec `android:autoMirrored="true"`.
- `supportsRtl="true"` déjà actif dans le manifeste.
- Structure prête : `values/` (français) + dossier `values-ar/` à créer plus tard, sans toucher aux layouts.
- Les nombres et dates restent formatés avec `Locale("fr", "TN")`.

---

## 8. Adaptation tunisienne (données & format)

### Devise
- Symbole affiché : **DT** (TND en technique).
- Format : `85,00 DT` ; avec millimes : `85,500 DT`.
- Récapitulatif : `3 jours × 85,00 DT` → `255,00 DT`.
- `BigDecimal` côté backend, jamais de `double` pour le prix.

### Téléphone
- Saisie : `21 111 111` (9 chiffres) ou `+216 21 111 111`.
- Validation : `^(?:\+216)?[2-9]\d{7}$`.
- Normalisation stockée : `+21621111111`.
- Appel : `tel:+21621111111` · WhatsApp : `https://wa.me/21621111111`.

### Dates
- Affichage unique : `JJ/MM/AAAA` (ex. `10/12/2026`).
- API : `yyyy-MM-dd`.
- Heures de départ/retour : champs `HH:mm` (plage indicative affichée uniquement si l'agence l'a renseignée dans ses conditions).

### Localisation
- 24 gouvernorats, régions : Grand Tunis, Nord-Est, Nord-Ouest, Centre, Centre-Est, Sud-Est, Sud-Ouest.
- Liste statique dans `res/values/arrays.xml` (`governorate_entries`, `city_entries`) — aucune valeur inventée, uniquement des noms administratifs tunisiens.
- L'agence renseigne son gouvernorat/ville dans ses paramètres ; le client peut indiquer un lieu de prise en charge (optionnel).

### Conditions de location
- **Aucune condition légale ou commerciale n'est codée en dur.**
- Modèle backend `AgencySettings` (singleton) : nom de l'agence, téléphone, WhatsApp, e-mail, adresse, gouvernorat, ville, région, conditions libres (`conditions_text`).
- Endpoint public : `GET /api/agency/settings/` → utilisé par accueil, profil, réservation.
- Endpoint admin : `PATCH /api/admin/agency/settings/`.
- Valeur initiale : chaîne vide ; l'UI affiche « Aucune condition renseignée par l'agence. » — jamais de texte juridique inventé.

---

## 9. Règles métier inchangées

- `PENDING` = demande, pas une réservation confirmée.
- Aucun chevauchement `CONFIRMED` / `IN_PROGRESS`.
- `end > start`, prix figé côté backend, contrôle de disponibilité côté backend.
- Rôle admin vérifié côté serveur ; client = uniquement ses propres réservations.
