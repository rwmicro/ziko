package app.kiko.onboarding

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.kiko.Language
import app.kiko.Languages
import app.kiko.i18n.uiLanguage
import app.kiko.resources.Res
import app.kiko.resources.onb_have_account
import app.kiko.resources.welcome_demo
import app.kiko.resources.welcome_free
import app.kiko.resources.welcome_headline_end
import app.kiko.resources.welcome_headline_start
import app.kiko.resources.welcome_lead
import app.kiko.resources.welcome_start
import app.kiko.resources.welcome_swap
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoTwoColumnsMax
import app.kiko.ui.components.LocalKikoWindow
import app.kiko.ui.components.kikoCentered
import app.kiko.ui.components.kikoFormFrame
import app.kiko.ui.components.relief
import app.kiko.ui.components.breathing
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/**
 * Premier lancement : l'accueil choisi sur le Canvas Ziko (« Accueil classique »).
 * Le mot ZIKO, la mascotte qui salue dans les deux langues sur un soleil, la promesse,
 * la paire de langues à inverser, puis Commencer et J'ai déjà un compte.
 *
 * [onStart] reçoit la langue placée en premier : c'est la langue natale proposée à l'inscription.
 * Un appui long sur le mot ZIKO ouvre les outils de développement (démo, design system).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WelcomeScreen(
    supabaseReady: Boolean,
    onStart: (nativeLanguage: String) -> Unit,
    onSignIn: () -> Unit,
    onDemo: () -> Unit,
    onCatalog: () -> Unit,
    footnote: String,
) {
    val c = Kiko.colors
    // Sur un téléphone en indonésien, la paire commence par l'indonésien (la langue natale proposée).
    var swapped by remember { mutableStateOf(uiLanguage() == "id") }
    var devTools by remember { mutableStateOf(false) }
    val pair = Languages.beta.take(2).let { if (swapped) it.reversed() else it }
    val greeting = if (swapped) "Halo ! Salut !" else "Salut ! Halo !"

    @Composable
    fun Logo() {
        Text(
            "ZIKO",
            style = Kiko.type.button.copy(fontSize = 18.sp, letterSpacing = 0.14.em, fontWeight = FontWeight.Black),
            color = c.primary,
            modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { devTools = !devTools }),
        )
    }

    @Composable
    fun Words() {
        Text(
            buildAnnotatedString {
                append(stringResource(Res.string.welcome_headline_start))
                withStyle(SpanStyle(color = c.primary)) { append(stringResource(Res.string.welcome_headline_end)) }
            },
            style = Kiko.type.display.copy(fontSize = 31.sp),
            color = c.ink,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            stringResource(Res.string.welcome_lead),
            style = Kiko.type.body,
            color = c.mid,
            modifier = Modifier.padding(top = 10.dp),
        )
        Row(
            Modifier.padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LanguageChip(pair[0])
            SwapButton(swapped) { swapped = !swapped }
            LanguageChip(pair[1])
        }
    }

    @Composable
    fun Actions(modifier: Modifier) {
        Column(modifier.padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            KikoButton(
                stringResource(Res.string.welcome_start),
                { onStart(pair[0].code) },
                Modifier.fillMaxWidth(),
                enabled = supabaseReady,
            )
            KikoLinkButton(
                stringResource(Res.string.onb_have_account),
                onSignIn,
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
            )
            Text(
                if (supabaseReady) stringResource(Res.string.welcome_free) else footnote,
                style = Kiko.type.micro,
                color = c.soft,
                textAlign = TextAlign.Center,
            )
            if (devTools || !supabaseReady) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 6.dp)) {
                    KikoLinkButton(stringResource(Res.string.welcome_demo), onDemo, color = c.mid)
                    KikoLinkButton("Design system", onCatalog, color = c.mid)
                }
                if (supabaseReady) Text(footnote, style = Kiko.type.micro, color = c.soft)
            }
        }
    }

    val screen = Modifier.fillMaxSize().safeDrawingPadding()
    if (LocalKikoWindow.current.isLandscapeTablet) {
        // Tablette couchée : la mascotte d'un côté, le texte et les boutons de l'autre.
        Row(
            screen.kikoCentered(KikoTwoColumnsMax).padding(horizontal = 40.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { WelcomeHero(greeting, scale = 1.9f) }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Logo()
                Words()
                Actions(Modifier.fillMaxWidth().padding(top = 28.dp))
            }
        }
    } else {
        val tablet = LocalKikoWindow.current.isTablet
        Column(
            screen.kikoFormFrame().padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 22.dp),
        ) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Logo()
                WelcomeHero(
                    greeting,
                    Modifier.align(Alignment.CenterHorizontally).padding(top = 26.dp, bottom = 6.dp),
                    scale = if (tablet) 1.4f else 1f,
                )
                Words()
            }
            Actions(Modifier.fillMaxWidth())
        }
    }
}

/** La mascotte sur son soleil, qui se balance, avec sa bulle « Salut ! Halo ! ». */
@Composable
private fun WelcomeHero(
    greeting: String,
    modifier: Modifier = Modifier,
    /** Agrandit tout le dessin d'un bloc, bulle comprise. */
    scale: Float = 1f,
) {
    val density = LocalDensity.current
    val scaled = remember(density, scale) { Density(density.density * scale, density.fontScale) }
    Box(modifier) { CompositionLocalProvider(LocalDensity provides scaled) { HeroDrawing(greeting) } }
}

