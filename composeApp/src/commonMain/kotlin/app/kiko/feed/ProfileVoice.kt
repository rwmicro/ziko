@file:OptIn(ExperimentalTime::class)

package app.kiko.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.kiko.data.ProfileService
import app.kiko.i18n.UiText
import app.kiko.media.rememberVoiceRecorder
import app.kiko.resources.Res
import app.kiko.resources.post_mic_denied
import app.kiko.resources.profile_voice_hint
import app.kiko.resources.profile_voice_record
import app.kiko.resources.profile_voice_stop
import app.kiko.resources.voice_too_short
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.PlayingBars
import app.kiko.ui.components.clockDuration
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** « Sa voix · 0:14 » (maquette 12) : une pastille qu'on touche pour écouter. */
@Composable
internal fun VoicePill(
    label: String,
    playing: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Kiko.colors
    Row(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(c.primaryLight)
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            if (playing) KikoIcons.Pause else KikoIcons.Play,
            contentDescription = null,
            tint = c.primary,
            modifier = Modifier.size(16.dp),
        )
        Text(label, style = Kiko.type.captionStrong, color = c.primaryDark)
        if (playing) PlayingBars(c.primary)
    }
}

/**
 * Sur mon profil : enregistrer quelques secondes pour me présenter. L'enregistrement s'arrête
 * seul à une minute ; il remplace la voix précédente.
 */
@Suppress("CyclomaticComplexMethod") // démarrer, arrêter (à la main ou à une minute), refus du micro, trop court
@Composable
internal fun MyVoiceRecorder(
    profile: ProfileService,
    onSaved: () -> Unit,
    onError: (UiText) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val recorder = rememberVoiceRecorder()
    var since by remember { mutableStateOf<Instant?>(null) }
    var elapsed by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }

    fun stop() {
        val started = since ?: return
        since = null
        busy = true
        scope.launch {
            val clip = recorder.stop()
            val seconds = (Clock.System.now() - started).inWholeSeconds.toInt().coerceAtMost(MAX_VOICE_SECONDS)
            if (clip == null || seconds < 1) {
                onError(UiText.Res(Res.string.voice_too_short, emptyList()))
            } else {
                guarded(onError) { profile.setVoiceIntro(clip.bytes, clip.contentType, clip.extension, seconds) }
                    ?.let { onSaved() }
            }
            busy = false
        }
    }

    LaunchedEffect(since) {
        val started = since ?: return@LaunchedEffect
        while (true) {
            elapsed = (Clock.System.now() - started).inWholeSeconds.toInt()
            if (elapsed >= MAX_VOICE_SECONDS) {
                stop()
                break
            }
            delay(250)
        }
    }

    fun start() {
        scope.launch {
            if (recorder.start()) {
                elapsed = 0
                since = Clock.System.now()
            } else {
                onError(UiText.Res(Res.string.post_mic_denied, emptyList()))
            }
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val recording = since != null
        KikoButton(
            if (recording) {
                stringResource(Res.string.profile_voice_stop) + " · " + clockDuration(elapsed)
            } else {
                stringResource(Res.string.profile_voice_record)
            },
            { if (recording) stop() else start() },
            style = if (recording) KikoButtonStyle.Sun else KikoButtonStyle.White,
            size = KikoButtonSize.Small,
            icon = if (recording) KikoIcons.Stop else KikoIcons.Mic,
            enabled = !busy,
        )
        Text(stringResource(Res.string.profile_voice_hint), style = Kiko.type.micro, color = Kiko.colors.mid)
    }
}

private const val MAX_VOICE_SECONDS = 60
