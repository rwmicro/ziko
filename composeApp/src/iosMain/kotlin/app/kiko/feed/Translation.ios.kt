package app.kiko.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Implémenté en Swift (iosApp/iosApp/KikoTranslator.swift) : la traduction d'Apple (framework
 * Translation) n'existe qu'en Swift, d'où ce pont. [onResult] reçoit la traduction, ou null si
 * le téléphone ne sait pas faire (iOS trop ancien, langue non installée, échec) ; l'app passe
 * alors par le serveur.
 */
interface NativeTranslator {
    fun translate(text: String, from: String, to: String, onResult: (String?) -> Unit)
}

/** Rempli par l'app Swift au démarrage (KikoBridge.start). */
object IosTranslation {
    var native: NativeTranslator? = null
}

@Composable
actual fun rememberLocalTranslator(): Translator? {
    val native = IosTranslation.native
    return remember(native) { native?.let(::AppleTranslator) }
}

private class AppleTranslator(private val native: NativeTranslator) : Translator {
    override suspend fun translate(text: String, from: String, to: String): String =
        suspendCancellableCoroutine { cont ->
            native.translate(text, from, to) { result ->
                if (!cont.isActive) return@translate
                if (result != null) {
                    cont.resume(result)
                } else {
                    cont.resumeWithException(
                        UnsupportedOperationException("traduction locale indisponible : $from → $to"),
                    )
                }
            }
        }
}
