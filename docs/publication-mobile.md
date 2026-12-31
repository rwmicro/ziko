# Publication mobile (Play Store, App Store)

Le workflow `.github/workflows/release-mobile.yml` construit, signe et envoie les apps.

| Déclencheur | Base visée | Android | iOS |
| --- | --- | --- | --- |
| Fusion sur `main` | Test (staging) | Piste « test interne » Play | TestFlight (testeurs internes) |
| Tag `v1.2.0` | Production | Production Play, déploiement progressif 10 % | TestFlight, puis soumission à Apple depuis App Store Connect |

Le job de production attend ton approbation (environnement GitHub `production`, « Required reviewers »).
Tant que les secrets d'un store manquent, son job est simplement sauté.

> **Identifiants définitifs : `com.nirmata.ziko` sur Android** (`androidApp/build.gradle.kts`) **et `app.ziko` sur iOS**
> (`iosApp/project.yml`). Ils ne peuvent plus changer une fois l'app créée sur les stores. Les packages Kotlin gardent `app.kiko` :
> c'est interne et invisible pour les stores. Lien de retour des connexions Apple et Google : `ziko://login`,
> à ajouter dans Supabase (Authentication > URL Configuration > Redirect URLs).
> Mot de passe oublié : l'app demande un code. Dans Authentication > Emails > **Reset password**, coller
> `supabase/templates/recovery.html` (le modèle doit contenir `{{ .Token }}`, sinon l'e-mail n'a qu'un lien).

## Mise en place, une fois

### Google Play (compte Play Console, 25 $ une fois)

1. Créer l'app dans la Play Console, activer **Play App Signing** (Google garde la clé de signature finale).
2. Générer la clé d'envoi (upload key), sur ton poste :
   `keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000`
3. Faire le **premier envoi à la main** (l'API Play refuse de créer la toute première version) :
   un AAB signé avec cette clé, sur la piste de test interne.
4. Créer un compte de service Google Cloud avec le seul rôle « Release manager » sur cette app, et télécharger sa clé JSON.
5. Dans GitHub (Settings > Environments), pour `staging` **et** `production` :
   - secrets `ANDROID_UPLOAD_KEYSTORE_BASE64` (`base64 -i upload.jks`), `ANDROID_UPLOAD_KEYSTORE_PASSWORD`,
     `ANDROID_UPLOAD_KEY_ALIAS`, `ANDROID_UPLOAD_KEY_PASSWORD`, `PLAY_SERVICE_ACCOUNT_JSON` ;
   - variable `ANDROID_PACKAGE_NAME` (l'identifiant de l'app) ;
   - variables `FIREBASE_APP_ID`, `FIREBASE_API_KEY`, `FIREBASE_PROJECT_ID`, `FIREBASE_SENDER_ID`, sauf si
     `androidApp/firebase.properties` est rempli. Sans Firebase, ni notifications ni sonnerie d'appel :
     la publication en production est refusée ;
   - variable `GOOGLE_WEB_CLIENT_ID` (facultative) : fenêtre Google native au lieu du navigateur.
6. Ranger `upload.jks` et ses mots de passe dans un gestionnaire de mots de passe, puis l'effacer du poste.
   Perdue, la clé d'envoi se remplace via le support Play ; la clé finale reste chez Google.

### Apple (Apple Developer Program, 99 $ / an)

1. Créer l'identifiant d'app et la fiche dans App Store Connect.
2. App Store Connect > Users and Access > Integrations : créer une clé API avec le rôle **App Manager**.
3. Dans GitHub, pour `staging` et `production` :
   - secrets `ASC_API_KEY_P8` (contenu du fichier .p8), `ASC_KEY_ID`, `ASC_ISSUER_ID` ;
   - variable `APPLE_TEAM_ID`.
   La signature est automatique : Xcode crée certificats et profils avec la clé API, rien d'autre à stocker.

### Production

L'environnement `production` reçoit aussi `SUPABASE_URL` et `SUPABASE_PUBLISHABLE_KEY` du projet de prod
(déjà demandés par « Déploiement de la base ») : le build de prod les intègre à l'app.

## Changer de version

La version s'écrit à un seul endroit : `iosApp/Version.xcconfig`. Xcode la lit pour iOS, Gradle pour Android. En
production, le tag la remplace (`v1.2.0` donne 1.2.0). Le numéro de build est celui du run GitHub, toujours croissant.
Les deux s'affichent en bas des Réglages de l'app : « Ziko, version 0.2.0 (37) ».

## Fermer l'app ou les inscriptions à distance

L'app lit `app_config()` au démarrage, puis à chaque retour au premier plan si la dernière lecture a plus de
10 minutes. Sans réponse du serveur, elle reste comme elle est.

| Réglage du tableau de bord | Effet dans l'app |
| --- | --- |
| Version minimale (`admin_set_version`) | En dessous, écran « Mets Ziko à jour » |
| `maintenance` | Écran de pause, avec `maintenance_message` (en français ; dans les autres langues, le texte de l'app reste) |
| `signups` | Le formulaire d'inscription est remplacé par « Inscriptions en pause » |
| `signups_id` | Pareil, seulement pour les personnes de langue maternelle indonésienne |

- **Ne monter le minimum qu'une fois la version disponible dans les deux stores**, sinon les gens sont bloqués sans
  pouvoir se mettre à jour. La base refuse un minimum au-dessus de la dernière version.
- Les versions antérieures à cette fonction (builds 0.2.0 envoyés avant) ne lisent rien : elles ne se bloquent pas.
- `signups` ferme l'écran, pas le serveur : une première connexion Apple ou Google depuis « J'ai déjà un compte »
  crée encore un compte. Pour tout fermer : Supabase > Authentication > « Allow new users to sign up ».
- `photos` coupe l'envoi de photos (discussions et Fil), et `video` la caméra dans les appels qui commencent. L'app
  et la base (ou le jeton LiveKit) refusent toutes les deux.
- iPhone : remplir `APP_STORE_URL` dans `Legal.kt` quand la fiche App Store existe ; d'ici là, l'écran dit d'ouvrir
  l'App Store ou TestFlight, sans bouton.

## Lire un rapport de plantage

Ils se lisent dans le tableau de bord (Retours des membres > Plantages). Les rapports acceptés arrivent dans la table `crash_reports` (un par plantage différent, version et jour, avec un
compteur), lisible par l'équipe seulement (`admin_can_read`). Sur Android, R8 a raccourci les noms : garder le
`mapping.txt` de chaque version publiée (il est dans l'AAB) et lancer
`retrace mapping.txt rapport.txt`. Sur iOS, seules les erreurs Kotlin sont captées ; un plantage du code Swift ou du
système se lit dans Xcode > Organizer.

## Ce que le pipeline garantit

- Les clés ne sont lisibles que par les jobs de leur environnement, et effacées du runner après usage.
- Version release minifiée par R8 (vérifiée à chaque PR par `bundleRelease` dans la CI).
- Trafic en clair interdit (`network_security_config.xml`), pas de sauvegarde cloud des données de l'app.
- Chaque AAB et binaire iOS reçoit une **attestation de provenance** signée, visible dans l'onglet
  Actions > Attestations et vérifiable avec `gh attestation verify <fichier> --repo rwmicro/kiko`.
- Déploiement Play progressif : à 10 %, on surveille les crashs dans la Play Console avant d'élargir.
  En cas de problème : « Arrêter le déploiement » dans la Play Console.
