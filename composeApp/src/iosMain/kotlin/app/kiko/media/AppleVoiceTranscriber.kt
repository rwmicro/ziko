@file:OptIn(ExperimentalForeignApi::class)

package app.kiko.media

import app.kiko.device.toNSData
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.Foundation.NSFileManager
import platform.Foundation.NSLocale
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.writeToURL
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFSpeechRecognizerAuthorizationStatus
import platform.Speech.SFSpeechURLRecognitionRequest

/** La reconnaissance d'Apple, forcée sur l'iPhone : sans le modèle de la langue, on ne transcrit pas. */
internal class AppleVoiceTranscriber : VoiceTranscriber {
    override suspend fun transcribe(audio: ByteArray, extension: String, language: String): VoiceTranscript =
        withContext(Dispatchers.Main) {
            val locale = Locales[language]?.let { NSLocale(localeIdentifier = it) }
            val recognizer = locale?.let { SFSpeechRecognizer(locale = it) }
            when {
                recognizer == null || !recognizer.supportsOnDeviceRecognition -> VoiceTranscript.Unavailable
                !authorized() -> VoiceTranscript.Refused
                else ->
                    withTimeoutOrNull(TIMEOUT_MS) { recognise(recognizer, audio, extension) } ?: VoiceTranscript.Nothing
            }
        }

    private suspend fun authorized(): Boolean = suspendCancellableCoroutine { cont ->
        SFSpeechRecognizer.requestAuthorization { status ->
            val ok = status == SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized
            if (cont.isActive) cont.resume(ok)
        }
    }

    private suspend fun recognise(
        recognizer: SFSpeechRecognizer,
        audio: ByteArray,
        extension: String,
    ): VoiceTranscript {
        val url = NSURL.fileURLWithPath(NSTemporaryDirectory() + "transcrire-" + NSUUID().UUIDString + "." + extension)
        if (!audio.toNSData().writeToURL(url, atomically = true)) return VoiceTranscript.Nothing
        try {
            return suspendCancellableCoroutine { cont ->
                val request = SFSpeechURLRecognitionRequest(uRL = url)
                request.requiresOnDeviceRecognition = true
                request.shouldReportPartialResults = false
                val task = recognizer.recognitionTaskWithRequest(request) { result, error ->
                    if (cont.isActive && (error != null || result?.isFinal() == true)) {
                        val text = result?.bestTranscription?.formattedString.orEmpty().trim()
                        cont.resume(if (text.isEmpty()) VoiceTranscript.Nothing else VoiceTranscript.Text(text))
                    }
                }
                cont.invokeOnCancellation { task.cancel() }
            }
        } finally {
            NSFileManager.defaultManager.removeItemAtURL(url, null)
        }
    }

    private companion object {
        const val TIMEOUT_MS = 60_000L
        val Locales = mapOf("fr" to "fr-FR", "id" to "id-ID")
    }
}
