@file:OptIn(ExperimentalTime::class)

package app.kiko.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.call_answer
import app.kiko.resources.call_connecting
import app.kiko.resources.call_ended
import app.kiko.resources.call_half
import app.kiko.resources.call_half_left
import app.kiko.resources.call_hang_up
import app.kiko.resources.call_incoming
import app.kiko.resources.call_mic
import app.kiko.resources.call_muted
import app.kiko.resources.call_note_added
import app.kiko.resources.call_note_placeholder
import app.kiko.resources.call_note_word
import app.kiko.resources.call_reconnecting
import app.kiko.resources.call_ringing
import app.kiko.resources.call_speaker
import app.kiko.resources.call_status_a11y
import app.kiko.resources.common_cancel
import app.kiko.resources.common_close
import app.kiko.resources.common_online
import app.kiko.resources.common_refuse
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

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
    onNoteWord: ((word: String, partner: String) -> Unit)? = null,
    /** Un appel où l'on s'est vraiment parlé vient de finir : le résumé peut s'ouvrir. */
    onTalkEnded: (callId: String) -> Unit = {},
) {
    val state by controller.state.collectAsState()
    var talked by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.phase, state.callId) {
        if (state.phase == CallPhase.Active && state.callId != null) talked = state.callId
        if (state.phase == CallPhase.Ended || state.phase == CallPhase.Idle) {
            talked?.let(onTalkEnded)
            talked = null
        }
    }
    if (state.phase == CallPhase.Idle) return
    CallScreen(
        state = state,
        onAnswer = { state.callId?.let(controller::answer) },
        onHangUp = { if (state.phase == CallPhase.Ended) controller.dismiss() else controller.hangUp() },
        onMute = controller::toggleMute,
        onSpeaker = controller::toggleSpeaker,
        extra = {
            if (state.phase == CallPhase.Active) CallHelpers(state, languages, onNoteWord)
        },
    )
}

