package app.kiko.android.calls

import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import app.kiko.calls.DeviceSpeechStatus
import app.kiko.calls.DeviceTranscriber
import app.kiko.calls.DeviceTranscriptListener
import app.kiko.calls.PcmTo16k
import com.google.mlkit.genai.common.audio.AudioSource
import com.google.mlkit.genai.speechrecognition.SpeechRecognizer
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerResponse
import com.google.mlkit.genai.speechrecognition.speechRecognizerRequest
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Les sous-titres transcrits sur le téléphone avec ML Kit (bêta). Deux modes, essayés dans l'ordre :
 * - avancé (Gemini Nano) : quelques téléphones haut de gamme ; français et indonésien ;
 * - de base : Android 12 et plus ; français, mais pas l'indonésien à ce jour.
 *
 * Rien n'est supposé : c'est `checkStatus()` qui dit ce que ce téléphone sait faire pour cette langue.
 * Partout ailleurs, l'app passe par Speechmatics.
 */
// Bibliothèque en bêta : quelle que soit l'erreur, l'appel continue et Speechmatics prend le relais.
@Suppress("TooGenericExceptionCaught")
class MlKitTranscriber(
    context: Context,
    private val scope: CoroutineScope,
    /** Le micro de l'appel, déjà ouvert par LiveKit : ML Kit ne peut pas l'ouvrir une deuxième fois. */
    private val setMicListener: (((ByteArray, Int) -> Unit)?) -> Unit,
) : DeviceTranscriber {
    private val models = MlKitModels(context, scope)
    private var ready: Pair<String, SpeechRecognizer>? = null
    private var job: Job? = null

    override fun prepare(language: String, onResult: (DeviceSpeechStatus) -> Unit) {
        val locale = MlKitModels.LOCALES[language]
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || locale == null) {
            onResult(DeviceSpeechStatus.Unavailable)
            return
        }
        scope.launch {
            val found = withTimeoutOrNull(CHECK_TIMEOUT_MS) { models.find(locale) }
            if (found != null) {
                ready?.second?.close()
                ready = language to found
            }
            onResult(if (found != null) DeviceSpeechStatus.Ready else DeviceSpeechStatus.Unavailable)
        }
    }

    /** ML Kit n'a pas de réglage pour le vocabulaire de l'appel : [vocabulary] n'est pas utilisé. */
    override fun start(language: String, vocabulary: List<String>, listener: DeviceTranscriptListener) {
        stopListening()
        val client = ready?.takeIf { it.first == language }?.second
        if (client == null) {
            listener.onFailed("prepare() manquant")
            return
        }
        ready = null
        val audio = Channel<ByteArray>(capacity = AUDIO_BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        val resampler = PcmTo16k()
        setMicListener { pcm, rate -> audio.trySend(resampler.convert(pcm, rate)) }
        job = scope.launch {
            try {
                var short = 0
                // ML Kit peut clore une session d'elle-même (long silence) : on en rouvre une.
                while (isActive && short < MAX_SHORT_SESSIONS) {
                    val since = SystemClock.elapsedRealtime()
                    recognise(client, audio, listener)
                    if (SystemClock.elapsedRealtime() - since < SHORT_SESSION_MS) short++ else short = 0
                }
                listener.onFailed("ML Kit s'arrête aussitôt")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Reconnaissance interrompue : ${e.message}")
                listener.onFailed(e.message ?: "ML Kit")
            } finally {
                client.close()
            }
        }
    }

    /** Une session : le micro passe dans un tube, que ML Kit lit comme un fichier audio sans fin. */
    private suspend fun recognise(
        client: SpeechRecognizer,
        audio: Channel<ByteArray>,
        listener: DeviceTranscriptListener,
    ) =
        coroutineScope {
            val (readEnd, writeEnd) = ParcelFileDescriptor.createPipe()
            val source = AudioSource.fromPfd(readEnd, AudioSource.Mode.STREAMING)
            val writer = launch(Dispatchers.IO) {
                try {
                    ParcelFileDescriptor.AutoCloseOutputStream(writeEnd).use { out ->
                        for (pcm in audio) out.write(pcm)
                    }
                } catch (_: IOException) {
                    // ML Kit a fermé le tube : la session est finie.
                }
            }
            try {
                client.startRecognition(speechRecognizerRequest { audioSource = source })
                    .takeWhile { it !is SpeechRecognizerResponse.CompletedResponse }
                    .collect { response ->
                        when (response) {
                            is SpeechRecognizerResponse.PartialTextResponse -> listener.onPartial(response.text)
                            is SpeechRecognizerResponse.FinalTextResponse -> listener.onFinal(response.text)
                            is SpeechRecognizerResponse.ErrorResponse -> throw response.e
                            else -> Unit
                        }
                    }
            } finally {
                // Fermer le côté lecture débloque l'écriture en cours, s'il y en a une.
                runCatching { source.close() }
                writer.cancel()
            }
        }

    override fun stop() {
        stopListening()
        ready?.second?.close()
        ready = null
    }

    private fun stopListening() {
        setMicListener(null)
        job?.cancel()
        job = null
    }

    private companion object {
        const val TAG = "Ziko.MlKit"
        const val CHECK_TIMEOUT_MS = 4_000L
        const val AUDIO_BUFFER = 200
        const val SHORT_SESSION_MS = 2_000L
        const val MAX_SHORT_SESSIONS = 3
    }
}
