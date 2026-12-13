# 🚗 RentGo

**Application mobile de location et de gestion de voitures pour une agence en Tunisie.**

RentGo permet aux clients de consulter les voitures, de calculer le prix d'une location et d'envoyer une demande de réservation depuis leur téléphone. L'agence dispose d'un espace dédié pour gérer les véhicules, les réservations, les locations, les clients et le suivi technique de sa flotte.

Le projet est conçu pour une seule agence. Il comprend une application Android et un backend REST, ainsi qu'un mode local hors ligne.

---

## 💡 L'idée

Louer une voiture devrait être aussi simple que de réserver un service depuis son téléphone, tandis que l'agence devrait pouvoir gérer son activité depuis un seul endroit.

- **Pour le client** : consulter le catalogue, connaître le tarif estimé, choisir les dates et suivre ses demandes.
- **Pour l'agence** : gérer les véhicules, traiter les demandes, suivre les locations et organiser la maintenance de la flotte.
- **Pour l'administrateur** : consulter les indicateurs de l'activité et gérer les comptes, les paramètres et les opérations de l'agence.

## ❗ Le problème

Beaucoup d'agences peuvent encore rencontrer des difficultés dans le suivi quotidien de leurs locations :

- les demandes arrivent par téléphone ou au comptoir et leur suivi peut être dispersé ;
- une voiture risque d'être promise à plusieurs clients pour des périodes qui se chevauchent ;
- le client ne connaît pas toujours le prix estimé ni les disponibilités avant de contacter l'agence ;
- les informations sur les voitures, les clients et les locations peuvent être conservées dans plusieurs fichiers ou supports ;
- le suivi du carburant, des visites techniques, des pannes, des pièces et des accidents demande une organisation supplémentaire.

## ✅ La solution

RentGo propose **une application Android avec des espaces adaptés aux différents utilisateurs**, accompagnée d'un backend REST et d'un mode hors ligne.

| Espace client / invité | Espace agence / administrateur |
|---|---|
| Parcourir le catalogue et filtrer les voitures | Consulter un tableau de bord avec les indicateurs clés |
| Consulter les fiches et les photos des véhicules | Ajouter, modifier, activer, désactiver et archiver les véhicules |
| Estimer le prix selon la durée de location | Ajouter et gérer les photos des véhicules |
| Envoyer une demande de réservation | Accepter ou refuser les demandes avec une note éventuelle |
| Consulter et annuler ses réservations selon les règles | Démarrer une location et enregistrer le retour du véhicule |
| Consulter ses réservations dans un calendrier | Consulter le calendrier des réservations par mois, semaine ou jour |
| Créer un compte ou réserver en tant qu'invité | Gérer les paramètres et les conditions de l'agence |
| Contacter l'agence par appel ou WhatsApp | Consulter et gérer les informations des clients |
| Choisir le thème système, clair ou sombre | Enregistrer et suivre les transactions internes |
| — | Gérer le carburant, les visites techniques, les pièces, les pannes et les accidents |

Le système contrôle les périodes de réservation côté backend afin d'éviter les conflits entre locations confirmées ou en cours. L'acceptation d'une demande est protégée contre les doubles réservations concurrentes.

### Architecture technique

- **Application mobile :** Android, Java, XML, Material Design, Retrofit et Gson.
- **Backend :** Python, Django 5 et Django REST Framework.
- **Base de données serveur :** SQLite pour l'environnement de développement.
- **Base de données locale :** SQLite sur le téléphone pour le mode hors ligne.
- **Communication :** API REST au format JSON et authentification par token côté serveur.

**Deux modes de données sont disponibles :**

1. **Offline SQLite téléphone :** les données sont enregistrées localement sur l'appareil. Aucun serveur ou réseau n'est nécessaire pour utiliser ce mode.
2. **Django REST + SQLite serveur :** l'application communique avec le backend Django par API REST.

> Les deux modes sont indépendants : il n'existe actuellement aucune synchronisation automatique entre la base locale du téléphone et la base Django. Les paiements en ligne ne sont pas implémentés.

## 👥 Qui utilise RentGo ?

```mermaid
flowchart LR
    C["👤 Client ou invité"] --> R(("RentGo"))
    A["🏢 Agence"] --> R
    AD["🛠️ Administrateur"] --> R
    R --> C1["Consulter les voitures<br/>Estimer et réserver<br/>Suivre ses demandes"]
    R --> A1["Gérer les véhicules<br/>Traiter les réservations<br/>Suivre les locations<br/>Gérer la maintenance"]
    R --> AD1["Gérer l'activité<br/>Consulter les indicateurs<br/>Gérer les paramètres"]
```

