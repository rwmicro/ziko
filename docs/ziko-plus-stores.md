# Ziko Plus : App Store, Google Play et vérification des achats

Les achats passent par le magasin de la plateforme : StoreKit 2 sur iPhone
(`iosApp/iosApp/KikoStore.swift`), Google Play Billing sur Android
(`androidApp/.../store/PlayStore.kt`). Le magasin encaisse ; la fonction Supabase `plus`
relit ensuite chaque achat chez Apple ou Google, avec ses propres clés, avant d'ouvrir Plus
dans la base (`20261203000000_plus_and_freezes.sql`). L'app ne décide jamais seule
qu'une personne est membre, et aucune clé n'est livrée dans l'app ni dans le dépôt.

## Ce qui se passe

1. La personne choisit une formule. L'app ouvre la fenêtre du magasin avec l'identifiant du
   compte Ziko attaché à l'achat (`appAccountToken` chez Apple, `obfuscatedAccountId` chez Google).
2. Le magasin rend une transaction (iPhone) ou un jeton d'achat (Android). L'app l'envoie à `plus`.
3. `plus` relit l'achat chez le magasin, vérifie l'app et le compte, puis l'enregistre
   (`plus_record_subscription`). Sur Android, elle confirme l'achat (`acknowledge`) ; sans cette
   confirmation, Google rembourse au bout de trois jours.
4. L'app relit l'état (`my_plus`). Sur iPhone, la transaction est close seulement à ce moment-là :
   si l'app est coupée entre-temps, StoreKit la redonne au lancement suivant.
5. Renouvellement, résiliation, remboursement, délai de grâce : Apple et Google préviennent `plus`
   (notifications serveur). Une notification n'est qu'un signal : l'état est toujours relu chez le magasin.

Pause et résiliation se font dans la gestion des abonnements du magasin (Apple et Google l'exigent) :
les boutons de l'app l'ouvrent. Apple ne propose pas de pause ; sur iPhone, le bouton mène à la résiliation.

Un cadeau (1 ou 3 mois) est un achat unique. Il s'applique tout de suite, ou, si la personne paie déjà
son abonnement, il est mis de côté et prend le relais quand l'abonnement s'arrête.
Duo : le ou la titulaire invite un partenaire de discussion, qui a Plus tant que l'abonnement Duo tient.

## Les produits (mêmes identifiants dans les deux magasins)

| Identifiant | Type | Contenu |
| --- | --- | --- |
| `app.ziko.plus.yearly` | Abonnement, 1 an | Essai gratuit de 7 jours |
| `app.ziko.plus.monthly` | Abonnement, 1 mois | Essai gratuit de 7 jours |
| `app.ziko.plus.duo` | Abonnement, 1 an | Deux comptes |
| `app.ziko.plus.gift.1m` | Achat unique, consommable | 1 mois offert |
| `app.ziko.plus.gift.3m` | Achat unique, consommable | 3 mois offerts |

Les prix affichés dans l'app viennent du magasin (devise et taxes de la personne) ; les prix des
maquettes (35,88 €, 5,99 €, 53,88 €, 4,99 €, 12,99 €) sont à reprendre dans les deux consoles.

## Mise en place, une fois

### App Store Connect

1. Accords, taxes et activités : signer l'accord « Apps payantes » et renseigner banque et fiscalité
   (sans cela, aucun produit n'est renvoyé à l'app).
2. App `app.ziko` > Monétisation > **Abonnements** : créer un groupe « Ziko Plus », puis les trois
   abonnements `app.ziko.plus.yearly`, `app.ziko.plus.monthly`, `app.ziko.plus.duo` dans ce groupe
   (un même groupe permet de changer de formule sans double paiement).
   Pour l'annuel et le mensuel : Offre de lancement > **Essai gratuit**, 1 semaine.
3. Monétisation > **Achats intégrés** : créer `app.ziko.plus.gift.1m` et `app.ziko.plus.gift.3m`,
   type « Consommable ».
4. Utilisateurs et accès > Intégrations > **Achats intégrés** : générer une clé. Noter son ID de clé
   et l'ID de l'émetteur (Issuer ID), télécharger le fichier `.p8` (une seule fois possible).
5. App > Informations sur l'app > **Notifications du serveur App Store** : version 2, URL
   `https://<projet>.supabase.co/functions/v1/plus/apple`, pour la production et le bac à sable.
6. Comptes de test : Utilisateurs et accès > Bac à sable. Les achats faits depuis Xcode ou TestFlight
   passent par le bac à sable ; `plus` le reconnaît toute seule.

### Google Play Console

1. Profil de paiement : le relier au compte de développeur (Paramètres > Profil de paiement).
2. App `com.nirmata.ziko` > Monétiser > Produits > **Abonnements** : créer `app.ziko.plus.yearly` (forfait de
   base annuel, renouvellement automatique), `app.ziko.plus.monthly` (mensuel), `app.ziko.plus.duo` (annuel).
   Pour l'annuel et le mensuel, ajouter une offre « Essai gratuit » de 7 jours, éligibilité « Nouveaux clients ».
3. Monétiser > Produits > **Produits intégrés** : `app.ziko.plus.gift.1m` et `app.ziko.plus.gift.3m`.
4. Google Cloud (même projet que la Play Console, ou un projet relié) : activer l'API
   **Google Play Android Developer**, créer un compte de service et télécharger sa clé JSON.
5. Play Console > Utilisateurs et autorisations : inviter l'adresse du compte de service avec
   « Afficher les données financières » et « Gérer les commandes et les abonnements ».
6. Notifications en temps réel : créer un sujet Pub/Sub (par exemple `ziko-play`), donner le rôle
   « Éditeur Pub/Sub » à `google-play-developer-notifications@system.gserviceaccount.com`, puis un
   abonnement **push** vers `https://<projet>.supabase.co/functions/v1/plus/google`, avec
   **« Activer l'authentification »** coché : choisir un compte de service dédié (par exemple
   `rtdn-push@<projet-gcp>.iam.gserviceaccount.com`, sans aucun rôle) et laisser l'audience vide (Google
   met alors l'URL du point de terminaison). Pub/Sub envoie un jeton OIDC signé par Google que `plus`
   vérifie : aucun secret ne passe dans l'URL, donc aucun dans les journaux.
   Dans la Play Console > Monétiser > Configuration de la monétisation, renseigner le nom du sujet.
