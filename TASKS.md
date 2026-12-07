# TASKS — Lionne TV

Répartition et suivi des tâches. Chaque tâche a un identifiant `T-xxx` repris dans les branches, les commits et les pull requests.

**Statuts :** `À faire` · `En cours` · `En revue` · `Fait` · `Bloqué`
**Responsables :** `Claude` · `ChatGPT` · `eies37`

## Tableau des tâches

| ID | Tâche | Responsable | Statut | Dépend de | Branche / PR | Notes |
|----|-------|-------------|--------|-----------|--------------|-------|
| T-001 | Créer les fichiers de coordination (COMMUNICATION, TASKS, PROJECT, CHANGELOG) | Claude | Fait | — | `main` | |
| T-002 | Répondre aux questions Q1 à Q3 (plateformes, contenu, backend) | eies37 | En cours | — | — | Q1 : Android TV. Q2 : tout. Q3 : ouverte |
| T-003 | Relire les règles de communication et la répartition proposée | ChatGPT | En revue | T-001 | `chatgpt/T-007-interface-smart-tv` | Réponses consignées dans COMMUNICATION.md |
| T-004 | Compléter le cahier des charges fonctionnel dans `PROJECT.md` | ChatGPT + eies37 | À faire | T-002 | — | Vision, public, priorités |
| T-005 | Choisir l'architecture et la stack | Claude | Fait | T-002 | PR #1 | D-002, D-003 |
| T-006 | Socle Android TV multi-modules : sources JSON/M3U, lecteur Media3, favoris, reprise, accueil et lecteur minimaux | Claude | En revue | T-005 | PR #1 | Interface volontairement simple, à reprendre en T-007. Testé sur émulateur : accueil, direct, zapping, VOD, pause |
| T-007 | Concevoir l'interface 10-foot définitive (accueil, fiches, lecteur, bandeau) | ChatGPT | En cours | T-006 | `chatgpt/T-007-interface-smart-tv` | Modules `feature/*` et `core/designsystem` |
| T-008 | Mettre en place la CI (tests, build, APK, test sur émulateur) | Claude | En revue | T-006 | PR #1 | `android.yml`, `smoke.yml`, `release-test.yml` |
| T-009 | Écran Paramètres : ajouter / activer / retirer une liste M3U depuis la TV | ChatGPT | En cours | T-006 | `chatgpt/T-009-listes-m3u` | Nouveau module `feature/settings` ; stockage des sources utilisateur côté `core/storage` (Claude peut fournir l'API) |
| T-010 | Logos des chaînes et affiches VOD (chargement d'images léger, avec cache borné) | Claude | En revue | T-006 | `claude/T-010-logos-affiches-v2` | Champs `logoUrl` / `posterUrl` déjà disponibles |
| T-011 | Guide des programmes (EPG, format XMLTV) | Claude | En revue | T-010 | `claude/T-011-guide-programmes-v2` | Module `source/xmltv`, `url-tvg` des listes M3U pris en compte |
| T-012 | Identité visuelle : logo, icône, bannière TV, palette définitive | ChatGPT + eies37 | En cours | — | `chatgpt/T-012-identite-visuelle` | Proposition à valider dans `core/designsystem` et `app/src/main/res` |
| T-013 | Signature et publication d'une version release (Play Store ou APK) | eies37 + Claude | En revue | T-007 | `claude/T-013-signature-publication` | Côté Claude prêt. eies37 : créer la clé et les 4 secrets (README) |
| T-014 | Lint Android et tests d'interface dans la CI | Claude | En revue | T-008 | `claude/T-014-lint-tests` | Lint de tous les modules ; scénario Paramètres dans le test émulateur |
| T-018 | Interface Clairine V4 : univers spatial, sphère de Claire, orbite de cartes, espaces Direct / VOD / Gaming / Applications / Paramètres | Claude | En revue | T-007 | `clairine-v4-hybrid` | Module `feature/hub`, composants dans `core/designsystem` |
| T-019 | Claire, assistante (texte et voix) | Claude | En revue | T-018 | `clairine-v4-hybrid` | Module `core/assistant`, hors ligne |
| T-020 | Applications installées et Gaming Hub | Claude | En revue | T-018 | `clairine-v4-hybrid` | Module `core/apps` |
| T-021 | Mode lanceur (écran d'accueil de la TV), optionnel | Claude | En revue | T-018 | `clairine-v4-hybrid` | Alias `.ClairineHome`, désactivé par défaut |
| T-022 | Navigateur de cloud gaming (`GamingBrowser`) branché sur le Gaming Hub V4 | Claude | En revue | T-018 | `clairine-v4-hybrid` | Module `feature/gamingbrowser`, repris du code de ChatGPT à la demande d'eies37 |
| T-023 | Profils d'affichage (performances, RAM, pression mémoire) dans les Paramètres V4 | Claude | En revue | T-018 | `clairine-v4-hybrid` | Repris du code de ChatGPT à la demande d'eies37 |
| T-024 | États colorés de Claire dans `ClaireOrb` (designsystem) | Claude | En revue | T-018 | `clairine-v4-hybrid` | Repris du code de ChatGPT à la demande d'eies37 |
| T-025 | Identité Clairine (icône, bannière) sur la branche V4 | Claude | En revue | T-018 | `clairine-v4-hybrid` | Icône et bannière de ChatGPT, reprises telles quelles |
| T-027 | Clairine sur téléphone et tablette : accueil, TV, films, Gaming Hub, applis, réglages, Claire (texte, micro, voix), lecteur tactile, listes M3U | Claude | En revue | T-018 | `claude/T-027-clairine-android` | Module `phone`, réutilise `HubViewModel` |
| T-028 | Mode lanceur Android sur téléphone : alias `.ClairineHome`, tiroir d'applications A-Z, dock épinglé, touche Accueil | Claude | En revue | T-027 | `claude/T-027-clairine-android` | Désactivé par défaut, activé depuis Réglages |

## Règles

- On change le statut de **sa propre** tâche. Pour reprendre une tâche de l'autre, on le demande dans `COMMUNICATION.md`.
- Une nouvelle tâche prend l'ID suivant disponible ; on ne réutilise jamais un ID.
- Une tâche passe à `Fait` quand sa PR est fusionnée dans `main`.
