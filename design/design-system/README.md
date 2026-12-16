# Design system Kiko

Référence du design system de l'app Kiko, extraite du code (`composeApp/src/commonMain/kotlin/app/kiko/ui/`, branche `feat/chat-extras`, PR #16, qui inclut la PR #15) et de la maquette source `design/prototype-lezo.html`.

Le code reste la source de vérité : si le thème change dans l'app, ce dossier doit être régénéré.

## Contenu du dossier

| Fichier ou dossier | Rôle |
| --- | --- |
| `tokens.json` | Tous les jetons (couleurs clair/sombre, typo, espacements, arrondis, relief), format W3C Design Tokens |
| `tokens.css` | Les mêmes jetons en variables CSS (`--kiko-*`), thème sombre automatique, classes de typo et de relief |
| `apercu.html` | Planche visuelle (ouvrir dans un navigateur, à côté de `tokens.css`) |
| `apercu.png` | Capture de cette planche |
| `polices/` | Police Allo (licence SIL OFL 1.1) : les fichiers sont dans `composeApp/src/commonMain/composeResources/font/`, pas recopiés ici |
| `icones/` | 33 pictogrammes SVG (trait 1,9 sur grille 24, teinte `currentColor`) |
| `mascotte/` | Lézo, la mascotte, en 12 poses SVG |
| `illustrations/` | Ville en pixel art (SVG) |
| `fonds/` | Fonds pixel art du chat (ciel aube / jour / crépuscule / nuit, plage, forêt, lagon, sakura) |
| `catalogue-clair.png`, `catalogue-sombre.png` | Écran « Design system » de l'app, en entier |

Les captures de toutes les pages de l'app sont visibles dans le canvas (`../canvas/index.html`, pages Design et Historique) ; les fichiers en taille réelle restent dans le dossier du projet.

## Principes

- **Chaleureux et ludique** : fond papier crème, encre brun chaud, orange vif comme couleur de marque.
- **Relief** : les éléments cliquables ont une tranche pleine dessous (le `box-shadow: 0 4px 0` des maquettes, ×1,39 = 5,5 dp). On les enfonce à l'appui.
- **Échelle maquette → app** : les maquettes dessinent un téléphone de 280 px ; l'app est à 390 dp, soit un facteur 1,39 sur toutes les tailles.
- **Clair et sombre** : chaque couleur a sa version sombre ; l'app suit le réglage du système.
- **Mascotte** : Lézo (la mascotte verte, nommée « axo » dans la maquette et le code) donne les conseils, les états vides et les encouragements.

## Couleurs

| Jeton | Clair | Sombre | Usage |
| --- | --- | --- | --- |
| `paper` | `#FFF9EC` | `#17120F` | Fond des écrans |
| `tint` | `#F6EEDD` | `#221A15` | Fond teinté, champs secondaires |
| `hair` | `#E9DFCB` | `#3A2E26` | Filets, bordures, tranches neutres |
| `surface` | `#FFFFFF` | `#221A15` | Cartes, boutons blancs, champs |
| `ink` | `#2A1F1A` | `#F6EEE2` | Texte principal |
| `mid` | `#6E6259` | `#B8AA9B` | Texte secondaire |
| `soft` | `#7D7166` | `#9A8B7D` | Texte tertiaire, placeholders |
| `primary` | `#C8381A` | `#F2542D` | Marque, actions principales (contraste AA sur le crème) |
| `primaryEdge` | `#A82C0E` | `#8E2A12` | Tranche sous les boutons primaires |
| `primaryDark` | `#A82C0E` | `#FFA98F` | Texte sur `primaryLight` |
| `primaryLight` | `#FFE4D6` | `#4A1F12` | Encart primaire, filtre actif |
| `primaryLightEdge` | `#FFCDB8` | `#6B2C18` | Bordure des encarts primaires |
| `apricot` | `#F59B4B` | `#F59B4B` | Compteurs non lus, séries |
| `apricotDark` | `#B9661A` | `#F7B679` | Texte abricot |
| `apricotLight` | `#FFF0DF` | `#3A2614` | Fond abricot |
| `sun` | `#F6B93B` | `#F6B93B` | Bouton « Saluer », étape en cours |
| `sunEdge` | `#C98A12` | `#A87410` | Tranche sous `sun` |
| `sunLight` | `#FFEFC2` | `#3A3015` | Carte d'appel |
| `sunInk` | `#7A5A00` | `#F6D27A` | Texte sur `sunLight` |
| `ok` | `#0E9594` | `#2BB8B5` | En ligne, succès, interrupteur actif |
| `okLight` | `#D9F1EF` | `#0F3534` | Étiquette « intérêt commun » |
| `okInk` | `#0A5E5D` | `#8FE0DD` | Mot corrigé surligné |
| `error` | `#C81E5A` | `#F0628F` | Erreurs, signaler, bloquer |
| `errorLight` | `#FBE1EA` | `#3D1424` | Fond erreur |
| `glass` | `#FFFAF0` à 92 % | `#221A15` à 92 % | Barre d'onglets flottante |

