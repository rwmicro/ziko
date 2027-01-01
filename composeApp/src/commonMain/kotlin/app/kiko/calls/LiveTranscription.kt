package app.kiko.calls

import app.kiko.data.CallTranscriptLine
import app.kiko.data.TranscriptionAccess
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Ce que le son de l'appel offre en plus pour les sous-titres. Facultatif : un [CallMedia] qui ne
 * l'implémente pas n'a simplement pas de sous-titres réels.
 *
 * Chaque téléphone transcrit son propre micro et envoie ses lignes à l'autre par LiveKit :
 * l'audio reste sur le téléphone quand il sait transcrire, sinon il va au service de transcription.
 */
interface CallTranscriptChannel {
    /** La reconnaissance vocale du téléphone ; null s'il n'en a pas. */
    val deviceTranscriber: DeviceTranscriber?

    /** Le son du micro local, PCM 16 bits petit-boutiste mono. null : arrêter. */
    fun setMicListener(listener: ((pcm: ByteArray, sampleRate: Int) -> Unit)?)
    fun sendTranscript(payload: ByteArray)
    fun setTranscriptListener(listener: ((payload: ByteArray) -> Unit)?)
}

/** Ce qui passe entre les deux téléphones. */
@Serializable
internal data class TranscriptPacket(
    /**
     * - "want" : l'autre voudrait des sous-titres, il faut mon accord ;
     * - "yes", "no" : la réponse ;
     * - "stop" : l'un des deux arrête, donc les deux ;
     * - "line" : une ligne de transcription.
     */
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

/** Où en est la demande que j'ai faite à l'autre. */
enum class PartnerAnswer { None, Waiting, Accepted, Refused, Stopped }

data class SubtitlesStatus(
    val partner: PartnerAnswer = PartnerAnswer.None,
    /** L'autre voudrait des sous-titres et attend ma réponse. */
    val asked: Boolean = false,
    /** Nous sommes d'accord tous les deux : ma voix est transcrite. */
    val sharing: Boolean = false,
)

/**
 * Les sous-titres d'un appel : mon micro transcrit, mes lignes vers l'autre, et les siennes vers moi.
 *
 * Rien n'est transcrit, d'un côté comme de l'autre, avant que les deux aient dit oui ; et dès que l'un
 * arrête, les deux s'arrêtent. Mon micro passe par le téléphone s'il sait faire ([DeviceTranscriber]),
 * sinon par Speechmatics.
 */
class LiveTranscription(
    private val channel: CallTranscriptChannel,
    /** `local` : le vocabulaire et les prénoms seulement, sans clé Speechmatics. */
    private val access: suspend (local: Boolean) -> TranscriptionAccess?,
    private val partnerName: String,
    private val meName: String,
    private val scope: CoroutineScope,
    private val now: () -> Long,
) {
    private val current = MutableStateFlow<List<CallTranscriptLine>>(emptyList())
    val lines: StateFlow<List<CallTranscriptLine>> = current

    private val state = MutableStateFlow(SubtitlesStatus())
    val status: StateFlow<SubtitlesStatus> = state

    private val cloud = SpeechmaticsStream(channel)
    private var session: Job? = null
    private var asking: Job? = null
    private var language: String? = null
    private var refusals = 0
    private var seq = 0

    fun start() {
        channel.setTranscriptListener { bytes -> onPacket(bytes) }
    }

    /** J'allume les sous-titres : l'autre doit être d'accord avant que quoi que ce soit commence. */
    fun want() {
        val s = state.value
        when {
            s.sharing || s.partner == PartnerAnswer.Waiting -> Unit
            // Il me le demandait justement.
            s.asked -> accept()
            else -> {
                state.value = SubtitlesStatus(partner = PartnerAnswer.Waiting)
                asking = scope.launch {
                    // L'app de l'autre peut être à l'arrière-plan : on redemande un moment.
                    repeat(ASK_TIMES) {
                        send(TranscriptPacket(t = "want"))
                        delay(ASK_EVERY_MS)
                    }
                }
            }
        }
    }

    fun accept() {
        send(TranscriptPacket(t = "yes"))
        begin()
    }

    fun refuse() {
        refusals++
        state.update { it.copy(asked = false) }
        send(TranscriptPacket(t = "no"))
    }

    /** J'arrête les sous-titres, pour nous deux. */
    fun leave() {
        val s = state.value
        if (s.sharing || s.partner == PartnerAnswer.Waiting) send(TranscriptPacket(t = "stop"))
        end(PartnerAnswer.None)
    }

    /** La langue de la moitié en cours ; à son changement, on relance le flux dans la nouvelle. */
    fun setLanguage(language: String) {
        val changed = language != this.language
        this.language = language
        if (state.value.sharing && (changed || session == null)) transcribe(language)
    }

    fun stop() {
        leave()
        channel.setMicListener(null)
        channel.setTranscriptListener(null)
    }

    private fun onPacket(bytes: ByteArray) {
        val packet = runCatching { json.decodeFromString(TranscriptPacket.serializer(), bytes.decodeToString()) }
            .getOrNull() ?: return
        val s = state.value
        val waiting = s.partner == PartnerAnswer.Waiting
        when (packet.t) {
            "want" -> onWant(s, waiting)
            "yes" -> if (waiting) begin()
            "no" -> if (waiting) end(PartnerAnswer.Refused)
            "stop" -> onStop(s, waiting)
            "line" -> {
                // Une ancienne version de l'app ne répond pas « yes » : elle transcrit directement.
                if (waiting) begin()
                if (state.value.sharing) onPartnerLine(packet)
            }
        }
    }

    /** L'autre voudrait des sous-titres. */
    private fun onWant(s: SubtitlesStatus, waiting: Boolean) = when {
        s.sharing -> send(TranscriptPacket(t = "yes"))
        // Nous l'avons demandé tous les deux.
        waiting -> accept()
        // Deux refus : on ne repose plus la question pendant cet appel.
        refusals >= MAX_REFUSALS -> send(TranscriptPacket(t = "no"))
        else -> state.value = SubtitlesStatus(asked = true)
    }

    /** L'autre arrête, ou retire sa demande avant que j'aie répondu. */
    private fun onStop(s: SubtitlesStatus, waiting: Boolean) {
        if (s.asked) end(PartnerAnswer.None) else if (s.sharing || waiting) end(PartnerAnswer.Stopped)
    }

    private fun onPartnerLine(packet: TranscriptPacket) = upsert(
        CallTranscriptLine(
            id = "p-${packet.id}",
            speakerName = partnerName,
            isMe = false,
            text = packet.text.take(MAX_LINE),
            isFinal = packet.final,
            atMillis = now(),
        ),
    )

    private fun begin() {
        asking?.cancel()
        state.value = SubtitlesStatus(partner = PartnerAnswer.Accepted, sharing = true)
        language?.let(::transcribe)
    }

    private fun end(answer: PartnerAnswer) {
        asking?.cancel()
        session?.cancel()
        session = null
        state.value = SubtitlesStatus(partner = answer)
    }

    private fun transcribe(language: String) {
        val previous = session
        previous?.cancel()
        session = scope.launch {
            // Un seul flux à la fois : l'ancien rend le micro avant que le nouveau le prenne.
            previous?.join()
            val sink = Mine(language)
            val device = channel.deviceTranscriber
            when (device?.status(language) ?: DeviceSpeechStatus.Unavailable) {
                DeviceSpeechStatus.Ready -> {
                    // Sans réponse du serveur, on transcrit quand même : il manque juste le vocabulaire.
                    val words = accessOrNull(local = true)?.vocabulary.orEmpty()
                    device?.run(language, words, sink, now)
                    viaCloud(language, sink)
                }
                DeviceSpeechStatus.Unavailable -> viaCloud(language, sink)
                DeviceSpeechStatus.Refused -> leave()
            }
        }
    }

    /** Speechmatics, reconnecté quelques fois s'il coupe, avec une nouvelle clé à chaque fois. */
    private suspend fun viaCloud(language: String, sink: TranscriptSink) {
        repeat(CLOUD_CONNECTIONS) { attempt ->
            if (attempt > 0) delay(CLOUD_RETRY_MS * attempt)
            cloud.run(language, sink) { accessOrNull(local = false) }
        }
    }

    private suspend fun accessOrNull(local: Boolean): TranscriptionAccess? =
        try {
            access(local)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    /** Secondes que j'ai parlées dans chaque langue. */
    private val spoken = mutableMapOf<String, Double>()

    fun spokenSeconds(): Map<String, Int> = spoken.mapValues { it.value.toInt() }.filterValues { it > 0 }

    /** Mes phrases : à l'écran et chez l'autre. */
    private inner class Mine(private val language: String) : TranscriptSink {
        private var id = nextId()

        override fun partial(text: String) = publish(text, final = false)

        override fun sentence(text: String) {
            publish(text, final = true)
            id = nextId()
        }

        override fun spoken(seconds: Double) {
            spoken[language] = (spoken[language] ?: 0.0) + seconds
        }

        private fun publish(text: String, final: Boolean) {
            val line = text.take(MAX_LINE)
            upsert(
                CallTranscriptLine(
                    id = "m-$id",
                    speakerName = meName,
                    isMe = true,
                    text = line,
                    isFinal = final,
                    atMillis = now(),
                ),
            )
            send(TranscriptPacket(t = "line", id = id, text = line, final = final))
        }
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
        runCatching {
            channel.sendTranscript(json.encodeToString(TranscriptPacket.serializer(), packet).encodeToByteArray())
        }
    }

    private fun nextId(): String = "${now()}-${seq++}"

    internal companion object {
        val json = Json { ignoreUnknownKeys = true }
        const val MAX_LINES = 60
        const val MAX_LINE = 500
        const val MAX_REFUSALS = 2
        const val ASK_TIMES = 6
        const val ASK_EVERY_MS = 10_000L
        const val CLOUD_CONNECTIONS = 3
        const val CLOUD_RETRY_MS = 2_000L
    }
}
