package app.kiko.chats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import app.kiko.data.ChatBackground
import app.kiko.ui.theme.Kiko

/**
 * Le ciel chez l'autre : il colore le fond « Son ciel » selon l'heure locale du partenaire.
 * Aube 5 h–8 h, jour 8 h–18 h, crépuscule 18 h–21 h, nuit 21 h–5 h.
 */
enum class SkyPeriod(val top: Color, val bottom: Color, val onDark: Boolean) {
    Dawn(Color(0xFFF6C29F), Color(0xFFFCE7C8), false),
    Day(Color(0xFFD6ECFA), Color(0xFFF0F8FD), false),
    Dusk(Color(0xFFEDA886), Color(0xFFF9D8B8), false),
    Night(Color(0xFF171C42), Color(0xFF283068), true),
    ;

    val brush: Brush get() = Brush.verticalGradient(listOf(top, bottom))

    companion object {
        fun at(hour: Int): SkyPeriod = when (hour) {
            in 5..7 -> Dawn
            in 8..17 -> Day
            in 18..20 -> Dusk
            else -> Night
        }
    }
}

/** Indique si l'en-tête au-dessus de ce fond doit passer en écriture claire sur fond sombre. */
@Composable
internal fun ChatBackground.headerOnDark(period: SkyPeriod): Boolean {
    val darkTheme = Kiko.colors.paper.luminance() < 0.25f
    return when (this) {
        ChatBackground.DoodleNight, ChatBackground.Aurora -> true
        ChatBackground.Sky -> period.onDark
        ChatBackground.DoodleSand, ChatBackground.None -> darkTheme
        else -> false
    }
}

/** Dégradé doux de l'en-tête assorti au fond choisi (évite un ciel bleu au-dessus d'un papier crème). */
@Composable
internal fun ChatBackground.headerBrush(period: SkyPeriod): Brush {
    val c = Kiko.colors
    return when (this) {
        ChatBackground.DoodleSand, ChatBackground.None -> Brush.verticalGradient(listOf(c.paper, c.paper))
        ChatBackground.DoodleNight -> Brush.verticalGradient(listOf(Color(0xFF161B3D), Color(0xFF1D244E)))
        ChatBackground.Sky -> period.brush
        ChatBackground.Lagoon -> Brush.verticalGradient(listOf(Color(0xFFD2F0EE), Color(0xFFE3F7F6)))
        ChatBackground.Beach -> Brush.verticalGradient(listOf(Color(0xFFDCF0FA), Color(0xFFF0F8FC)))
        ChatBackground.Forest -> Brush.verticalGradient(listOf(Color(0xFFDDECD9), Color(0xFFEAF4E7)))
        ChatBackground.Sakura -> Brush.verticalGradient(listOf(Color(0xFFFCE4EC), Color(0xFFFFF2F6)))
        ChatBackground.Desert -> Brush.verticalGradient(listOf(Color(0xFFFADBBF), Color(0xFFFDEBD6)))
        ChatBackground.Savanna -> Brush.verticalGradient(listOf(Color(0xFFFCE3B4), Color(0xFFFFF1D4)))
        ChatBackground.Aurora -> Brush.verticalGradient(listOf(Color(0xFF111B33), Color(0xFF162840)))
    }
}

/**
 * Fond de discussion vectoriel HD (Canvas) : lisible derrière les bulles à toutes les densités,
 * adapté aux thèmes clair et sombre, sans pixelisation.
 */
@Composable
fun ChatBackdrop(background: ChatBackground, period: SkyPeriod, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    val darkTheme = c.paper.luminance() < 0.25f

    if (background == ChatBackground.None) {
        Box(modifier.background(c.paper))
        return
    }

    // Les motifs du bord dépassent du cadre : sans découpe, ils se voient à côté sur grand écran.
    Canvas(modifier.clipToBounds()) {
        drawChatBackdrop(background, period, darkTheme, c.paper)
    }
}

