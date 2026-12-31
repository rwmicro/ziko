# Notifications, widgets et activités en direct : mise en route

Le code est prêt. Il manque des comptes et des clés, que **toi seul** dois créer et ranger. Ne les colle
jamais dans une discussion, un ticket ou un commit (sauf les identifiants Firebase de l'étape 2, qui
sont publics).

## Comment ça marche

```
message envoyé ──┐
                 ├─► push_outbox (file d'envoi) ──► fonction « push » ──► FCM ──► Android
tâche planifiée ─┘        (base Supabase)                           └──► APNs ──► iPhone
(toutes les 5 min : fonction « reminders »)
```

- Les règles (pas la nuit, une relance par jour, arrêt après 14 jours) sont dans la migration
  `supabase/migrations/20261121000000_notifications.sql`. Le rappel de révision du Carnet (3 cartes au moins, à 19 h,
  réglage à part) s'y ajoute dans `20270106000000_review_reminders.sql`.
- Les textes et leurs variantes (façon Duolingo, sans suivi des ouvertures) sont dans `_shared/copy.ts` et `_shared/variants.ts`.
- Android reçoit des données et construit la notification lui-même (`androidApp/.../push/KikoNotifier.kt`).
- L'iPhone reçoit une alerte APNs, enrichie par `iosApp/KikoNotificationService`, ou un push
  d'activité en direct (iOS 17.2+).

## 1. Apple (iPhone) : compte développeur payant, 99 $ par an

Sans ce compte, l'iPhone n'a ni notifications, ni widgets qui lisent les données de l'app, ni îlot dynamique.

1. developer.apple.com → Certificates, Identifiers & Profiles → **Identifiers** :
   - `app.ziko` avec **Push Notifications**, **App Groups** (`group.app.ziko`),
     **Communication Notifications** et **Time Sensitive Notifications** ;
   - `app.ziko.widgets` et `app.ziko.notifications` avec **App Groups** (`group.app.ziko`).
2. **Keys** → nouvelle clé avec **Apple Push Notifications service (APNs)**. Télécharge le fichier `.p8`
   (une seule fois possible), note le **Key ID** et ton **Team ID** (en haut à droite du portail).

## 2. Firebase (Android)

