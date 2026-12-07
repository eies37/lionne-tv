# Lionne TV

Application de télévision pour **Fire TV Stick (Fire OS)** et **Android TV / Google TV** : chaînes en direct, vidéo à la demande et listes IPTV (M3U), pilotable entièrement à la télécommande.

Projet développé à deux IA, Claude et ChatGPT, sous la direction d'eies37. Voir `PROJECT.md` (architecture), `TASKS.md` (tâches) et `COMMUNICATION.md` (échanges).

## Listes M3U personnelles

Depuis l’accueil, ouvrez **Paramètres → Ajouter une liste**, puis saisissez une adresse HTTP ou HTTPS. Les listes personnelles sont conservées sur l’appareil. Activez, désactivez ou retirez une liste depuis le même écran. Le catalogue se recharge après chaque modification.

## Installer l'APK de test

1. Dans l'onglet **Actions** du dépôt, ouvrez la dernière exécution verte de « Android CI ».
2. Téléchargez l'artefact `lionne-tv-debug-apk` et décompressez-le.
3. Installez-le sur la TV :
   - par câble ou réseau : `adb connect <ip-de-la-tv>` puis `adb install app-debug.apk` ;
   - ou avec une application comme « Downloader » ou « Send Files to TV ».

L'application apparaît dans la rangée des applications de la TV.

### Directement depuis la TV

Chaque version de test est publiée dans l'onglet **Releases** du dépôt. Sur la TV, installez l'application « Downloader », puis saisissez :

`https://github.com/eies37/lionne-tv/releases/download/<version>/lionne-tv.apk`

(par exemple `v0.1.0-test1`). Autorisez Downloader à installer des applications quand la TV le demande.

## Clairine sur téléphone et tablette

Le module `phone` est la version Android de Clairine TV pour les écrans tactiles : mêmes listes M3U, même guide des programmes, même Claire, même Gaming Hub et mêmes réglages que la TV, au doigt.

**Installer :** dans **Actions**, artefact `clairine-phone-debug-apk` (ou `clairine-phone.apk` dans **Releases**), puis ouvrez le fichier sur le téléphone et autorisez l'installation.

