package app.kiko.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.coroutines.cancellation.CancellationException
import app.kiko.data.Post
import app.kiko.i18n.uiLanguage
import app.kiko.ui.components.guarded
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Traduit un texte : sur l'appareil, ou par le serveur (voir [HybridTranslator]). */
interface Translator {
    /** [from] et [to] sont des codes ISO 639-1 (« fr », « id »). Lève une exception en cas d'échec. */
    suspend fun translate(
        text: String,
        from: String,
        to: String,
    ): String
}

/**
 * Le traducteur du téléphone, sans réseau : ML Kit sur Android, la traduction d'Apple sur iOS
 * (pont Swift, langues déjà installées). Null là où il n'y en a pas (web). Il lève une exception
 * pour une langue qu'il ne connaît pas.
 */
@Composable
expect fun rememberLocalTranslator(): Translator?

/** Le traducteur du serveur (fonction Edge « translate »), fourni par l'app ; null sans serveur. */
val LocalRemoteTranslator = staticCompositionLocalOf<Translator?> { null }

/**
 * Sur le téléphone quand il connaît les deux langues, sinon par le serveur. Null si aucun des
 * deux n'existe : le bouton « Traduire » n'apparaît pas.
 */
@Composable
fun rememberTranslator(): Translator? {
    val local = rememberLocalTranslator()
    val remote = LocalRemoteTranslator.current
    return remember(local, remote) { HybridTranslator.of(local, remote) }
}

/** Essaie [local] ; s'il ne sait pas (langue absente, modèle introuvable), passe à [remote]. */
class HybridTranslator private constructor(
    private val local: Translator?,
    private val remote: Translator?,
) : Translator {
    override suspend fun translate(
        text: String,
        from: String,
        to: String,
    ): String {
        if (from == to) return text
        return local?.let { tryLocal(it, text, from, to) }
            ?: checkNotNull(remote) { "aucun traducteur" }.translate(text, from, to)
    }

    /** La traduction du téléphone, ou null s'il ne sait pas et que le serveur peut prendre le relais. */
    private suspend fun tryLocal(local: Translator, text: String, from: String, to: String): String? =
        try {
            local.translate(text, from, to)
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception, // chaque plateforme lève la sienne
        ) {
            if (remote == null) throw e
            null
        }

    companion object {
        fun of(local: Translator?, remote: Translator?): Translator? =
            if (local == null && remote == null) null else HybridTranslator(local, remote)
    }
}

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
