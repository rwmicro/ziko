# Version tablette

Une seule app pour téléphone et tablette. La mise en page suit la **place disponible** (la fenêtre), pas l'appareil : écran partagé, pliant et iPad en Split View compris. Les règles sont dans `composeApp/src/commonMain/kotlin/app/kiko/ui/components/KikoWindow.kt`.

| Place | Ce qui change |
| --- | --- |
| Fenêtre de 600 dp de large ou plus | Les onglets passent dans un rail à gauche |
| 600 dp dans les deux sens | Les feuilles du bas deviennent des fenêtres au centre |
| Contenu de 680 dp ou plus | Partenaires, Discussions et Réglages : la liste à gauche, ce qu'on ouvre à droite |
| Contenu de 840 dp ou plus | Carnet et Moi sur deux colonnes |
| Contenu de 960 dp ou plus | Communautés : les commentaires s'ouvrent à côté du fil |

« Contenu » : la largeur qui reste une fois le rail retiré.

## Pour un nouvel écran

- Une page simple : `KikoFullScreen`, déjà centrée et bornée.
- Un formulaire à étapes : `Modifier.kikoFormFrame()`.
- Une liste et son détail : `KikoTwoPane`. Le détail reste au même endroit dans l'arbre : tourner l'appareil ne perd ni brouillon ni position. À deux panneaux, le détail n'a pas de bouton retour.
- Un onglet qui défile : `Modifier.kikoTabInsets()` et `barSpace()` en bas, pour passer sous la barre de gestes.
- Une feuille : `SheetOverlay`, qui choisit seule entre le bas et le centre.
- Une saisie à ne pas perdre : ajouter sa route à `hidesRail` (`main/Routes.kt`), pour qu'un appui sur le rail ne la ferme pas.

## Vérifier

Dans l'aperçu web, redimensionner la fenêtre : 1280 × 800, 800 × 1280, 900 × 412 et 412 × 900.
