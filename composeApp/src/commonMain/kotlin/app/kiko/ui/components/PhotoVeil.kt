package app.kiko.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.kiko.resources.Res
import app.kiko.resources.common_photo
import app.kiko.resources.msg_photo_reveal
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * Une photo reçue, pas encore regardée : des taches de couleur, et de quoi comprendre qu'un toucher la montre.
 * Dans une mosaïque ([compact]), l'œil suffit : le texte n'y tient pas dans toutes les langues.
 */
@Composable
internal fun VeiledPhoto(image: ImageBitmap, modifier: Modifier = Modifier, compact: Boolean = false) {
    val label = stringResource(Res.string.msg_photo_reveal)
    var veil by remember(image) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(image) { veil = withContext(Dispatchers.Default) { veilOf(image) } }
    Box(modifier.background(Kiko.colors.tint), contentAlignment = Alignment.Center) {
        veil?.let {
            Image(
                it,
                contentDescription = stringResource(Res.string.common_photo),
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.matchParentSize(),
            )
        }
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.25f)))
        Row(
            Modifier
                .background(Color.Black.copy(alpha = 0.52f), CircleShape)
                .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                KikoIcons.Eye,
                contentDescription = label.takeIf { compact },
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
            if (!compact) Text(label, style = Kiko.type.caption, color = Color.White)
        }
    }
}

/**
 * L'image réduite à quelques pixels, moitié par moitié pour que chaque pixel soit une vraie moyenne. Étirée, elle est
 * floue partout, alors que `Modifier.blur` ne fait rien avant Android 12 et laisserait voir la photo.
 */
internal fun veilOf(image: ImageBitmap): ImageBitmap {
    var current = image
    while (maxOf(current.width, current.height) > VEIL_SIDE) current = current.half()
    return current
}

private fun ImageBitmap.half(): ImageBitmap {
    val to = IntSize((width + 1) / 2, (height + 1) / 2)
    val out = ImageBitmap(to.width, to.height)
    Canvas(out).drawImageRect(this, dstSize = to, paint = Paint().apply { filterQuality = FilterQuality.Low })
    return out
}

private const val VEIL_SIDE = 14
