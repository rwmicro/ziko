# Canvas Ziko

Vue interactive du projet, sans serveur : ouvrir `index.html` dans un navigateur.

## Générer la vue

```sh
python3 design/canvas/build.py
```

Le script lit six fichiers et écrit `index.html` :

| Fichier | À quoi il sert | À quel moment le modifier |
| --- | --- | --- |
| `canvas.json` | Photo exportée du canvas claude.ai : pages, éléments, images, liens. | Quand on réexporte le canvas vivant. |
| `layout.json` | Origine et couleur de chaque page dans le monde unique. | Quand on veut déplacer ou recolorer une page. |
| `status.json` | Jalons, avancement, blocages, prochaines actions, ressources, journal. | À chaque point d'étape. |
| `annotations.json` | Statut de chaque élément (fait, en cours, à valider, plus tard, bloqué, ancien). | Quand une maquette ou un chantier change d'état. |
| `overrides.json` | Liens locaux, pages ajoutées (Design system, Logos & pistes) et éléments hors export (catalogues, mascotte, logos…). | Quand une adresse change ou qu'un élément manque à l'export. |
| `edits.json` | Modifications visuelles du mode Édition : déplacements, ajouts, images, notes, statuts, suppressions. | En déposant le fichier exporté depuis le navigateur. |

`canvas.json` est un export : il ne faut pas y mettre d'informations durables, elles seraient perdues au prochain export. C'est le rôle des cinq autres fichiers.

## Déplacer une page

Dans `layout.json`, `origin` est ajouté aux coordonnées internes de la page :

```json
"p1": { "origin": [0, 0], "color": "#C8381A" }
```

Les coordonnées internes de `canvas.json` ne changent pas. Pour décaler une page de 300 px vers la droite et 200 px vers le bas, utiliser `[300, 200]`.

## Poser un statut

Dans `annotations.json`, ajouter l'ID de l'élément dans la bonne liste :

```json
"status": {
  "done":    ["e213", "e214"],
  "current": ["e344"],
  "blocked": ["e423", "e425"]
}
```

Les IDs sont ceux de `canvas.json` (`e45`, `e213`…). La légende (libellé et couleur) est dans le même fichier, sous `legend`.

## Liens et éléments ajoutés

`overrides.json` corrige l'export sans le modifier. `links` remplace l'adresse d'un élément existant :

```json
"links": {
  "e213": "../maquettes/ziko-plus-notifications.html"
}
```

`elements` ajoute un élément absent de l'export ; il est aussi ajouté à la fin de l'ordre d'affichage :

```json
"elements": {
  "e530": { "type": "link", "page": "p2", "x": 3324, "y": 1628, "title": "…", "href": "…" }
}
```

`pages` ajoute une page absente de l'export. C'est ainsi que sont construites les 7e et 8e pages, « Design system » et « Logos & pistes » :

```json
"pages": [
  { "id": "p7", "name": "Design system" },
  { "id": "p8", "name": "Logos & pistes" }
]
```

Les 170 éléments `ds-*` et les 103 éléments `lg-*` sont dans `elements`. Les catalogues et les captures de mockups sont dans `images/` ; les poses de Lézo, les fonds, les pictogrammes, les logos et les assets Play Store sont lus directement dans `../design-system/`, `../logo/` et `../play-store/`. Ainsi, un nouvel export de `canvas.json` ne casse ni les liens, ni ces pages.

## Mode édition

Le bouton `✎` (ou la touche `E`) ouvre l'inspecteur à droite. Tout se fait dans le navigateur, sans serveur :

