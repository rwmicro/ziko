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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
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
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.LocalKikoWindow
import app.kiko.ui.components.kikoCentered
import app.kiko.ui.components.relief
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/**
 * Premier lancement (maquette « L'échange ») : le mot ZIKO, Lézo qui salue devant une conversation qui commence,
 * la promesse, la paire de langues à inverser, puis Commencer et J'ai déjà un compte.
 *
 * [onStart] reçoit la langue placée en premier : c'est la langue natale proposée à l'inscription.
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
    // Sur un téléphone en indonésien, la paire commence par l'indonésien (la langue natale proposée).
    var swapped by remember { mutableStateOf(uiLanguage() == "id") }
    var devTools by remember { mutableStateOf(false) }
    val pair = Languages.beta.take(2).let { if (swapped) it.reversed() else it }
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
            hero = { WelcomeHero(greeting(pair[1]), greeting(pair[0]), window.isTablet, it) },
        ) { look, shrink ->
            Promise(look, shrink)
            LanguagePair(pair, swapped, Modifier.padding(top = look.pairTop)) { swapped = !swapped }
            Actions(
                ready = supabaseReady,
                onStart = { onStart(pair[0].code) },
                onSignIn = onSignIn,
                footnote = footnote,
                modifier = Modifier.padding(top = look.actionsTop),
            )
            if (devTools || !supabaseReady) DevTools(onDemo, onCatalog, footnote.takeIf { supabaseReady })
        }
    }
}

private fun greeting(language: Language): String = if (language.code == "id") "Halo! Apa kabar?" else "Salut ! Ça va ?"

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

/** Sa langue, le bouton pour inverser, la langue apprise : les trois remplissent la ligne. */
@Composable
private fun LanguagePair(pair: List<Language>, swapped: Boolean, modifier: Modifier = Modifier, onSwap: () -> Unit) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LanguageChip(pair[0], Modifier.weight(pair[0].chipWeight))
        SwapButton(swapped, onSwap)
        LanguageChip(pair[1], Modifier.weight(pair[1].chipWeight))
    }
}

/** La part de la ligne d'une langue suit la longueur de son nom, drapeau compris. */
private val Language.chipWeight: Float get() = nativeName.length + 8f

/** Une langue de la paire : drapeau rond et nom natif, en relief. */
@Composable
private fun LanguageChip(language: Language, modifier: Modifier) {
    val c = Kiko.colors
    Row(
        modifier
            .relief(RoundedCornerShape(18.dp), c.surface, c.hair, 4.dp, borderColor = c.hair, borderWidth = 2.dp)
            .height(52.dp)
            .padding(horizontal = 9.dp),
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

/** Le bouton qui inverse la paire : les flèches font un demi-tour à chaque appui. */
@Composable
private fun SwapButton(swapped: Boolean, onClick: () -> Unit) {
    val c = Kiko.colors
    val turn by animateFloatAsState(if (swapped) 180f else 0f, tween(300), label = "swap")
    Box(
        Modifier
            // La tranche des langues dépasse de 4 dp : sans elle, le rond paraît trop bas.
            .padding(bottom = 4.dp)
            .size(44.dp)
            .clip(CircleShape)
            .background(c.tint)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            KikoIcons.Swap,
            contentDescription = stringResource(Res.string.welcome_swap),
            tint = c.mid,
            modifier = Modifier.size(20.dp).rotate(turn),
        )
    }
}
