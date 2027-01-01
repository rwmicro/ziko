@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.TextFieldValue
import app.kiko.data.ChatMessage
import app.kiko.data.ComposeTranslateSettings
import app.kiko.data.Conversation
import app.kiko.data.ConversationStatus
import app.kiko.data.ThreeRegistersResult
import app.kiko.data.ToneTranslateService
import app.kiko.data.correction
import app.kiko.data.voice
import app.kiko.feed.Translator
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.post_translate_failed
import app.kiko.ui.components.guarded
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource

internal const val MAX_DRAFT = 4000

/** Ce qui se passe dans une discussion ouverte : ce que j'écris, ce que je corrige, la feuille affichée. */
@Stable
internal class ChatScreenState(private val convId: String) {
    var draft by mutableStateOf("")
        private set
    var sheet by mutableStateOf<ChatSheet?>(null)
    var error by mutableStateOf<StringResource?>(null)

    /** Le message auquel je réponds. */
    var replyingTo by mutableStateOf<ChatMessage?>(null)
        private set

    /** Le message que je corrige dans sa bulle, et ce que j'en ai fait. */
    var correcting by mutableStateOf<ChatMessage?>(null)
        private set
    var correction by mutableStateOf(correctionDraft(""))
        private set

    /** Le message que je viens de garder. */
    var justKept by mutableStateOf<ChatMessage?>(null)

    /** Traduire mes messages : langue et ton réglés une fois pour ce chat ; null : je n'envoie pas de traduction. */
    var translateSettings by mutableStateOf(ComposeTranslateSettings.load(convId))
        private set
    var translating by mutableStateOf(false)
        private set

    val registers = mutableStateMapOf<String, ThreeRegistersResult>()

    /** Textes d'origine de mes messages traduits, lus une fois depuis le téléphone puis gardés ici. */
    val originals = mutableStateMapOf<String, String?>()

    fun write(text: String) {
        draft = text.take(MAX_DRAFT)
    }

    /** null : on ne répond plus à un message en particulier. */
    fun replyTo(m: ChatMessage?) {
        if (m != null) correcting = null
        replyingTo = m
    }

    fun startCorrecting(m: ChatMessage) {
        sheet = null
        replyingTo = null
        correction = correctionDraft(m.body)
        correcting = m
    }

    fun correct(text: TextFieldValue) {
        if (text.text.length <= MAX_DRAFT) correction = text
    }

    fun stopCorrecting() {
        correcting = null
    }

    fun saveTranslateSettings(settings: ComposeTranslateSettings?) {
        if (settings == null) {
            ComposeTranslateSettings.clear(convId)
        } else {
            ComposeTranslateSettings.save(convId, settings)
        }
        translateSettings = settings
    }

    /**
     * Envoie le brouillon. Traduction activée pour ce chat : on traduit d'abord, puis on envoie la traduction ;
     * si elle échoue, le brouillon reste là et rien ne part.
     */
    suspend fun send(store: ChatStore, translator: ToneTranslateService?) {
        if (translating) return
        val settings = translateSettings
        if (settings == null || translator == null || draft.isBlank()) {
            store.send(draft, replyTo = replyingTo?.id)
            replyingTo = null
            draft = ""
            return
        }
        val source = draft
        translating = true
        error = null
        val out = guarded({ error = Res.string.post_translate_failed }) {
            translator.translate(source.trim(), settings.language, settings.tone)
        }
        translating = false
        if (out != null && draft == source) {
            val translated = out.take(MAX_DRAFT)
            val original = source.trim().takeIf { it != translated.trim() }
            val id = store.send(translated, original, replyTo = replyingTo?.id)
            replyingTo = null
            if (id != null && original != null) originals[id] = original
            draft = ""
        }
    }
}

/** L'heure qu'il est, chez moi et chez l'autre. */
internal data class ChatClock(val now: Instant, val zone: TimeZone, val partnerZone: TimeZone?) {
    val today = now.toLocalDateTime(zone).date

    /** Le ciel de la discussion suit l'heure de l'autre. */
    val period = SkyPeriod.at(partnerZone?.let { now.toLocalDateTime(it).hour } ?: 12)
}

/** Ma langue, et celle de l'autre (celle que j'apprends ici). */
internal data class ChatLanguages(val mine: String, val theirs: String)

/** Ce que partagent toutes les parties d'une discussion ouverte. */
internal data class ChatScene(
    val store: ChatStore,
    val conv: Conversation,
    val state: ChatScreenState,
    val voice: ChatVoice,
    val clock: ChatClock,
    val languages: ChatLanguages,
    val translator: Translator?,
    val translations: ChatTranslations,
    /** Appeler tout de suite ; null : pas possible ici. */
    val callNow: (() -> Unit)?,
) {
    val accepted get() = conv.status == ConversationStatus.Accepted

    fun isMine(m: ChatMessage) = m.senderId == store.myId
}

/** La clé d'une traduction affichée : un message modifié en demande une nouvelle. */
internal val ChatMessage.textKey get() = if (edited) "$id:${body.hashCode()}" else id