/** Pendant l'appel (maquette 20) : la langue du moment et le temps qui reste, et les mots notés. */
@Composable
private fun CallHelpers(
    state: CallState,
    languages: Pair<String, String>?,
    onNoteWord: ((String, String) -> Unit)?,
) {
    var now by remember { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Clock.System.now()
            delay(1000)
        }
    }
    var word by remember { mutableStateOf("") }
    val noted = remember { mutableStateListOf<String>() }
    Column(
        Modifier.fillMaxWidth().padding(top = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val started = state.startedAt
        if (languages != null && started != null) {
            val seconds = (now - started).inWholeSeconds.coerceAtLeast(0)
            val learning = (seconds / HALF_SECONDS) % 2 == 0L
            val code = if (learning) languages.first else languages.second
            val left = HALF_SECONDS - seconds % HALF_SECONDS
            Text(
                stringResource(Res.string.call_half, Languages.byCode(code)?.inSentence() ?: code) + " · " +
                    stringResource(Res.string.call_half_left, elapsed(left)),
                style = Kiko.type.captionStrong,
                color = Color.White,
                modifier =
                    Modifier
                        .background(
                            Color.White.copy(alpha = 0.2f),
                            CircleShape,
                        ).padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        if (onNoteWord != null) {
            noted.forEach {
                Text(
                    "$it · " + stringResource(Res.string.call_note_added) + " ✓",
                    style = Kiko.type.caption,
                    color = Color.White,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KikoTextField(
                    word,
                    { word = it.take(80) },
                    Modifier.weight(1f),
                    placeholder = stringResource(Res.string.call_note_placeholder),
                )
                KikoButton(
                    stringResource(Res.string.call_note_word),
                    {
                        val w = word.trim()
                        if (w.isNotEmpty()) {
                            onNoteWord(w, state.partnerName)
                            noted.add(w)
                            word = ""
                        }
                    },
                    size = KikoButtonSize.Small,
                    style = KikoButtonStyle.White,
                    keepCase = true,
                )
            }
        }
    }
}

/** L'appel alterne de langue toutes les cinq minutes. */
private const val HALF_SECONDS = 300L

@Composable
fun CallScreen(
    state: CallState,
    onAnswer: () -> Unit,
    onHangUp: () -> Unit,
    onMute: () -> Unit,
    onSpeaker: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    val c = Kiko.colors
    var now by remember { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(state.phase) {
        while (state.phase == CallPhase.Active || state.phase == CallPhase.Reconnecting) {
            now = Clock.System.now()
            delay(1000)
        }
    }
    val status =
        when (state.phase) {
            CallPhase.Calling -> stringResource(Res.string.call_ringing, state.partnerName)
            CallPhase.Incoming -> stringResource(Res.string.call_incoming)
            CallPhase.Connecting -> stringResource(Res.string.call_connecting)
            CallPhase.Active ->
                state.startedAt?.let { elapsed((now - it).inWholeSeconds) } ?: stringResource(
                    Res.string.common_online,
                )
            CallPhase.Reconnecting -> stringResource(Res.string.call_reconnecting)
            CallPhase.Ended -> state.message?.text() ?: stringResource(Res.string.call_ended)
            CallPhase.Idle -> ""
        }
    val a11y = stringResource(Res.string.call_status_a11y, state.partnerName, status)
    val sky = Brush.verticalGradient(listOf(c.primaryDark, c.primary))
    Box(
        Modifier
            .fillMaxSize()
            .background(sky)
            // L'écran d'appel arrête les touchers destinés à l'app en dessous.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
    ) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 28.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(40.dp))
            KikoAvatar(state.partnerName, size = 132.dp, ring = state.phase == CallPhase.Active)
            Spacer(Modifier.height(22.dp))
            Text(state.partnerName, style = Kiko.type.title, color = Color.White, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(
                status,
                style = Kiko.type.body,
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { contentDescription = a11y },
            )
            extra()
            Spacer(Modifier.weight(1f))
            when (state.phase) {
                CallPhase.Incoming ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        RoundButton(KikoIcons.Close, stringResource(Res.string.common_refuse), c.error, onHangUp)
                        RoundButton(KikoIcons.Phone, stringResource(Res.string.call_answer), c.ok, onAnswer)
                    }
                CallPhase.Ended ->
                    RoundButton(
                        KikoIcons.Check,
                        stringResource(Res.string.common_close),
                        Color.White.copy(alpha = 0.22f),
                        onHangUp,
                    )
                else ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(28.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            RoundButton(
                                KikoIcons.Mic,
                                stringResource(if (state.muted) Res.string.call_muted else Res.string.call_mic),
                                if (state.muted) Color.White else Color.White.copy(alpha = 0.22f),
                                onMute,
                                tint = if (state.muted) c.primaryDark else Color.White,
                            )
                            RoundButton(
                                KikoIcons.Wave,
                                stringResource(Res.string.call_speaker),
                                if (state.speaker) Color.White else Color.White.copy(alpha = 0.22f),
                                onSpeaker,
                                tint = if (state.speaker) c.primaryDark else Color.White,
                            )
                        }
                        RoundButton(
                            KikoIcons.Phone,
                            stringResource(
                                if (state.phase ==
                                    CallPhase.Calling
                                ) {
                                    Res.string.common_cancel
                                } else {
                                    Res.string.call_hang_up
                                },
                            ),
                            c.error,
                            onHangUp,
                        )
                    }
            }
        }
    }
}

@Composable
private fun RoundButton(
    icon: ImageVector,
    label: String,
    face: Color,
    onClick: () -> Unit,
    tint: Color = Color.White,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(face)
                .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(30.dp))
        }
        Text(label, style = Kiko.type.micro, color = Color.White)
    }
}

internal fun elapsed(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = (s % 60).toString().padStart(2, '0')
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$sec" else "$m:$sec"
}