private fun DrawScope.drawChatBackdrop(
    background: ChatBackground,
    period: SkyPeriod,
    darkTheme: Boolean,
    fallback: Color,
) {
    when (background) {
        ChatBackground.DoodleSand -> drawZikoPaper(
            base = if (darkTheme) Color(0xFF191411) else Color(0xFFF4EBDC),
            motif = if (darkTheme) {
                Color(0xFFF6EEE2).copy(alpha = 0.065f)
            } else {
                Color(0xFF7B5D44).copy(alpha = 0.085f)
            },
        )
        ChatBackground.DoodleNight -> drawNightDoodle()
        ChatBackground.Sky -> drawAtmosphericSky(period)
        ChatBackground.Lagoon -> drawLagoon()
        ChatBackground.Beach -> drawBeach()
        ChatBackground.Forest -> drawForest()
        ChatBackground.Sakura -> drawSakura()
        ChatBackground.Desert -> drawDesert()
        ChatBackground.Savanna -> drawSavanna()
        ChatBackground.Aurora -> drawAurora()
        ChatBackground.None -> drawRect(fallback)
    }
}

/** Motif vectoriel discret « Papier Ziko » : mini bulles, nuages Ziko, étoiles et vagues. */
private fun DrawScope.drawZikoPaper(base: Color, motif: Color) {
    drawRect(base)
    val tile = 112.dp.toPx()
    val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
    val cols = (size.width / tile).toInt() + 2
    val rows = (size.height / tile).toInt() + 2

    for (r in 0..rows) {
        val rowShift = if (r % 2 == 1) tile * 0.5f else 0f
        for (col in -1..cols) {
            drawZikoTile(
                origin = Offset(col * tile + rowShift, r * tile),
                tile = tile,
                variant = (r * 3 + col).mod(4),
                motif = motif,
                stroke = stroke,
            )
        }
    }
}

private fun DrawScope.drawZikoTile(
    origin: Offset,
    tile: Float,
    variant: Int,
    motif: Color,
    stroke: Stroke,
) {
    val ox = origin.x
    val oy = origin.y
    when (variant) {
        0 -> {
            drawRoundRect(
                color = motif,
                topLeft = Offset(ox + tile * 0.14f, oy + tile * 0.16f),
                size = Size(tile * 0.28f, tile * 0.20f),
                cornerRadius = CornerRadius(tile * 0.08f, tile * 0.08f),
                style = stroke,
            )
            drawSparkle(Offset(ox + tile * 0.72f, oy + tile * 0.68f), tile * 0.09f, motif)
        }
        1 -> {
            val cx = ox + tile * 0.18f
            val cy = oy + tile * 0.30f
            drawRoundRect(motif, Offset(cx, cy), Size(tile * 0.30f, tile * 0.11f), CornerRadius(6f, 6f))
            drawRoundRect(
                motif,
                Offset(cx + tile * 0.06f, cy - tile * 0.07f),
                Size(tile * 0.16f, tile * 0.09f),
                CornerRadius(5f, 5f),
            )
            drawCircle(
                motif,
                radius = tile * 0.06f,
                center = Offset(ox + tile * 0.74f, oy + tile * 0.74f),
                style = stroke,
            )
        }
        2 -> {
            val wx = ox + tile * 0.16f
            val wy = oy + tile * 0.28f
            val wave = Path().apply {
                moveTo(wx, wy)
                quadraticTo(wx + tile * 0.08f, wy - tile * 0.07f, wx + tile * 0.16f, wy)
                quadraticTo(wx + tile * 0.24f, wy + tile * 0.07f, wx + tile * 0.32f, wy)
            }
            drawPath(wave, motif, style = stroke)
            drawCircle(
                motif,
                radius = tile * 0.09f,
                center = Offset(ox + tile * 0.72f, oy + tile * 0.66f),
                style = stroke,
            )
        }
        else -> {
            drawSparkle(Offset(ox + tile * 0.26f, oy + tile * 0.26f), tile * 0.08f, motif)
            repeat(3) { i ->
                drawCircle(
                    motif,
                    radius = 2.dp.toPx(),
                    center = Offset(ox + tile * 0.64f + i * 7.dp.toPx(), oy + tile * 0.72f),
                )
            }
        }
    }
}

private fun DrawScope.drawSparkle(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x, center.y, center.x + radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + radius)
        quadraticTo(center.x, center.y, center.x - radius, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - radius)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawNightDoodle() {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF151A3B), Color(0xFF212957))))
    drawZikoPaperOverlay(Color(0xFFFFF9EC).copy(alpha = 0.065f))
    drawStars(Color(0xFFF6B93B).copy(alpha = 0.38f), count = 18)
}

