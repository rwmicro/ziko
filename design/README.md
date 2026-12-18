# Design de Ziko

Ce dossier rassemble le canvas du projet et les fichiers de design produits pendant la conception de l'app : design system, maquettes, explorations, logos et captures. Rien ici n'est compilé dans l'app. Le code reste la source de vérité pour le thème (`composeApp/src/commonMain/kotlin/app/kiko/ui/theme/`).

## Contenu

| Dossier | Ce qu'on y trouve |
| --- | --- |
| `canvas/` | Le canvas du projet et son tableau de bord : 8 pages (Projet, Design, Tech, Roadmap, Admin, Historique, Design system, Logos & pistes), un HUD d'état, des statuts, un journal et un mode édition avec export. Ouvrir `canvas/index.html` dans un navigateur. |
| `design-system/` | Jetons (`tokens.json`, `tokens.css`), planche d'aperçu, pictogrammes, fonds pixel art, ancienne mascotte Lézo. Voir son README. |
| `maquettes/` | Les maquettes validées, en HTML autonome : Ziko Plus et notifications, notifications avec la mascotte, rendu iOS 27 et Android 17, et l'accueil choisi. |
| `explorations/` | Pistes non retenues ou dépassées : directions visuelles, styles ludiques, duos de mascottes, axolotl, prototype et tablette Lézo, et les 4 pistes d'écran d'accueil (`explorations/accueil/`). Les versions récentes fournies pour le canvas sont `tablette-lezo-v2.html` et `axo-entre-deux-v2.html`. |
| `logo/` | Pistes de logo A à D, propositions (avion, bulle, luciole, tarsier) et piste maki, avec leur script de génération. |
| `play-store/` | Icône 512 px et bannière 1024 × 500 préparées pour la fiche Play Store. |

Les captures du design validé et les catalogues sont intégrées au canvas (pages Design, Historique et Design system). Les fichiers en taille réelle restent dans le dossier du projet, pour ne pas alourdir le dépôt.

## Le canvas

