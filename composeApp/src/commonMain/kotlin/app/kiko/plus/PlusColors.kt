package app.kiko.plus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.resources.Res
import app.kiko.resources.common_back
import app.kiko.resources.common_close
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/**
 * La nuit brune et l'or de Ziko Plus. Ces couleurs ne servent qu'aux écrans Plus ;
 * le pied crème et le bouton orange restent ceux du design system (`.plus2` des maquettes).
 */
internal object PlusColors {
    val nightTop = Color(0xFF4A2512)
    val night = Color(0xFF221A15)
    val nightBottom = Color(0xFF17120F)
    val glow = Color(0xFFC8381A)
    val text = Color(0xFFFBF3E6)
    val textMuted = Color(0xFFD9C9B4)
    val textSoft = Color(0xFFA8957F)
    val gold = Color(0xFFF6B93B)
    val goldLight = Color(0xFFFFD66B)
    val goldEdge = Color(0xFFB9861A)
    val panel = Color(0x14FFFFFF)
    val panelLine = Color(0x1FFFFFFF)
    val cream = Color(0xFFFFF9EC)
    val creamHair = Color(0xFFE9DFCB)
    val ink = Color(0xFF2A1F1A)
    val primary = Color(0xFFC8381A)
    val pink = Color(0xFFF79AC0)
}

/** Fond de nuit : lueur orange en haut, dégradé brun, quelques étoiles. */
@Composable
internal fun PlusNightBackground(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(
            Brush.radialGradient(
                0f to PlusColors.nightTop,
                0.55f to PlusColors.night,
                1f to PlusColors.nightBottom,
                center = Offset(size.width / 2, 0f),
                radius = size.height * 0.85f,
            ),
        )
        drawRect(
            Brush.radialGradient(
                0f to PlusColors.glow.copy(alpha = 0.6f),
                1f to Color.Transparent,
                center = Offset(size.width / 2, 0f),
                radius = size.width * 0.75f,
            ),
        )
        val stars =
            listOf(
                0.20f to 0.12f,
                0.70f to 0.08f,
                0.85f to 0.22f,
                0.12f to 0.34f,
                0.55f to 0.28f,
                0.40f to 0.05f,
            )
        stars.forEachIndexed { i, (x, y) ->
            drawCircle(
                if (i % 3 == 2) Color(0xFFFFE9A8) else Color.White,
                radius = if (i % 2 == 0) 1.6.dp.toPx() else 1.2.dp.toPx(),
                center = Offset(size.width * x, size.height * y),
                alpha = 0.9f,
            )
        }
    }
}

/**
 * Écran Plus : la nuit, une barre du haut (fermer ou retour, et une étiquette ou une action
 * à droite), le contenu qui défile, et le pied crème qui porte les boutons.
 */
@Composable
internal fun PlusScaffold(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    back: Boolean = false,
    title: String? = null,
    trailing: @Composable () -> Unit = {},
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxSize().background(PlusColors.nightBottom)) {
        PlusNightBackground()
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.statusBars,
                    ).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .size(
                            44.dp,
                        ).clip(
                            CircleShape,
                        ).clickable(
                            role = Role.Button,
                            onClickLabel = stringResource(
                                if (back) Res.string.common_back else Res.string.common_close,
                            ),
                            onClick = onClose,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (back) KikoIcons.Back else KikoIcons.Close,
                        contentDescription = stringResource(
                            if (back) Res.string.common_back else Res.string.common_close,
                        ),
                        tint = PlusColors.text,
                        modifier = Modifier.size(24.dp),
                    )
                }
                if (title != null) {
                    Text(title, style = Kiko.type.title, color = PlusColors.text, modifier = Modifier.weight(1f))
                } else {
                    Spacer(Modifier.weight(1f))
                }
                trailing()
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content,
            )
            if (foot != null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(PlusColors.cream, RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    content = foot,
                )
            }
        }
    }
}

/** Cercle doré qui entoure une photo ou un avatar (anneau Plus). */
internal fun Modifier.goldRing(width: Dp = 4.dp): Modifier =
    this.border(width, PlusColors.gold, CircleShape).padding(
        width + 2.dp,
    )
