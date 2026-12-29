package app.kiko.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** L'axolotl des maquettes (symboles `axo` et `axo-yay`), en couleurs. Fichier généré par tools/design/svg2kt.py. */
internal object MascotVectors {
    /** Les pattes descendent jusqu'à 126,1 : un cadre de 120 leur coupait les doigts. */
    const val AXO_VIEWPORT = 127f

    /** Le corps, les branchies et les pattes : commun à toutes les humeurs. */
    fun ImageVector.Builder.axoBody(): ImageVector.Builder = this
        .addPath(addPathNodes("M 70 106 q 26 6 36 -8 q 8 -14 -4 -22 q -10 -5 -15 3 q -3 6 3 9"), fill = null, fillAlpha = 1f, stroke = SolidColor(Color(0xFF9EB84A)), strokeAlpha = 1f, strokeLineWidth = 10f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 98 76 q -10 -5 -15 3 q -3 6 3 9"), fill = null, fillAlpha = 1f, stroke = SolidColor(Color(0xFF9EB84A)), strokeAlpha = 1f, strokeLineWidth = 5f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 46 80 30 74 24 84"), fill = null, fillAlpha = 1f, stroke = SolidColor(Color(0xFF9EB84A)), strokeAlpha = 1f, strokeLineWidth = 8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 74 80 90 74 96 84"), fill = null, fillAlpha = 1f, stroke = SolidColor(Color(0xFF9EB84A)), strokeAlpha = 1f, strokeLineWidth = 8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 50 102 34 106 30 114"), fill = null, fillAlpha = 1f, stroke = SolidColor(Color(0xFF9EB84A)), strokeAlpha = 1f, strokeLineWidth = 8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 70 102 84 108 86 115"), fill = null, fillAlpha = 1f, stroke = SolidColor(Color(0xFF9EB84A)), strokeAlpha = 1f, strokeLineWidth = 8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 24.2 90.9 A 3.2 3.2 0 1 0 30.6 90.9 A 3.2 3.2 0 1 0 24.2 90.9 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 20.8 92 A 3.2 3.2 0 1 0 27.2 92 A 3.2 3.2 0 1 0 20.8 92 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 17.4 90.9 A 3.2 3.2 0 1 0 23.8 90.9 A 3.2 3.2 0 1 0 17.4 90.9 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 96.2 90.9 A 3.2 3.2 0 1 0 102.6 90.9 A 3.2 3.2 0 1 0 96.2 90.9 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 92.8 92 A 3.2 3.2 0 1 0 99.2 92 A 3.2 3.2 0 1 0 92.8 92 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 89.4 90.9 A 3.2 3.2 0 1 0 95.8 90.9 A 3.2 3.2 0 1 0 89.4 90.9 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 29.3 121.4 A 3.2 3.2 0 1 0 35.7 121.4 A 3.2 3.2 0 1 0 29.3 121.4 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 25.8 121.9 A 3.2 3.2 0 1 0 32.2 121.9 A 3.2 3.2 0 1 0 25.8 121.9 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 22.6 120.2 A 3.2 3.2 0 1 0 29 120.2 A 3.2 3.2 0 1 0 22.6 120.2 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 87 121.2 A 3.2 3.2 0 1 0 93.4 121.2 A 3.2 3.2 0 1 0 87 121.2 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 83.8 122.9 A 3.2 3.2 0 1 0 90.2 122.9 A 3.2 3.2 0 1 0 83.8 122.9 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 80.3 122.4 A 3.2 3.2 0 1 0 86.7 122.4 A 3.2 3.2 0 1 0 80.3 122.4 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 43 90 A 17 20 0 1 0 77 90 A 17 20 0 1 0 43 90 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 18 48 q 2 -26 42 -28 q 40 2 42 28 q -2 24 -42 26 q -40 -2 -42 -26 z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 14 44 A 13 13 0 1 0 40 44 A 13 13 0 1 0 14 44 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 80 44 A 13 13 0 1 0 106 44 A 13 13 0 1 0 80 44 Z"), fill = SolidColor(Color(0xFF9EB84A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 51 94 A 9 12 0 1 0 69 94 A 9 12 0 1 0 51 94 Z"), fill = SolidColor(Color(0xFFF4EFCB)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 57 30 A 3 3 0 1 0 63 30 A 3 3 0 1 0 57 30 Z"), fill = SolidColor(Color(0xFF6F8A2C)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 48 34 A 2 2 0 1 0 52 34 A 2 2 0 1 0 48 34 Z"), fill = SolidColor(Color(0xFF6F8A2C)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 68 34 A 2 2 0 1 0 72 34 A 2 2 0 1 0 68 34 Z"), fill = SolidColor(Color(0xFF6F8A2C)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 57.6 76 A 2.4 2.4 0 1 0 62.4 76 A 2.4 2.4 0 1 0 57.6 76 Z"), fill = SolidColor(Color(0xFF6F8A2C)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 52.2 84 A 1.8 1.8 0 1 0 55.8 84 A 1.8 1.8 0 1 0 52.2 84 Z"), fill = SolidColor(Color(0xFF6F8A2C)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 64.2 84 A 1.8 1.8 0 1 0 67.8 84 A 1.8 1.8 0 1 0 64.2 84 Z"), fill = SolidColor(Color(0xFF6F8A2C)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 101 92 A 2 2 0 1 0 105 92 A 2 2 0 1 0 101 92 Z"), fill = SolidColor(Color(0xFF6F8A2C)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 90 104 A 2 2 0 1 0 94 104 A 2 2 0 1 0 90 104 Z"), fill = SolidColor(Color(0xFF6F8A2C)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 28 62 A 6 3.6 0 1 0 40 62 A 6 3.6 0 1 0 28 62 Z"), fill = SolidColor(Color(0xFFFF8F7A)), fillAlpha = 0.35f, stroke = null, strokeAlpha = 0.35f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 80 62 A 6 3.6 0 1 0 92 62 A 6 3.6 0 1 0 80 62 Z"), fill = SolidColor(Color(0xFFFF8F7A)), fillAlpha = 0.35f, stroke = null, strokeAlpha = 0.35f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .addPath(addPathNodes("M 37.208 28.693 A 7 2.6 -14 1 0 50.792 25.307 A 7 2.6 -14 1 0 37.208 28.693 Z"), fill = SolidColor(Color(0xFFFFFFFF)), fillAlpha = 0.45f, stroke = null, strokeAlpha = 0.45f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)

    val Smile: ImageVector by lazy {
        ImageVector.Builder("axo", 120.dp, 120.dp, AXO_VIEWPORT, AXO_VIEWPORT).axoBody()
            .addPath(addPathNodes("M 17.5 44 A 9.5 9.5 0 1 0 36.5 44 A 9.5 9.5 0 1 0 17.5 44 Z"), fill = SolidColor(Color(0xFFFFFFFF)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .addPath(addPathNodes("M 83.5 44 A 9.5 9.5 0 1 0 102.5 44 A 9.5 9.5 0 1 0 83.5 44 Z"), fill = SolidColor(Color(0xFFFFFFFF)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .addPath(addPathNodes("M 22.5 45 A 6.5 6.5 0 1 0 35.5 45 A 6.5 6.5 0 1 0 22.5 45 Z"), fill = SolidColor(Color(0xFF2A1F1A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .addPath(addPathNodes("M 84.5 45 A 6.5 6.5 0 1 0 97.5 45 A 6.5 6.5 0 1 0 84.5 45 Z"), fill = SolidColor(Color(0xFF2A1F1A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .addPath(addPathNodes("M 28.8 42.5 A 2.2 2.2 0 1 0 33.2 42.5 A 2.2 2.2 0 1 0 28.8 42.5 Z"), fill = SolidColor(Color(0xFFFFFFFF)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .addPath(addPathNodes("M 90.8 42.5 A 2.2 2.2 0 1 0 95.2 42.5 A 2.2 2.2 0 1 0 90.8 42.5 Z"), fill = SolidColor(Color(0xFFFFFFFF)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .addPath(addPathNodes("M 44 58 q 16 10 32 0"), fill = null, fillAlpha = 1f, stroke = SolidColor(Color(0xFF2A1F1A)), strokeAlpha = 1f, strokeLineWidth = 3f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .addPath(addPathNodes("M 53.7 49 A 1.3 1.3 0 1 0 56.3 49 A 1.3 1.3 0 1 0 53.7 49 Z"), fill = SolidColor(Color(0xFF6F8A2C)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .addPath(addPathNodes("M 63.7 49 A 1.3 1.3 0 1 0 66.3 49 A 1.3 1.3 0 1 0 63.7 49 Z"), fill = SolidColor(Color(0xFF6F8A2C)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .build()
    }

    val Yay: ImageVector by lazy {
        ImageVector.Builder("axo-yay", 120.dp, 120.dp, AXO_VIEWPORT, AXO_VIEWPORT).axoBody()
            .addPath(addPathNodes("M 19 46 q 8 -10 16 0"), fill = null, fillAlpha = 1f, stroke = SolidColor(Color(0xFF2A1F1A)), strokeAlpha = 1f, strokeLineWidth = 3.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .addPath(addPathNodes("M 85 46 q 8 -10 16 0"), fill = null, fillAlpha = 1f, stroke = SolidColor(Color(0xFF2A1F1A)), strokeAlpha = 1f, strokeLineWidth = 3.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .addPath(addPathNodes("M 44 55 h 32 q -2 14 -16 14 t -16 -14 z"), fill = SolidColor(Color(0xFF2A1F1A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .addPath(addPathNodes("M 53 65 q 7 -4 14 0 -3 3.500 -7 3.500 t -7 -3.500 z"), fill = SolidColor(Color(0xFFFF8F7A)), fillAlpha = 1f, stroke = null, strokeAlpha = 1f, strokeLineWidth = 1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            .build()
    }
}