`canvas/canvas.json` contient la photo exportée du tableau : les pages, l'ordre d'affichage et chaque élément (formes, textes, flèches, images, liens, la maquette interactive de l'accueil). Les images sont dans `canvas/images/`. C'est un export : un nouvel export depuis claude.ai remplace ce fichier.

Cinq fichiers séparés portent la couche vivante, pour ne pas être écrasés par un nouvel export :

| Fichier | Rôle |
| --- | --- |
| `canvas/layout.json` | Origine et couleur de chaque page dans le monde unique. C'est ce qui place Projet à gauche, Design à droite, Tech en dessous, etc. |
| `canvas/status.json` | État actuel : jalon, avancement estimé, blocages, prochaines actions, ressources et journal des décisions. |
| `canvas/annotations.json` | Statuts posés sur les éléments : `fait`, `en cours`, `à valider`, `plus tard`, `bloqué`, `ancien`. |
| `canvas/overrides.json` | Correctifs durables à l'export : liens locaux, pages Design system et Logos & pistes, éléments ajoutés (catalogues, mascotte, logos, mockups…). |
| `canvas/edits.json` | Modifications faites dans le mode Édition : éléments déplacés ou ajoutés, images, notes, statuts et suppressions. |

`canvas/index.html` est la vue interactive, sans serveur. Elle est générée à partir des six fichiers JSON. Après une modification :

```sh
python3 design/canvas/build.py
```

### Ce que fait la vue

- **Un seul monde.** Les 8 pages ne sont plus des diapositives : elles sont posées côte à côte, avec un cadre et un libellé colorés. Les onglets servent de caméra, et « Ensemble » recadre tout.
- **Un HUD d'état.** Le panneau de gauche répond à « où on en est » : jalon, avancement, blocages, prochaines actions, avancement par zone. Il se replie.
- **Des statuts visuels.** Une pastille et un filtre par état. Cliquer sur « Bloqué » éteint tout le reste et ne laisse que les points bloquants.
- **Une recherche.** `Ctrl/⌘ + K` ou `/` cherche dans tous les textes, titres et liens, puis ouvre le résultat sur la carte. En édition, le résultat est aussi sélectionné.
- **Une mini-carte.** En bas à droite, le plan permet de sauter d'une zone à l'autre.
- **Des liens locaux.** Les maquettes validées, le design system et les explorations s'ouvrent directement depuis le canvas, sans dépendre de claude.ai.
- **Un mode édition.** `E` ouvre l'inspecteur : sélectionner, déplacer, redimensionner, ajouter du texte, une forme, un lien, une image ou une note, dupliquer, changer l'ordre, le statut, annuler et rétablir. Les modifications sont conservées dans le navigateur, puis exportées en `edits.json` pour être fusionnées par `build.py`.
- **Une page Design system.** Catalogues clair et sombre, palette, typographie, espacements, 65 composants, 12 poses de Lézo, 8 fonds, 33 pictogrammes et les mockups Lézo sur tablette et entre-deux.
- **Une page Logos & pistes.** Les 4 pistes A–D, la piste maki, les 5 mascottes, les 2 assets Play Store, la ville pixel art et les 17 explorations d'interface, avec un lien vers chaque fichier source.
- **Trois niveaux de lecture.** À zoom arrière, seuls les titres, les grands chiffres et les statuts restent nets ; le détail apparaît en zoomant.
- **Un mode liste.** Sur mobile, le bouton `☰` ouvre une vue verticale des pages, avec leur état. C'est aussi un bon point d'entrée pour une revue rapide.
- **Un journal.** Le bouton `◷` liste les décisions datées, pas seulement les anciennes captures.
- **Un export imprimable.** Le bouton `⎙` imprime la vue d'ensemble sur une page A4 paysage ; choisir « Enregistrer au format PDF » dans la boîte d'impression pour obtenir un fichier. Le détail redevient net sur le papier, et la caméra reprend sa place ensuite.

### Raccourcis

| Touche | Action |
| --- | --- |
| Glisser | Se déplacer |
| Molette / pincement | Zoomer autour du curseur |
| `0` ou `F` | Tout voir |
| `1` – `8` | Cadrer Projet, Design, Tech, Roadmap, Admin, Historique, Design system ou Logos & pistes |
| `+` / `−` | Zoom avant / arrière |
| `Ctrl/⌘ + K` ou `/` | Chercher |
| `Ctrl/⌘ + P` | Imprimer la vue d'ensemble (PDF) |
| `E` | Entrer ou sortir du mode édition |
| `Suppr` | Supprimer l'élément sélectionné |
| `Ctrl/⌘ + D` | Dupliquer la sélection |
| `Ctrl/⌘ + Z` | Annuler (avec `Maj` : rétablir) |
| Flèches | Déplacer de 8 px (avec `Maj` : 1 px) |
| `?` | Aide |
| `Échap` | Fermer une fenêtre, désélectionner ou effacer le filtre |

### Mettre à jour

1. **État du projet** : modifier `canvas/status.json` (jalon, blocages, prochaines actions, journal).
2. **Statuts** : ajouter ou retirer des IDs dans `canvas/annotations.json`, ou passer par l'inspecteur du mode édition.
3. **Disposition** : déplacer une page dans `canvas/layout.json` avec son `origin`.
4. **Liens et ajouts** : corriger une adresse ou ajouter un élément dans `canvas/overrides.json`, pour que le prochain export ne l'efface pas.
5. **Édition visuelle** : ouvrir `canvas/index.html`, appuyer sur `E`, faire les changements, puis cliquer sur **Exporter** et déposer le `edits.json` téléchargé dans `canvas/`.
6. Régénérer : `python3 design/canvas/build.py`.

Le mode édition garde un brouillon dans le navigateur (`localStorage`). Le bouton **Exporter** produit un patch daté ; `build.py` l'applique après `overrides.json`, extrait les images `data:` dans `canvas/images/edits/` et réécrit `edits.json` avec des chemins locaux. `canvas.json` n'est jamais modifié.

Le canvas vivant reste sur claude.ai, où il s'édite à plusieurs. Cet export est une photo à une date donnée. Les liens vers les maquettes sont maintenant locaux ; seul le plan de déploiement DevSecOps pointe encore vers claude.ai, et ne s'ouvre que pour les personnes qui y ont accès. L'adresse du dashboard admin a été retirée de l'export, puisque ce dépôt est public.

## Ce qui n'est pas ici

- **La police Allo** est déjà dans `composeApp/src/commonMain/composeResources/font/`.
- **Les captures du 20 novembre** (ancien design Kiko, thèmes clair et sombre) sont visibles en miniature sur la page Historique du canvas. Les fichiers en taille réelle restent dans le dossier du projet.
- **Les grandes explorations de logo** (animaux, loufoque) restent dans le dossier du projet, pour ne pas alourdir le dépôt.
- **Les captures du dashboard admin** sont sur la page Admin du canvas. Le reste appartient au dépôt du dashboard.
- **L'icône actuelle de l'app** (« Nuages en relief » Soleil/Nuit + 4 variantes Plus) est intégrée directement en vectoriel Android (`androidApp/src/main/res/`) et `.appiconset` iOS (`iosApp/iosApp/Assets.xcassets/`).
- **Rôle du canvas vs tâches quotidiennes :** le canvas sert à suivre l'architecture produit, les maquettes, le design system, les jalons et le journal des décisions. Les compteurs techniques (migrations, fonctions Edge, workflows CI, suites de tests) sont mesurés automatiquement par `build.py` ; les bugs et micro-tâches quotidiennes vivent dans GitHub Issues. `design/canvas/index.html` est généré à la demande (`python3 design/canvas/build.py`) et publié en artefact par `.github/workflows/canvas-build.yml` sans être versionné.
