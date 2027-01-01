@file:OptIn(ExperimentalTime::class)

package app.kiko.calls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import app.kiko.data.CallAssistService
import app.kiko.data.CallPerson
import app.kiko.data.CallPrompterRequest
import app.kiko.data.CallTranscriptLine
import app.kiko.data.DemoCallAssistService
import app.kiko.data.PrompterResult
import app.kiko.data.SubtitleTranslateRequest
import app.kiko.data.TranscriptionAccess
import app.kiko.i18n.text
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Le souffleur reçoit les 30 dernières secondes de transcription. */
private const val PROMPTER_WINDOW_MS = 30_000L

/** Ceux qui se parlent, et la langue de la moitié en cours. */
internal data class CallTalk(val me: CallPerson, val partner: CallPerson, val language: String?)

/** Les sous-titres et le souffleur d'un appel : ce qui est ouvert, ce qui a été dit, ce qui est proposé. */
@Stable
internal class CallAssist {
    var subtitlesOn by mutableStateOf(false)
    var prompterOpen by mutableStateOf(false)
    var prompterLoading by mutableStateOf(false)
        private set
    var prompterResult by mutableStateOf<PrompterResult?>(null)
        private set
    var spokenIndex by mutableStateOf<Int?>(null)

    /** Qui parle : rempli par call-transcribe-token (prénoms, langues, niveaux). */
    var people by mutableStateOf<TranscriptionAccess?>(null)

    val lines = mutableStateListOf<CallTranscriptLine>()
    private val asked = mutableSetOf<String>()

    /** Les lignes transcrites : une ligne finie ne change plus, et garde sa traduction. */
    fun merge(incoming: List<CallTranscriptLine>) = incoming.forEach { line ->
        val at = lines.indexOfFirst { it.id == line.id }
        if (at < 0) {
            lines.add(line)
        } else if (!lines[at].isFinal) {
            lines[at] = line.copy(
                translation = lines[at].translation,
                words = lines[at].words,
                language = lines[at].language,
            )
        }
    }

    /**
     * Seuls les résultats finaux partent à la traduction ; la transcription s'affiche tout de suite et la
     * traduction la rejoint quand elle arrive. [talk] est relu à chaque phrase : la moitié change en route.
     */
    suspend fun translateLines(service: CallAssistService, talk: () -> CallTalk) = coroutineScope {
        snapshotFlow { lines.filter { it.isFinal && it.translation == null }.map { it.id } }.collect { ids ->
            ids.filter { asked.add(it) }.forEach { id -> launch { translate(id, service, talk()) } }
        }
    }

    private suspend fun translate(id: String, service: CallAssistService, talk: CallTalk) {
        val index = lines.indexOfFirst { it.id == id }
        if (index < 0) return
        val line = lines[index]
        val me = talk.me
        val speaker = if (line.isMe) me else talk.partner
        // La phrase est dans la langue de la moitié en cours : son apprenant est celui des deux qui apprend
        // cette langue.
        val spoken = talk.language ?: speaker.native
        val learner = if (spoken != null && talk.partner.learning == spoken) talk.partner else me
        val request = SubtitleTranslateRequest(
            callLanguages = listOfNotNull(me.native, me.learning).distinct().joinToString(", ").ifBlank { "fr, id" },
            speakerLabel = describe(speaker, line.speakerName),
            readerNativeLanguage = me.native ?: "fr",
            learnerDescription = describe(learner, learner.firstName),
            learnerLevel = learner.level ?: "inconnu",
            context = lines.take(index).filter { it.isFinal }.takeLast(4).map { it.speakerName to it.text },
            phrase = line.text,
        )
        val result = runCatching { service.translateSubtitle(request) }.getOrNull()
        val at = lines.indexOfFirst { it.id == id }
        if (at >= 0 && result?.traduction != null) {
            lines[at] = lines[at].copy(translation = result.traduction, words = result.mots, language = spoken)
        }
    }

    /** Demande au souffleur comment finir ma phrase. */
    suspend fun askPrompter(service: CallAssistService, talk: CallTalk, partnerName: String) {
        val unfinished = lines.lastOrNull { it.isMe && !it.isFinal }?.text.orEmpty()
        val since = nowMillis() - PROMPTER_WINDOW_MS
        // Les 30 dernières secondes (les lignes de démo n'ont pas d'heure : toutes comptent).
        val history = lines
            .filter { it.isFinal && (it.atMillis == 0L || it.atMillis >= since) }
            .takeLast(8)
            .map { it.speakerName to it.text }
        prompterLoading = true
        prompterResult = runCatching {
            service.askPrompter(
                CallPrompterRequest(
                    learnerDescription = describe(talk.me, talk.me.firstName.ifBlank { "Moi" }),
                    partnerDescription = describe(talk.partner, partnerName),
                    transcript30s = history,
                    unfinishedPhrase = unfinished,
                ),
            )
        }.getOrNull()
        prompterLoading = false
    }
}

/** « Ayu, natif id, apprend fr, niveau B1 » : ce que les prompts attendent. */
private fun describe(person: CallPerson, fallbackName: String): String = buildList {
    add(person.firstName.ifBlank { fallbackName }.ifBlank { "Partenaire" })
    person.native?.let { add("natif $it") }
    person.learning?.let { add("apprend $it") }
    person.level?.let { add("niveau $it") }
}.joinToString(", ")

/**
 * Transcription réelle, lignes échangées avec l'autre. Elle existe même sans Ziko Plus : c'est l'autre qui
 * peut l'avoir, et me demander mon accord. null : le son de l'appel ne sait pas transcrire.
 */
@Composable
internal fun rememberLiveTranscription(
    state: CallState,
    channel: CallTranscriptChannel?,
    service: CallAssistService?,
    assist: CallAssist,
    talk: CallTalk,
    onSpokenSeconds: (callId: String, seconds: Map<String, Int>) -> Unit,
): LiveTranscription? {
    val scope = rememberCoroutineScope()
    val callId = state.callId
    val live = remember(callId, channel, service) {
        if (callId == null || channel == null || service == null) {
            null
        } else {
            LiveTranscription(
                channel = channel,
                access = { local -> service.transcriptionAccess(callId, local)?.also { assist.people = it } },
                partnerName = state.partnerName,
                meName = talk.me.firstName.ifBlank { "Moi" },
                scope = scope,
                now = ::nowMillis,
            )
        }
    }
    DisposableEffect(live) {
        live?.start()
        onDispose {
            live?.stop()
            if (live != null && callId != null) onSpokenSeconds(callId, live.spokenSeconds())
        }
    }
    LaunchedEffect(live, talk.language) {
        if (talk.language != null) live?.setLanguage(talk.language)
    }
    LaunchedEffect(live, assist.subtitlesOn) {
        if (assist.subtitlesOn) live?.want()
    }
    LaunchedEffect(live) { live?.lines?.collect(assist::merge) }
    return live
}

/** Remplit et traduit les sous-titres tant qu'ils sont ouverts ; [service] null : pas de Ziko Plus. */
@Composable
internal fun SubtitlesWork(assist: CallAssist, service: CallAssistService?, talk: CallTalk, partnerName: String) {
    LaunchedEffect(assist.subtitlesOn, assist, service) {
        if (assist.subtitlesOn && assist.lines.isEmpty() && service is DemoCallAssistService) {
            assist.lines.addAll(DemoCallAssistService.demoLines(partnerName))
        }
    }
    val current by rememberUpdatedState(talk)
    LaunchedEffect(assist.subtitlesOn, assist, service) {
        if (assist.subtitlesOn && service != null) assist.translateLines(service) { current }
    }
}
