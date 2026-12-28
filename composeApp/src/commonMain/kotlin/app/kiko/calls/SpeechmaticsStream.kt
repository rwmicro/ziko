package app.kiko.calls

import app.kiko.data.TranscriptionAccess
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.http.encodeURLParameter
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Mon micro vers Speechmatics, quand le téléphone ne sait pas transcrire lui-même. */
internal class SpeechmaticsStream(private val channel: CallTranscriptChannel) {
    /**
     * Une connexion, jusqu'à ce que le service la ferme ou que la coroutine soit annulée.
     * [access] est demandé une fois le micro ouvert : la clé ne vit que quelques minutes et ne sert
     * qu'à une connexion. S'il rend null, rien n'est envoyé.
     */
    suspend fun run(language: String, sink: TranscriptSink, access: suspend () -> TranscriptionAccess?) {
        val audio = Channel<Pair<ByteArray, Int>>(AUDIO_BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        channel.setMicListener { pcm, rate -> audio.trySend(pcm to rate) }
        val client = HttpClient { install(WebSockets) }
        val assembler = SentenceAssembler()
        try {
            val first = audio.receive()
            val key = access()
            val url = key?.url
            val jwt = key?.jwt
            if (url == null || jwt == null) return
            val ws = client.webSocketSession("$url?jwt=${jwt.encodeURLParameter()}")
            ws.send(Frame.Text(startRecognition(language, first.second, key.vocabulary).toString()))
            coroutineScope {
                val sender = launch {
                    ws.send(Frame.Binary(true, first.first))
                    for ((pcm, _) in audio) ws.send(Frame.Binary(true, pcm))
                }
                try {
                    for (frame in ws.incoming) {
                        val text = (frame as? Frame.Text)?.readText().orEmpty()
                        val msg = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                        if (msg != null && !read(msg, assembler, sink)) break
                    }
                } finally {
                    sender.cancel()
                    runCatching { ws.close() }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Transcription indisponible : l'appel continue sans sous-titres.
        } finally {
            channel.setMicListener(null)
            audio.close()
            client.close()
            assembler.flush()?.let(sink::sentence)
        }
    }

    /** Rend false quand le service a signalé une erreur. */
    private fun read(msg: JsonObject, assembler: SentenceAssembler, sink: TranscriptSink): Boolean {
        when (msg["message"]?.jsonPrimitive?.contentOrNull) {
            "AddPartialTranscript" ->
                assembler.pending(transcript(msg)).takeIf { it.isNotEmpty() }?.let(sink::partial)
            "AddTranscript" -> {
                duration(msg)?.let(sink::spoken)
                assembler.addFinal(transcript(msg)).forEach(sink::sentence)
                assembler.pending("").takeIf { it.isNotEmpty() }?.let(sink::partial)
            }
            "EndOfUtterance" -> assembler.flush()?.let(sink::sentence)
            "Error" -> return false
        }
        return true
    }

    private fun duration(msg: JsonObject): Double? {
        val meta = msg["metadata"] as? JsonObject
        val start = meta?.get("start_time")?.jsonPrimitive?.doubleOrNull
        val end = meta?.get("end_time")?.jsonPrimitive?.doubleOrNull
        // Un résultat sans mot (silence) a une durée mais pas de texte : il ne compte pas.
        if (start == null || end == null) return null
        return (end - start).takeIf { it > 0 && transcript(msg).isNotBlank() }
    }

    private fun transcript(msg: JsonObject): String =
        msg["metadata"]?.jsonObject?.get("transcript")?.jsonPrimitive?.contentOrNull.orEmpty().trim()

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private const val AUDIO_BUFFER = 200

        /** Réglages de la section 1 : partiels, ponctuation, vocabulaire, fin de tour de parole. */
        fun startRecognition(language: String, sampleRate: Int, vocabulary: List<String>) = buildJsonObject {
            put("message", "StartRecognition")
            putJsonObject("audio_format") {
                put("type", "raw")
                put("encoding", "pcm_s16le")
                put("sample_rate", sampleRate)
            }
            putJsonObject("transcription_config") {
                put("language", language)
                put("operating_point", "enhanced")
                put("enable_partials", true)
                put("max_delay", 1.5)
                putJsonObject("conversation_config") { put("end_of_utterance_silence_trigger", 0.8) }
                if (vocabulary.isNotEmpty()) {
                    putJsonArray("additional_vocab") {
                        vocabulary.forEach { word -> addJsonObject { put("content", word) } }
                    }
                }
            }
        }
    }
}
