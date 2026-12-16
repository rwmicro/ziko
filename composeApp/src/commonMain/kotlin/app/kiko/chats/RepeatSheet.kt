@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.dp
import app.kiko.media.audioType
import app.kiko.media.rememberVoicePlayer
import app.kiko.media.rememberVoiceRecorder
import app.kiko.resources.Res
import app.kiko.resources.common_close
import app.kiko.resources.mic_denied_voice
import app.kiko.resources.repeat_hint
import app.kiko.resources.repeat_listen
import app.kiko.resources.repeat_mine
import app.kiko.resources.repeat_record
import app.kiko.resources.repeat_send
import app.kiko.resources.repeat_stop
import app.kiko.resources.repeat_title
import app.kiko.resources.voice_too_short
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.RecordingDot
import app.kiko.ui.components.clockDuration
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Écouter et répéter (appui long sur un vocal de l'autre) : j'écoute, je m'enregistre en
 * répétant, je compare les deux à l'oreille, et je peux envoyer mon essai pour avoir son avis.
 */
@Suppress("CyclomaticComplexMethod") // écouter, enregistrer, réécouter, envoyer : un état par geste
@Composable
internal fun RepeatSheet(
    name: String,
    original: ByteArray,
    originalPath: String,
    onSend: (MediaFile, Long) -> Unit,
    onClose: () -> Unit,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    val recorder = rememberVoiceRecorder()
    val player = rememberVoicePlayer()
    var playing by remember { mutableStateOf<String?>(null) }
    var since by remember { mutableStateOf<Instant?>(null) }
    var elapsed by remember { mutableStateOf(0) }
    var mine by remember { mutableStateOf<Pair<MediaFile, Long>?>(null) }
    var error by remember { mutableStateOf<StringResource?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            recorder.cancel()
            player.stop()
        }
    }
    LaunchedEffect(since) {
        val started = since ?: return@LaunchedEffect
        while (true) {
            elapsed = (Clock.System.now() - started).inWholeSeconds.toInt()
            delay(TICK_MS)
        }
    }

    fun play(key: String, bytes: ByteArray, type: String) {
        if (playing == key) {
            player.stop()
            playing = null
            return
        }
        player.stop()
        playing = key
        player.play(bytes, type) { if (playing == key) playing = null }
    }

    fun toggleRecording() {
        val started = since
        if (started == null) {
            player.stop()
            playing = null
            error = null
            scope.launch {
                if (recorder.start()) {
                    elapsed = 0
                    since = Clock.System.now()
                } else {
                    error = Res.string.mic_denied_voice
                }
            }
        } else {
            since = null
            scope.launch {
                val clip = recorder.stop()
                val length = Clock.System.now() - started
                if (clip == null || length < MIN_LENGTH_MS.milliseconds) {
                    error = Res.string.voice_too_short
                } else {
                    mine = clip to length.inWholeMilliseconds
                }
            }
        }
    }

    KikoSheet(stringResource(Res.string.repeat_title)) {
        Text(stringResource(Res.string.repeat_hint, name), style = Kiko.type.caption, color = c.mid)
        KikoButton(
            stringResource(Res.string.repeat_listen, name),
            { play(ORIGINAL, original, audioType(originalPath)) },
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.White,
            icon = if (playing == ORIGINAL) KikoIcons.Pause else KikoIcons.Play,
            enabled = since == null,
        )
        val recording = since != null
        if (recording) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RecordingDot(c.error)
                Text(clockDuration(elapsed), style = Kiko.type.bodyStrong, color = c.ink)
            }
        }
        KikoButton(
            stringResource(if (recording) Res.string.repeat_stop else Res.string.repeat_record),
            ::toggleRecording,
            Modifier.fillMaxWidth(),
            style = if (recording) KikoButtonStyle.Sun else KikoButtonStyle.Primary,
            icon = if (recording) KikoIcons.Stop else KikoIcons.Mic,
        )
        mine?.let { (clip, ms) ->
            KikoButton(
                stringResource(Res.string.repeat_mine),
                { play(MINE, clip.bytes, clip.contentType) },
                Modifier.fillMaxWidth(),
                style = KikoButtonStyle.White,
                icon = if (playing == MINE) KikoIcons.Pause else KikoIcons.Play,
                enabled = !recording,
            )
            KikoButton(
                stringResource(Res.string.repeat_send, name),
                { onSend(clip, ms) },
                Modifier.fillMaxWidth(),
                style = KikoButtonStyle.Soft,
                icon = KikoIcons.Send,
                enabled = !recording,
            )
        }
        error?.let { KikoErrorText(stringResource(it)) }
        KikoLinkButton(
            stringResource(Res.string.common_close),
            onClose,
            Modifier.align(Alignment.CenterHorizontally),
            color = c.mid,
        )
    }
}

private const val ORIGINAL = "original"
private const val MINE = "mine"
private const val TICK_MS = 250L
private const val MIN_LENGTH_MS = 700
