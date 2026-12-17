@file:OptIn(ExperimentalTime::class)

package app.kiko.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.data.uiText
import app.kiko.i18n.UiText
import app.kiko.resources.Res
import app.kiko.resources.ago_days
import app.kiko.resources.ago_hours
import app.kiko.resources.ago_minutes
import app.kiko.resources.ago_now
import app.kiko.resources.common_back
import app.kiko.resources.common_close
import app.kiko.ui.theme.Kiko
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Largeur de lecture : sur tablette, les écrans restent une colonne centrée. */
val KikoReadingWidth = 640.dp

/**
 * Écran plein qui couvre les onglets : fond papier, rien ne passe en dessous.
 * Le contenu reste centré et borné en largeur sur tablette.
 */
@Composable
fun KikoFullScreen(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .fillMaxSize()
            .background(Kiko.colors.paper)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(Modifier.widthIn(max = KikoReadingWidth).fillMaxSize(), content = content)
    }
}

/**
 * Le retour du téléphone (bouton ou geste) appelle [onBack] tant que [enabled] : pour fermer un écran
 * posé par-dessus un onglet. Le plus récemment affiché passe en premier.
 */
@Composable
fun KikoBackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(state = state, isBackEnabled = enabled, onBackCompleted = onBack)
}

/** Colonne qui défile, avec les marges des maquettes. */
@Composable
fun KikoScrollColumn(
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 24.dp,
    spacing: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content,
    )
}

/** En-tête d'écran secondaire : retour (ou croix), titre, et une action à droite. */
@Composable
fun KikoBackHeader(
    title: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    close: Boolean = false,
    kicker: String? = null,
    trailing: @Composable () -> Unit = {},
) {
    val c = Kiko.colors
    Row(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(44.dp).clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (close) KikoIcons.Close else KikoIcons.Back,
                contentDescription = stringResource(if (close) Res.string.common_close else Res.string.common_back),
                tint = c.ink,
                modifier = Modifier.size(24.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            if (title != null) {
                Text(
                    title,
                    style = Kiko.type.titleSmall,
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (kicker != null) Text(kicker.uppercase(), style = Kiko.type.label, color = c.soft)
        trailing()
    }
}

/** Texte avec des passages en **gras**, comme dans les notes. */
fun richText(text: String): AnnotatedString =
    buildAnnotatedString {
        val parts = text.split("**")
        parts.forEachIndexed { i, part ->
            if (i % 2 == 1) {
                pushStyle(SpanStyle(fontWeight = FontWeight.ExtraBold))
                append(part)
                pop()
            } else {
                append(part)
            }
        }
    }

/** « à l'instant », « il y a 12 min », « il y a 2 h », « il y a 3 j ». */
@Composable
fun agoLabel(
    at: Instant,
    now: Instant = Clock.System.now(),
): String {
    val minutes = ((now - at).inWholeMinutes).coerceAtLeast(0)
    return when {
        minutes < 1 -> stringResource(Res.string.ago_now)
        minutes < 60 -> stringResource(Res.string.ago_minutes, minutes.toInt())
        minutes < 24 * 60 -> stringResource(Res.string.ago_hours, (minutes / 60).toInt())
        else -> stringResource(Res.string.ago_days, (minutes / (24 * 60)).toInt())
    }
}

/** « 0:18 », « 12:04 ». */
fun clockDuration(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/**
 * Lance [block] et rend son résultat ; une erreur (hors annulation) passe à [onError] en texte
 * lisible et donne null. Pour les appels serveur des écrans.
 */
@Suppress("TooGenericExceptionCaught")
inline fun <T> guarded(
    onError: (UiText) -> Unit,
    block: () -> T,
): T? =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onError(e.uiText() ?: UiText.Plain(e.toString()))
        null
    }

/** Encart d'erreur sous un formulaire. */
@Composable
fun KikoErrorText(
    text: String?,
    modifier: Modifier = Modifier,
) {
    if (text == null) return
    Text(
        text,
        style = Kiko.type.caption,
        color = Kiko.colors.error,
        modifier =
            modifier
                .fillMaxWidth()
                .background(Kiko.colors.errorLight, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}
