package app.kiko.calls

import app.kiko.data.CallTranscriptLine
import app.kiko.data.TranscriptionAccess
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.http.encodeURLParameter
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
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

/**
 * Ce que le son de l'appel offre en plus pour les sous-titres. Facultatif : un [CallMedia] qui ne
 * l'implémente pas (iPhone pour l'instant) n'a simplement pas de sous-titres réels.
 *
 * Chaque téléphone transcrit son propre micro et envoie ses lignes à l'autre par LiveKit :
 * l'audio ne quitte le téléphone que vers le service de transcription.
 */
interface CallTranscriptChannel {
    /** Le son du micro local, PCM 16 bits petit-boutiste mono. null : arrêter. */
    fun setMicListener(listener: ((pcm: ByteArray, sampleRate: Int) -> Unit)?)
    fun sendTranscript(payload: ByteArray)
    fun setTranscriptListener(listener: ((payload: ByteArray) -> Unit)?)
}

/** Ce qui passe entre les deux téléphones. */
@Serializable
internal data class TranscriptPacket(
    /** "want" : l'autre a allumé les sous-titres ; "line" : une ligne de transcription. */
    val t: String,
    val id: String = "",
    val text: String = "",
    val final: Boolean = false,
)

/**
 * Découpe un flux de transcription en phrases grâce à la ponctuation automatique.
 * Seules les phrases finies partent à la traduction.
 */
internal class SentenceAssembler {
    private var buffer = ""

    /** Ajoute un résultat final ; rend les phrases terminées. */
    fun addFinal(text: String): List<String> {
        buffer = join(buffer, text)
        val out = mutableListOf<String>()
        while (true) {
            val end = SENTENCE_END.find(buffer) ?: break
            val cut = end.range.last + 1
            buffer.substring(0, cut).trim().takeIf { it.isNotEmpty() }?.let(out::add)
            buffer = buffer.substring(cut).trimStart()
        }
        return out
    }

    /** Fin de tour de parole (silence) : ce qui reste est une phrase. */
    fun flush(): String? = buffer.trim().takeIf { it.isNotEmpty() }.also { buffer = "" }

    /** Ce qu'on affiche en gris : la phrase en cours plus le résultat intermédiaire. */
    fun pending(partial: String): String = join(buffer, partial).trim()

    private fun join(a: String, b: String): String = when {
        a.isEmpty() -> b
        b.isEmpty() -> a
        b.first() in ".,!?;:…" -> a + b
        else -> "$a $b"
    }

    private companion object {
        val SENTENCE_END = Regex("[.!?…]+[\"»”)]*(?=\\s|$)")
    }
}

/**
 * Les sous-titres d'un appel : mon micro vers Speechmatics, mes lignes vers l'autre,
 * et les siennes vers moi.
 */
