@file:OptIn(ExperimentalTime::class)

package app.kiko.calls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.kiko.chats.ReportSheet
import app.kiko.chats.SheetOverlay
import app.kiko.data.LocalBalance
import app.kiko.data.ReportReason
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.launch

/**
 * L'écran d'appel, par-dessus toute l'app tant qu'un appel est en cours. Sur iPhone, CallKit montre
 * aussi le sien (écran verrouillé, îlot dynamique) ; sur Android, la notification d'appel.
 */
@Composable
fun CallOverlay(
    controller: CallController = Calls.controller,
    /** Langue apprise et langue natale : l'appel alterne de l'une à l'autre (50/50). */
    languages: Pair<String, String>? = null,
    /** Un mot entendu pendant l'appel part au carnet. */
    onNoteWord: ((CallWord) -> Unit)? = null,
    /** Un appel où l'on s'est vraiment parlé vient de finir : le résumé peut s'ouvrir. */
    onTalkEnded: (callId: String) -> Unit = {},
    /** Sous-titres et souffleur : réservés à Ziko Plus. */
    assistAllowed: Boolean = true,
    /** Signaler l'autre pendant l'appel (vidéo) : l'appel s'arrête à l'envoi. */
    onReport: ((conversationId: String, reason: ReportReason, details: String, block: Boolean) -> Unit)? = null,
) {
    val state by controller.state.collectAsState()
    val half = rememberSharedHalf(controller, state, languages)
    val plan = half.plan
    var talked by remember { mutableStateOf<String?>(null) }
    val saveSpeech = rememberSpeechSaver()

    var lastPlan by remember { mutableStateOf<HalfPlan?>(null) }
    LaunchedEffect(plan) { if (plan != null) lastPlan = plan }
    LaunchedEffect(state.phase, state.callId) {
        if (state.phase == CallPhase.Active && state.callId != null) talked = state.callId
        if (state.phase == CallPhase.Ended || state.phase == CallPhase.Idle) {
            talked?.let { id ->
                // Sans sous-titres, le temps de chaque langue vient du minuteur.
                saveSpeech(id, lastPlan?.timerSeconds(nowMillis()).orEmpty(), "timer")
                onTalkEnded(id)
            }
            talked = null
        }
    }
    // La personne qu'on signale : la feuille reste ouverte même si l'autre raccroche.
    var reported by remember { mutableStateOf<CallState?>(null) }
    val video = rememberCallVideoActions(
        controller,
        state,
        onReport = remember(controller, onReport != null) {
            {
                controller.showPartner(false)
                reported = controller.state.value
            }.takeIf { onReport != null }
        },
    )
    val noteWord = inHalfLanguage(onNoteWord, plan, languages?.second)
    if (state.phase != CallPhase.Idle) CallScreen(
        state = state,
        controls = CallControls(
            answer = { state.callId?.let(controller::answer) },
            hangUp = { if (state.phase == CallPhase.Ended) controller.dismiss() else controller.hangUp() },
            toggleMute = controller::toggleMute,
            toggleSpeaker = controller::toggleSpeaker,
            video = video,
        ),
        onNoteWord = noteWord,
        transcriptChannel = controller.media as? CallTranscriptChannel,
        languages = languages,
        assistAllowed = assistAllowed,
        plan = plan,
        onSpokenSeconds = { id, seconds -> saveSpeech(id, seconds, "speech") },
        extra = {
            if (state.phase == CallPhase.Active) CallHelpers(state, plan, half::plusTwo, half::skip, noteWord)
        },
    )
    val target = reported
    val conversation = target?.conversationId
    if (onReport != null && conversation != null) {
        ReportPartner(target.partnerName, onCancel = { reported = null }) { reason, details, block ->
            reported = null
            // Pas de « Comment s'est passé l'appel ? » après un signalement.
            talked = null
            if (controller.state.value.callId == target.callId) controller.hangUp()
            onReport(conversation, reason, details, block)
        }
    }
}

/** Garde le temps parlé dans chaque langue ; [source] dit d'où vient la mesure. */
@Composable
private fun rememberSpeechSaver(): (callId: String, seconds: Map<String, Int>, source: String) -> Unit {
    val balance = LocalBalance.current
    val scope = rememberCoroutineScope()
    return { id, seconds, source ->
        if (balance != null && seconds.isNotEmpty()) {
            scope.launch { runCatching { balance.recordSpeech(id, seconds, source) } }
        }
    }
}

/** Un mot tapé à la main n'a pas de langue : celle de la moitié en cours, jamais la mienne. */
private fun inHalfLanguage(note: ((CallWord) -> Unit)?, plan: HalfPlan?, native: String?): ((CallWord) -> Unit)? {
    if (note == null) return null
    return { word -> note(word.copy(language = word.language ?: plan?.noteLanguage(nowMillis(), native))) }
}

/** Le minuteur moitié-moitié, partagé avec l'autre téléphone. */
private class SharedHalf(private val sync: HalfSync?, val plan: HalfPlan?, private val device: String) {
    fun plusTwo() {
        sync?.change { it.plusTwoMinutes(nowMillis(), device) }
    }

    fun skip() {
        sync?.change { it.skipNow(nowMillis(), device) }
    }
}

@Composable
private fun rememberSharedHalf(
    controller: CallController,
    state: CallState,
    languages: Pair<String, String>?,
): SharedHalf {
    val balance = LocalBalance.current
    val callId = state.callId
    val device = remember { Random.nextLong().toString(36) }
    val sync = remember(callId, controller.media) {
        callId?.let { HalfSync(controller.media as? CallPlanChannel, device) }
    }
    DisposableEffect(sync) {
        sync?.start()
        onDispose { sync?.stop() }
    }
    val active = state.phase == CallPhase.Active
    LaunchedEffect(sync, active) {
        if (sync == null || callId == null || !active) return@LaunchedEffect
        val info = balance?.let { runCatching { it.callPlan(callId) }.getOrNull() }
        val started = info?.answeredAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
            ?: state.startedAt ?: Clock.System.now()
        val first = info?.first ?: languages?.first ?: return@LaunchedEffect
        val second = info?.second ?: languages?.second ?: return@LaunchedEffect
        sync.base(HalfPlan.of(first, second, started.toEpochMilliseconds(), info?.minutes ?: DEFAULT_CALL_MINUTES))
    }
    return SharedHalf(sync, sync?.plan?.collectAsState()?.value, device)
}

@Composable
private fun ReportPartner(
    name: String,
    onCancel: () -> Unit,
    onSend: (reason: ReportReason, details: String, block: Boolean) -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        SheetOverlay(onDismiss = onCancel) {
            ReportSheet(name = name, busy = false, quote = null, onSend = onSend, onCancel = onCancel)
        }
    }
}

/** Durée réservée quand le serveur ne répond pas. */
private const val DEFAULT_CALL_MINUTES = 20

internal fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()
