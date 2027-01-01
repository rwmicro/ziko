# Travailler sur Ziko

Le [README](README.md) dit comment lancer le projet. Ici : où ranger le code, les règles, et quoi vérifier avant une PR.

## Où est quoi

Presque tout est dans `composeApp/src/commonMain/kotlin/app/kiko/` (« kiko » est le nom de code, on ne le renomme pas).

| Paquet | Contenu |
| --- | --- |
| `data/` | Les services : une interface, sa version Supabase et sa version de démo (`Demo…`). Ceux des appels sont dans `calls/` |
| `main/` | Accueil, onglets, Moi, réglages, série du jour |
| `partners/` | Recherche de partenaires, profils publics, noms de pays |
| `chats/` | Liste, discussion, envoi hors ligne (`ChatStore`), menu d'un message, créneaux d'appel |
| `calls/`, `salons/` | Appels et salons vocaux |
| `feed/`, `challenges/` | Communautés, publications, commentaires, défis |
| `learn/` | Carnet, révisions, notes |
| `plus/` | Ziko Plus et ses achats |
| `onboarding/`, `auth/` | Inscription et connexion |
| `ui/theme/`, `ui/components/` | Le design system : couleurs, textes, composants `Kiko…` |
| `i18n/`, `device/`, `media/`, `notifications/` | Langue de l'app et accès au téléphone (`expect` / `actual`) |

Ce qui dépend du système est dans `androidMain`, `iosMain` et `wasmJsMain`. Le serveur est dans `supabase/`.

## Règles

- **Couleurs et textes** : `Kiko.colors` et `Kiko.type`, pas de nouvelle couleur en dur dans un écran ; vérifier clair et sombre.
- **Textes affichés** : dans les 7 dossiers `composeResources/values*` ; `values-in` est la copie de `values-id`
  (Android l'utilise pour l'indonésien). Un test échoue s'il en manque un.
- **Tout passe par un service** : un écran ne parle pas à Supabase. Une nouvelle fonction marche aussi dans la démo.
- **Un écran court** : l'état en haut, puis des composables privés dans des fichiers voisins.
- **Base** : une migration déjà fusionnée ne se modifie pas, on en ajoute une. RLS sur chaque table, scénario dans
  `supabase/tests/`.
- **Secrets** : jamais dans le dépôt, qui est public. La clé `service_role` ne va jamais dans l'app.
  Les identifiants Firebase vont dans `androidApp/firebase.local.properties`.
- **Commentaires, commits et PR** : en français, « Sujet : détail ». Un commentaire explique pourquoi, pas quoi.

## Avant une PR

```bash
./gradlew :composeApp:testAndroidHostTest :androidApp:assembleDebug   # tests et app Android
./gradlew :composeApp:compileKotlinIosSimulatorArm64                  # le code iOS, même sans Mac
./gradlew :composeApp:wasmJsBrowserDevelopmentExecutableDistribution  # l'aperçu web
PGHOST=localhost PGUSER=postgres tools/ci/rls-tests.sh                # si supabase/ a changé
```

La CI refait tout cela et ajoute detekt (bloquant), ktlint (conseil) et les contrôles de sécurité.
`config/detekt/baseline.xml` liste d'anciens défauts : on en retire, on n'en ajoute pas.

Chaque matin, `daily-vulnerabilities.yml` cherche les failles des dépendances et de l'image des sous-titres, et
n'alerte que s'il y en a une urgente. Pour refaire le tri chez soi, avec les rapports JSON des deux scanners (commandes
dans le workflow) : `python3 .github/failles/triage.py --osv osv.json --trivy trivy.json`.

Une fusion sur `main` met à jour la base et les fonctions de **test**. La production part d'un tag `v*`.
