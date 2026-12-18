package app.kiko.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Composable
actual fun rememberLocalTranslator(): Translator? = remember { MlKitTranslator }

/**
 * ML Kit traduit sur le téléphone. Le modèle de chaque langue (une trentaine de Mo) se
 * télécharge à la première traduction, puis reste sur l'appareil.
 */
private object MlKitTranslator : Translator {
    private val lock = Mutex()
    private var activePair: Pair<String, String>? = null
    private var activeClient: com.google.mlkit.nl.translate.Translator? = null

    override suspend fun translate(
        text: String,
        from: String,
        to: String,
    ): String = lock.withLock {
        val source = requireNotNull(TranslateLanguage.fromLanguageTag(from)) { "langue non prise en charge : $from" }
        val target = requireNotNull(TranslateLanguage.fromLanguageTag(to)) { "langue non prise en charge : $to" }

        var client = activeClient
        if (client == null || activePair != (source to target)) {
            client?.close()
            client = Translation.getClient(
                TranslatorOptions
                    .Builder()
                    .setSourceLanguage(source)
                    .setTargetLanguage(target)
                    .build(),
            )
            activeClient = client
            activePair = source to target
        }

        client.downloadModelIfNeeded(DownloadConditions.Builder().build()).await()
        client.translate(text).await()
    }
}

private suspend fun <T> Task<T>.await(): T =
    suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }
