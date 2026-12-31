package app.kiko.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.kiko.Language
import app.kiko.device.LocalReducedMotion
import app.kiko.resources.Res
import app.kiko.resources.onb_have_account
import app.kiko.resources.welcome_demo
import app.kiko.resources.welcome_free
import app.kiko.resources.welcome_headline_end
import app.kiko.resources.welcome_headline_start
import app.kiko.resources.welcome_lead
import app.kiko.resources.welcome_start
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.LocalKikoWindow
import app.kiko.ui.components.kikoCentered
import app.kiko.ui.components.relief
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/**
 * Premier lancement (maquette « L'échange ») : le mot ZIKO, Lézo qui salue devant une conversation qui commence,
 * la promesse, sa langue et celles qu'on peut rencontrer, puis Commencer et J'ai déjà un compte.
 *
 * À gauche, la langue de la personne : [onStart] la reçoit, comme langue natale proposée à l'inscription.
 * À droite, une autre langue toutes les trois secondes, que le partenaire parle dans la scène.
 * Un appui long sur le mot ZIKO ouvre les outils de développement (démo, design system).
 */
@Composable
fun WelcomeScreen(
    supabaseReady: Boolean,
    onStart: (nativeLanguage: String) -> Unit,
    onSignIn: () -> Unit,
    onDemo: () -> Unit,
    onCatalog: () -> Unit,
    footnote: String,
) {
    val mine = deviceLanguage()
    val partners = remember(mine) { partnerLanguages(mine) }
    var turn by remember(mine) { mutableIntStateOf(0) }
    LaunchedEffect(mine) {
        while (true) {
            delay(PARTNER_TURN_MS)
            turn++
        }
    }
    val partner = partners[turn % partners.size]
    var devTools by remember { mutableStateOf(false) }
    val window = LocalKikoWindow.current

    val page = Modifier.fillMaxSize().safeDrawingPadding()
    Column(
        if (window.isTablet) {
            page.padding(horizontal = 56.dp, vertical = 32.dp)
        } else {
            page.kikoCentered(480.dp).padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 12.dp)
        },
    ) {
        Logo(if (window.isTablet) 30f else 22f) { devTools = !devTools }
        WelcomeLayout(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            // Le partenaire parle la langue qu'on apprend, on répond dans la sienne.
            hero = { WelcomeHero(greeting(partner), greeting(mine), window.isTablet, it) },
        ) { look, shrink ->
            Promise(look, shrink)
            LanguagePair(mine, partner, turn, Modifier.padding(top = look.pairTop))
            Actions(
                ready = supabaseReady,
                onStart = { onStart(mine.code) },
                onSignIn = onSignIn,
                footnote = footnote,
                modifier = Modifier.padding(top = look.actionsTop),
            )
            if (devTools || !supabaseReady) DevTools(onDemo, onCatalog, footnote.takeIf { supabaseReady })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Logo(size: Float, onLongPress: () -> Unit) {
    Text(
        "ZIKO",
        style = Kiko.type.display.copy(fontSize = size.sp, lineHeight = size.sp, letterSpacing = 0.14.em),
        color = Kiko.colors.primary,
        modifier = Modifier.combinedClickable(onClick = {}, onLongClick = onLongPress),
    )
}

@Composable
private fun Promise(look: WelcomeLook, shrink: Float) {
    val c = Kiko.colors
    val size = look.headline * shrink
    Text(
        buildAnnotatedString {
            append(stringResource(Res.string.welcome_headline_start).trim())
            append("\n")
            withStyle(SpanStyle(color = c.primary)) { append(stringResource(Res.string.welcome_headline_end)) }
        },
        style = Kiko.type.display.copy(
            fontSize = size.sp,
            lineHeight = (size * 1.05f).sp,
            letterSpacing = (-0.03).em,
            lineBreak = LineBreak.Heading,
        ),
        color = c.ink,
        modifier = Modifier.semantics { heading() },
    )
    Text(
        stringResource(Res.string.welcome_lead),
        style = Kiko.type.body.copy(
            fontSize = look.lead.sp,
            lineHeight = (look.lead * 1.42f).sp,
            lineBreak = LineBreak.Heading,
        ),
        color = c.mid,
        modifier = Modifier.padding(top = (look.lead * 0.72f).dp),
    )
}

@Composable
private fun Actions(
    ready: Boolean,
    onStart: () -> Unit,
    onSignIn: () -> Unit,
    footnote: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        KikoButton(stringResource(Res.string.welcome_start), onStart, Modifier.fillMaxWidth(), enabled = ready)
        KikoLinkButton(
            stringResource(Res.string.onb_have_account),
            onSignIn,
            Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        Text(
            if (ready) stringResource(Res.string.welcome_free) else footnote,
            style = Kiko.type.caption,
            color = Kiko.colors.mid,
            textAlign = TextAlign.Center,
        )
    }
}

/** Démo sans compte et design system ; [version] sous les boutons quand elle n'est pas déjà affichée. */
@Composable
private fun DevTools(onDemo: () -> Unit, onCatalog: () -> Unit, version: String?) {
    val c = Kiko.colors
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            KikoLinkButton(stringResource(Res.string.welcome_demo), onDemo, color = c.mid)
            KikoLinkButton("Design system", onCatalog, color = c.mid)
        }
        if (version != null) Text(version, style = Kiko.type.micro, color = c.soft)
    }
}

