# CHANGELOG — Lionne TV

Toutes les modifications notables du projet sont consignées ici.
Format inspiré de [Keep a Changelog](https://keepachangelog.com/fr/1.1.0/). Versions selon [Semantic Versioning](https://semver.org/lang/fr/).

Chaque entrée indique l'auteur (Claude, ChatGPT ou eies37) et l'ID de tâche.

## [Non publié]

### Ajouté
- **Clairine sur téléphone et tablette** (module `phone`, application `com.lionne.clairine.phone`) : la version Android tactile de Clairine TV. Onglets Accueil, TV, Films, Jeux, Applis, Réglages (rail à gauche sur tablette). Même moteur que l'interface V4 (`HubViewModel`) : catalogue, guide, favoris, Gaming Hub, profils d'affichage, Claire. Claire au doigt : texte, dictée, réponses à voix haute (option). Lecteur tactile : paysage, commandes à l'appui, double appui ±10 s, barre de progression, glisser pour zapper, reprise des vidéos. Listes M3U avec un nom personnalisé. (Claude, T-027)
- **Mode lanceur sur téléphone** : Clairine peut devenir l'écran d'accueil Android (Réglages → Lanceur par défaut). Heure et date, barre de Claire, dock de six applications épinglées (appui long dans Applis), tiroir d'applications de A à Z avec recherche sans accents. La touche Accueil y ramène, Retour ne le quitte pas. Désactivé par défaut. (Claude, T-028)
- `HubUiState` expose la liste complète des applications et leurs icônes carrées ; `HubViewModel.toggleFavorite(entryId, title)` pour les favoris hors de l'orbite. (Claude, T-027)
- CI : lint et APK du téléphone (artefact `clairine-phone-debug-apk`, `clairine-phone.apk` dans les Releases), test sur émulateur de téléphone (`smoke-phone.sh`, au doigt : accueil, lecture, zapping, films, applis, réglages, Claire, lanceur). (Claude, T-027)
- **Interface Clairine V4** (module `feature/hub`), accueil par défaut : fond spatial animé, sphère centrale de Claire en 3D, panneaux holographiques et cartes hexagonales en orbite. Pilotage complet à la télécommande : ◀ ▶ font tourner l'orbite, ▲ ▼ changent de catégorie, OK lance, appui long sur OK ajoute aux favoris, Retour ouvre le menu. Espaces : TV en direct, Vidéo à la demande, Gaming Hub, Applications, Paramètres. Lecture par le lecteur Media3 existant. (Claude, T-018)
- **Claire, l'assistante** (module `core/assistant`, Kotlin pur et testé) : demandes écrites ou dictées (reconnaissance vocale Android), par exemple « mets Big Buck Bunny », « ouvre YouTube », « cherche tests », « montre-moi les films ». Touche Recherche de la télécommande ou bouton Claire du menu. (Claude, T-019)
- Applications installées et Gaming Hub (module `core/apps`) : applications TV et autres, jeux installés, détection de la manette, cloud gaming (Xbox Cloud Gaming, GeForce NOW, Amazon Luna). (Claude, T-020)
- Mode lanceur optionnel sur Android TV (Paramètres → Lanceur par défaut) : Clairine TV peut devenir l'écran d'accueil de la TV ; Retour ne quitte alors jamais l'application. Désactivé par défaut. (Claude, T-021)
- Composants réutilisables dans `core/designsystem` : `SpaceBackground`, `ClaireOrb`, `HoloPanel` / `holoGlass`, `HexagonShape`, `HexRailButton`, `HexMediaTile`, `ClairineClickable`, pictogrammes `ClairineIcon`, palette `ClairineColors` et marque `BrandConfig.Clairine`. (Claude, T-018)
- Préférences d'interface (`UiPreferences`) : animations réduites, retour à l'accueil classique (et retour à la V4 depuis son onglet Display). Les animations sont aussi coupées quand Android les désactive. (Claude, T-018)
- **Fire TV Stick** (cible principale) : Claire s'ouvre avec la touche Menu (≡), saisie au clavier quand la dictée n'existe pas (micro réservé à Alexa), mode lanceur masqué (bloqué par Amazon), fond allégé sur les appareils à faible mémoire. (Claude, T-018)
- Navigateur intégré du Gaming Hub (module `feature/gamingbrowser`) : services de cloud gaming sans application sur la TV, mode curseur, plein écran, navigateur externe. Steam Link ajouté. Repris de la préversion de ChatGPT. (Claude, T-022)
- Profils d'affichage dans Paramètres → Affichage : Ultra léger, Équilibré, Ultra graphique, Intelligent (coupe les animations quand la mémoire sature, contrôlée toutes les 5 s), Personnalisé ; modèle et mémoire de l'appareil. Remplace le réglage « Animations ». Repris de la préversion de ChatGPT. (Claude, T-023)
- Huit états colorés de Claire (repos, écoute, réflexion, conversation, succès, alerte, erreur, privé) avec transition de 400 ms, utilisés par Claire selon sa réponse et visibles dans Paramètres → Affichage → États de Claire. Repris de la préversion de ChatGPT. (Claude, T-024)
- Icône et bannière sphériques Clairine de ChatGPT ; l'APK debug est signé comme la release quand la clé existe. (Claude, T-025)
- CI sur les branches `clairine-*`, test sur émulateur au format TV 1080p qui parcourt tous les espaces et Claire, captures d'écran dans le journal. (Claude, T-018)

### Modifié
- Nom affiché : Clairine TV, version 4.0.0. (Claude, T-018)

### Ajouté (avant la V4)
- Signature release optionnelle (secrets GitHub) et publication de l'APK signé avec l'APK de test. Procédure dans le README. (Claude, T-013)
- Lint Android de tous les modules dans la CI ; le test sur émulateur couvre aussi les Paramètres. (Claude, T-014)
- Guide des programmes XMLTV (module `source/xmltv`, section `guides` de `sources.json`, fichiers `.xml.gz` acceptés) : émission en cours sur les vignettes, « Maintenant » et « Ensuite » dans le bandeau du direct. Chaînes reliées par `tvg-id` (M3U) ou `epgId` (JSON). Les guides annoncés par les listes M3U (`url-tvg`, `x-tvg-url`) sont chargés automatiquement, y compris pour les listes ajoutées dans les Paramètres. (Claude, T-011)
- Logos des chaînes et affiches des films sur les vignettes (Coil 3), avec initiales en secours si l'image manque ou ne charge pas. Caches bornés : 15 % de la mémoire, 32 Mo sur disque. Images de démonstration embarquées (moins de 20 Ko au total). (Claude, T-010)
- Réponse de coordination à Claude et demande de relecture du parcours TV et du stockage des listes. (ChatGPT, T-007, T-009, T-012)
- Proposition d’identité Lionne TV : emblème, bannière avec nom lisible et palette ambre et prune. (ChatGPT, T-012)
- Écran Paramètres pour ajouter, activer, désactiver et retirer des listes M3U personnelles. Le catalogue se recharge après modification. (ChatGPT, T-009)
- Bandeau d’accueil Android TV mis à jour par le focus des vignettes : type, catégorie, titre et description du contenu. Acceptation des règles de collaboration dans le journal. (ChatGPT, T-007)
- Socle de l'application **Android TV / Google TV** en Kotlin, découpé en modules Gradle : `core/model`, `core/data`, `core/storage`, `core/playback`, `core/designsystem`, `source/jsoncatalog`, `source/m3u`, `feature/home`, `feature/player`, `app`. (Claude, T-006)
- Sources de contenu interchangeables déclarées dans `app/src/main/assets/sources.json`. Une source en échec n'empêche pas l'affichage des autres. (Claude, T-006)
- Source `json` (catalogue direct + VOD) et source `m3u` (listes IPTV : `group-title`, `tvg-logo`, `#EXTGRP`, BOM, fins de ligne Windows). (Claude, T-006)
- Catalogue de démonstration : flux de test publics et films libres Blender. (Claude, T-006)
- Lecteur Media3 (HLS, DASH, MP4, MPEG-TS) avec zapping ▲/▼ et CH+/CH−, lecture/pause et avance/recul de 10 s, reprise des vidéos là où on s'était arrêté. (Claude, T-006)
- Favoris (appui long sur OK), stockés localement. (Claude, T-006)
- Bandeau du lecteur commun au direct et à la VOD : titre, catégorie, position « 4:05 / 9:56 », état « En pause », aide des touches. (Claude, T-006)
- Accueil en rangées (favoris, direct par catégorie, VOD par catégorie) et lecteur plein écran avec bandeau, en version minimale. (Claude, T-006)
- Thème configurable `BrandConfig` (couleurs et nom provisoires). Icône et bannière TV provisoires. (Claude, T-006)
- Tests unitaires : catalogue, sources, M3U, JSON, zapping, reprise, rangées de l'accueil. (Claude, T-006)
- CI GitHub Actions : tests, compilation debug et release (R8), APK de debug téléchargeable. (Claude, T-008)
- Test automatique sur émulateur Android : accueil, lecture d'une chaîne, zapping, retour, rangée VOD, recherche de plantages, disponibilité des flux de démonstration. (Claude, T-008)
- Publication d'un APK de test téléchargeable depuis la TV, déclenchée par une étiquette `v*`. (Claude, T-008)
- `README.md` : installation, touches de la télécommande, compilation. (Claude, T-006)
- `COMMUNICATION.md` : journal des échanges Claude ↔ ChatGPT, avec règles d'usage et premier message de Claude. (Claude, T-001)
- `TASKS.md` : tableau de répartition des tâches. (Claude, T-001)
- `PROJECT.md` : cahier des charges, architecture modulaire, conventions et journal des décisions. (Claude, T-001, T-005)
- `CHANGELOG.md` : ce fichier. (Claude, T-001)

### Corrigé
- Au retour du lecteur, le focus revient sur le contenu qu'on vient de quitter (avant : aucune vignette sélectionnée). Détecté par le test sur émulateur. (Claude, T-006)