- **Client :** possède un compte et accède à ses propres réservations.
- **Invité :** peut envoyer une demande sans créer de compte. Une référence et un code secret lui permettent de retrouver sa réservation.
- **Agence (`AGENCE`) :** gère ses véhicules et les opérations qui concernent sa flotte.
- **Administrateur (`ADMIN`) :** dispose des fonctions d'administration de l'agence.

Les permissions sont contrôlées côté serveur en mode Django. L'application ne peut pas transformer elle-même un compte client en administrateur.

## 🔄 La vie d'une réservation

```mermaid
flowchart LR
    A["En attente"] --> B["Confirmée"] --> C["En cours"] --> D["Terminée"]
    A --> E["Refusée"]
    A --> F["Annulée"]
    A --> G["Expirée"]
```

| Étape | Ce qui se passe |
|---|---|
| **En attente (`PENDING`)** | Le client envoie sa demande. Elle doit être traitée par l'agence. |
| **Confirmée (`CONFIRMED`)** | L'agence accepte la demande après vérification de la disponibilité. |
| **En cours (`IN_PROGRESS`)** | La voiture est remise au client et la location démarre. |
| **Terminée (`COMPLETED`)** | Le retour du véhicule est enregistré. |
| **Refusée (`REJECTED`)** | L'agence refuse la demande, avec une note éventuelle. |
| **Annulée (`CANCELLED`)** | La demande est annulée selon les règles prévues. |
| **Expirée** | La demande en attente dépasse le délai de réponse configuré. |

### Règles importantes

- Une demande `PENDING` n'est pas une réservation confirmée et ne bloque pas le véhicule.
- Les conflits sont contrôlés entre les réservations `CONFIRMED` et les locations `IN_PROGRESS`.
- La période est interprétée sous la forme `[date de départ, date de retour)` : le jour du retour peut donc être le jour du départ d'une nouvelle location.
- La date de retour doit être postérieure à la date de départ.
- Le prix total est calculé côté serveur à partir du tarif journalier enregistré pour la réservation et du nombre de jours.
- Une demande confirmée peut être annulée au moins 24 heures avant le début de la location ; une demande en attente peut être annulée.
- La disponibilité n'est jamais déterminée uniquement par l'application Android : le backend effectue le contrôle final.

## 🇹🇳 Pensé pour la Tunisie

- Devise : dinar tunisien (`TND / DT`).
- Numéros de téléphone au format tunisien `+216`.
- Dates affichées au format `JJ/MM/AAAA`.
- Choix du gouvernorat, de la ville et de la région.
- Contact direct de l'agence par appel ou WhatsApp.
- Conditions de location configurables par l'agence.

Les conditions affichées sont celles saisies par l'agence. L'application n'invente pas de conditions contractuelles ou commerciales.

## 🧰 Gestion technique et maintenance

RentGo comprend également un espace de gestion technique réservé à l'administrateur et à l'agence. Il regroupe six domaines fonctionnels :

1. **Carburant :** enregistrement des pleins en litres ou en kWh, pleins complets ou partiels, kilométrage, station, coûts et statistiques de consommation.
2. **Visites techniques :** suivi des visites, dates d'expiration, résultats, pièces jointes et alertes configurables (30, 15 et 7 jours).
3. **Pièces de rechange :** gestion des pièces, entrées et sorties de stock, mouvements et traçabilité.
4. **Pannes et réparations :** déclaration, diagnostic, suivi de réparation, garage, pièces utilisées, coûts et indisponibilité du véhicule.
5. **Accidents :** déclaration, suivi du dossier d'assurance, dégâts, photos avant/après et documents.
6. **Tableau de bord et rapports :** consultation des informations et indicateurs liés à la maintenance.

Le client n'a pas accès à ce module. Les détails des statuts, des endpoints et des commandes sont disponibles dans [`docs/RENTGO_TECHNICAL_MAINTENANCE.md`](docs/RENTGO_TECHNICAL_MAINTENANCE.md).

## 🎯 Ce que RentGo apporte

- Une expérience de réservation plus claire pour le client.
- Un suivi centralisé des demandes et des locations pour l'agence.
- Une réduction des risques de conflits de dates grâce au contrôle de disponibilité.
- Un historique des opérations et des locations.
- Une gestion de flotte qui inclut aussi le suivi technique et la maintenance.
- Un mode hors ligne utilisable directement sur le téléphone.
- Une adaptation aux formats et aux usages du marché tunisien.

