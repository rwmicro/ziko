package app.kiko.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.ui.components.LocalKikoWindow

private val PhoneLook = WelcomeLook(38f, 17f, pairTop = 20.dp, actionsTop = 32.dp)

/** Petit téléphone ou petite tablette couchée : tout tient sans faire défiler jusqu'à « Commencer ». */
private val CompactLook = WelcomeLook(33f, 16f, pairTop = 14.dp, actionsTop = 18.dp)
private val PortraitLook =
    WelcomeLook(48f, 18.3f, pairTop = 25.dp, actionsTop = 33.dp, scale = 1.2f, designWidth = 560.dp)
private val LandscapeLook =
    WelcomeLook(43f, 18.3f, pairTop = 25.dp, actionsTop = 33.dp, scale = 1.2f, designWidth = 500.dp)

private val CompactHeight = 720.dp
private val ShortLandscape = 580.dp
private val ColumnGap = 64.dp

/**
 * La place de la scène ([hero]) et du texte ([copy]) : l'un sous l'autre sur téléphone et tablette debout, côte à
 * côte sur tablette couchée. [copy] reçoit ses tailles, et le facteur qui rétrécit le titre sur un écran étroit.
 */
@Composable
internal fun WelcomeLayout(
    modifier: Modifier,
    hero: @Composable (Modifier) -> Unit,
    copy: @Composable ColumnScope.(look: WelcomeLook, shrink: Float) -> Unit,
) {
    val window = LocalKikoWindow.current
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val viewport = maxHeight
        if (window.isLandscapeTablet) {
            val row = minOf(maxWidth, 1064.dp)
            Row(
                Modifier.widthIn(max = row),
                horizontalArrangement = Arrangement.spacedBy(ColumnGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                hero(Modifier.weight(1f).aspectRatio(HeroWidth / HeroHeight))
                val side = Modifier.weight(1f).verticalScroll(rememberScrollState())
                val look = if (viewport < ShortLandscape) CompactLook else LandscapeLook
                Copy(look, (row - ColumnGap) / 2, side, copy)
            }
        } else {
            val width = minOf(maxWidth, 560.dp)
            val column = Modifier.widthIn(max = width).verticalScroll(rememberScrollState())
            if (window.isTablet) {
                FillAbove(viewport, 150.dp..427.dp, 40.dp, column) {
                    hero(Modifier)
                    Copy(PortraitLook, width, Modifier, copy)
                }
            } else {
                val compact = viewport < CompactHeight
                FillAbove(viewport, 150.dp..HeroHeight * 1.4f, if (compact) 16.dp else 24.dp, column) {
                    hero(Modifier.padding(top = if (compact) 6.dp else 14.dp))
                    Copy(if (compact) CompactLook else PhoneLook, width, Modifier, copy)
                }
            }
        }
    }
}

/** Tailles et espaces du texte. [scale] agrandit tout d'un bloc sur tablette, boutons compris. */
internal class WelcomeLook(
    val headline: Float,
    val lead: Float,
    val pairTop: Dp,
    val actionsTop: Dp,
    val scale: Float = 1f,
    /** Largeur pour laquelle le titre est prévu : plus étroit, il rétrécit au lieu de couper autrement. */
    val designWidth: Dp = 364.dp,
)

@Composable
private fun Copy(
    look: WelcomeLook,
    width: Dp,
    modifier: Modifier,
    copy: @Composable ColumnScope.(WelcomeLook, Float) -> Unit,
) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density * look.scale, density.fontScale)) {
        Column(modifier) { copy(look, (width / look.designWidth).coerceAtMost(1f)) }
    }
}

/**
 * Deux blocs l'un sous l'autre : le second prend sa hauteur, le premier ce qu'il reste de [viewport], dans les
 * limites de [top]. Sur un écran trop court, l'ensemble dépasse et défile.
 */
@Composable
private fun FillAbove(
    viewport: Dp,
    top: ClosedRange<Dp>,
    gap: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier) { (above, below), constraints ->
        val width = constraints.maxWidth
        val bottom = below.measure(Constraints(minWidth = width, maxWidth = width))
        val left = viewport.roundToPx() - gap.roundToPx() - bottom.height
        val height = left.coerceIn(top.start.roundToPx(), top.endInclusive.roundToPx())
        val hero = above.measure(Constraints.fixed(width, height))
        layout(width, height + gap.roundToPx() + bottom.height) {
            hero.place(0, 0)
            bottom.place(0, height + gap.roundToPx())
        }
    }
}
