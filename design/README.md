# Design de Ziko

Ce dossier rassemble le canvas du projet et les fichiers de design produits pendant la conception de l'app : design system, maquettes, explorations, logos et captures. Rien ici n'est compilé dans l'app. Le code reste la source de vérité pour le thème (`composeApp/src/commonMain/kotlin/app/kiko/ui/theme/`).

## Contenu

| Dossier | Ce qu'on y trouve |
| --- | --- |
| `canvas/` | Le canvas du projet, exporté le 9 décembre 2026, avec ses 6 pages : Projet, Design, Tech, Roadmap, Admin, Historique. Ouvrir `canvas/index.html` dans un navigateur. |
| `design-system/` | Jetons (`tokens.json`, `tokens.css`), planche d'aperçu, pictogrammes, fonds pixel art, ancienne mascotte Lézo. Voir son README. |
| `maquettes/` | Les maquettes validées, en HTML autonome : Ziko Plus et notifications, notifications avec la mascotte, rendu iOS 27 et Android 17, et l'accueil choisi. |
| `explorations/` | Pistes non retenues ou dépassées : directions visuelles, styles ludiques, duos de mascottes, axolotl, prototype et tablette Lézo, et les 4 pistes d'écran d'accueil (`explorations/accueil/`). |
| `logo/` | Pistes de logo A à D, propositions (avion, bulle, luciole, tarsier) et piste maki, avec leur script de génération. |
| `captures/` | Captures du design validé : Ziko Plus (37 écrans), notifications avec la mascotte, iOS 27 et Android 17, connexion Apple et Google, planches clair et sombre. |
| `play-store/` | Icône 512 px et bannière 1024 × 500 préparées pour la fiche Play Store. |

## Le canvas

`canvas/canvas.json` contient tout le tableau : les pages, l'ordre d'affichage et chaque élément (formes, textes, flèches, images, liens, la maquette interactive de l'accueil). Les images sont dans `canvas/images/`.

`canvas/index.html` est une vue en lecture seule, sans serveur : on change de page avec les onglets, on se déplace en glissant, et on zoome à la molette ou au pincement. Après une modification de `canvas.json`, on la régénère avec :

```sh
python3 design/canvas/build.py
```

Le canvas vivant reste sur claude.ai, où il s'édite à plusieurs. Cet export est une photo à une date donnée. Les liens vers les maquettes claude.ai ne s'ouvrent que pour les personnes qui y ont accès. L'adresse du dashboard admin a été retirée de l'export, puisque ce dépôt est public.

## Ce qui n'est pas ici

- **La police Allo** est déjà dans `composeApp/src/commonMain/composeResources/font/`.
- **Les captures du 20 novembre** (ancien design Kiko, thèmes clair et sombre) sont visibles en miniature sur la page Historique du canvas. Les fichiers en taille réelle restent dans le dossier du projet.
- **Les grandes explorations de logo** (animaux, loufoque) restent dans le dossier du projet, pour ne pas alourdir le dépôt.
- **Les captures du dashboard admin** sont sur la page Admin du canvas. Le reste appartient au dépôt du dashboard.
- **L'icône actuelle de l'app** (tête du gecko sur fond terracotta) est générée par `tools/design/app_icon.py`.
