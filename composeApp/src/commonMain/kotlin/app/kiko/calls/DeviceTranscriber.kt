package app.kiko.calls

import kotlin.coroutines.resume
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.suspendCancellableCoroutine

/** Ce que la reconnaissance vocale du téléphone répond pour une langue. */
enum class DeviceSpeechStatus {
    /** Modèle présent : la voix ne quitte pas le téléphone. */
    Ready,

    /** Téléphone, langue ou modèle absent : on passe par Speechmatics. */
    Unavailable,

    /** La personne a refusé la permission du système : on ne transcrit pas, ni ici ni en ligne. */
    Refused,
}

/**
 * La reconnaissance vocale du téléphone : ML Kit sur Android, Speech d'Apple sur iPhone. Elle écoute
 * elle-même le micro de l'appel, toujours en local ; l'implémentation ne doit jamais envoyer le son.
 */
interface DeviceTranscriber {
    /**
     * Prêt pour cette langue (« fr », « id ») ? Peut demander la permission du système, et lancer le
     * téléchargement du modèle : dans ce cas répondre [DeviceSpeechStatus.Unavailable] tout de suite,
     * il servira au prochain appel.
     */
    fun prepare(language: String, onResult: (DeviceSpeechStatus) -> Unit)
    fun start(language: String, vocabulary: List<String>, listener: DeviceTranscriptListener)
    fun stop()
}

interface DeviceTranscriptListener {
    /** Ce qui est compris de la phrase en cours : remplace le précédent. */
    fun onPartial(text: String)

    /** Fin de la phrase ou du tour de parole. */
    fun onFinal(text: String)

    /** La reconnaissance s'est arrêtée toute seule : la suite passe par Speechmatics. */
    fun onFailed(message: String)
}

/** Ce que la transcription de mon micro produit, d'où qu'elle vienne. */
internal interface TranscriptSink {
    fun partial(text: String)
    fun sentence(text: String)

    /** Durée parlée, pour l'équilibre des langues à la fin de l'appel. */
    fun spoken(seconds: Double)
}

internal suspend fun DeviceTranscriber.status(language: String): DeviceSpeechStatus =
    suspendCancellableCoroutine { cont ->
        prepare(language) { status -> if (cont.isActive) cont.resume(status) }
    }

/** Transcrit sur le téléphone jusqu'à l'annulation ; rend la main seulement si la reconnaissance lâche. */
internal suspend fun DeviceTranscriber.run(
    language: String,
    vocabulary: List<String>,
    sink: TranscriptSink,
    now: () -> Long,
) {
    // Les rappels arrivent d'un autre fil : tout repasse par la coroutine de l'appel.
    val events = Channel<DeviceEvent>(Channel.UNLIMITED)
    val assembler = SentenceAssembler()
    var pending = ""
    var since: Long? = null
    fun hear(text: String) {
        if (text.isEmpty()) return
        since = since ?: now()
        pending = text
        sink.partial(text)
    }
    fun finish(text: String) {
        if (text.isNotEmpty()) {
            (assembler.addFinal(text) + listOfNotNull(assembler.flush())).forEach(sink::sentence)
            sink.spoken(spokenSeconds(text, since?.let { now() - it }))
        }
        pending = ""
        since = null
    }
    start(language, vocabulary, Relay(events))
    try {
        for (event in events) {
            when (event) {
                is DeviceEvent.Partial -> hear(event.text)
                is DeviceEvent.Final -> finish(event.text)
                DeviceEvent.Failed -> return
            }
        }
    } finally {
        stop()
        // Une phrase entamée reste à l'écran telle qu'elle a été comprise.
        finish(pending)
    }
}

private sealed interface DeviceEvent {
    data class Partial(val text: String) : DeviceEvent
    data class Final(val text: String) : DeviceEvent
    data object Failed : DeviceEvent
}

private class Relay(private val events: SendChannel<DeviceEvent>) : DeviceTranscriptListener {
    override fun onPartial(text: String) {
        events.trySend(DeviceEvent.Partial(text.trim()))
    }

    override fun onFinal(text: String) {
        events.trySend(DeviceEvent.Final(text.trim()))
    }

    override fun onFailed(message: String) {
        events.trySend(DeviceEvent.Failed)
    }
}

/**
 * La reconnaissance du téléphone ne donne pas de durée : on prend le temps entre le premier mot
 * compris et la fin de la phrase, borné par le nombre de mots (un silence ne compte pas).
 */
internal fun spokenSeconds(text: String, elapsedMillis: Long?): Double {
    val words = text.split(' ').count { it.isNotBlank() }
    val measured = elapsedMillis?.let { it / 1000.0 } ?: 0.0
    return measured.coerceIn(words * MIN_SECONDS_PER_WORD, words * MAX_SECONDS_PER_WORD)
}

private const val MIN_SECONDS_PER_WORD = 0.25
private const val MAX_SECONDS_PER_WORD = 1.0