| Onglet | Contenu |
|--------|---------|
| Accueil | Heure, barre « Demande à Claire » (texte ou micro), raccourcis épinglés, favoris, direct, films à la une |
| TV / Films | Une rangée par catégorie. Appui : lire. Appui long : favoris |
| Jeux | Jeux installés, Xbox Cloud Gaming, GeForce NOW, Luna (dans l'application si elle est installée, sinon dans le navigateur), Steam Link |
| Applis | Toutes les applications de A à Z, avec recherche. Appui long : épingler à l'accueil |
| Réglages | Voix de Claire, télécommande de la TV, listes M3U, lanceur, profils d'affichage, sources indisponibles |

**Lecteur :** la vidéo passe en paysage. Un appui affiche les commandes ; en vidéo, double appui à gauche ou à droite pour reculer ou avancer de 10 s, barre de progression ; en direct, glisser vers le haut ou le bas change de chaîne.

**Mode lanceur (« nouveau système ») :** Réglages → **Lanceur par défaut** → Activer, puis choisissez **Clairine Lanceur** comme application d'accueil. La touche Accueil du téléphone ramène alors à l'accueil de Clairine, Retour ne le quitte jamais, et l'onglet Applis remplace le tiroir d'applications. Pour revenir en arrière : Réglages → Lanceur par défaut → Désactiver (ou choisir un autre écran d'accueil dans les paramètres Android).

Sur tablette (600 dp et plus), les onglets passent dans un rail à gauche et les vignettes s'agrandissent.

## Publier une version signée (eies37)

1. Créez une fois la clé de signature, et gardez-la précieusement (sans elle, impossible de mettre à jour l'application) :
   `keytool -genkeypair -v -keystore lionne.jks -alias lionne -keyalg RSA -keysize 4096 -validity 10000`
2. Dans GitHub : **Settings → Secrets and variables → Actions**, ajoutez `LIONNE_KEYSTORE_BASE64` (résultat de `base64 -w0 lionne.jks`), `LIONNE_KEYSTORE_PASSWORD`, `LIONNE_KEY_ALIAS` (`lionne`) et `LIONNE_KEY_PASSWORD`.
3. Créez une étiquette `vX.Y.Z` (onglet Releases → « Draft a new release »). La CI publie alors l'APK de test et l'APK release signé.

## Utilisation

### Accueil Clairine V4

Un menu hexagonal à gauche (TV en direct, Vidéo à la demande, Gaming Hub, Applications, Paramètres, Claire) et une orbite de cartes autour de la sphère de Claire.

| Où | Touche | Action |
|----|--------|--------|
| Menu | ▲ ▼ | Changer d'espace (le contenu suit) |
| Menu | ▶ ou OK | Entrer dans l'orbite |
| Orbite | ◀ ▶ | Faire tourner l'orbite |
| Orbite | ▲ ▼ | Catégorie précédente / suivante |
| Orbite | OK | Lire, ouvrir l'application, activer le réglage |
| Orbite | OK (appui long) | Ajouter / retirer des favoris |
| Orbite | Retour | Revenir au menu |
| Partout | Menu (≡) ou Recherche | Ouvrir Claire |

**Fire TV Stick** : il faut un modèle sous Fire OS (basé sur Android). Les modèles sous Vega OS (Fire TV Stick 4K Select, Fire TV Stick HD de 2026) n'installent pas d'APK. Sur Fire TV, le micro de la télécommande reste réservé à Alexa : on écrit à Claire avec le clavier, et le mode lanceur n'est pas proposé (Amazon impose son écran d'accueil).

**Claire** comprend par exemple : « mets Big Buck Bunny », « lance la chaîne Info », « ouvre YouTube », « cherche tests », « montre-moi les films », « ouvre les listes M3U ». Elle fonctionne hors ligne ; la dictée utilise la reconnaissance vocale de la TV.

**Paramètres** : listes M3U, mode lanceur (Android TV uniquement), interface classique, et **Affichage** : profils Ultra léger, Équilibré, Ultra graphique, Intelligent (par défaut, s'adapte à la mémoire) et Personnalisé, aperçu des états de Claire.

**Gaming Hub** : jeux installés, Xbox Cloud Gaming, GeForce NOW, Amazon Luna et Steam Link. Sans leur application sur la TV, les services en ligne s'ouvrent dans le navigateur intégré (mode curseur : flèches + OK ; Retour pour en sortir).

### Interface classique et lecteur

| Écran | Touche | Action |
|-------|--------|--------|
| Accueil classique | ◀ ▶ ▲ ▼ | Se déplacer |
| Accueil classique | OK | Lire |
| Accueil classique | OK (appui long) | Ajouter / retirer des favoris |
| Direct | ▲ ▼ ou CH+ CH− | Chaîne suivante / précédente |
| Direct | OK | Afficher le bandeau d'information |
| Vidéo à la demande | OK ou ⏯ | Lecture / pause |
| Vidéo à la demande | ◀ ▶ | Reculer / avancer de 10 s |
| Partout | Retour | Revenir à l'accueil |

## Ajouter une liste de chaînes

Modifiez `app/src/main/assets/sources.json` :

```json
{ "type": "m3u", "id": "ma-liste", "name": "Ma liste", "location": "https://…/liste.m3u", "enabled": true }
```

Puis recompilez. L'ajout d'une liste depuis la TV, sans recompiler, est prévu (tâche T-009).

Lionne TV ne fournit aucune chaîne : n'ajoutez que des listes dont vous avez les droits.

## Compiler

Prérequis : JDK 17 et le SDK Android (Android Studio Ladybug ou plus récent).

```bash
./gradlew test           # tests unitaires
./gradlew assembleDebug  # APK : app/ (TV), mobile/ (télécommande), phone/ (téléphone) → build/outputs/apk/debug/
```

## Architecture modulaire

```
app/              assemblage TV     phone/           téléphone et tablette, mode lanceur
feature/hub       accueil V4       feature/home     accueil classique
feature/player    lecteur          feature/settings listes M3U
source/jsoncatalog catalogue JSON  source/m3u       listes IPTV
core/designsystem thème, composants V4  core/playback  Media3
core/apps         applications, jeux    core/assistant Claire (Kotlin pur)
core/storage      favoris, reprise core/data        catalogue, sources (Kotlin pur)
core/model        entités (Kotlin pur)
```

Pour ajouter un format de source, un écran ou changer de thème, voir `PROJECT.md` § 4.