@Composable
private fun HeroDrawing(greeting: String) {
    val c = Kiko.colors
    val t by breathing(0f, 1f, 1500)
    Box(Modifier.size(width = 210.dp, height = 190.dp)) {
        Box(
            Modifier
                .offset(x = 15.dp, y = 10.dp)
                .size(180.dp)
                .background(
                    Brush.radialGradient(0f to c.sunLight, 0.55f to c.sunLight, 0.72f to c.paper, 1f to c.paper),
                    CircleShape,
                ),
        )
        KikoMascot(
            size = 150.dp,
            modifier =
                Modifier
                    .offset(x = 30.dp, y = 16.dp)
                    .graphicsLayer {
                        translationY = -6.dp.toPx() * t
                        rotationZ = -2f * t
                    },
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 18.dp, y = 6.dp)
                .relief(
                    RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp),
                    c.surface,
                    c.hair,
                    3.dp,
                    borderColor = c.hair,
                    borderWidth = 2.dp,
                ).padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                greeting,
                style = Kiko.type.captionStrong.copy(fontWeight = FontWeight.ExtraBold, fontSize = 13.sp),
                color = c.ink,
            )
        }
    }
}

/** Une langue de la paire : drapeau rond et nom natif, en relief. */
@Composable
private fun LanguageChip(language: Language) {
    val c = Kiko.colors
    Row(
        Modifier
            .relief(RoundedCornerShape(50), c.surface, c.hair, 3.dp, borderColor = c.hair, borderWidth = 2.dp)
            .padding(start = 8.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(20.dp).clip(CircleShape).border(1.dp, c.hair, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            KikoFlag(language.code, width = 30.dp)
        }
        Text(
            language.nativeName,
            style = Kiko.type.captionStrong.copy(fontWeight = FontWeight.ExtraBold, fontSize = 14.sp),
            color = c.ink,
        )
    }
}

/** Le bouton ⇄ qui inverse la paire : il fait un demi-tour à chaque appui. */
@Composable
private fun SwapButton(
    swapped: Boolean,
    onClick: () -> Unit,
) {
    val c = Kiko.colors
    val turn by animateFloatAsState(if (swapped) 180f else 0f, tween(300), label = "swap")
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(c.tint, CircleShape)
            .border(2.dp, c.hair, CircleShape)
            .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.welcome_swap), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "⇄",
            style = Kiko.type.bodyStrong.copy(fontWeight = FontWeight.Black),
            color = c.mid,
            modifier = Modifier.rotate(turn),
        )
    }
}
