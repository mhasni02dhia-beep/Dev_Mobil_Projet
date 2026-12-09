# Installation sur Windows — RentGo V2

## 1. Prérequis

- **Python 3.11+** (testé avec Python 3.13) : https://www.python.org/downloads/windows/
  - Cochez « Add Python to PATH ».
- **Android Studio** avec :
  - Android SDK Platform **35**
  - Android SDK Build-Tools **35.x**
  - un émulateur ou un téléphone avec débogage USB
- **JDK 17** ou **21** (Android Studio fournit son JDK, mais un JDK séparé fonctionne aussi).

Vérifier :

```powershell
python --version
java -version
```

## 2. Backend Django

Depuis la racine du dépôt :

```powershell
cd backend
python -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install --upgrade pip
python -m pip install -r requirements.txt
```

Si PowerShell bloque l'activation du venv :

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
.\.venv\Scripts\Activate.ps1
```

Initialiser la base et les données fictives :

```powershell
python manage.py migrate
python manage.py seed_demo
python manage.py runserver 0.0.0.0:8000
```

Le serveur répond sur `http://127.0.0.1:8000/api/`.

Interface d'administration Django (facultative) : `http://127.0.0.1:8000/admin/`.

## 3. Réseau Android ↔ Windows

### Émulateur Android

L'émulateur atteint la machine hôte avec `10.0.2.2`. La valeur par défaut est déjà :
`http://10.0.2.2:8000/api/` dans `android/app/src/main/java/com/rentgo/app/utils/Constants.java`.

### Téléphone physique sur le même Wi-Fi

1. Trouver l'IP du PC :

```powershell
ipconfig
```

Repérer l'adresse IPv4 (ex. `192.168.1.10`).

2. Modifier `Constants.BASE_URL` :

```java
public static final String BASE_URL = "http://192.168.1.10:8000/api/";
```

3. Ajouter cette IP dans `backend/rentgo_backend/settings.py` → `ALLOWED_HOSTS`.

4. Autoriser Python/8000 dans le pare-feu Windows si nécessaire.

 Le fichier `network_security_config.xml` autorise déjà le HTTP en clair pour `10.0.2.2`, `localhost` et le réseau local.

## 4. Application Android

1. Ouvrir Android Studio.
2. `File > Open…` puis sélectionner le dossier **`android`** (pas la racine du dépôt).
3. Laisser Gradle synchroniser.
4. `Run > Run 'app'` sur l'émulateur ou le téléphone.

Si Gradle n'est pas trouvé, utiliser le wrapper généré par Android Studio ou laisser Studio télécharger la distribution indiquée dans `android/gradle/wrapper/gradle-wrapper.properties`.

## 5. Tests

```powershell
cd backend
python manage.py test agency reservations --verbosity 1
python smoke_api.py
```

## 6. Réinitialiser les données de démonstration

```powershell
Remove-Item db.sqlite3
python manage.py migrate
python manage.py seed_demo
```

Les images générées restent dans `backend/media/vehicles/` ; elles peuvent être supprimées aussi si vous voulez repartir de zéro.
