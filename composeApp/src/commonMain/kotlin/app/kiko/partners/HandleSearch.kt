package app.kiko.partners

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import app.kiko.data.AccountException
import app.kiko.data.Partner
import app.kiko.data.PartnerHandle
import app.kiko.data.describe
import app.kiko.data.formatHandle
import app.kiko.resources.Res
import app.kiko.resources.common_copied
import app.kiko.resources.handle_not_found_message
import app.kiko.resources.handle_not_found_title
import app.kiko.resources.handle_searching
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.theme.Kiko
import kotlin.time.Instant
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** Ce que donne la recherche d'un identifiant. */
private sealed interface HandleLookup {
    data object Searching : HandleLookup

    data class Found(val partner: Partner) : HandleLookup

    data object Missing : HandleLookup

    data class Failed(val message: String?) : HandleLookup
}

/**
 * La recherche « Putri#1234 » : une seule personne, cherchée dans tout Ziko (pas seulement parmi les
 * suggestions). On attend que la saisie se pose avant d'interroger le serveur.
 */
@Composable
internal fun HandleResult(
    handle: PartnerHandle,
    findByTag: suspend (String, Int) -> Partner?,
    contentPadding: PaddingValues,
    now: Instant,
    onOpen: (Partner) -> Unit,
    onGreet: (Partner) -> Unit,
) {
    var lookup by remember { mutableStateOf<HandleLookup>(HandleLookup.Searching) }
    LaunchedEffect(handle) {
        lookup = HandleLookup.Searching
        delay(SETTLE_MS)
        lookup =
            try {
                findByTag(handle.name, handle.tag)?.let { HandleLookup.Found(it) } ?: HandleLookup.Missing
            } catch (e: AccountException) {
                HandleLookup.Failed(e.describe())
            }
    }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = contentPadding.calculateBottomPadding())) {
        when (val l = lookup) {
            HandleLookup.Searching ->
                Text(
                    stringResource(Res.string.handle_searching, handle.toString()),
                    style = Kiko.type.body,
                    color = Kiko.colors.mid,
                    modifier = Modifier.padding(top = 24.dp).align(Alignment.CenterHorizontally),
                )
            is HandleLookup.Found -> PartnerItem(l.partner, now, onOpen, onGreet)
            HandleLookup.Missing ->
                KikoEmptyState(
                    title = stringResource(Res.string.handle_not_found_title),
                    message = stringResource(Res.string.handle_not_found_message, handle.toString()),
                    mood = KikoMascotMood.Think,
                )
            is HandleLookup.Failed ->
                KikoEmptyState(
                    title = stringResource(Res.string.handle_not_found_title),
                    message = l.message ?: stringResource(Res.string.handle_not_found_message, handle.toString()),
                )
        }
    }
}

/**
 * Onglet Moi : « #0420 » à côté du prénom. Un toucher copie « Martin#0420 » pour le partager ;
 * « Copié » s'affiche un instant à la place.
 */
@Composable
internal fun HandleTag(firstName: String, tag: Int) {
    val c = Kiko.colors
    @Suppress("DEPRECATION") // LocalClipboard demande un ClipEntry propre à chaque plateforme.
    val clipboard = LocalClipboardManager.current
    var copied by remember(tag) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(COPIED_MS)
            copied = false
        }
    }
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (copied) c.okLight else c.surface, CircleShape)
            .clickable(role = Role.Button) {
                clipboard.setText(AnnotatedString(formatHandle(firstName, tag)))
                copied = true
            }
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            if (copied) stringResource(Res.string.common_copied) else "#" + tag.toString().padStart(4, '0'),
            style = Kiko.type.bodyStrong,
            color = if (copied) c.ok else c.mid,
            maxLines = 1,
        )
    }
}

private const val SETTLE_MS = 400L
private const val COPIED_MS = 2000L
