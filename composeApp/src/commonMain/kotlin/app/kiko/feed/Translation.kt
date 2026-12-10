package app.kiko.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.kiko.data.Post
import app.kiko.i18n.uiLanguage
import app.kiko.ui.components.guarded
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Traduit un texte sur l'appareil, sans l'envoyer à un serveur. */
interface Translator {
    /** [from] et [to] sont des codes ISO 639-1 (« fr », « id »). Lève une exception en cas d'échec. */
    suspend fun translate(
        text: String,
        from: String,
        to: String,
    ): String
}

/** Null là où l'appareil ne sait pas traduire : le bouton « Traduire » n'apparaît pas. */
@Composable
expect fun rememberTranslator(): Translator?

/** « Traduire » sous une publication (maquette 24) : vers la langue de l'app, et retour à l'original. */
@Stable
internal class PostTranslation(
    private val translator: Translator?,
    private val scope: CoroutineScope,
    private val original: String?,
    private val from: String,
    private val to: String,
) {
    private var translated by mutableStateOf<String?>(null)
    var showing by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    /** Seulement pour un texte écrit dans une autre langue que celle de l'app. */
    val available: Boolean get() = translator != null && !original.isNullOrBlank() && from != to

    /** Le texte à afficher : la traduction quand elle est montrée, sinon l'original. */
    val text: String? get() = if (showing) translated ?: original else original

    fun toggle() {
        when {
            showing -> showing = false
            translated != null -> showing = true
            !busy && translator != null && original != null -> {
                busy = true
                failed = false
                scope.launch {
                    translated = guarded({ failed = true }) { translator.translate(original, from, to) }
                    showing = translated != null
                    busy = false
                }
            }
        }
    }
}

@Composable
internal fun rememberPostTranslation(post: Post): PostTranslation {
    val translator = rememberTranslator()
    val scope = rememberCoroutineScope()
    val to = uiLanguage()
    return remember(post.id, post.body, to, translator) {
        PostTranslation(translator, scope, post.body?.takeIf { it.isNotBlank() }, post.language, to)
    }
}
