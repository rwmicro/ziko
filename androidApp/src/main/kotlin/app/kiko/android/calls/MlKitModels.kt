package app.kiko.android.calls

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.speechrecognition.SpeechRecognition
import com.google.mlkit.genai.speechrecognition.SpeechRecognizer
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.speechRecognizerOptions
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch

/** Les modèles de reconnaissance de ML Kit présents sur ce téléphone, pour les appels et les vocaux. */
@Suppress("TooGenericExceptionCaught") // bibliothèque en bêta : toute erreur veut dire « indisponible »
class MlKitModels(context: Context, private val scope: CoroutineScope) {
    private val app = context.applicationContext
    private var download: Job? = null

    /** Le meilleur mode déjà installé ; sinon, télécharge le premier possible pour la prochaine fois. */
    suspend fun find(locale: Locale): SpeechRecognizer? {
        var downloadable: SpeechRecognizer? = null
        for (mode in listOf(SpeechRecognizerOptions.Mode.MODE_ADVANCED, SpeechRecognizerOptions.Mode.MODE_BASIC)) {
            val client = SpeechRecognition.getClient(
                speechRecognizerOptions {
                    this.locale = locale
                    preferredMode = mode
                },
            )
            when (statusOf(client)) {
                FeatureStatus.AVAILABLE -> {
                    downloadable?.close()
                    return client
                }
                FeatureStatus.DOWNLOADABLE -> if (downloadable == null) downloadable = client else client.close()
                else -> client.close()
            }
        }
        downloadable?.let(::fetchModel)
        return null
    }

    private suspend fun statusOf(client: SpeechRecognizer): Int =
        try {
            client.checkStatus()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.i(TAG, "ML Kit indisponible : ${e.message}")
            FeatureStatus.UNAVAILABLE
        }

    /** Le modèle pèse lourd : seulement en Wi-Fi, et un seul téléchargement à la fois. */
    private fun fetchModel(client: SpeechRecognizer) {
        val metered = app.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true
        if (metered || download?.isActive == true) {
            client.close()
            return
        }
        download = scope.launch {
            try {
                client.download()
                    .takeWhile { it !is DownloadStatus.DownloadCompleted && it !is DownloadStatus.DownloadFailed }
                    .collect {}
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.i(TAG, "Modèle non téléchargé : ${e.message}")
            } finally {
                client.close()
            }
        }
    }

    companion object {
        private const val TAG = "Ziko.MlKit"
        val LOCALES = mapOf("fr" to Locale.forLanguageTag("fr-FR"), "id" to Locale.forLanguageTag("id-ID"))
    }
}
