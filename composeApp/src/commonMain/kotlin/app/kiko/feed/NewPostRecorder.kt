@file:OptIn(ExperimentalTime::class)

package app.kiko.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kiko.resources.Res
import app.kiko.resources.post_record
import app.kiko.resources.post_record_hint
import app.kiko.resources.post_record_stop
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.breathing
import app.kiko.ui.components.clockDuration
import app.kiko.ui.components.relief
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.KikoDepth
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** L'enregistreur d'une publication, dans la carte d'écriture. */
@Composable
internal fun NewPostRecorder(draft: NewPostDraft) {
    var elapsed by remember { mutableStateOf(0) }
    LaunchedEffect(draft.recordingSince) {
        elapsed = 0
        val since = draft.recordingSince ?: return@LaunchedEffect
        while (true) {
            elapsed = (Clock.System.now() - since).inWholeSeconds.toInt()
            delay(250)
        }
    }
    VoiceRecorderCard(
        recording = draft.recordingSince != null,
        seconds = elapsed,
        onToggle = draft::toggleRecording,
        onClose = draft::clearVoice,
    )
}

@Composable
private fun VoiceRecorderCard(
    recording: Boolean,
    seconds: Int,
    onToggle: () -> Unit,
    onClose: () -> Unit,
) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .relief(shape, c.primaryFill, c.primaryEdge, KikoDepth.large)
            .background(c.primaryFill, shape)
            .padding(horizontal = 16.dp, vertical = 18.dp),
    ) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.22f))
                .clickable(role = Role.Button, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(KikoIcons.Close, null, tint = Color.White, modifier = Modifier.size(15.dp))
        }
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RecordingWave(seconds.toFloat() / WAVE_SECONDS, live = recording)
            Text(clockDuration(seconds), style = Kiko.type.name, color = Color.White)
            val halo = if (recording) breathing(HALO_MIN, HALO_MAX, HALO_MS).value else HALO_MIN
            Box(
                Modifier
                    .size(72.dp)
                    .background(Color.White.copy(alpha = halo), CircleShape)
                    .padding(7.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(
                        role = Role.Button,
                        onClickLabel =
                            stringResource(
                                if (recording) Res.string.post_record_stop else Res.string.post_record,
                            ),
                        onClick = onToggle,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (recording) {
                    Box(Modifier.size(22.dp).background(c.error, RoundedCornerShape(6.dp)))
                } else {
                    Icon(KikoIcons.Mic, null, tint = c.primary, modifier = Modifier.size(28.dp))
                }
            }
            Text(
                stringResource(Res.string.post_record_hint),
                style = Kiko.type.caption,
                color = Color.White.copy(alpha = 0.92f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** L'onde se remplit en une minute. */
private const val WAVE_SECONDS = 60f

/**
 * Les barres de l'onde : pleines jusqu'à [progress], pâles ensuite. En direct ([live]),
 * la barre qui se remplit bat pour montrer que le micro écoute.
 */
@Composable
private fun RecordingWave(progress: Float, live: Boolean) {
    val filled = (WaveHeights.size * progress.coerceIn(0f, 1f)).toInt()
    val beat = if (live) breathing(LIVE_MIN, 1f, LIVE_MS) else null
    Row(
        Modifier.fillMaxWidth().height(46.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WaveHeights.forEachIndexed { i, h ->
            Box(
                Modifier
                    .width(5.dp)
                    .fillMaxHeight(h)
                    .graphicsLayer { if (beat != null && i == filled) scaleY = beat.value }
                    .background(
                        Color.White.copy(alpha = if (i < filled || beat != null && i == filled) 1f else 0.45f),
                        CircleShape,
                    ),
            )
        }
    }
}

private const val HALO_MIN = 0.28f
private const val HALO_MAX = 0.5f
private const val HALO_MS = 700
private const val LIVE_MIN = 0.4f
private const val LIVE_MS = 320

private val WaveHeights =
    listOf(
        0.30f, 0.55f, 0.40f, 0.80f, 0.65f, 0.45f, 0.90f, 0.60f, 0.35f, 0.75f, 0.50f, 0.85f, 0.40f, 0.70f,
        0.30f, 0.55f, 0.45f, 0.65f, 0.35f, 0.50f, 0.30f, 0.45f, 0.35f, 0.50f, 0.40f, 0.30f, 0.45f, 0.35f,
    )
