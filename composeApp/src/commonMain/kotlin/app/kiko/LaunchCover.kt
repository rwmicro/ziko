package app.kiko

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.kiko.device.LocalReducedMotion
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.delay

/** La taille de Lézo sur l'écran de lancement du téléphone : la changer ici oblige à la changer là-bas. */
private val LAUNCH_MASCOT = 96.dp
private const val FADE_MS = 280
private const val SWAY_MS = 140
private const val PAUSE_MS = 900L

/** Lézo se penche d'un côté, de l'autre, puis revient (degrés). */
private val SWAY = listOf(-9f, 8f, -5f, 0f)

/**
 * Posé sur l'app pendant qu'elle retrouve la session. Il commence exactement comme l'écran de lancement du téléphone
 * (themes.xml sur Android, UILaunchScreen sur iPhone) : on passe de l'un à l'autre sans rien voir. Lézo salue tant que
 * ça charge, puis tout s'efface sur l'écran déjà prêt dessous. Rien n'est retardé pour laisser finir l'animation.
 */
@Composable
internal fun LaunchCover(visible: Boolean) {
    AnimatedVisibility(visible, enter = EnterTransition.None, exit = fadeOut(tween(FADE_MS))) {
        Box(Modifier.fillMaxSize().background(Kiko.colors.paper), contentAlignment = Alignment.Center) {
            WavingMascot()
        }
    }
}

@Composable
private fun WavingMascot() {
    val still = LocalReducedMotion.current
    val angle = remember { Animatable(0f) }
    var mood by remember { mutableStateOf(KikoMascotMood.Smile) }
    LaunchedEffect(still) {
        if (still) {
            angle.snapTo(0f)
            mood = KikoMascotMood.Smile
            return@LaunchedEffect
        }
        while (true) {
            mood = KikoMascotMood.Hello
            SWAY.forEach { angle.animateTo(it, tween(SWAY_MS)) }
            mood = KikoMascotMood.Smile
            delay(PAUSE_MS)
        }
    }
    KikoMascot(
        size = LAUNCH_MASCOT,
        mood = mood,
        modifier = Modifier.graphicsLayer {
            rotationZ = angle.value
            // Entre ses deux pieds : la queue décale le dessin vers la gauche.
            transformOrigin = TransformOrigin(pivotFractionX = 0.44f, pivotFractionY = 0.93f)
        },
    )
}
