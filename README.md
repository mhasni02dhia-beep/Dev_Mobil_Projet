# 🚗 RentGo

**Application mobile de location de voitures pour une agence en Tunisie.**

RentGo permet à un client de choisir une voiture et de la réserver depuis son téléphone, et à l'agence de gérer sa flotte et ses demandes au même endroit.

---

## 💡 L'idée

Louer une voiture devrait être aussi simple que de commander depuis son téléphone.

- **Pour le client** : voir les voitures, connaître le prix à l'avance, réserver en quelques étapes.
- **Pour l'agence** : recevoir les demandes, les accepter ou les refuser, et suivre chaque location.

## ❗ Le problème

Aujourd'hui, beaucoup d'agences travaillent encore à la main :

- les réservations arrivent par téléphone ou au comptoir, sans trace claire ;
- une même voiture peut être promise à deux clients pour les mêmes dates ;
- le client ne voit ni les disponibilités ni le prix avant de se déplacer ;
- l'agence suit sa flotte et ses clients sur papier ou dans des messages dispersés.

## ✅ La solution

RentGo propose **une seule application avec deux espaces** :

| Espace client | Espace agence |
|---|---|
| Parcourir le catalogue | Tableau de bord avec les chiffres clés |
| Voir la fiche et les photos d'une voiture | Gérer les voitures et leurs photos |
| Calculer le prix selon le nombre de jours | Accepter ou refuser les demandes |
| Réserver, suivre et annuler une demande | Démarrer une location et enregistrer le retour |
| Voir ses réservations dans un calendrier | Gérer les clients et les informations de l'agence |
| Contacter l'agence par appel ou WhatsApp | Consulter le calendrier du mois, de la semaine ou du jour |

Le système vérifie automatiquement qu'une voiture n'est pas déjà réservée aux mêmes dates, pour éviter les conflits.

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

## 🔭 Pour aller plus loin

Les évolutions envisagées comprennent notamment :

- poursuivre l'amélioration du design et de l'expérience utilisateur ;
- améliorer les écrans et les retours liés aux notifications ;
- préparer une configuration de production avec PostgreSQL et des paramètres de sécurité adaptés ;
- étudier une synchronisation contrôlée entre le mode hors ligne et le serveur ;
- intégrer ultérieurement un moyen de paiement en ligne.

Ces éléments sont des pistes d'évolution et ne sont pas présentés comme des fonctionnalités déjà livrées.

## 📚 Pour en savoir plus

Les comptes de démonstration, l'installation et les maquettes sont décrits dans le dossier `docs/`.

---

*Projet de développement mobile : application de location de voitures pour une agence en Tunisie.*
