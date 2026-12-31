package app.kiko.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.device.LocalReducedMotion

/**
 * Avancement de la lecture d'un vocal, de 0 à 1. Le lecteur ne donne pas sa position :
 * on avance au rythme de la durée connue, et on revient à 0 dès que la lecture s'arrête.
 */
@Composable
fun rememberPlaybackProgress(playing: Boolean, seconds: Int, speed: Float = 1f): State<Float> {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(playing, seconds, speed) {
        if (playing && seconds > 0) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween((seconds * MILLIS_PER_SECOND / speed).toInt(), easing = LinearEasing))
        } else {
            progress.snapTo(0f)
        }
    }
    return progress.asState()
}

/** Secondes restantes à écouter, pour remplacer la durée pendant la lecture. */
fun remainingSeconds(seconds: Int, progress: Float): Int =
    (seconds - (seconds * progress).toInt()).coerceIn(0, seconds.coerceAtLeast(0))

/**
 * Les barres d'un vocal : écoutées jusqu'à [progress] dans [played], le reste dans [rest].
 * Pendant la lecture, la barre sous la tête de lecture respire doucement.
 */
@Composable
fun VoiceBars(
    heights: List<Int>,
    progress: Float,
    playing: Boolean,
    played: Color,
    rest: Color,
    modifier: Modifier = Modifier,
    barWidth: Dp = 3.dp,
    gap: Dp = 2.dp,
    /** Remplir toute la largeur donnée : la forme d'onde est rééchantillonnée en autant de barres qu'il faut. */
    fillWidth: Boolean = false,
) {
    if (fillWidth) {
        BoxWithConstraints(modifier) {
            val count = ((maxWidth + gap) / (barWidth + gap)).toInt().coerceAtLeast(1)
            val resampled = List(count) { i -> heights[i * heights.size / count] }
            Bars(
                resampled,
                progress,
                playing,
                played,
                rest,
                Modifier.fillMaxWidth(),
                barWidth,
                Arrangement.SpaceBetween,
            )
        }
    } else {
        Bars(heights, progress, playing, played, rest, modifier, barWidth, Arrangement.spacedBy(gap))
    }
}

@Composable
private fun Bars(
    heights: List<Int>,
    progress: Float,
    playing: Boolean,
    played: Color,
    rest: Color,
    modifier: Modifier,
    barWidth: Dp,
    arrangement: Arrangement.Horizontal,
) {
    val head = (heights.size * progress.coerceIn(0f, 1f)).toInt()
    val pulse = if (playing) breathing(PULSE_MIN, 1f, BAR_PULSE_MS) else null
    Row(
        modifier,
        horizontalArrangement = arrangement,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        heights.forEachIndexed { i, h ->
            val atHead = pulse != null && i == head
            Box(
                Modifier
                    .width(barWidth)
                    .height(h.dp)
                    .graphicsLayer { if (atHead) scaleY = pulse.value }
                    .background(if (playing && i < head || atHead) played else rest, CircleShape),
            )
        }
    }
}

/** Le point rouge d'un enregistrement en cours : il bat comme un voyant. */
@Composable
fun RecordingDot(color: Color, modifier: Modifier = Modifier, size: Dp = 10.dp) {
    val beat = breathing(DOT_MIN, 1f, DOT_PULSE_MS)
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                alpha = beat.value
                scaleX = 0.85f + 0.15f * beat.value
                scaleY = scaleX
            }
            .background(color, CircleShape),
    )
}

/** Trois petites barres qui dansent : « ça joue », là où il n'y a pas de place pour une onde. */
@Composable
fun PlayingBars(color: Color, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    val bars = listOf(
        breathing(EQ_MIN, 1f, EQ_MS),
        breathing(EQ_MIN, 1f, EQ_MS * 3 / 4),
        breathing(EQ_MIN, 1f, EQ_MS * 5 / 4),
    )
    Row(
        modifier.height(height),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        bars.forEach { bar ->
            Box(
                Modifier
                    .width(3.dp)
                    .height(height)
                    .graphicsLayer {
                        scaleY = bar.value
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .background(color, CircleShape),
            )
        }
    }
}

/** Une valeur qui va et vient entre [from] et [to], sans fin ; fixe à [to] si le téléphone réduit les animations. */
@Composable
fun breathing(from: Float, to: Float, millis: Int, easing: Easing = FastOutSlowInEasing): State<Float> {
    if (LocalReducedMotion.current) return rememberUpdatedState(to)
    return rememberInfiniteTransition(label = "breathing").animateFloat(
        initialValue = from,
        targetValue = to,
        animationSpec = infiniteRepeatable(tween(millis, easing = easing), RepeatMode.Reverse),
        label = "breathing",
    )
}

private const val MILLIS_PER_SECOND = 1000
private const val PULSE_MIN = 0.55f
private const val BAR_PULSE_MS = 380
private const val DOT_MIN = 0.35f
private const val DOT_PULSE_MS = 650
private const val EQ_MIN = 0.3f
private const val EQ_MS = 420
