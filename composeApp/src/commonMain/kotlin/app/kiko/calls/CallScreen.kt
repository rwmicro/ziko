@file:OptIn(ExperimentalTime::class)

package app.kiko.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.kiko.data.CallPerson
import app.kiko.data.LocalCallAssist
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.call_connecting
import app.kiko.resources.call_ended
import app.kiko.resources.call_incoming
import app.kiko.resources.call_reconnecting
import app.kiko.resources.call_ringing
import app.kiko.resources.call_ringing_video
import app.kiko.resources.call_status_a11y
import app.kiko.resources.call_subtitles_toggle
import app.kiko.resources.common_online
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** L'appel alterne de langue toutes les cinq minutes. */
private const val HALF_SECONDS = 300L

/** Ce que montrent les deux présentations de l'appel. */
internal data class CallView(
    val state: CallState,
    val controls: CallControls,
    val assist: CallAssist,
    /** « 4:12 », « Ça sonne chez Ayu… ». */
    val status: String,
    /** Sous-titres et souffleur sont possibles. */
    val assisted: Boolean,
    val subtitles: SubtitlesStatus,
    /** Langue apprise : celle que le souffleur lit à voix haute. */
    val learning: String?,
    /** Le minuteur moitié-moitié, et l'heure où on le lit. */
    val plan: HalfPlan?,
    val nowMillis: Long,
    val onSubtitles: (Boolean) -> Unit,
    val onPrompter: () -> Unit,
) {
    val talking get() = state.phase == CallPhase.Active || state.phase == CallPhase.Reconnecting

    /** Ma voix est transcrite pour l'autre alors que je n'ai pas ouvert les sous-titres. */
    val sharingUnseen get() = subtitles.sharing && !assist.subtitlesOn

    val assisting get() = state.phase == CallPhase.Active && (assist.subtitlesOn || assist.prompterOpen)

    /** Une image à montrer : la scène vidéo, avec le même en-tête et les mêmes boutons que les sous-titres. */
    val stage get() = controls.video.takeIf { talking && state.video.onScreen }
}

