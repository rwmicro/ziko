package app.kiko.salons

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kiko.data.SalonService
import app.kiko.data.SalonSummary
import app.kiko.resources.Res
import app.kiko.resources.salon_listen
import app.kiko.resources.salon_listeners
import app.kiko.resources.salon_strip_empty
import app.kiko.resources.salon_strip_title
import app.kiko.resources.salon_with_host
import app.kiko.resources.salons_see_all
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.theme.Kiko
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** En haut du Fil : les salons en direct, à écouter d'un toucher, et l'accès au programme. */
@Composable
internal fun SalonStrip(
    service: SalonService,
    onListen: (SalonSummary) -> Unit,
    onSeeAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var live by remember(service) { mutableStateOf<List<SalonSummary>>(emptyList()) }
    LaunchedEffect(service) {
        while (true) {
            live = runCatching { service.list() }.getOrNull()?.filter { it.live } ?: live
            delay(RefreshEvery)
        }
    }
    val c = Kiko.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.salon_strip_title).uppercase(),
                style = Kiko.type.label,
                color = c.mid,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(Res.string.salons_see_all),
                style = Kiko.type.captionStrong,
                color = c.primaryDark,
                modifier = Modifier.clickable(onClick = onSeeAll).padding(4.dp),
            )
        }
        if (live.isEmpty()) {
            KikoCard(onClick = onSeeAll, contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
                Text(stringResource(Res.string.salon_strip_empty), style = Kiko.type.caption, color = c.mid)
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(live, key = { it.id }) { s -> LiveCard(s, { onListen(s) }, Modifier.width(272.dp)) }
            }
        }
    }
}

@Composable
private fun LiveCard(s: SalonSummary, onListen: () -> Unit, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    val look = s.kind.look()
    KikoCard(modifier, onClick = onListen, color = look.face) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OnAirBadge()
            KindLabel(s.kind, s.level)
        }
        Spacer(Modifier.padding(top = 6.dp))
        Text(s.title, style = Kiko.type.name, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            stringResource(Res.string.salon_with_host, s.host.name) + " · " +
                pluralStringResource(Res.plurals.salon_listeners, s.listeners, s.listeners),
            style = Kiko.type.caption,
            color = c.mid,
            maxLines = 1,
        )
        Spacer(Modifier.padding(top = 8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FaceStack(s.faces, 26.dp, Modifier.weight(1f))
            KikoButton(
                stringResource(Res.string.salon_listen),
                onListen,
                size = KikoButtonSize.Small,
                style = KikoButtonStyle.Ink,
            )
        }
    }
}

private val RefreshEvery = 30.seconds
