package app.kiko.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.ui.theme.Kiko

/**
 * Drapeau d'une langue ou d'un pays, dessiné (les émojis drapeaux ne s'affichent
 * pas partout). Codes connus : voir [FlagPainters]. Sinon, le code en capitales.
 */
@Composable
fun KikoFlag(code: String, modifier: Modifier = Modifier, width: Dp = 22.dp) {
    val height = width * 0.7f
    val shape = RoundedCornerShape(3.dp)
    val painter = FlagPainters[code.lowercase()]
    if (painter == null) {
        Box(modifier.size(width, height).background(Kiko.colors.tint, shape), contentAlignment = Alignment.Center) {
            Text(
                code.uppercase().take(2),
                style = Kiko.type.micro.copy(fontSize = Kiko.type.micro.fontSize * 0.7f),
                color = Kiko.colors.mid,
            )
        }
        return
    }
    Canvas(modifier.size(width, height).clip(shape)) {
        painter()
        drawRect(Color.Black.copy(alpha = 0.08f), style = Stroke(width = 1f))
    }
}

private fun DrawScope.vertical(colors: List<Color>) = colors.forEachIndexed { i, col ->
    drawRect(col, Offset(size.width * i / colors.size, 0f), Size(size.width / colors.size + 0.5f, size.height))
}

private fun DrawScope.horizontal(vararg parts: Pair<Color, Float>) {
    var y = 0f
    parts.forEach { (col, share) ->
        drawRect(col, Offset(0f, y), Size(size.width, size.height * share + 0.5f))
        y += size.height * share
    }
}

private const val THIRD = 1f / 3

/** Langues (fr, id, es, it, de, jp, mx) et pays des partenaires (nl, be, sg, ch, ca, us). */
private val FlagPainters: Map<String, DrawScope.() -> Unit> = mapOf(
    "fr" to { vertical(listOf(Color(0xFF0055A4), Color.White, Color(0xFFEF4135))) },
    "it" to { vertical(listOf(Color(0xFF009246), Color.White, Color(0xFFCE2B37))) },
    "mx" to { vertical(listOf(Color(0xFF006847), Color.White, Color(0xFFCE1126))) },
    "be" to { vertical(listOf(Color.Black, Color(0xFFFDDA24), Color(0xFFEF3340))) },
    "id" to { horizontal(Color(0xFFCE1126) to 0.5f, Color.White to 0.5f) },
    "es" to { horizontal(Color(0xFFAA151B) to 0.25f, Color(0xFFF1BF00) to 0.5f, Color(0xFFAA151B) to 0.25f) },
    "de" to { horizontal(Color.Black to THIRD, Color(0xFFDD0000) to THIRD, Color(0xFFFFCE00) to THIRD) },
    "nl" to { horizontal(Color(0xFFAE1C28) to THIRD, Color.White to THIRD, Color(0xFF21468B) to THIRD) },
    "jp" to {
        drawRect(Color.White)
        drawCircle(Color(0xFFBC002D), radius = size.height * 0.3f)
    },
    "sg" to {
        horizontal(Color(0xFFEF3340) to 0.5f, Color.White to 0.5f)
        drawCircle(Color.White, radius = size.height * 0.17f, center = Offset(size.width * 0.24f, size.height * 0.25f))
        drawCircle(
            Color(0xFFEF3340),
            radius = size.height * 0.15f,
            center = Offset(size.width * 0.29f, size.height * 0.25f),
        )
    },
    "ch" to {
        drawRect(Color(0xFFDA291C))
        val (w, h) = size.width to size.height
        drawRect(Color.White, Offset(w * 0.42f, h * 0.2f), Size(w * 0.16f, h * 0.6f))
        drawRect(Color.White, Offset(w * 0.3f, h * 0.39f), Size(w * 0.4f, h * 0.22f))
    },
    "ca" to {
        vertical(listOf(Color(0xFFD52B1E), Color.White, Color.White, Color(0xFFD52B1E)))
        drawCircle(Color(0xFFD52B1E), radius = size.height * 0.2f)
    },
    "us" to {
        val stripes = 7
        repeat(stripes) { i ->
            val col = if (i % 2 == 0) Color(0xFFB22234) else Color.White
            drawRect(col, Offset(0f, size.height * i / stripes), Size(size.width, size.height / stripes + 0.5f))
        }
        drawRect(Color(0xFF3C3B6E), Offset.Zero, Size(size.width * 0.45f, size.height * 4 / stripes))
    },
)