@Composable
internal fun CallScreen(
    state: CallState,
    controls: CallControls,
    onNoteWord: ((CallWord) -> Unit)? = null,
    /** Le son de l'appel, s'il sait transcrire : sinon, pas de sous-titres réels. */
    transcriptChannel: CallTranscriptChannel? = null,
    /** Langue apprise et langue natale, pour savoir dans quelle langue on parle (50/50). */
    languages: Pair<String, String>? = null,
    /** Sous-titres et souffleur : réservés à Ziko Plus. */
    assistAllowed: Boolean = true,
    /** Le minuteur moitié-moitié partagé ; sans lui, l'alternance toutes les 5 minutes. */
    plan: HalfPlan? = null,
    /** À la fin : les secondes que j'ai parlées dans chaque langue, mesurées par la transcription. */
    onSpokenSeconds: (callId: String, seconds: Map<String, Int>) -> Unit = { _, _ -> },
    extra: @Composable () -> Unit = {},
) {
    val service = LocalCallAssist.current
    val helper = service.takeIf { assistAllowed }
    val scope = rememberCoroutineScope()
    val now = rememberCallTime(state.phase)
    val assist = remember(state.callId) { CallAssist() }
    // Ici et pas dans la carte : la phrase lue va au bout même si on referme le souffleur.
    val speak = rememberEarpieceVoice()
    val language = plan?.languageAt(now.toEpochMilliseconds()) ?: alternatingLanguage(languages, state.startedAt, now)
    val talk = callTalk(assist, state.partnerName, languages, language)
    val live = rememberLiveTranscription(state, transcriptChannel, service, assist, talk, onSpokenSeconds)
    val subtitles = live?.status?.collectAsState()?.value ?: SubtitlesStatus()
    SubtitlesWork(assist, helper, talk, state.partnerName)

    val view = CallView(
        state = state,
        controls = controls,
        assist = assist,
        status = callStatus(state, now),
        assisted = helper != null,
        subtitles = subtitles,
        learning = talk.me.learning ?: languages?.first,
        plan = plan,
        nowMillis = now.toEpochMilliseconds(),
        onSubtitles = { on ->
            assist.subtitlesOn = on
            if (!on) live?.leave()
        },
        onPrompter = {
            assist.prompterOpen = !assist.prompterOpen
            if (assist.prompterOpen && helper != null) {
                scope.launch { assist.askPrompter(helper, talk, state.partnerName) }
            }
        },
    )
    val stage = view.stage
    val onStage = view.assisting || stage != null
    val sky = if (onStage) {
        listOf(CallNavyTop, CallNavyBottom)
    } else {
        listOf(Kiko.colors.primaryDark, Kiko.colors.primary)
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(sky))
            // L'écran d'appel arrête les touchers destinés à l'app en dessous.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
    ) {
        if (stage != null) PartnerVideoBackdrop(state, stage)
        if (onStage) StageCall(view, onNoteWord, speak) else PortraitCall(view, extra)
        if (subtitles.asked) {
            SubtitlesRequestCard(
                partnerName = state.partnerName,
                onAccept = { live?.accept() },
                onRefuse = { live?.refuse() },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
    }
}

/** L'heure, à la seconde tant qu'on se parle. */
@Composable
private fun rememberCallTime(phase: CallPhase): Instant {
    var now by remember { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(phase) {
        while (phase == CallPhase.Active || phase == CallPhase.Reconnecting) {
            now = Clock.System.now()
            delay(1000)
        }
    }
    return now
}

/** Qui parle quelle langue : ce que dit le serveur, sinon ce que l'app sait déjà. */
private fun callTalk(
    assist: CallAssist,
    partnerName: String,
    languages: Pair<String, String>?,
    language: String?,
): CallTalk {
    val learning = languages?.first
    val native = languages?.second
    return CallTalk(
        me = assist.people?.me ?: CallPerson(native = native, learning = learning),
        partner = assist.people?.partner ?: CallPerson(partnerName, native = learning, learning = native),
        language = language,
    )
}

/** Sans minuteur partagé : langue apprise d'abord, puis l'autre, toutes les cinq minutes. */
private fun alternatingLanguage(languages: Pair<String, String>?, startedAt: Instant?, now: Instant): String? {
    if (languages == null || startedAt == null) return null
    val seconds = (now - startedAt).inWholeSeconds.coerceAtLeast(0)
    return if ((seconds / HALF_SECONDS) % 2 == 0L) languages.first else languages.second
}

@Composable
private fun callStatus(state: CallState, now: Instant): String = when (state.phase) {
    CallPhase.Calling -> stringResource(
        if (state.video.wanted) Res.string.call_ringing_video else Res.string.call_ringing,
        state.partnerName,
    )
    CallPhase.Incoming -> stringResource(Res.string.call_incoming)
    CallPhase.Connecting -> stringResource(Res.string.call_connecting)
    CallPhase.Active ->
        state.startedAt?.let { elapsed((now - it).inWholeSeconds) } ?: stringResource(Res.string.common_online)
    CallPhase.Reconnecting -> stringResource(Res.string.call_reconnecting)
    CallPhase.Ended -> state.message?.text() ?: stringResource(Res.string.call_ended)
    CallPhase.Idle -> ""
}

@Composable
internal fun SubtitlesPill(alpha: Float, onClick: () -> Unit) {
    Text(
        stringResource(Res.string.call_subtitles_toggle),
        style = Kiko.type.captionStrong,
        color = Color.White,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = alpha))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Le lecteur d'écran dit aussi avec qui on parle : « Ayu : 4:12 ». */
@Composable
internal fun Modifier.spokenStatus(view: CallView): Modifier {
    val spoken = stringResource(Res.string.call_status_a11y, view.state.partnerName, view.status)
    return semantics { contentDescription = spoken }
}

internal fun elapsed(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = (s % 60).toString().padStart(2, '0')
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$sec" else "$m:$sec"
}
