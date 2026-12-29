package app.kiko.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.ui.theme.Kiko

/**
 * La place dont l'app dispose : toute la fenêtre, pas l'appareil. Une tablette en écran partagé
 * peut n'offrir que la largeur d'un téléphone, un pliant change de taille en route.
 */
data class KikoWindow(val width: Dp, val height: Dp) {
    /** Onglets dans un rail à gauche plutôt que dans la barre du bas. */
    val hasRail: Boolean get() = width >= MediumWidth

    /** Assez grand dans les deux sens : les feuilles du bas deviennent des fenêtres au centre. */
    val isTablet: Boolean get() = width >= MediumWidth && height >= MediumWidth

    /** Tablette couchée : assez large pour poser deux blocs côte à côte. */
    val isLandscapeTablet: Boolean get() = isTablet && width >= ExpandedWidth && width > height

    /** Téléphone couché : un titre et un bouton fixes ne laisseraient presque rien au formulaire. */
    val isShort: Boolean get() = height < ShortHeight

    /** Une bulle de message s'élargit avec la place, sans devenir une ligne trop longue à lire. */
    val bubbleMax: Dp get() = if (isLandscapeTablet) 420.dp else 290.dp
}

private val MediumWidth = 600.dp
private val ExpandedWidth = 840.dp
private val ShortHeight = 480.dp

/** La fenêtre de l'app ; sans [ProvideKikoWindow] (aperçus), celle d'un téléphone. */
val LocalKikoWindow = compositionLocalOf { KikoWindow(width = 412.dp, height = 900.dp) }

@Composable
fun ProvideKikoWindow(content: @Composable () -> Unit) {
    val size = LocalWindowInfo.current.containerDpSize
    CompositionLocalProvider(LocalKikoWindow provides KikoWindow(size.width, size.height), content = content)
}

/** Colonne centrée, bornée à [max] : à poser après le fond, qui reste sur toute la largeur. */
fun Modifier.kikoCentered(max: Dp = KikoReadingWidth): Modifier =
    fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = max).fillMaxWidth()

/**
 * Marges système d'un onglet qui défile. Avec le rail, rien ne flotte en bas : le contenu passe sous la
 * barre de gestes au lieu de s'arrêter net au-dessus, et la liste ajoute la marge à sa fin.
 */
@Composable
fun Modifier.kikoTabInsets(): Modifier =
    if (LocalKikoWindow.current.hasRail) {
        val sides = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        windowInsetsPadding(sides.union(WindowInsets.ime))
    } else {
        safeDrawingPadding()
    }

/**
 * Cadre des écrans à étapes (connexion, inscription). Sur tablette, un bloc centré dans les deux sens :
 * le bouton reste près du formulaire. Sur téléphone, tout l'écran.
 */
@Composable
fun Modifier.kikoFormFrame(): Modifier =
    if (LocalKikoWindow.current.isTablet) {
        wrapContentSize(Alignment.Center).sizeIn(maxWidth = 480.dp, maxHeight = 860.dp).fillMaxSize()
    } else {
        kikoCentered(480.dp)
    }

/**
 * Un écran à étapes : [header] en haut, [content] qui défile, [footer] (erreur, boutons) en bas.
 * Sur un téléphone couché, tout défile ensemble : les champs gardent la place, même clavier ouvert.
 */
