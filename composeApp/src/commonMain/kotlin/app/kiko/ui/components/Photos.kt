package app.kiko.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * Télécharge une photo de profil ou de couverture (bucket des médias du fil).
 * Fourni par l'écran principal ; sans lui (aperçus, catalogue), les avatars gardent leur initiale.
 */
val LocalPhotoLoader = staticCompositionLocalOf<(suspend (String) -> ByteArray)?> { null }

/** Les dernières photos décodées, pour ne pas les retélécharger à chaque passage dans une liste. */
private object PhotoCache {
    private const val MAX = 64
    private val images = LinkedHashMap<String, ImageBitmap>()

    operator fun get(path: String): ImageBitmap? = images[path]

    operator fun set(path: String, image: ImageBitmap) {
        images.remove(path)
        images[path] = image
        if (images.size > MAX) images.remove(images.keys.first())
    }
}

/** La photo à [path], ou null tant qu'elle charge, sans photo, ou si elle ne se lit pas. */
@Composable
fun rememberPhoto(path: String?): ImageBitmap? {
    val load = LocalPhotoLoader.current
    var image by remember(path) { mutableStateOf(path?.let { PhotoCache[it] }) }
    LaunchedEffect(path, load) {
        if (path == null || load == null || image != null) return@LaunchedEffect
        image = decodePhoto(path, load)?.also { PhotoCache[path] = it }
    }
    return image
}

@Suppress("TooGenericExceptionCaught", "SwallowedException") // une photo illisible laisse l'initiale
private suspend fun decodePhoto(path: String, load: suspend (String) -> ByteArray): ImageBitmap? =
    try {
        load(path).takeIf { it.isNotEmpty() }?.decodeToImageBitmap()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

/** Le contenu à passer à [KikoAvatar] (`image`) quand la photo est là. */
fun avatarImage(photo: ImageBitmap?): (@Composable () -> Unit)? =
    photo?.let { { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
