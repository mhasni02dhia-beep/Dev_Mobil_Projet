# Comptes de démonstration (local uniquement)

Ces identifiants sont **fictifs** et réservés à l'environnement de développement.  
Ils sont créés par `python manage.py seed_demo`. Ne les utilisez jamais en production.

| Rôle | Identifiant | Mot de passe | Usage |
|---|---|---|---|
| Administrateur | `admin@gmail.com` | `Admin@1234` | Espace agence (connexion « Espace administrateur ») |
| Client | `client@gmail.com` | `Client@1234` | Réservations personnelles, profil |
| Agence (`AGENCE`) | `agence@gmail.com` | `Agence@1234` | Contact agence + gestion de **ses** voitures + calendrier / réservations de **ses** voitures |
| Client (second) | `client2.demo` | `Client2@1234` | Vérifier qu'un client ne voit pas les réservations de l'autre |

Connexion acceptée avec **nom d'utilisateur ou e-mail**. Les anciens comptes `admin.rentgo`, `client`, `client.demo` sont renommés automatiquement par `seed_demo`, sans suppression, lorsque les nouveaux noms sont libres.
| Invité | référence `RG-XXXXXX` + code secret | — | Formulaire sans compte puis « Mon calendrier » (identifiants affichés une seule fois à la création) |

Le compte administrateur est créé côté serveur avec `role=ADMIN`.  
L'application Android **ne peut pas** promouvoir un compte en admin : `role` est ignore à l'inscription et vérifié par le backend.

## Données fictives générées

- 6 véhicules avec 2 photos générées chacune (images de démonstration, pas de vraies photos d'agence).
- 1 réservation `PENDING` client, 1 `PENDING` invité, 1 `PENDING` expirée,
  1 `CONFIRMED`, 1 `IN_PROGRESS` (avec location active), 1 `COMPLETED`, 1 `REJECTED`, 1 `CANCELLED`.
- 1 notification agence et 1 notification client.
- Paramètres agence `RentGo Tunisie` : téléphone/WhatsApp `+216 20 000 000`, Tunis (Grand Tunis), conditions laissées vides (à saisir par l'agence).

Les dates sont relatives au jour de l'exécution de `seed_demo`, donc la démo reste cohérente plusieurs jours.

## Accès invité au calendrier

`seed_demo` attribue une référence et un code secret aux réservations invitées et les **affiche dans la console** à chaque exécution (y compris lorsqu'il complète une base créée avant le calendrier). Exemple sur la base locale actuelle :

```text
Invité RentGo : RG-IMX5D3 / CXyVz1r8N_Iir37sYnYGacoNPYX0Plqy
```

Ces valeurs sont régénérées à chaque `seed_demo` : relevez toujours la sortie de la commande. Le code secret n'est stocké que sous forme de hash SHA-256 côté serveur et n'est jamais renvoyé par une API de lecture ; l'application le conserve localement après la création ou la saisie dans « Mon calendrier ».
