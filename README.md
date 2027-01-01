# Ziko

> « Kiko » est le nom de code : il reste dans les packages (`app.kiko`), les modules et les propriétés Gradle.

App d'échange linguistique entre natifs (iPhone, iPad, Android, tablettes Android).
Bêta : **français ↔ indonésien**.
Interface en six langues : français, indonésien, anglais (par défaut), espagnol, portugais du Brésil, japonais
(pour en ajouter une : `AppLanguage.kt`).

Stack : Kotlin Multiplatform + Compose Multiplatform, Supabase (Postgres, Auth, Storage, Realtime),
LiveKit pour les appels et les salons, API Claude côté serveur pour l'aide pendant les appels et la correction.
Traduction : sur le téléphone (ML Kit, Apple), sinon DeepL ou Google. Sous-titres : sur le téléphone (ML Kit, Apple Speech)
ou Speechmatics pour les appels, Deepgram et TinyASR pour les salons.

## Structure

| Dossier | Contenu |
| --- | --- |
| `composeApp/` | Code partagé (interface Compose, logique, accès Supabase) et code propre à Android et iOS |
| `androidApp/` | Application Android (AGP 9 impose un module séparé du code partagé) |
| `iosApp/` | Application iOS. Le projet Xcode est décrit dans `project.yml` et généré par [XcodeGen](https://github.com/yonaskolb/XcodeGen) |
| `supabase/migrations/` | Schéma SQL de la base, avec les politiques Row Level Security |
| `supabase/functions/` | Fonctions Edge : notifications, appels, traduction, IA, achats, suppression de compte |
| `supabase/tests/` | Test des politiques de sécurité sur un Postgres local |
| `livekit/salon-captions/` | Agent Python qui sous-titre les salons vocaux |
| `tools/` | Scripts, dont ceux de la CI |
| `docs/` | Guides de mise en place |
| `.github/workflows/` | CI (Android, iOS, base, sécurité), déploiements et publication sur les stores |
| `design/` | Canvas du projet, design system, maquettes, explorations, logos et captures (voir [design/README.md](design/README.md)) |

## Lancer le projet

**Android** (Linux, Windows ou Mac, JDK 17+, Android SDK 37) :

```bash
./gradlew :androidApp:assembleDebug          # APK de debug
./gradlew :composeApp:testAndroidHostTest    # tests du code partagé
```

Ou ouvrir le dossier dans Android Studio et lancer la configuration `androidApp`.
L'APK de chaque build est aussi téléchargeable dans l'onglet Actions de GitHub (artefact `kiko-debug-apk`).

**Aperçu web** (même interface, compilée en WebAssembly ; sans les fonctions natives) :

```bash
./gradlew :composeApp:wasmJsBrowserDevelopmentRun   # ouvre l'app dans le navigateur
```

La CI publie aussi la version web compilée (artefact `kiko-web-preview`).

**iOS** (Mac requis en local, sinon GitHub Actions) :

```bash
brew install xcodegen
cd iosApp && xcodegen generate && open iosApp.xcodeproj
```

Sans Mac, la CI compile l'app iOS sur un runner macOS à chaque pull request.
L'envoi sur Play et TestFlight est prêt (`release-mobile.yml`) ; il est sauté tant que les secrets des stores manquent :
voir [docs/publication-mobile.md](docs/publication-mobile.md).

## Supabase

Deux projets Supabase séparés, région UE :

| Environnement | Projet | Qui y applique les migrations |
| --- | --- | --- |
| Test (staging) | `lescjpotipglrlpfqlsu` (l'ancien projet du prototype) | La CI, à chaque fusion sur `main` qui touche `supabase/migrations` |
| Production | à créer | La CI, sur un tag `v*`, après approbation dans GitHub |

**Les migrations ne se collent plus dans le SQL Editor.** On ajoute un fichier dans `supabase/migrations/`,
la PR le teste sur un Postgres jetable, puis le workflow « Déploiement de la base » l'applique.

L'app vise l'environnement de test par défaut (`gradle.properties`). Un build de production passe
`-Pkiko.env=prod -Pkiko.supabaseUrl=… -Pkiko.supabaseKey=…` ; la tâche `generateBuildEnv` refuse un build
de prod pointé sur la base de test, et toute clé secrète. Ne jamais mettre la clé `service_role` dans l'app.

**Mise en place, une fois** (Settings > Environments du dépôt) :

1. Environnement `staging` : variables `SUPABASE_PROJECT_REF`, `SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY` ;
   secrets `SUPABASE_ACCESS_TOKEN` (supabase.com > Account > Access Tokens) et `SUPABASE_DB_PASSWORD`.
2. Environnement `production` : les mêmes, avec les valeurs du projet de prod, et **Required reviewers** coché.
3. Variable de dépôt `STAGING_SUPABASE_URL` + secret `STAGING_SUPABASE_KEY` pour activer les scans de nuit.
4. Les migrations déjà collées à la main : lancer « Déploiement de la base » à la main avec
   `repair_until` = la dernière version déjà appliquée (par exemple `20261118030000`), pour que la CI ne les rejoue pas.

Connexion avec Apple et Google : réglages à faire dans Supabase, Google Cloud et Apple dans
[docs/connexion-apple-google.md](docs/connexion-apple-google.md).

Supabase en local (Docker) : `supabase start`, puis `supabase db reset` pour rejouer migrations et `seed.sql`.

Tester les politiques sur un Postgres local (la CI fait la même chose à chaque PR qui touche `supabase/`) :

```bash
PGHOST=localhost PGUSER=postgres tools/ci/rls-tests.sh
```

Le script rejoue toutes les migrations sur des bases jetables, vérifie que chaque ligne marquée
« doit échouer » est bien refusée, rejoue les scénarios, puis contrôle le schéma
(RLS sur chaque table, fonctions `SECURITY DEFINER` avec `search_path`, rien d'écrivable sans connexion).

## Documentation

| Sujet | Où |
| --- | --- |
| Organisation du code, règles, vérifications | [CONTRIBUTING.md](CONTRIBUTING.md) |
| Publier sur Play et l'App Store | [docs/publication-mobile.md](docs/publication-mobile.md) |
| Notifications, appels, salons, traduction, IA : comptes et secrets | [supabase/functions/README.md](supabase/functions/README.md) |
| Connexion Apple et Google | [docs/connexion-apple-google.md](docs/connexion-apple-google.md) |
| Ziko Plus et les achats | [docs/ziko-plus-stores.md](docs/ziko-plus-stores.md) |
| Discussions hors ligne | [docs/chat-hors-ligne.md](docs/chat-hors-ligne.md) |
| Version tablette | [docs/tablette.md](docs/tablette.md) |
| Agent de sous-titres des salons | [livekit/salon-captions/README.md](livekit/salon-captions/README.md) |
| Texte à ajouter à la politique de confidentialité | [docs/politique-confidentialite-ajouts.md](docs/politique-confidentialite-ajouts.md) |
| Sécurité | [SECURITY.md](SECURITY.md) |
