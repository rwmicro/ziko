package app.kiko.android.push

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.mascotVector

/**
 * La tête de la mascotte en image, pour les vignettes des notifications et les widgets Glance,
 * qui n'affichent ni Compose ni vecteurs construits en code. Le dessin est celui de l'app
 * ([mascotVector]), rejoué sur un Canvas Android.
 */
object MascotBitmaps {
    private val cache = HashMap<Pair<KikoMascotMood, Int>, Bitmap>()

    @Synchronized
    fun of(
        mood: KikoMascotMood,
        size: Int = 192,
    ): Bitmap = cache.getOrPut(mood to size) { draw(mood, size) }

    private fun draw(
        mood: KikoMascotMood,
        size: Int,
    ): Bitmap {
        val vector = mascotVector(mood)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(size / vector.viewportWidth, size / vector.viewportHeight)
        drawGroup(canvas, vector.root, Paint(Paint.ANTI_ALIAS_FLAG))
        return bitmap
    }

    private fun drawGroup(
        canvas: Canvas,
        group: VectorGroup,
        paint: Paint,
    ) {
        for (node in group) {
            when (node) {
                is VectorGroup -> drawGroup(canvas, node, paint)
                is VectorPath -> drawPath(canvas, node, paint)
            }
        }
    }

    private fun drawPath(
        canvas: Canvas,
        node: VectorPath,
        paint: Paint,
    ) {
        val path = PathParser().addPathNodes(node.pathData).toPath().asAndroidPath()
        (node.fill as? SolidColor)?.let { fill ->
            paint.style = Paint.Style.FILL
            paint.color = fill.value.copy(alpha = fill.value.alpha * node.fillAlpha).toArgb()
            canvas.drawPath(path, paint)
        }
        (node.stroke as? SolidColor)?.let { stroke ->
            paint.style = Paint.Style.STROKE
            paint.color = stroke.value.copy(alpha = stroke.value.alpha * node.strokeAlpha).toArgb()
            paint.strokeWidth = node.strokeLineWidth
            paint.strokeCap = if (node.strokeLineCap == StrokeCap.Round) Paint.Cap.ROUND else Paint.Cap.BUTT
            paint.strokeJoin = if (node.strokeLineJoin == StrokeJoin.Round) Paint.Join.ROUND else Paint.Join.MITER
            canvas.drawPath(path, paint)
        }
    }
}
