package app.kiko.android.calls

import android.content.Context
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import app.kiko.calls.PcmTo16k
import app.kiko.calls.toMono
import app.kiko.media.VoiceTranscriber
import app.kiko.media.VoiceTranscript
import com.google.mlkit.genai.common.audio.AudioSource
import com.google.mlkit.genai.speechrecognition.SpeechRecognizer
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerResponse
import com.google.mlkit.genai.speechrecognition.speechRecognizerRequest
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Transcrit un vocal reçu avec ML Kit, sur le téléphone : le fichier est décodé en mémoire, ramené
 * à 16 kHz mono, et passé à ML Kit par un tube. Rien n'est écrit sur le disque ni envoyé.
 */
class MlKitVoiceTranscriber(context: Context, scope: CoroutineScope) : VoiceTranscriber {
    private val models = MlKitModels(context, scope)

    @Suppress("TooGenericExceptionCaught", "ReturnCount") // ML Kit (bêta) et MediaCodec lèvent des types variés
    override suspend fun transcribe(audio: ByteArray, extension: String, language: String): VoiceTranscript {
        val locale = MlKitModels.LOCALES[language]
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || locale == null) return VoiceTranscript.Unavailable
        val client = withTimeoutOrNull(CHECK_TIMEOUT_MS) { models.find(locale) } ?: return VoiceTranscript.Unavailable
        return try {
            val text = withTimeoutOrNull(TIMEOUT_MS) { recognise(client, audio) }.orEmpty().trim()
            if (text.isEmpty()) VoiceTranscript.Nothing else VoiceTranscript.Text(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Vocal non transcrit : ${e.message}")
            VoiceTranscript.Nothing
        } finally {
            client.close()
        }
    }

    private suspend fun recognise(client: SpeechRecognizer, audio: ByteArray): String = coroutineScope {
        val (readEnd, writeEnd) = ParcelFileDescriptor.createPipe()
        val source = AudioSource.fromPfd(readEnd, AudioSource.Mode.STREAMING)
        val writer = launch(Dispatchers.IO) {
            try {
                // Fermer le tube dit à ML Kit que le vocal est fini.
                ParcelFileDescriptor.AutoCloseOutputStream(writeEnd).use { decode(audio, it) }
            } catch (_: IOException) {
                // ML Kit a fermé le tube avant la fin.
            }
        }
        val said = StringBuilder()
        try {
            client.startRecognition(speechRecognizerRequest { audioSource = source })
                .takeWhile { it !is SpeechRecognizerResponse.CompletedResponse }
                .collect { response ->
                    when (response) {
                        is SpeechRecognizerResponse.FinalTextResponse -> said.append(response.text).append(' ')
                        is SpeechRecognizerResponse.ErrorResponse -> throw response.e
                        else -> Unit
                    }
                }
        } finally {
            withContext(Dispatchers.IO) { runCatching { source.close() } }
            writer.cancel()
        }
        said.toString()
    }

    /** Décode le fichier (AAC, Opus…) et écrit du PCM 16 bits, 16 kHz, mono. */
    private fun decode(audio: ByteArray, out: OutputStream) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(InMemory(audio))
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
            } ?: return
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME).orEmpty())
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            pump(extractor, decoder, out)
        } finally {
            codec?.release()
            extractor.release()
        }
    }

    private fun pump(extractor: MediaExtractor, decoder: MediaCodec, out: OutputStream) {
        val info = MediaCodec.BufferInfo()
        val resampler = PcmTo16k()
        var fed = false
        while (true) {
            if (!fed) fed = feed(extractor, decoder)
            val index = decoder.dequeueOutputBuffer(info, STEP_US)
            if (index < 0) continue
            if (info.size > 0) {
                val pcm = ByteArray(info.size)
                decoder.getOutputBuffer(index)?.get(pcm)
                val format = decoder.outputFormat
                val mono = toMono(pcm, format.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
                out.write(resampler.convert(mono, format.getInteger(MediaFormat.KEY_SAMPLE_RATE)))
            }
            decoder.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
        }
    }

    /** Donne un morceau du fichier au décodeur ; vrai quand tout est donné. */
    private fun feed(extractor: MediaExtractor, decoder: MediaCodec): Boolean {
        val index = decoder.dequeueInputBuffer(STEP_US)
        if (index < 0) return false
        val size = decoder.getInputBuffer(index)?.let { extractor.readSampleData(it, 0) } ?: -1
        val done = size < 0
        if (done) {
            decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        } else {
            decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
            extractor.advance()
        }
        return done
    }

    /** Le fichier reste en mémoire : MediaExtractor le lit comme s'il était sur le disque. */
    private class InMemory(private val bytes: ByteArray) : MediaDataSource() {
        override fun getSize(): Long = bytes.size.toLong()

        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= bytes.size) return -1
            val count = minOf(size, bytes.size - position.toInt())
            bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
            return count
        }

        override fun close() = Unit
    }

    private companion object {
        const val TAG = "Ziko.MlKit"
        const val CHECK_TIMEOUT_MS = 4_000L
        const val TIMEOUT_MS = 60_000L
        const val STEP_US = 10_000L
    }
}
