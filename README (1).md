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
    C["👤 Client ou invité"] --> A(("RentGo"))
    A --> G["🏢 Agence"]
    C -.- C1["Consulter le catalogue<br/>Simuler et réserver<br/>Suivre ses réservations"]
    G -.- G1["Gérer les voitures<br/>Accepter ou refuser<br/>Démarrer et clôturer une location"]
```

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
| **En attente** | Le client envoie sa demande |
| **Confirmée** | L'agence accepte |
| **En cours** | La voiture est remise au client |
| **Terminée** | Le retour est enregistré |
| **Refusée** | L'agence refuse, avec un motif |
| **Annulée** | Le client annule sa demande |
| **Expirée** | L'agence n'a pas répondu à temps |

## 🇹🇳 Pensé pour la Tunisie

- Prix en dinars (DT)
- Numéros de téléphone au format +216
- Dates au format JJ/MM/AAAA
- Choix du gouvernorat et de la ville

## 🎯 Ce que RentGo apporte

- Une réservation claire et rapide pour le client
- Un suivi simple pour l'agence
- Plus de conflits de dates
- Un historique de toutes les locations

## 🔭 Pour aller plus loin

- Nouveau design des écrans
- Mode sombre
- Suivi des encaissements

## 📚 Pour en savoir plus

Les comptes de démonstration, l'installation et les maquettes sont décrits dans le dossier `docs/`.

---

*Projet de développement mobile : application de location de voitures pour une agence en Tunisie.*
