package app.kiko.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * Télécharge une photo de profil ou de couverture (bucket des médias du fil).
 * Fourni par l'écran principal ; sans lui (aperçus, catalogue), les avatars gardent leur initiale.
 */
val LocalPhotoLoader = staticCompositionLocalOf<(suspend (String) -> ByteArray)?> { null }

/**
 * Les dernières photos décodées, pour ne pas les retélécharger à chaque passage dans une liste.
 * Bornées en nombre et en pixels : une photo de 1600 px occupe une dizaine de mégaoctets.
 */
private object PhotoCache {
    private const val MAX = 64
    private const val MAX_PIXELS = 24_000_000L
    private val images = LinkedHashMap<String, ImageBitmap>()
    private val mutex = Mutex()

    suspend operator fun get(path: String): ImageBitmap? = mutex.withLock { images[path] }

    suspend operator fun set(path: String, image: ImageBitmap) = mutex.withLock {
        images.remove(path)
        images[path] = image
        var pixels = images.values.sumOf { it.width.toLong() * it.height }
        while (images.size > MAX || (pixels > MAX_PIXELS && images.size > 1)) {
            val oldest = images.remove(images.keys.first()) ?: break
            pixels -= oldest.width.toLong() * oldest.height
        }
    }

    suspend fun clear() = mutex.withLock { images.clear() }
}

/** Vide le cache mémoire des photos (déconnexion, changement de compte). */
suspend fun clearPhotoCache() {
    PhotoCache.clear()
}

/** État du décodage asynchrone d'un [ByteArray] en [ImageBitmap]. */
@Immutable
data class DecodedBitmapState(
    val image: ImageBitmap? = null,
    val decoding: Boolean = false,
    val failed: Boolean = false,
)

/** Au-delà, une image n'est pas décodée. Les nôtres font 1600 px de côté au plus, soit 2,6 millions de pixels. */
private const val MAX_DECODED_PIXELS = 16_000_000L

/**
 * Décode un [ByteArray] en [ImageBitmap] hors du thread principal ([Dispatchers.Default]).
 * Null si ce n'est pas une image connue, ou si elle est démesurée.
 */
@Suppress("TooGenericExceptionCaught", "SwallowedException")
suspend fun decodeBitmapAsync(bytes: ByteArray): ImageBitmap? {
    val pixels = imagePixels(bytes)
    if (pixels == null || pixels > MAX_DECODED_PIXELS) return null
    return withContext(Dispatchers.Default) {
        try {
            bytes.decodeToImageBitmap()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}

/** Décode [bytes] en arrière-plan sans bloquer la composition ni le scroll, avec état chargement/erreur. */
@Composable
fun rememberDecodedBitmapState(bytes: ByteArray?): DecodedBitmapState {
    var state by remember(bytes) {
        mutableStateOf(DecodedBitmapState(decoding = bytes != null))
    }
    LaunchedEffect(bytes) {
        if (bytes == null) {
            state = DecodedBitmapState()
            return@LaunchedEffect
        }
        state = DecodedBitmapState(decoding = true)
        val decoded = decodeBitmapAsync(bytes)
        state = DecodedBitmapState(image = decoded, decoding = false, failed = decoded == null)
    }
    return state
}

/** Raccourci pratique quand seul le bitmap décodé importe (aperçu photo, fil, éditeur). */
@Composable
fun rememberDecodedBitmap(bytes: ByteArray?): ImageBitmap? = rememberDecodedBitmapState(bytes).image

/** La photo à [path], ou null tant qu'elle charge, sans photo, ou si elle ne se lit pas. */
@Composable
fun rememberPhoto(path: String?): ImageBitmap? {
    val load = LocalPhotoLoader.current
    var image by remember(path) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(path, load) {
        if (path == null) return@LaunchedEffect
        val cached = PhotoCache[path]
        if (cached != null) {
            image = cached
            return@LaunchedEffect
        }
        if (load == null) return@LaunchedEffect
        val decoded = decodePhoto(path, load)
        if (decoded != null) {
            PhotoCache[path] = decoded
            image = decoded
        }
    }
    return image
}

@Suppress("TooGenericExceptionCaught", "SwallowedException") // une photo illisible laisse l'initiale
private suspend fun decodePhoto(path: String, load: suspend (String) -> ByteArray): ImageBitmap? =
    try {
        decodeBitmapAsync(load(path))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

/** Le contenu à passer à [KikoAvatar] (`image`) quand la photo est là. */
@Composable
fun KikoPhotoFill(image: ImageBitmap) {
    Image(image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
}
