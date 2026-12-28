# Connexion avec Apple et Google

L'app propose trois façons de créer un compte ou de se connecter : Apple, Google et e-mail.
Les boutons sont sur « Crée ton compte » et sur « J'ai déjà un compte ».
L'app demande à Supabase quelles connexions sont activées et ne montre que celles-là : tant qu'Apple et Google
ne sont pas activés, il ne reste que l'e-mail. Une fois activés, ils apparaissent au lancement suivant, sans nouvelle version.

**Avant de publier sur l'App Store**, active Apple en même temps que Google : Apple refuse une app iPhone
qui propose Google sans une connexion équivalente (règle 4.8).

## Ce qui se passe, par plateforme

| | Apple | Google |
| --- | --- | --- |
| iPhone, iPad | Fenêtre native (Face ID), jeton envoyé à Supabase | Fenêtre de connexion intégrée (ASWebAuthenticationSession), retour sur `ziko://login` |
| Android | Onglet du navigateur (Custom Tabs), retour sur `ziko://login` | Fenêtre native du Gestionnaire d'identifiants si `kiko.googleWebClientId` est renseigné, sinon onglet du navigateur |
| Aperçu web | Redirection | Redirection |

Le retour par le navigateur utilise PKCE : seul un code à usage unique passe dans le lien, jamais les jetons.

## Données gardées

On ne demande au fournisseur que l'e-mail. Apple n'envoie pas le nom (on ne demande pas cette autorisation).
Google envoie toujours nom et photo : la migration `20261121020000_social_sign_in.sql` les efface à l'écriture,
dans `auth.users` comme dans `auth.identities`, à chaque connexion. Seuls restent l'e-mail, l'identifiant
du compte chez le fournisseur (`sub`) et l'émetteur (`iss`).

Le prénom et la date de naissance (18 ans minimum) sont demandés dans l'app, à l'étape « Faisons connaissance »,
puis enregistrés seulement dans le profil. Un compte Apple ou Google sans profil au bout de 30 jours est supprimé
par le ménage de nuit (voir `20261121010000_privacy.sql`).

## Mise en place, une fois

### Supabase (projet de test, puis de production)

1. Authentication > URL Configuration > Redirect URLs : ajouter `ziko://login`.
2. Authentication > Sign In / Providers > **Google** : activer, puis
   - Client IDs : l'ID client « Application Web » (en premier), puis l'ID client iOS s'il existe ;
   - Client Secret : le secret du client « Application Web » ;
   - laisser « Skip nonce check » décoché.
3. Authentication > Sign In / Providers > **Apple** : activer, puis
   - Client IDs : l'ID de services (par exemple `app.ziko.signin`), puis `app.ziko` (identifiant du bundle iOS) ;
   - Secret Key : le secret généré à partir de la clé `.p8` (Supabase explique comment ; il expire tous les 6 mois).

### Google Cloud (console.cloud.google.com > API et services > Identifiants)

1. Écran de consentement OAuth : nom « Ziko », portées `openid` et `email` seulement.
2. ID client **Application Web** : URI de redirection autorisée
   `https://<projet>.supabase.co/auth/v1/callback`. Son ID va dans `kiko.googleWebClientId`
   (gradle.properties en local, variable `GOOGLE_WEB_CLIENT_ID` de chaque environnement GitHub pour la publication). Ce n'est pas un secret.
3. ID client **Android** : paquet `com.nirmata.ziko`, empreinte SHA-1 de la clé de signature
   (debug : `./gradlew :androidApp:signingReport` ; production : celle de Google Play > Intégrité de l'app).
   Sans lui, la fenêtre native Google répond « aucun identifiant ».

### Apple (developer.apple.com, une fois le compte développeur créé)

1. Identifiers > `app.ziko` : cocher **Sign in with Apple**.
2. Identifiers > Services IDs : créer `app.ziko.signin`, cocher Sign in with Apple, domaine
   `<projet>.supabase.co`, URL de retour `https://<projet>.supabase.co/auth/v1/callback`.
   C'est lui qui sert pour Android et l'aperçu web.
3. Keys : créer une clé avec Sign in with Apple, télécharger le `.p8` (une seule fois) pour générer le secret.

L'app iOS déclare déjà la capacité (`com.apple.developer.applesignin` dans `iosApp/project.yml`).

## Essayer

- Android : avec `kiko.googleWebClientId` vide, les deux boutons ouvrent un onglet et reviennent dans l'app.
- iPhone : Apple ne marche que sur un appareil ou un simulateur connecté à un compte Apple, avec l'app signée.
- Une erreur « Cette méthode de connexion n'est pas encore activée » veut dire que le fournisseur
  n'est pas activé dans Supabase.

## Suppression de compte et Apple

Apple demande de révoquer son autorisation quand la personne supprime son compte (règle 5.1.1(v)). Sur iPhone, l'app
rouvre la fenêtre d'Apple au moment de supprimer et envoie le code reçu à `delete-account`, qui l'échange puis révoque
le jeton : rien n'est gardé dans la base. Si la fenêtre est fermée, un deuxième appui supprime sans révoquer.

À poser dans les secrets des fonctions Edge : `APPLE_SIGNIN_KEY` (contenu du `.p8` de l'étape 3 ci-dessus),
`APPLE_SIGNIN_KEY_ID` et `APNS_TEAM_ID`. Sans eux, le compte est supprimé mais l'accès reste listé chez Apple
(message « apple token not revoked » dans les journaux).

Limite : sur Android et sur le web, la révocation n'est pas faite. La personne peut retirer Ziko dans les réglages
de son compte Apple.