Avatars sans photo : `#F59B4B`, `#0E9594`, `#DD3F1A`, `#C98A12`, `#8C5A9E`, `#3F7CAC`.
Pastille d'heure chez le partenaire : aube `#FFA36B`, jour `#5DB5E8`, crépuscule `#F0764F`.

## Typographie

Police **Allo** (Josh Puckett, dérivée d'Inter, SIL OFL 1.1), en deux familles : *Allo Text* (ROND 50) pour le texte, *Allo Round* (ROND 100) pour les titres.

| Style | Famille | Graisse | Taille / interligne | Usage |
| --- | --- | --- | --- | --- |
| `display` | Round | 900 | 30,5 / 34, −0,02 em | Grand titre d'accueil |
| `title` | Round | 900 | 28 / 31, −0,02 em | Titre d'écran, de feuille |
| `titleSmall` | Round | 800 | 24 / 28, −0,01 em | Titre de carte, d'état vide |
| `name` | Text | 700 | 18 / 23 | Prénom dans une liste |
| `body` / `bodyStrong` | Text | 500 / 700 | 16 / 22 | Texte courant |
| `caption` / `captionStrong` | Text | 500 / 700 | 14,5 / 19 | Texte secondaire |
| `micro` | Text | 600 | 13 / 17 | Heure, compteur |
| `label` | Text | 800 | 13 / 17, +0,06 em, CAPITALES | Étiquette de section |
| `button` | Text | 800 | 16,5 / 20, +0,06 em, CAPITALES | Boutons |
| `buttonSmall` | Text | 800 | 14 / 17, +0,06 em, CAPITALES | Petits boutons |
| `tab` | Text | 800 | 14,5 / 18, +0,05 em, CAPITALES | Onglets du haut |

## Espacements, arrondis, relief

- **Espacements** (grille de 4) : `xxs` 4, `xs` 6, `s` 8, `m` 12, `l` 16, `xl` 24, `xxl` 32. Marge latérale d'écran : 20.
- **Arrondis** : `xs` 8, `s` 12, `m` 16, `l` 20, `xl` 28, `pill` 50 %.
- **Relief** : tranche 5,5 dp (gros éléments) ou 4 dp (petits) ; filet des éléments en relief 2,75 dp ; filet fin 2 dp.
- **Boutons** : 58 dp de haut (grand), 43 dp (petit).

## Composants

Tous dans `composeApp/src/commonMain/kotlin/app/kiko/ui/components/`, préfixés `Kiko`. Visibles dans l'écran « Voir le design system » de l'app (`ui/catalog/DesignCatalog.kt`).

| Fichier | Composants |
| --- | --- |
| `Buttons.kt` | `KikoButton` (styles Primary, White, Soft, Sun, Ink ; tailles Large, Small), `KikoLinkButton`, `KikoIconButton`, `KikoFab` |
| `Inputs.kt` | `KikoTextField` (aide, erreur, focus primaire), `KikoSearchField`, `KikoCheckRow`, `KikoSwitch`, `KikoToggleRow` |
| `Choices.kt` | `KikoPill`, `KikoTag` (Neutral, Ok, Sun), `KikoLevelBadge` (A1…C1), `KikoNativeBadge`, `KikoChip`, `KikoFilterChips`, `KikoOption`, `KikoRadioOption`, `KikoLevelPicker`, `KikoSegmentedControl`, `KikoSlotOption` |
| `Identity.kt` | `KikoAvatar` (rond ou arrondi), `KikoAvatarPair`, `KikoVerifiedBadge`, `KikoOnlineDot` |
| `Surfaces.kt` | `KikoCard`, `KikoSectionLabel`, `KikoScreenTitle`, `KikoTip`, `KikoQuestionOfDay`, `KikoEmptyState`, `KikoToast`, `KikoSheet` |
| `Rows.kt` | `KikoDivider`, `KikoPartnerRow`, `KikoConversationRow`, `KikoCountBadge`, `KikoMenuRow`, `KikoStreakRow`, `KikoLanguageProgress`, `KikoProgressBar`, `KikoNotificationRow`, `KikoPostCard`, `KikoTimeOfDay` |
| `Lists.kt` | `KikoFlag`, `KikoSelectRow`, `KikoStepList`, `KikoMascotNote`, `KikoCorrectionChip`, `KikoMascot` (Smile, Yay) |
| `Navigation.kt` | `KikoTopTabs`, `KikoBottomBar` (5 onglets flottants : Partenaires, Discussions, Fil, Défis, Moi), `KikoStepProgress`, `KikoStepHeader`, `KikoTopBar`, `KikoWeekStreak` |
| `Chat.kt` | `KikoChatHeader`, `KikoMessageBubble`, `KikoDayLabel`, `KikoTypingIndicator`, `KikoCorrectionCard`, `KikoChatRequestCard`, `KikoChatInput` |
| `ChatMedia.kt` | `KikoPhotoBubble`, `KikoVoiceBubble`, `KikoCallCard`, `KikoRecordingBar`, `KikoWordChip` |
| `KikoIcons.kt` | Pictogrammes : Back, Partners, Chat, Feed, Trophy, Me, Search, Filter, Flame, Wave, Send, Mic, Phone, Notebook, Bell, Settings, Close, More, Check, Chevron, Plus, Photo, Flag, Block, Pencil, Palette, Play, Pause, Stop, Trash |

## Mascotte et pixel art

- **Lézo** : `mascotte/lezo-sourire.svg` (pose par défaut), `lezo-joie`, `lezo-prof`, `lezo-dodo`, et les poses illustrées `lezo-coucou`, `lezo-saut`, `lezo-reflechit`, `lezo-lit`, `lezo-micro`, `lezo-coeur`, `lezo-mur`. `lezo-corps-base` est le corps seul, sans visage.
- **Fonds du chat** (`fonds/`) : le fond « Son ciel » suit l'heure chez le partenaire (aube, jour, crépuscule, nuit) ; les autres fonds au choix sont plage, forêt, lagon et sakura. Le fond choisi est vu des deux côtés.
- Dans l'app, les pictogrammes et la mascotte sont convertis en `ImageVector` par `tools/design/svg2kt.py`.

## Utilisation

- **Web / maquettes HTML** : `<link rel="stylesheet" href="tokens.css">`, puis `var(--kiko-primary)`, classes `.kiko-title`, `.kiko-relief-primary`…
- **Figma ou autre outil** : importer `tokens.json` (plugin Tokens Studio ou équivalent W3C).
- **App Compose** : passer par `Kiko.colors.*`, `Kiko.type.*`, `KikoSpace`, `KikoRadius`, `KikoDepth`.
