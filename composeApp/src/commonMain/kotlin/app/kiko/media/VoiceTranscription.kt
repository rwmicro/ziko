package app.kiko.media

/** Ce que donne la transcription d'un vocal. */
sealed interface VoiceTranscript {
    data object Working : VoiceTranscript

    data class Text(val text: String) : VoiceTranscript

    /** Le téléphone n'a pas (ou pas encore) le modèle de cette langue. */
    data object Unavailable : VoiceTranscript

    /** La personne a refusé la reconnaissance vocale. */
    data object Refused : VoiceTranscript

    /** Rien compris, ou la reconnaissance a lâché. */
    data object Nothing : VoiceTranscript
}

/**
 * Transcrit un vocal sur le téléphone. Le son est celui de quelqu'un d'autre : l'implémentation ne
 * doit jamais l'envoyer à un serveur, et répondre [VoiceTranscript.Unavailable] si elle ne sait pas.
 */
interface VoiceTranscriber {
    /** [language] : « fr » ou « id » ; [extension] : celle du fichier reçu. */
    suspend fun transcribe(audio: ByteArray, extension: String, language: String): VoiceTranscript
}

/** Posé au lancement par chaque plateforme ; null dans l'aperçu web. */
object VoiceTranscription {
    var transcriber: VoiceTranscriber? = null
}