@Composable
fun KikoFormPage(
    header: @Composable () -> Unit,
    footer: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val short = LocalKikoWindow.current.isShort
    val scroll = rememberScrollState()
    val page = Modifier.fillMaxSize().safeDrawingPadding().kikoFormFrame()
    Column(
        (if (short) page.verticalScroll(scroll) else page).padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        header()
        Column(
            (if (short) Modifier else Modifier.weight(1f).verticalScroll(scroll)).padding(top = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
        footer()
    }
}

/**
 * Une liste et ce qu'on y ouvre. Côte à côte quand il y a la place ; sinon l'un remplace l'autre.
 *
 * Le détail est toujours appelé au même endroit : plier ou tourner l'appareil ne lui fait rien perdre
 * (un brouillon, une position). [placeholder] occupe le panneau de droite tant que rien n'est ouvert.
 */
@Composable
fun KikoTwoPane(
    detailOpen: Boolean,
    list: @Composable BoxScope.(wide: Boolean) -> Unit,
    placeholder: @Composable BoxScope.() -> Unit,
    detail: @Composable BoxScope.(wide: Boolean) -> Unit,
    /** Une liste qui a plus à montrer (l'aperçu des messages) prend un peu de la place du détail. */
    roomyList: Boolean = false,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= KikoTwoPaneWidth
        val listWidth = listPaneWidth(maxWidth, roomyList)
        Row(Modifier.fillMaxSize()) {
            if (wide || !detailOpen) {
                val pane =
                    if (wide) {
                        Modifier
                            .width(listWidth)
                            .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                    } else {
                        Modifier.weight(1f)
                    }
                Box(pane.fillMaxHeight()) { list(wide) }
            }
            if (wide) KikoPaneDivider()
            val inset =
                if (wide) {
                    Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                } else {
                    Modifier
                }
            if (detailOpen) {
                Box(Modifier.weight(1f).fillMaxHeight().then(inset).clipToBounds()) { detail(wide) }
            } else if (wide) {
                Box(Modifier.weight(1f).fillMaxHeight().then(inset), contentAlignment = Alignment.Center) {
                    placeholder()
                }
            }
        }
    }
}

/** La largeur de la liste dans [total] ; le détail garde toujours la largeur d'un petit téléphone. */
internal fun listPaneWidth(total: Dp, roomy: Boolean): Dp =
    if (roomy) {
        (total * ROOMY_LIST_SHARE).coerceIn(RoomyListMin, RoomyListMax).coerceAtMost(total - DetailPaneMin)
    } else {
        (total * LIST_SHARE).coerceIn(ListPaneMin, ListPaneMax)
    }

/** Le filet entre deux panneaux. */
@Composable
fun KikoPaneDivider() {
    Box(Modifier.width(1.dp).fillMaxHeight().background(Kiko.colors.hair))
}

/** Le fond de la ligne ouverte à côté ; il dépasse un peu, pour ne pas coller à la photo. */
@Composable
fun kikoSelectedRow(selected: Boolean): Modifier {
    if (!selected) return Modifier
    val color = Kiko.colors.primaryLight
    return Modifier.drawBehind {
        val margin = 10.dp.toPx()
        drawRoundRect(
            color,
            topLeft = Offset(-margin, 0f),
            size = Size(size.width + 2 * margin, size.height),
            cornerRadius = CornerRadius(16.dp.toPx()),
        )
    }
}

/** Deux blocs l'un sous l'autre, ou côte à côte si [wide]. */
@Composable
fun KikoColumns(
    wide: Boolean,
    spacing: Dp,
    start: @Composable ColumnScope.() -> Unit,
    end: @Composable ColumnScope.() -> Unit,
) {
    val rows = Arrangement.spacedBy(spacing)
    if (wide) {
        Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.weight(1f), rows, content = start)
            Column(Modifier.weight(1f), rows, content = end)
        }
    } else {
        Column(verticalArrangement = rows) {
            start()
            end()
        }
    }
}

/** Largeur de contenu à partir de laquelle un onglet passe sur deux colonnes. */
val KikoTwoColumnsWidth = 840.dp

/** Largeur des onglets sur deux colonnes : au-delà, les lignes seraient trop longues. */
val KikoTwoColumnsMax = 1080.dp

/** Une tablette de 10 pouces debout (800 dp) garde 712 dp une fois le rail retiré. */
val KikoTwoPaneWidth = 680.dp

/** En dessous, un prénom, son badge et l'heure ne tiennent plus sur une ligne. */
private val ListPaneMin = 340.dp
private val ListPaneMax = 400.dp
private const val LIST_SHARE = 0.36f
private val RoomyListMin = 360.dp
private val RoomyListMax = 460.dp
private const val ROOMY_LIST_SHARE = 0.4f
private val DetailPaneMin = 340.dp
