package app.kiko.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.breathing
import app.kiko.ui.components.relief
import app.kiko.ui.theme.Kiko

/** La scène est dessinée dans ce cadre, puis agrandie ou réduite d'un bloc à la place disponible. */
internal val HeroWidth = 364.dp
internal val HeroHeight = 345.dp

/** Les mesures de la scène. [helloEnd] et [typingEnd] : l'écart entre les bulles blanches et le bord droit. */
private class HeroLook(
    val mascot: Dp,
    val sun: Dp,
    val firstBubble: Dp,
    val helloEnd: Dp,
    val typingEnd: Dp,
    val height: Dp = HeroHeight,
)

private val PhoneHero =
    HeroLook(mascot = 228.dp, sun = 214.dp, firstBubble = 16.dp, helloEnd = 40.dp, typingEnd = 74.dp)
private val TabletHero =
    HeroLook(mascot = 250.dp, sun = 236.dp, firstBubble = 4.dp, helloEnd = 40.dp, typingEnd = 48.dp)

/** Petit téléphone : Lézo passe à côté des bulles plutôt que dessous, pour rester lisible. */
private val ShortHero =
    HeroLook(mascot = 172.dp, sun = 162.dp, firstBubble = 4.dp, helloEnd = 20.dp, typingEnd = 115.dp, height = 176.dp)
private val ShortHeight = 230.dp
private val BubbleStep = 60.dp

/**
 * L'échange : Lézo salue pendant qu'une conversation commence. [hello] vient du partenaire, [reply] de la personne,
 * et le partenaire écrit déjà la suite. Il faut une hauteur et une largeur bornées.
 */
@Composable
internal fun WelcomeHero(hello: String, reply: String, tablet: Boolean, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.BottomCenter) {
        val look = when {
            tablet -> TabletHero
            maxHeight < ShortHeight -> ShortHero
            else -> PhoneHero
        }
        val scale = minOf(maxWidth / HeroWidth, maxHeight / look.height)
        // C'est un dessin : la taille de police du téléphone ne doit pas pousser les bulles sur Lézo.
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density * scale, fontScale = 1f)) {
            Box(Modifier.size(HeroWidth, look.height)) { HeroDrawing(hello, reply, look) }
        }
    }
}

@Composable
private fun BoxScope.HeroDrawing(hello: String, reply: String, look: HeroLook) {
    val c = Kiko.colors
    val t by breathing(1f, 0f, 1500)
    Box(
        Modifier
            .align(Alignment.BottomStart)
            .offset(x = (-6).dp)
            .size(look.sun)
            .background(c.sunLight, CircleShape),
    )
    KikoMascot(
        size = look.mascot,
        mood = KikoMascotMood.Hello,
        modifier =
            Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-10).dp, y = 6.dp)
                .graphicsLayer {
                    translationY = -5.dp.toPx() * t
                    rotationZ = -2f * t
                },
    )
    Bubble(Modifier.align(Alignment.TopEnd).offset(x = -look.helloEnd, y = look.firstBubble)) {
        // La bulle prend la largeur du nouveau bonjour en même temps qu'il apparaît.
        AnimatedContent(
            hello,
            transitionSpec = { fadeIn(tween(HELLO_MS, delayMillis = HELLO_MS)) togetherWith fadeOut(tween(HELLO_MS)) },
            label = "bonjour",
        ) { BubbleText(it, c.ink) }
    }
    Bubble(Modifier.align(Alignment.TopEnd).offset(y = look.firstBubble + BubbleStep), mine = true) {
        BubbleText(reply, c.onPrimary)
    }
    Bubble(
        Modifier.align(Alignment.TopEnd).offset(x = -look.typingEnd, y = look.firstBubble + BubbleStep * 2),
        padding = PaddingValues(horizontal = 17.dp, vertical = 15.dp),
    ) { TypingDots() }
}

/** Une bulle de discussion : blanche pour le partenaire, rouge pour soi ([mine]). */
@Composable
private fun Bubble(
    modifier: Modifier,
    mine: Boolean = false,
    padding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    content: @Composable () -> Unit,
) {
    val c = Kiko.colors
    val tail = 5.dp
    val round = 18.dp
    val shape = RoundedCornerShape(round, round, if (mine) tail else round, if (mine) round else tail)
    val relief = if (mine) {
        Modifier.relief(shape, c.primaryFill, c.primaryEdge, 4.dp)
    } else {
        Modifier.relief(shape, c.surface, c.hair, 4.dp, borderColor = c.hair, borderWidth = 2.dp)
    }
    Box(modifier.then(relief).padding(padding)) { content() }
}

@Composable
private fun BubbleText(text: String, color: Color) {
    Text(
        text,
        style = Kiko.type.bodyStrong.copy(fontSize = 16.5.sp, lineHeight = 20.sp),
        color = color,
        maxLines = 1,
        softWrap = false,
    )
}

/** « Ton partenaire écrit » : la lumière passe d'un point à l'autre. */
@Composable
private fun TypingDots() {
    val t by breathing(1f, 0f, 700)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(3) { index ->
            Box(
                Modifier
                    .size(8.dp)
                    .graphicsLayer {
                        alpha = when (index) {
                            0 -> 1f - DOT_FADE * t
                            1 -> 1f - DOT_FADE / 2
                            else -> 1f - DOT_FADE * (1f - t)
                        }
                    }.background(Kiko.colors.apricot, CircleShape),
            )
        }
    }
}

private const val DOT_FADE = 0.6f
private const val HELLO_MS = 160
