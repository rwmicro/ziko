package app.kiko.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.resources.Res
import app.kiko.resources.app_icon_applied
import app.kiko.resources.app_icon_hint
import app.kiko.resources.app_icon_lagoon
import app.kiko.resources.app_icon_night
import app.kiko.resources.app_icon_paper
import app.kiko.resources.app_icon_sun
import app.kiko.resources.app_icon_sun_auto
import app.kiko.resources.app_icon_sunset
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.components.KikoTip
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Libellé localisé d'une variante d'icône d'application. */
@Composable
internal fun AppIconVariant.displayName(): String =
    when (this) {
        AppIconVariant.Sun -> stringResource(Res.string.app_icon_sun)
        AppIconVariant.Sunset -> stringResource(Res.string.app_icon_sunset)
        AppIconVariant.Lagoon -> stringResource(Res.string.app_icon_lagoon)
        AppIconVariant.Paper -> stringResource(Res.string.app_icon_paper)
        AppIconVariant.Night -> stringResource(Res.string.app_icon_night)
    }

/**
 * Aperçu vectoriel fidèle de l'icône Ziko « Nuages en relief » (même géométrie 1024×1024
 * que les ressources Android/iOS), sans embarquer de PNG dans composeResources.
 */
@Composable
internal fun ZikoAppIconPreview(
    variant: AppIconVariant,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(size * 0.225f)
    val needsBorder = variant == AppIconVariant.Paper
    Canvas(
        modifier =
            modifier
                .size(size)
                .clip(shape)
                .then(
                    if (needsBorder) Modifier.border(1.dp, Kiko.colors.hair, shape) else Modifier,
                ),
    ) {
        val s = this.size.width / 1024f
        drawRect(color = variant.bg)

        fun rect(x: Float, y: Float, w: Float, h: Float, color: Color) {
            drawRect(color = color, topLeft = Offset(x * s, y * s), size = Size(w * s, h * s))
        }

        // Nuage haut gauche (tranche puis dessus)
        rect(210f, 170f, 80f, 40f, variant.cloudEdge)
        rect(170f, 210f, 200f, 40f, variant.cloudEdge)
        rect(130f, 250f, 280f, 40f, variant.cloudEdge)
        rect(210f, 150f, 80f, 40f, variant.cloud)
        rect(170f, 190f, 200f, 40f, variant.cloud)
        rect(130f, 230f, 280f, 40f, variant.cloud)

        // Nuage bas droite (tranche puis dessus)
        rect(732f, 836f, 64f, 32f, variant.cloudEdge)
        rect(700f, 868f, 160f, 32f, variant.cloudEdge)
        rect(668f, 900f, 224f, 32f, variant.cloudEdge)
        rect(732f, 820f, 64f, 32f, variant.cloud)
        rect(700f, 852f, 160f, 32f, variant.cloud)
        rect(668f, 884f, 224f, 32f, variant.cloud)

        // Monogramme Z en relief : translate(51, 61) scale(0.9)
        val zPath =
            Path().apply {
                moveTo(318f, 336f)
                lineTo(690f, 336f)
                lineTo(340f, 708f)
                lineTo(706f, 708f)
            }
        val stroke = Stroke(width = 150f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({
            scale(s, s, pivot = Offset.Zero)
            translate(51f, 61f)
            scale(0.9f, 0.9f, pivot = Offset.Zero)
        }) {
            withTransform({ translate(0f, 70f) }) {
                drawPath(path = zPath, color = variant.zEdge, style = stroke)
            }
            drawPath(path = zPath, color = variant.zColor, style = stroke)
        }
    }
}

/**
 * Sélecteur d'icône d'application dans Réglages.
 * Soleil est toujours disponible ; les 4 variantes Plus ouvrent l'abonnement si l'utilisateur n'est pas membre.
 */
@Composable
internal fun AppIconSettingsContent(
    isPlus: Boolean,
    onOpenPlus: () -> Unit,
) {
    var selected by remember { mutableStateOf(AppIconManager.current()) }
    var feedback by remember { mutableStateOf<AppIconVariant?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // En-tête aperçu de l'icône active
        KikoCard(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ZikoAppIconPreview(selected, size = 68.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        selected.displayName(),
                        style = Kiko.type.title,
                        color = Kiko.colors.ink,
                    )
                    Text(
                        if (selected == AppIconVariant.Sun) {
                            stringResource(Res.string.app_icon_sun_auto)
                        } else {
                            stringResource(Res.string.app_icon_hint)
                        },
                        style = Kiko.type.caption,
                        color = Kiko.colors.mid,
                    )
                }
            }
        }

        feedback?.let { applied ->
            KikoTip(stringResource(Res.string.app_icon_applied, applied.displayName()))
        }

        KikoSectionLabel(stringResource(Res.string.app_icon_hint))

        // Grille 2 colonnes des 5 nuances
        val rows = AppIconVariant.entries.chunked(2)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            rows.forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { variant ->
                        val active = variant == selected
                        val locked = variant.isLocked(isPlus)
                        AppIconOptionTile(
                            variant = variant,
                            active = active,
                            locked = locked,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (locked) {
                                    onOpenPlus()
                                } else if (!active) {
                                    AppIconManager.apply(variant) { ok ->
                                        if (ok) {
                                            selected = variant
                                            feedback = variant
                                        }
                                    }
                                }
                            },
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AppIconOptionTile(
    variant: AppIconVariant,
    active: Boolean,
    locked: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val borderColor = if (active) Kiko.colors.primary else Kiko.colors.hair
    val borderWidth = if (active) 2.dp else 1.dp
    Box(
        modifier
            .clip(shape)
            .background(Kiko.colors.surface)
            .border(borderWidth, borderColor, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 12.dp),
    ) {
        if (active) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Kiko.colors.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(KikoIcons.Check, null, tint = Color.White, modifier = Modifier.size(13.dp))
            }
        } else if (locked) {
            Box(Modifier.align(Alignment.TopEnd)) {
                KikoTag("PLUS", style = KikoTagStyle.Sun)
            }
        }

        Column(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ZikoAppIconPreview(variant, size = 64.dp)
            Text(
                variant.displayName(),
                style = Kiko.type.label.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold),
                color = Kiko.colors.ink,
                textAlign = TextAlign.Center,
                fontSize = 14.sp,
            )
        }
    }
}