1. console.firebase.google.com → nouveau projet (Analytics inutile).
2. Ajoute une app **Android** avec le nom de paquet `com.nirmata.ziko` (l'`applicationId` ; l'iPhone garde `app.ziko`).
3. Paramètres du projet → Vos applications → recopie dans `androidApp/firebase.properties` :
   `app_id` (ID d'application), `api_key` (clé API Web), `project_id`, `sender_id` (numéro du projet).
   Ce sont des identifiants publics, ils peuvent être commités. Gitleaks risque de signaler la clé API :
   à toi de choisir entre une exception pour ce fichier ou des variables d'environnement
   `FIREBASE_APP_ID`, `FIREBASE_API_KEY`, `FIREBASE_PROJECT_ID`, `FIREBASE_SENDER_ID` dans la CI.
4. Paramètres du projet → **Comptes de service** → « Générer une nouvelle clé privée » : un fichier JSON.
   **Celui-là est secret.**

## 3. Supabase

1. Les migrations sont appliquées par la CI (« Déploiement de la base », voir le README à la racine), jamais collées
   dans le SQL Editor. Applique-les avant de déployer les fonctions.
2. SQL Editor, une seule fois **par projet** (test, puis production), avec l'URL de ce projet-là :
   ```sql
   select vault.create_secret('https://<projet>.supabase.co', 'project_url');
   ```
   (Le secret partagé entre la base et les fonctions, `push_secret`, est créé par la migration.)
3. Edge Functions → **Secrets** :
   | Nom | Valeur |
   | --- | --- |
   | `FCM_SERVICE_ACCOUNT` | le contenu entier du JSON de l'étape 2.4 |
   | `APNS_KEY` | le contenu du fichier `.p8` (lignes BEGIN/END comprises) |
   | `APNS_KEY_ID` | le Key ID |
   | `APNS_TEAM_ID` | le Team ID |
   | `BREVO_API_KEY` | la clé API de Brevo (étape 3.4) |
   | `LIVEKIT_URL` | l'adresse du projet LiveKit, `wss://….livekit.cloud` (section « Appels ») |
   | `LIVEKIT_API_KEY` | la clé d'API LiveKit (section « Appels ») |
   | `LIVEKIT_API_SECRET` | le secret qui va avec (section « Appels »). **Secret.** |
   | `ANTHROPIC_API_KEY` | clé de l'API Claude (section « Fonctions IA »). `ANTHROPIC_MODEL` et ses variantes sont facultatifs |
   | `SPEECHMATICS_API_KEY` | sous-titres des appels quand le téléphone ne sait pas transcrire |
   | `GOOGLE_VISION_API_KEY` | filtre de nudité des photos (section « Photos »). **Secret.** |
   | `DEEPL_API_KEY` ou `GOOGLE_TRANSLATE_API_KEY` | traduction (section « Traduction ») |
   | `APPLE_SIGNIN_KEY`, `APPLE_SIGNIN_KEY_ID` | clé `.p8` « Sign in with Apple » et son Key ID, pour révoquer l'accès à la suppression du compte |

   Les secrets des achats (`APPLE_*`, `GOOGLE_PLAY_*`, `PLAY_*`) sont dans `docs/ziko-plus-stores.md`.
4. E-mail aux comptes inactifs depuis 2 ans (prévenus 30 jours avant d'être supprimés) :
   - brevo.com → compte gratuit (300 e-mails par jour, service français, données en Europe) ;
   - Expéditeurs et domaines → ajoute le domaine `ziko.help` et vérifie-le (enregistrements DNS
     fournis par Brevo), puis l'expéditeur `contact@ziko.help` ;
   - SMTP & API → Clés API → nouvelle clé, à ranger dans le secret `BREVO_API_KEY` (étape 3).
     **Elle est secrète.**
   Sans cette clé, aucun e-mail ne part et aucun compte inactif n'est supprimé.
5. Déploie **toutes** les fonctions : onglet Actions de GitHub → « Déployer les fonctions Edge », en choisissant
   `staging` ou `production` (la production attend l'approbation). Une fusion sur `main` qui touche `supabase/functions/`
   les déploie aussi sur `staging`. Valeurs lues dans l'environnement GitHub : variable `SUPABASE_PROJECT_REF` et secret
   `SUPABASE_ACCESS_TOKEN`, les mêmes que pour la base. La liste complète est dans `.github/workflows/deploy-functions.yml` :
   une nouvelle fonction doit y être ajoutée.
   En local, pour une seule : `supabase functions deploy <nom> --no-verify-jwt`.

## Photos

```
photo (profil, couverture, publication, message) ──► fonction « photo-upload » ──► stockage
                                                      │  droit d'écrire et limite : reserve_photo()
                                                      └  contrôle et nettoyage : _shared/jpeg.ts
```

Aucune clé à créer. Une photo déposée directement dans le stockage est refusée, et la base n'accepte que les photos
passées par la fonction (migration `20270108000000_photo_uploads.sql`). La fonction refuse ce qui n'est pas un JPEG,
ce qui dépasse 2048 px de côté ou 5 Mo, et ne garde que l'image et son sens : ni position GPS, ni commentaire, ni
données collées à la fin. 60 photos par heure et par personne (`app_settings.limits` : `photos`). L'interrupteur
`photos` du tableau de bord coupe tous ces envois. 
### Filtre de nudité et de violence (Google Cloud Vision)

Les photos que les membres peuvent voir (profil, couverture, publications) sont analysées avant d'être rangées. **Les
photos des discussions ne partent jamais chez Google.** Une photo refusée n'est pas gardée.

1. console.cloud.google.com → le projet Firebase de Ziko → associe un compte de facturation (demandé même pour la part
   gratuite), puis active l'API « Cloud Vision API ».
2. API et services → Identifiants → nouvelle **clé d'API**, restreinte à « Cloud Vision API ». **Elle est secrète** :
   range-la seulement dans les secrets des fonctions Edge de Supabase, sous le nom `GOOGLE_VISION_API_KEY`.
3. Facturation → Budgets et alertes : crée une alerte, par sécurité.

Sans cette clé, le filtre est éteint et rien n'est envoyé. Plafond : 1 000 analyses par mois par défaut, la part
gratuite de Google ; au-delà, 1,50 $ les 1 000 (tarif lu le 31 décembre 2026). Pour le changer :

```sql
update public.app_settings set value = value || '{"photo_scans_month": 5000}' where key = 'limits';
```

Au plafond, ou si Google ne répond pas, les photos passent sans analyse, et la sonde « Analyse des photos » du tableau
de bord passe au rouge. Seuils dans `_shared/vision.ts` : nudité « probable » ou plus, violence « très probable ».

## Appels (LiveKit, CallKit, Telecom)

```
« Appeler » ──► start_call ──► push_outbox (call_ring) ──► push VoIP (iPhone, CallKit sonne)
                    │                                 └──► FCM prioritaire (Android, sonnerie plein écran)
                    └──► fonction « livekit-token » ──► salle LiveKit « call-<id> », micro (et caméra si la vidéo est ouverte)
```

1. cloud.livekit.io → nouveau projet (offre gratuite suffisante pour la bêta). Choisis une région en
   Europe si on te le propose. Settings → **API Keys** → nouvelle clé : note l'URL `wss://…`, la clé et
   le secret, et range-les dans les secrets des fonctions Edge (étape 3). On peut aussi héberger LiveKit
   soi-même plus tard : seules ces trois valeurs changent.
2. Apple : sur l'identifiant `app.ziko`, rien de plus à cocher (le push VoIP utilise la même clé `.p8`
   que les notifications). Sans compte Apple Developer, l'iPhone ne reçoit pas les appels, mais peut appeler.
3. Android : rien à faire de plus que Firebase (étape 2). Sur Android 14 et plus, la sonnerie plein
   écran demande l'autorisation « Notifications plein écran » ; sans elle, l'appel arrive en bannière.
4. Google Play demandera, à la publication, pourquoi l'app utilise `USE_FULL_SCREEN_INTENT` et un service
   au premier plan de type « appel téléphonique » : réponse, « appels audio entre partenaires ».

Règles (dans `supabase/migrations/20261122000000_calls.sql`) : on n'appelle que dans une discussion
acceptée, jamais quelqu'un qu'on a bloqué ; pas de sonnerie entre 22 h et 8 h chez l'autre, sauf pour un
appel prévu ensemble ; 10 appels par heure au plus ; sans réponse au bout de 45 secondes, l'appel est manqué.

Vidéo : un appel commence toujours en audio. Chacun allume sa caméra pendant l'appel, et l'image de l'autre
n'est téléchargée et affichée qu'après « Voir ». L'interrupteur `video` du tableau de bord (`video_open()`,
migration `20270103000000_video_calls.sql`) décide si le jeton ouvre la caméra ; il compte pour les appels qui
commencent. La vidéo consomme bien plus de données LiveKit que le son : surveiller le quota du projet.

## Salons vocaux (LiveKit, sous-titres Deepgram et TinyASR)

```
« Écouter » ──► join_salon ──► fonction « salon-token » ──► salle LiveKit « salon-<id> » (micro si sur scène)
                                                          └──► agent « salon-captions » ──► sous-titres
« Inviter sur scène » ──► invite_to_stage ──► answer_stage_invite ──► salon-token {sync} ──► micro donné
```

1. Même projet LiveKit que les appels (rien de plus à créer côté LiveKit Cloud).
2. Sous-titres : crée une clé sur console.deepgram.com, puis déploie l'agent avec la CLI `lk`
   (pas-à-pas dans `livekit/salon-captions/README.md`). Sans l'agent, les salons marchent sans sous-titres.
3. Fonction : `salon-token` est déployée avec les autres (`.github/workflows/deploy-functions.yml`).

Règles (dans `supabase/migrations/20261212000000_salons.sql`) : tout le monde écoute et peut monter sur
scène ; ouvrir un salon demande Ziko Plus ; 6 personnes sur scène, 200 dans la salle ; 10 salons par jour et
3 prévus au plus ; un salon s'arrête si l'animateur part ou disparaît 2 minutes, et au bout de 4 heures.
Les personnes qui suivent l'animateur ou ont demandé un rappel sont prévenues (`salon_live`, `salon_soon`).
Traductions des sous-titres : sur le téléphone seulement (un salon entier passerait vite le quota du serveur).

## Traduction (DeepL ou Google)

```
« Traduire » ──► téléphone (ML Kit sur Android, traduction d'Apple sur iOS 26+) ──► fini
                 └── langue absente, iOS ancien, web ──► fonction « translate » ──► DeepL ou Google
```

1. Crée une clé DeepL (deepl.com/pro-api ; l'offre gratuite donne une clé qui finit par `:fx`), ou à défaut
   une clé Google Cloud Translation (API « Cloud Translation » activée, clé restreinte à cette API).
2. Range-la dans les secrets du projet Supabase : `DEEPL_API_KEY` (prioritaire) ou `GOOGLE_TRANSLATE_API_KEY`.
   Sans clé, la fonction répond 503 et l'app ne traduit que sur le téléphone.
3. Fonction : `translate` est déployée avec les autres.

Quota (dans `supabase/migrations/20261213000000_translation_and_practice.sql`) : 20 000 caractères par jour
et par personne, 100 000 avec Ziko Plus (réglables dans `app_settings.limits` : `translate_chars_day`,
`plus_translate_chars_day`). Seul le nombre de caractères est gardé, jamais le texte.

## Fonctions IA (Claude) et transcription des appels

Toutes les fonctions qui demandent quelque chose à Claude passent par `_shared/claude.ts` et par le quota
`use_ai_quota` (migration `20261228000000_tighten_privileges.sql`) : les caractères comptent dans la limite de
traduction ci-dessus, et chaque demande compte aussi, quelle que soit sa taille (150 par jour, 3 000 avec Ziko
Plus ; `app_settings.limits` : `ai_requests_day`, `plus_ai_requests_day`).

Sous-titres d'un appel : le téléphone transcrit d'abord lui-même la voix de sa propriétaire ou de son
propriétaire (ML Kit sur Android, Apple Speech sur iPhone). S'il ne sait pas faire dans cette langue,
`call-transcribe-token` lui donne une clé Speechmatics de 5 minutes, qui ne sert qu'à ouvrir le flux. Il faut un
appel en cours et Ziko Plus pour l'un des deux ; 40 clés par jour et par personne (`transcription_keys_day`).
Rien de privé à l'autre (carnet, parcours, ville cachée) n'entre dans le vocabulaire envoyé.

## Surveillance (`monitor`)

Toutes les 5 minutes (`ziko-monitor`, pg_cron), la base mesure ce qu'elle voit seule (`measure_probes` : file
d'attente, envois, plantages, taille) et réveille `monitor`, qui appelle Auth, le stockage, le temps réel, LiveKit,
DeepL et ziko.help. `record_probe` range la mesure pour la page « État des services » du tableau de bord, ouvre un
incident en cas de panne et le ferme au retour à la normale. Personne n'est prévenu : pour cela, il faut une
surveillance extérieure. Sans `LIVEKIT_URL` ou `DEEPL_API_KEY`, la sonde reste « pas encore mesurée ».

## Données gardées

Le reste de l'app (profil, discussions, signalements, comptes) suit les mêmes règles : voir
`supabase/migrations/20261121010000_privacy.sql`.

- `push_devices` : un jeton par téléphone connecté, supprimé à la déconnexion, quand Apple ou Google le
  disent périmé, ou après 90 jours sans ouvrir l'app.
- `push_outbox` : le contenu d'une notification est effacé dès l'envoi. Il reste la nature et la date
  (pour la règle « une relance par jour » et pour ne pas répéter un texte), 30 jours au plus.
- `calls` : qui a appelé qui, quand, et l'issue (décroché, refusé, manqué), 30 jours au plus, puis effacé.
  Le son et l'image passent par LiveKit, chiffrés en transit, et ne sont jamais enregistrés. LiveKit ne reçoit que
  l'identifiant du compte, ni prénom ni e-mail. Les appels n'apparaissent pas dans l'historique
  « Récents » de l'iPhone, ni dans le journal d'appels d'Android.
- Aucune mesure des ouvertures, aucun outil d'analyse ou de publicité (Firebase sert seulement à l'envoi).
- Les textes passent par les serveurs de Google (Android) et d'Apple (iPhone), chiffrés en transit,
  comme pour toute app qui envoie des notifications.

## 4. Vérifier

- Android : installe l'APK de la CI, connecte-toi, accepte les notifications, puis demande à quelqu'un de t'écrire.
- Table `push_outbox` : chaque ligne a `sent_at` une fois partie ; `error` dit pourquoi un envoi a échoué.
- Table `push_devices` : un jeton par téléphone connecté.

## Tests

```sh
deno test --no-check supabase/functions/_shared      # textes, variantes, contenu des envois
# SQL : supabase/tests/notifications_scenario.sql, privacy_scenario.sql et calls_scenario.sql, sur une base locale
#       chargée avec les migrations
```