class LiveTranscription(
    private val channel: CallTranscriptChannel,
    private val access: suspend () -> TranscriptionAccess?,
    private val partnerName: String,
    private val meName: String,
    private val scope: CoroutineScope,
    private val now: () -> Long,
) {
    private val current = MutableStateFlow<List<CallTranscriptLine>>(emptyList())
    val lines: StateFlow<List<CallTranscriptLine>> = current

    private var cachedAccess: TranscriptionAccess? = null
    private var session: Job? = null
    private var language: String? = null
    private var wanted = false
    private var seq = 0

    fun start() {
        channel.setTranscriptListener { bytes -> onPacket(bytes) }
    }

    /** J'allume les sous-titres : je transcris mon micro et je demande à l'autre de faire pareil. */
    fun want(language: String) {
        wanted = true
        send(TranscriptPacket(t = "want"))
        transcribe(language)
    }

    /** La moitié de l'appel change de langue : on relance le flux dans la nouvelle langue. */
    fun languageChanged(language: String) {
        if (wanted && language != this.language) transcribe(language)
    }

    fun stop() {
        session?.cancel()
        session = null
        channel.setMicListener(null)
        channel.setTranscriptListener(null)
    }

    private fun onPacket(bytes: ByteArray) {
        val packet = runCatching { json.decodeFromString(TranscriptPacket.serializer(), bytes.decodeToString()) }
            .getOrNull() ?: return
        when (packet.t) {
            // L'autre a allumé les sous-titres : je transcris aussi mon micro, pour lui.
            "want" -> if (session?.isActive != true) {
                wanted = true
                language?.let(::transcribe)
            }
            "line" -> upsert(
                CallTranscriptLine(
                    id = "p-${packet.id}",
                    speakerName = partnerName,
                    isMe = false,
                    text = packet.text.take(MAX_LINE),
                    isFinal = packet.final,
                    atMillis = now(),
                ),
            )
        }
    }

    /** Langue de départ, connue même si c'est l'autre qui a allumé les sous-titres. */
    fun setInitialLanguage(language: String) {
        if (this.language == null) this.language = language
        if (wanted && session == null) transcribe(language)
    }

    private fun transcribe(language: String) {
        this.language = language
        session?.cancel()
        session = scope.launch {
            val ok = cachedAccess ?: runCatching { access() }.getOrNull()?.also { cachedAccess = it }
            ok ?: return@launch
            runSession(ok, language)
        }
    }

    private suspend fun runSession(access: TranscriptionAccess, language: String) {
        val audio = Channel<Pair<ByteArray, Int>>(capacity = AUDIO_BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        channel.setMicListener { pcm, rate -> audio.trySend(pcm to rate) }
        val client = HttpClient { install(WebSockets) }
        val assembler = SentenceAssembler()
        var partialId = nextId()
        try {
            val first = audio.receive()
            val ws = client.webSocketSession("${access.url}?jwt=${access.jwt.encodeURLParameter()}")
            ws.send(Frame.Text(startRecognition(language, first.second, access.vocabulary).toString()))
            val sender = scope.launch {
                ws.send(Frame.Binary(true, first.first))
                for ((pcm, _) in audio) ws.send(Frame.Binary(true, pcm))
            }
            try {
                for (frame in ws.incoming) {
                    if (frame !is Frame.Text) continue
                    val msg = runCatching { json.parseToJsonElement(frame.readText()).jsonObject }.getOrNull() ?: continue
                    when (msg["message"]?.jsonPrimitive?.contentOrNull) {
                        "AddPartialTranscript" -> {
                            val text = assembler.pending(transcript(msg))
                            if (text.isNotEmpty()) mine(partialId, text, final = false)
                        }
                        "AddTranscript" -> {
                            countSpoken(msg, language)
                            assembler.addFinal(transcript(msg)).forEach { sentence ->
                                mine(partialId, sentence, final = true)
                                partialId = nextId()
                            }
                            assembler.pending("").takeIf { it.isNotEmpty() }?.let { mine(partialId, it, final = false) }
                        }
                        "EndOfUtterance" -> assembler.flush()?.let {
                            mine(partialId, it, final = true)
                            partialId = nextId()
                        }
                        "Error" -> break
                    }
                }
            } finally {
                sender.cancel()
                runCatching { ws.close() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Transcription indisponible : l'appel continue sans sous-titres.
        } finally {
            channel.setMicListener(null)
            audio.close()
            client.close()
            assembler.flush()?.let { mine(partialId, it, final = true) }
        }
    }

    /** Secondes que j'ai parlées dans chaque langue (durées des résultats définitifs). */
    private val spoken = mutableMapOf<String, Double>()

    fun spokenSeconds(): Map<String, Int> = spoken.mapValues { it.value.toInt() }.filterValues { it > 0 }

    private fun countSpoken(msg: JsonObject, language: String) {
        val meta = msg["metadata"] as? JsonObject ?: return
        val start = meta["start_time"]?.jsonPrimitive?.doubleOrNull ?: return
        val end = meta["end_time"]?.jsonPrimitive?.doubleOrNull ?: return
        // Un résultat sans mot (silence) a une durée mais pas de texte : il ne compte pas.
        if (transcript(msg).isBlank() || end <= start) return
        spoken[language] = (spoken[language] ?: 0.0) + (end - start)
    }

    private fun mine(id: String, text: String, final: Boolean) {
        upsert(
            CallTranscriptLine(
                id = "m-$id",
                speakerName = meName,
                isMe = true,
                text = text.take(MAX_LINE),
                isFinal = final,
                atMillis = now(),
            ),
        )
        send(TranscriptPacket(t = "line", id = id, text = text.take(MAX_LINE), final = final))
    }

    private fun upsert(line: CallTranscriptLine) {
        current.update { list ->
            val at = list.indexOfFirst { it.id == line.id }
            when {
                at < 0 -> (list + line).takeLast(MAX_LINES)
                list[at].isFinal -> list
                else -> list.toMutableList().also { it[at] = line }
            }
        }
    }

    private fun send(packet: TranscriptPacket) {
        runCatching { channel.sendTranscript(json.encodeToString(TranscriptPacket.serializer(), packet).encodeToByteArray()) }
    }

    private fun nextId(): String = "${now()}-${seq++}"

    private fun transcript(msg: JsonObject): String =
        msg["metadata"]?.jsonObject?.get("transcript")?.jsonPrimitive?.contentOrNull.orEmpty().trim()

    internal companion object {
        val json = Json { ignoreUnknownKeys = true }
        const val MAX_LINES = 60
        const val MAX_LINE = 500
        const val AUDIO_BUFFER = 200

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