private fun DrawScope.drawZikoPaperOverlay(motif: Color) {
    val tile = 112.dp.toPx()
    val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
    val cols = (size.width / tile).toInt() + 2
    val rows = (size.height / tile).toInt() + 2
    for (r in 0..rows) {
        val shift = if (r % 2 == 1) tile * 0.5f else 0f
        for (col in -1..cols) {
            val ox = col * tile + shift
            val oy = r * tile
            if ((r + col) % 2 == 0) {
                drawRoundRect(
                    motif,
                    Offset(ox + tile * 0.16f, oy + tile * 0.18f),
                    Size(tile * 0.26f, tile * 0.18f),
                    CornerRadius(tile * 0.07f, tile * 0.07f),
                    style = stroke,
                )
            } else {
                drawSparkle(Offset(ox + tile * 0.55f, oy + tile * 0.52f), tile * 0.08f, motif)
            }
        }
    }
}

private fun DrawScope.drawAtmosphericSky(period: SkyPeriod) {
    drawRect(period.brush)
    if (period == SkyPeriod.Night) {
        drawStars(Color(0xFFFFF9EC).copy(alpha = 0.55f), count = 28)
        // Halo lunaire discret
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFFF6B93B).copy(alpha = 0.22f), Color.Transparent),
                center = Offset(size.width * 0.80f, size.height * 0.16f),
                radius = size.width * 0.35f,
            ),
            radius = size.width * 0.35f,
            center = Offset(size.width * 0.80f, size.height * 0.16f),
        )
        drawHill(0.87f, 0.05f, Color(0xFF141838).copy(alpha = 0.65f))
        drawHill(0.93f, 0.04f, Color(0xFF0E1129).copy(alpha = 0.85f))
    } else {
        // Halo solaire doux
        val sunColor = if (period == SkyPeriod.Day) Color.White else Color(0xFFFFE4A8)
        val sunCenter = Offset(size.width * 0.78f, size.height * 0.18f)
        val sunRadius = size.width * 0.45f
        val sunBrush =
            Brush.radialGradient(
                listOf(sunColor.copy(alpha = 0.45f), Color.Transparent),
                center = sunCenter,
                radius = sunRadius,
            )
        drawCircle(sunBrush, radius = sunRadius, center = sunCenter)
        drawSoftCloud(
            Offset(size.width * 0.22f, size.height * 0.24f),
            size.width * 0.26f,
            Color.White.copy(alpha = 0.35f),
        )
        drawSoftCloud(
            Offset(size.width * 0.74f, size.height * 0.46f),
            size.width * 0.22f,
            Color.White.copy(alpha = 0.26f),
        )
        val hillTint = if (period == SkyPeriod.Day) Color(0xFF8CC5E3) else Color(0xFFD68D6A)
        drawHill(0.86f, 0.05f, hillTint.copy(alpha = 0.22f))
        drawHill(0.92f, 0.04f, hillTint.copy(alpha = 0.32f))
    }
}

private fun DrawScope.drawLagoon() {
    drawRect(Brush.verticalGradient(listOf(Color(0xFFE3F7F6), Color(0xFFC5ECEA), Color(0xFF9EDCD8))))
    drawHill(0.80f, 0.045f, Color(0xFF4BB9B6).copy(alpha = 0.22f))
    drawHill(0.88f, 0.04f, Color(0xFF0E9594).copy(alpha = 0.24f))
    drawHill(0.94f, 0.03f, Color(0xFF0A5E5D).copy(alpha = 0.20f))
}

private fun DrawScope.drawBeach() {
    drawRect(Brush.verticalGradient(listOf(Color(0xFFE6F5FC), Color(0xFFFCF3E1))))
    drawHill(0.80f, 0.04f, Color(0xFF62C3C8).copy(alpha = 0.26f))
    drawHill(0.87f, 0.035f, Color(0xFFFFFFFF).copy(alpha = 0.55f))
    drawHill(0.90f, 0.04f, Color(0xFFF3CF92).copy(alpha = 0.65f))
}

private fun DrawScope.drawForest() {
    drawRect(Brush.verticalGradient(listOf(Color(0xFFEBF4E8), Color(0xFFD4E7D1))))
    drawHill(0.79f, 0.06f, Color(0xFF7EAA82).copy(alpha = 0.22f))
    drawHill(0.86f, 0.05f, Color(0xFF53825B).copy(alpha = 0.24f))
    drawHill(0.93f, 0.04f, Color(0xFF33593B).copy(alpha = 0.26f))
}