- **Sélectionner** : cliquer un élément. `Échap` désélectionne.
- **Déplacer** : glisser, ou utiliser les flèches (8 px, `Maj` pour 1 px). L'aimantation se fait sur une grille de 8 px.
- **Redimensionner** : les 8 poignées du cadre. `Maj` désactive l'arrondi.
- **Ajouter** : texte, forme, lien, image ou note, au centre de la vue. Une image lue depuis le disque est d'abord stockée en `data:`.
- **Organiser** : dupliquer (`Ctrl/⌘ + D`), mettre devant ou derrière, supprimer (`Suppr`).
- **Inspecter** : position, taille, texte, couleur, forme, source d'image, adresse de lien et statut.
- **Annoter** : une note s'accroche à un élément ou à un point de la page ; l'épingle reste visible en lecture.
- **Annuler** : `Ctrl/⌘ + Z`, rétablir avec `Maj`. L'historique vit le temps de la session.
- **Sauvegarder** : le brouillon est écrit dans `localStorage` à chaque changement.

Le bouton **Exporter** télécharge `edits.json`. Le déposer dans `canvas/` puis relancer `build.py` : la couche est fusionnée après `overrides.json`, les images `data:` sont extraites dans `images/edits/` avec un nom fondé sur leur empreinte, et `edits.json` est réécrit avec des chemins locaux. **Réinitialiser** efface le brouillon local sans toucher au fichier. **Importer** permet de recharger un `edits.json` existant.

Structure de `edits.json` :

```json
{
  "ts": 1760000000000,
  "updated": "2026-12-11",
  "elements": {
    "e42": { "x": 120, "y": 340 },
    "ed-abc-1": { "type": "text", "page": "p1", "x": 10, "y": 20, "text": "Nouveau", "size": "body", "wrap": 320 }
  },
  "removed": ["e7"],
  "statuses": { "e42": "review" },
  "notes": [
    { "id": "note-abc", "page": "p1", "x": 5, "y": 5, "element": "e42", "text": "À revoir", "date": "2026-12-11" }
  ],
  "order": ["e42", "ed-abc-1"]
}
```

Un patch d'élément ne contient que les clés modifiées ; `build.py` les applique à l'élément de base. `removed` ne liste que des éléments de l'export (supprimer un ajout le retire simplement de `elements`). `order` n'est écrit que si l'ordre d'affichage a changé.

Le brouillon local est prioritaire sur le fichier tant que son horodatage `ts` est plus récent. Après un build, si un ancien brouillon traîne dans le navigateur, il suffit de cliquer sur **Réinitialiser** pour repartir de `edits.json`.

## La page Design system

Elle rassemble les catalogues clair et sombre, la palette, la typographie, les espacements, les 65 composants, les 12 poses de Lézo, les 8 fonds, les 33 pictogrammes et les mockups Lézo sur tablette et entre-deux. Les liens ouvrent les fichiers sources : `tokens.json`, `tokens.css`, `apercu.html`, les dossiers d'assets et les maquettes.

## La page Logos & pistes

Elle raconte l'identité visuelle : les 4 pistes A–D, la piste maki, les 5 mascottes (maki, avion, bulle, luciole, tarsier), les 2 assets Play Store, l'illustration `city.svg` et les 17 explorations d'interface. Chaque aperçu ouvre le fichier source correspondant, dans `logo/`, `play-store/`, `design-system/illustrations/` ou `explorations/`.

## Journal

`status.json` contient une liste `journal` de décisions datées. C'est la mémoire du projet : une ligne par décision, avec la date et la raison. Le bouton `◷` de la vue l'affiche.

## Imprimer

Le bouton `⎙` (ou `Ctrl/⌘ + P`) imprime la vue d'ensemble en A4 paysage. Dans la boîte d'impression, choisir « Enregistrer au format PDF » pour obtenir un fichier à partager. Le texte reprend sa netteté sur le papier et la caméra revient à sa position après l'impression.

## Raccourcis

Voir la fenêtre `?` dans la vue. Les principaux : `0` pour tout voir, `1` à `8` pour cadrer une page, `Ctrl/⌘ + K` pour chercher, `E` pour éditer, `Échap` pour fermer ou désélectionner.
