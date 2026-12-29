package app.kiko.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import app.kiko.ui.components.MascotVectors.AXO_VIEWPORT
import app.kiko.ui.components.MascotVectors.axoBody

/**
 * Les six têtes qui manquaient aux maquettes « Une tête par ton » : coucou, inquiet, panique,
 * triste, boude et dodo. Même corps que [MascotVectors], seul le visage change.
 * Les couleurs sont celles du design system (encre, peau, bleu des larmes, joues rose).
 */
internal object MascotFaces {
    private val ink = Color(0xFF2A1F1A)
    private val skin = Color(0xFF9EB84A)
    private val drop = Color(0xFF6DBDEE)
    private val cheek = Color(0xFFFF8F7A)

    private fun ImageVector.Builder.fill(
        d: String,
        color: Color,
        alpha: Float = 1f,
    ) = addPath(addPathNodes(d), fill = SolidColor(color), fillAlpha = alpha)

    private fun ImageVector.Builder.line(
        d: String,
        color: Color = ink,
        width: Float = 3f,
        alpha: Float = 1f,
    ) = addPath(
        addPathNodes(d),
        stroke = SolidColor(color),
        strokeAlpha = alpha,
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )

    private fun circle(
        cx: Float,
        cy: Float,
        r: Float,
    ) = "M ${cx - r} $cy A $r $r 0 1 0 ${cx + r} $cy A $r $r 0 1 0 ${cx - r} $cy Z"

    /** Deux yeux ouverts ; [look] décale les pupilles vers le haut (négatif) ou le bas. */
    private fun ImageVector.Builder.eyes(
        white: Float = 9.5f,
        pupil: Float = 6.5f,
        look: Float = 1f,
    ): ImageVector.Builder {
        fill(circle(27f, 44f, white), Color.White)
        fill(circle(93f, 44f, white), Color.White)
        fill(circle(29f, 44f + look, pupil), ink)
        fill(circle(91f, 44f + look, pupil), ink)
        fill(circle(31f, 42.5f + look, pupil / 3f), Color.White)
        return fill(circle(93f, 42.5f + look, pupil / 3f), Color.White)
    }

    private fun ImageVector.Builder.sweat(
        x: Float,
        y: Float,
    ) = fill("M $x $y q 6 9 0 13 q -6 -4 0 -13 z", drop)

    private fun build(
        name: String,
        face: ImageVector.Builder.() -> Unit,
    ): ImageVector =
        ImageVector
            .Builder(name, 120.dp, 120.dp, AXO_VIEWPORT, AXO_VIEWPORT)
            .axoBody()
            .apply(face)
            .build()

    /** Coucou : un clin d'œil et un grand sourire. */
    val Hello: ImageVector by lazy {
        build("axo-hello") {
            fill(circle(27f, 44f, 9.5f), Color.White)
            fill(circle(29f, 45f, 6.5f), ink)
            fill(circle(31f, 42.5f, 2.2f), Color.White)
            line("M 85 46 q 8 -10 16 0", width = 3.6f)
            line("M 42 57 q 18 13 36 0")
        }
    }

    /** Inquiet : sourcils levés, bouche qui tremble, une goutte. */
    val Worried: ImageVector by lazy {
        build("axo-worried") {
            eyes(look = -1.5f)
            line("M 18 30 l 15 -4")
            line("M 102 30 l -15 -4")
            line("M 46 63 q 3.5 -4 7 0 t 7 0 t 7 0 t 7 0")
            sweat(106f, 20f)
        }
    }

    /** Panique : yeux ronds, petites pupilles, bouche ouverte, deux gouttes. */
    val Panic: ImageVector by lazy {
        build("axo-panic") {
            eyes(white = 11f, pupil = 3.4f, look = 0f)
            line("M 16 27 l 16 3", width = 3.4f)
            line("M 104 27 l -16 3", width = 3.4f)
            fill(circle(60f, 63f, 7.5f), ink)
            fill(circle(60f, 66f, 3.5f), cheek)
            sweat(106f, 18f)
            sweat(10f, 22f)
        }
    }

    /** Triste : regard baissé, sourcils en accent circonflexe, une larme. */
    val Sad: ImageVector by lazy {
        build("axo-sad") {
            eyes(look = 3f)
            line("M 19 33 l 14 -6")
            line("M 101 33 l -14 -6")
            line("M 47 66 q 13 -9 26 0")
            fill("M 24 56 q 5 7 0 10 q -5 -3 0 -10 z", drop)
        }
    }

    /** Boude : paupières mi-closes, bouche de travers, joues gonflées. */
    val Sulk: ImageVector by lazy {
        build("axo-sulk") {
            eyes(look = 2f)
            fill("M 16.5 45 A 10.5 10.5 0 0 1 37.5 45 Z", skin)
            fill("M 82.5 45 A 10.5 10.5 0 0 1 103.5 45 Z", skin)
            line("M 17 45 h 21")
            line("M 82 45 h 21")
            line("M 52 63 q 9 -3 17 1")
            fill(circle(34f, 62f, 6f), cheek, alpha = 0.6f)
            fill(circle(86f, 62f, 6f), cheek, alpha = 0.6f)
        }
    }

    /** Dodo : yeux fermés, petite bouche, des Z au-dessus de la tête. */
    val Sleep: ImageVector by lazy {
        build("axo-sleep") {
            line("M 19 43 q 8 8 16 0", width = 3.4f)
            line("M 85 43 q 8 8 16 0", width = 3.4f)
            line("M 55 60 q 5 4 10 0")
            line("M 98 8 h 9 l -9 10 h 9", width = 2.6f, alpha = 0.7f)
            line("M 108 0 h 6 l -6 7 h 6", width = 2.2f, alpha = 0.5f)
        }
    }
}