private fun DrawScope.drawSakura() {
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFFF4F7), Color(0xFFFCE0E8))))
    val petal = Color(0xFFE58AA5).copy(alpha = 0.24f)
    for (i in 0 until 16) {
        val x = ((i * 73 + 29) % 100) / 100f * size.width
        val y = ((i * 47 + 13) % 100) / 100f * size.height
        val r = (8f + (i % 4) * 3f).dp.toPx()
        rotate(degrees = (i * 37) % 360f, pivot = Offset(x, y)) {
            drawOval(petal, topLeft = Offset(x - r, y - r * 0.55f), size = Size(r * 2f, r * 1.1f))
        }
    }
    drawHill(0.90f, 0.045f, Color(0xFFF2B6C9).copy(alpha = 0.30f))
}

private fun DrawScope.drawDesert() {
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFDF0DF), Color(0xFFF8D6B0))))
    drawHill(0.80f, 0.06f, Color(0xFFE3A168).copy(alpha = 0.30f))
    drawHill(0.88f, 0.05f, Color(0xFFD2814B).copy(alpha = 0.32f))
    drawHill(0.94f, 0.04f, Color(0xFFB56032).copy(alpha = 0.26f))
}

private fun DrawScope.drawSavanna() {
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFFF3D6), Color(0xFFFBD99A))))
    val sun = Offset(size.width * 0.50f, size.height * 0.72f)
    val sunRadius = size.width * 0.42f
    val sunBrush =
        Brush.radialGradient(
            listOf(Color(0xFFF6B93B).copy(alpha = 0.38f), Color.Transparent),
            center = sun,
            radius = sunRadius,
        )
    drawCircle(sunBrush, radius = sunRadius, center = sun)
    drawHill(0.85f, 0.035f, Color(0xFFD99838).copy(alpha = 0.30f))
    drawHill(0.92f, 0.03f, Color(0xFFA96920).copy(alpha = 0.32f))
}

private fun DrawScope.drawAurora() {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF101930), Color(0xFF162740), Color(0xFF1C2346))))
    drawStars(Color(0xFFFFF9EC).copy(alpha = 0.48f), count = 24)
    val ribbon1 = Path().apply {
        moveTo(0f, size.height * 0.32f)
        cubicTo(
            size.width * 0.30f, size.height * 0.16f,
            size.width * 0.68f, size.height * 0.44f,
            size.width, size.height * 0.24f,
        )
        lineTo(size.width, size.height * 0.48f)
        cubicTo(
            size.width * 0.65f, size.height * 0.62f,
            size.width * 0.32f, size.height * 0.36f,
            0f, size.height * 0.50f,
        )
        close()
    }
    drawPath(
        ribbon1,
        Brush.horizontalGradient(
            listOf(
                Color(0xFF2BB8B5).copy(alpha = 0.18f),
                Color(0xFF66E2B3).copy(alpha = 0.24f),
                Color(0xFF8B6CFF).copy(alpha = 0.18f),
            ),
        ),
    )
    drawHill(0.90f, 0.05f, Color(0xFF0A1124).copy(alpha = 0.78f))
}

private fun DrawScope.drawHill(baseYFraction: Float, ampFraction: Float, color: Color) {
    val baseY = size.height * baseYFraction
    val amp = size.height * ampFraction
    val path = Path().apply {
        moveTo(0f, size.height)
        lineTo(0f, baseY)
        cubicTo(
            size.width * 0.30f, baseY - amp,
            size.width * 0.70f, baseY + amp * 0.7f,
            size.width, baseY - amp * 0.35f,
        )
        lineTo(size.width, size.height)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawSoftCloud(center: Offset, width: Float, color: Color) {
    val h = width * 0.34f
    drawRoundRect(
        color = color,
        topLeft = Offset(center.x - width * 0.5f, center.y - h * 0.5f),
        size = Size(width, h),
        cornerRadius = CornerRadius(h * 0.5f, h * 0.5f),
    )
    drawCircle(color, radius = h * 0.58f, center = Offset(center.x - width * 0.14f, center.y - h * 0.35f))
    drawCircle(color, radius = h * 0.44f, center = Offset(center.x + width * 0.16f, center.y - h * 0.22f))
}

private fun DrawScope.drawStars(color: Color, count: Int) {
    for (i in 0 until count) {
        val x = ((i * 61 + 17) % 97) / 97f * size.width
        val y = ((i * 37 + 11) % 72) / 100f * size.height
        val r = (1.1f + (i % 3) * 0.55f).dp.toPx()
        drawCircle(color, radius = r, center = Offset(x, y))
    }
}