/**
 * Sa langue à gauche, celle du partenaire à droite, qui change à chaque [turn]. La place de chacune ne dépend pas de
 * la langue affichée à droite : rien ne bouge quand elle change.
 */
@Composable
private fun LanguagePair(mine: Language, partner: Language, turn: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val widest = remember(mine) { partnerLanguages(mine).maxOf { it.chipWeight } }
        LanguageChip(mine, Modifier.weight(mine.chipWeight))
        ExchangeArrows(turn)
        LanguageChip(partner, Modifier.weight(widest))
    }
}

/** La part de la ligne d'une langue suit la longueur de son nom, drapeau compris. */
private val Language.chipWeight: Float get() = nativeName.length + 8f

/** Une langue de la paire : drapeau rond et nom natif, en relief. Une nouvelle langue pousse l'ancienne. */
@Composable
private fun LanguageChip(language: Language, modifier: Modifier) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(18.dp)
    val still = LocalReducedMotion.current
    AnimatedContent(
        language,
        modifier.relief(shape, c.surface, c.hair, 4.dp, borderColor = c.hair, borderWidth = 2.dp).clip(shape),
        transitionSpec = {
            if (still) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                (slideInVertically(tween(TURN_MS)) { it / 2 } + fadeIn(tween(TURN_MS)))
                    .togetherWith(slideOutVertically(tween(TURN_MS)) { -it / 2 } + fadeOut(tween(TURN_MS / 2)))
            }
        },
        label = "langue",
    ) { FlagAndName(it) }
}

@Composable
private fun FlagAndName(language: Language) {
    val c = Kiko.colors
    Row(
        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        Box(
            Modifier.size(25.dp).clip(CircleShape).border(1.5.dp, c.hair, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            KikoFlag(language.code, width = 36.dp)
        }
        // Sur un écran étroit ou avec une grande police, le nom rétrécit au lieu d'être coupé.
        BasicText(
            language.nativeName,
            Modifier.weight(1f, fill = false),
            style = Kiko.type.bodyStrong.copy(color = c.ink),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.5.sp),
        )
    }
}

/** Les flèches de l'échange : un demi-tour à chaque nouvelle langue. Un dessin, pas un bouton. */
@Composable
private fun ExchangeArrows(turn: Int) {
    val c = Kiko.colors
    val angle by animateFloatAsState(turn * 180f, tween(TURN_MS), label = "échange")
    Box(
        Modifier
            // La tranche des langues dépasse de 4 dp : sans elle, le rond paraît trop bas.
            .padding(bottom = 4.dp)
            .size(44.dp)
            .background(c.tint, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val still = LocalReducedMotion.current
        Icon(
            KikoIcons.Swap,
            contentDescription = null,
            tint = c.mid,
            modifier = Modifier.size(20.dp).rotate(if (still) 0f else angle),
        )
    }
}

private const val TURN_MS = 350