7. Testeurs de licence (Paramètres > Test de licence) : leurs achats ne sont pas facturés et les
   abonnements se renouvellent en quelques minutes.

### Secrets Supabase (Edge Functions > Secrets, ou `supabase secrets set`)

| Secret | Valeur |
| --- | --- |
| `APPLE_ISSUER_ID` | Issuer ID de l'étape 4 d'App Store Connect |
| `APPLE_KEY_ID` | ID de la clé « Achats intégrés » |
| `APPLE_PRIVATE_KEY` | Contenu du fichier `.p8`, en entier |
| `APPLE_BUNDLE_ID` | `app.ziko` |
| `GOOGLE_PLAY_SERVICE_ACCOUNT` | Contenu du fichier JSON du compte de service, en entier |
| `PLAY_PACKAGE_NAME` | `com.nirmata.ziko` |
| `PLAY_RTDN_AUDIENCE` | L'URL exacte du point de terminaison : `https://<projet>.supabase.co/functions/v1/plus/google` |
| `PLAY_RTDN_SERVICE_ACCOUNT` | L'adresse du compte de service choisi dans l'abonnement push |
| `PLAY_RTDN_SECRET` | Ancien mode, à supprimer une fois les deux lignes ci-dessus en place : chaîne reprise dans l'URL (`?secret=`). Ignorée dès que `PLAY_RTDN_AUDIENCE` est défini |

Sans ces secrets, `plus` répond « store not configured » et l'app affiche « Les achats ne sont pas
encore ouverts ». La fonction est déployée par `deploy-functions.yml` avec les autres.

## Réglages côté base

Les limites se changent dans le tableau de bord (réglage `limits`), sans nouvelle version de l'app :

- `free_greetings` : saluts par jour sans Plus (10), remis à zéro à 8 h chez la personne ;
- `free_freezes` et `plus_freezes` : gels de série par mois (1 et 3) ;
- `requests` : garde-fou anti-spam pour tout le monde, membres compris (30 par 24 h).

## Vérifier avant la sortie

- iPhone : un achat en bac à sable ouvre Plus ; « Restaurer » le retrouve après réinstallation ;
  le même identifiant Apple sur un autre compte Ziko est refusé (« Cet achat appartient à un autre compte »).
- Android : un testeur de licence achète, l'abonnement apparaît « Confirmé » dans la Play Console ;
  une résiliation dans Play arrive dans `subscriptions` (colonne `renews` à false) en moins d'une minute.
- Un cadeau à un partenaire lui ouvre Plus ; un cadeau rejoué (même reçu) n'est compté qu'une fois.
