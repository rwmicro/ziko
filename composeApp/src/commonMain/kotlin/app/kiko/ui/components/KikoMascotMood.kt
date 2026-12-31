package app.kiko.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Les poses de Lézo. Les huit premières sont ses humeurs (« Une tête par ton »), reprises par les rappels et les
 * widgets ; les autres disent ce qu'on fait à l'écran.
 */
enum class KikoMascotMood(drawing: () -> String) {
    Smile(LezoPoses::Smile),
    Yay(LezoPoses::Yay),
    Hello(LezoPoses::Hello),
    Worried(LezoPoses::Worried),
    Panic(LezoPoses::Panic),
    Sad(LezoPoses::Sad),
    Sulk(LezoPoses::Sulk),
    Sleep(LezoPoses::Sleep),

    /** Il serre un cœur : un merci. */
    Love(LezoPoses::Love),

    /** Il lit : carnet, notes, rien à réviser. */
    Read(LezoPoses::Read),

    /** Il parle au micro : appels, parler à voix haute. */
    Talk(LezoPoses::Talk),

    /** Il grimpe au mur : décor, le long d'un bord. */
    Climb(LezoPoses::Climb),

    /** Il explique, lunettes sur le nez : conseils. */
    Teach(LezoPoses::Teach),

    /** Il se pose une question : question du jour, recherche sans résultat. */
    Think(LezoPoses::Think),

    /** Il saute de joie : une vraie réussite. */
    Jump(LezoPoses::Jump),
    ;

    internal val vector: ImageVector by lazy { lezoVector("lezo-$name", drawing()) }
}

/** Lézo, la mascotte. */
@Composable
fun KikoMascot(modifier: Modifier = Modifier, size: Dp = 46.dp, mood: KikoMascotMood = KikoMascotMood.Smile) {
    Image(rememberVectorPainter(mascotVector(mood)), contentDescription = null, modifier = modifier.size(size))
}

/** Le dessin d'une humeur : sert aussi aux vignettes des notifications et aux widgets Android. */
fun mascotVector(mood: KikoMascotMood): ImageVector = mood.vector

private const val LEZO_VIEWPORT = 120f

/** Lit les traits de [LezoPoses], un par ligne : `f couleur tracé`, `s couleur épaisseur tracé`, `c couleur x y r`. */
private fun lezoVector(name: String, drawing: String): ImageVector {
    val builder = ImageVector.Builder(name, LEZO_VIEWPORT.dp, LEZO_VIEWPORT.dp, LEZO_VIEWPORT, LEZO_VIEWPORT)
    drawing.lineSequence().filter { it.isNotBlank() }.forEach { line ->
        val (kind, color, rest) = line.split(' ', limit = 3)
        val brush = SolidColor(Color(color.padStart(8, 'F').toLong(16)))
        if (kind == "s") {
            val (width, path) = rest.split(' ', limit = 2)
            builder.addPath(
                addPathNodes(path),
                stroke = brush,
                strokeLineWidth = width.toFloat(),
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        } else {
            builder.addPath(addPathNodes(if (kind == "c") disc(rest) else rest), fill = brush)
        }
    }
    return builder.build()
}

private fun disc(numbers: String): String {
    val (x, y, r) = numbers.split(' ').map { it.toFloat() }
    return "M ${x - r} $y A $r $r 0 1 0 ${x + r} $y A $r $r 0 1 0 ${x - r} $y Z"
}