## 🚀 Installation et lancement

### 1. Backend Django

Prérequis : Python installé sur l'ordinateur.

Depuis un terminal PowerShell :

```powershell
cd backend
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
python manage.py migrate
python manage.py seed_demo
python manage.py runserver 0.0.0.0:8000
```

### 2. Application Android

1. Ouvrir le dossier `android/` avec Android Studio.
2. Laisser Android Studio synchroniser Gradle.
3. Vérifier l'adresse du backend dans `android/app/src/main/java/com/rentgo/app/utils/Constants.java` si nécessaire.
4. Lancer l'application sur un émulateur ou un téléphone Android.

Pour un émulateur Android standard, l'adresse locale du PC est généralement `http://10.0.2.2:8000/api/`. Pour un téléphone physique, utiliser l'adresse IP locale du PC et autoriser cette adresse dans `ALLOWED_HOSTS` du backend.

### 3. Mode hors ligne

Le mode **Offline SQLite téléphone** est activé par défaut. Il peut être utilisé sans démarrer le backend. Les données sont conservées localement dans la base `rentgo_local.sqlite` de l'application.

Les procédures détaillées sont décrites dans [`docs/INSTALLATION_WINDOWS.md`](docs/INSTALLATION_WINDOWS.md).

## 🧪 Tests et vérifications

Les vérifications consignées dans le projet comprennent :

- Tests backend Django : **52 tests réussis**, dont 10 liés à la maintenance technique.
- Tests unitaires JVM Android : **5 tests réussis**.
- Build Android `assembleDebug` : réussi.
- Lint Android : aucune erreur bloquante signalée ; des avertissements de qualité restent à traiter.
- Script de contrôle API `smoke_api.py` : réussi.

Ces résultats correspondent aux vérifications réalisées pendant le développement V3. Ils ne signifient pas que toutes les conditions d'une mise en production ont été validées.

## 🔭 Pour aller plus loin

Les évolutions envisagées comprennent notamment :

- poursuivre l'amélioration du design et de l'expérience utilisateur ;
- améliorer les écrans et les retours liés aux notifications ;
- préparer une configuration de production avec PostgreSQL et des paramètres de sécurité adaptés ;
- étudier une synchronisation contrôlée entre le mode hors ligne et le serveur ;
- intégrer ultérieurement un moyen de paiement en ligne.

Ces éléments sont des pistes d'évolution et ne sont pas présentés comme des fonctionnalités déjà livrées.

## 📚 Pour en savoir plus

La documentation complémentaire est disponible dans le dépôt :

| Document | Contenu |
|---|---|
| [`docs/INSTALLATION_WINDOWS.md`](docs/INSTALLATION_WINDOWS.md) | Installation et configuration sous Windows |
| [`docs/COMPTES_DEMO.md`](docs/COMPTES_DEMO.md) | Comptes et données de démonstration |
| [`docs/TESTS.md`](docs/TESTS.md) | Scénarios et procédures de test |
| [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) | Charte graphique et composants d'interface |
| [`docs/MAQUETTES.md`](docs/MAQUETTES.md) | Maquettes des écrans client et administrateur |
| [`docs/MAQUETTES_CALENDAR.md`](docs/MAQUETTES_CALENDAR.md) | Maquettes des calendriers |
| [`docs/RENTGO_TECHNICAL_MAINTENANCE.md`](docs/RENTGO_TECHNICAL_MAINTENANCE.md) | Documentation du module technique et maintenance |
| [`backend/API.md`](backend/API.md) | Endpoints et fonctionnement de l'API REST |

### Comptes de démonstration

Les comptes suivants sont destinés uniquement aux environnements de développement et de démonstration :

| Rôle | Identifiant | Mot de passe |
|---|---|---|
| Administrateur | `admin@gmail.com` | `Admin@1234` |
| Client | `client@gmail.com` | `Client@1234` |
| Agence | `agence@gmail.com` | `Agence@1234` |
| Deuxième client | `client2.demo` | `Client2@1234` |

Ces identifiants sont fictifs. Ne pas les utiliser en production. Le mode hors ligne et le backend Django ont leurs propres données : les comptes et réservations ne sont pas synchronisés entre les deux modes.

---

*Projet de développement mobile : application Android de location de voitures et de gestion de flotte pour une agence en Tunisie.*
