package app.kiko.salons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.data.SalonRecap
import app.kiko.data.SalonService
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.salon_close
import app.kiko.resources.salon_follow
import app.kiko.resources.salon_following
import app.kiko.resources.salon_leave
import app.kiko.resources.salon_mic_off
import app.kiko.resources.salon_mic_on
import app.kiko.resources.salon_recap_host_title
import app.kiko.resources.salon_recap_hosted
import app.kiko.resources.salon_recap_listened
import app.kiko.resources.salon_recap_next
import app.kiko.resources.salon_recap_stage
import app.kiko.resources.salon_recap_title
import app.kiko.resources.salon_recap_words
import app.kiko.resources.salon_speaking
import app.kiko.resources.salon_with_host
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoIconButton
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoReadingWidth
import app.kiko.ui.components.KikoScrollColumn
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoToast
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Le salon par-dessus l'app : l'écran de la salle, ou le mini-lecteur au-dessus des onglets
 * quand on l'a réduit, puis le bilan à la fin.
 */
@Composable
internal fun BoxScope.SalonLayer(controller: SalonController, service: SalonService, barSpace: Dp) {
    val state by controller.state.collectAsState()
    val id = state.salonId
    when {
        state.phase == SalonPhase.Ended && id != null -> SalonRecapScreen(service, id, state, controller)
        state.active && state.expanded -> SalonRoomScreen(state, controller)
        state.active -> MiniPlayer(
            state,
            controller,
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 12.dp, end = 12.dp, bottom = barSpace - 12.dp),
        )
        else -> state.notice?.let {
            KikoToast(it.text(), Modifier.align(Alignment.BottomCenter).padding(bottom = barSpace + 8.dp))
        }
    }
}

/** Le salon réduit : qui parle, le micro pour qui est sur scène, partir. */
@Composable
private fun MiniPlayer(state: SalonState, controller: SalonController, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    val room = state.room
    val speakers = room?.stage?.filter { it.id in state.speaking }?.map { it.name }.orEmpty()
    KikoCard(
        modifier.widthIn(max = KikoReadingWidth).fillMaxWidth(),
        onClick = controller::expand,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        color = room?.info?.kind?.look()?.face ?: c.surface,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OnAirBadge()
            Column(Modifier.weight(1f)) {
                Text(
                    room?.info?.title.orEmpty(),
                    style = Kiko.type.captionStrong,
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (speakers.isNotEmpty()) {
                    Text(
                        stringResource(Res.string.salon_speaking, speakers.joinToString(", ")),
                        style = Kiko.type.micro,
                        color = c.mid,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (state.myRole.onStage) {
                KikoIconButton(
                    KikoIcons.Mic,
                    stringResource(if (state.micOn) Res.string.salon_mic_on else Res.string.salon_mic_off),
                    { controller.setMic(!state.micOn) },
                    style = if (state.micOn) KikoButtonStyle.Primary else KikoButtonStyle.White,
                )
            }
            KikoIconButton(KikoIcons.Close, stringResource(Res.string.salon_leave), controller::leave)
        }
    }
}

/** Le bilan : le temps passé, suivre l'animateur, les mots épinglés à garder. */
@Composable
private fun SalonRecapScreen(service: SalonService, salonId: String, state: SalonState, controller: SalonController) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var recap by remember(salonId) { mutableStateOf<SalonRecap?>(null) }
    LaunchedEffect(salonId) { recap = runCatching { service.recap(salonId) }.getOrNull() }

    KikoFullScreen {
        KikoScrollColumn {
            Spacer(Modifier.height(24.dp))
            Text("🎧", style = Kiko.type.title)
            // Son propre salon : pas de « Suivre », et le temps passé à animer.
            val hosted = state.isHost
            Text(
                stringResource(if (hosted) Res.string.salon_recap_host_title else Res.string.salon_recap_title),
                style = Kiko.type.title,
                color = c.ink,
            )
            state.endedReason?.let { Text(it.text(), style = Kiko.type.body, color = c.mid) }
            val r = recap
            if (r != null) {
                Text(r.title, style = Kiko.type.name, color = c.ink)
                if (!hosted) {
                    RecapHost(r) { on ->
                        recap = r.copy(following = on)
                        scope.launch { runCatching { service.follow(r.host.id, on) } }
                    }
                }
                RecapTime(r, hosted)
                r.nextStartsAt?.let {
                    Text(
                        stringResource(Res.string.salon_recap_next, startsLabel(it)),
                        style = Kiko.type.caption,
                        color = c.mid,
                    )
                }
                if (r.pins.isNotEmpty()) KikoSectionLabel(stringResource(Res.string.salon_recap_words))
                r.pins.forEach { pin ->
                    val saved = pin.id in state.savedPins
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(pin.term, style = Kiko.type.name, color = c.ink)
                            pin.meaning?.let { Text(it, style = Kiko.type.caption, color = c.mid) }
                        }
                        KikoIconButton(
                            if (saved) KikoIcons.Check else KikoIcons.Notebook,
                            pin.term,
                            { controller.savePin(pin) },
                            style = if (saved) KikoButtonStyle.Soft else KikoButtonStyle.White,
                        )
                    }
                }
                // Son propre salon : en faire une note, relue par deux natifs.
                if (hosted) SalonNoteForm(service, r)
            }
            KikoButton(
                stringResource(Res.string.salon_close),
                controller::close,
                Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun RecapHost(r: SalonRecap, onFollow: (Boolean) -> Unit) {
    val c = Kiko.colors
    KikoCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SalonAvatar(r.host.name, r.host.avatarPath, 48.dp)
            Box(Modifier.weight(1f)) {
                Text(stringResource(Res.string.salon_with_host, r.host.name), style = Kiko.type.name, color = c.ink)
            }
            KikoButton(
                stringResource(if (r.following) Res.string.salon_following else Res.string.salon_follow),
                { onFollow(!r.following) },
                size = KikoButtonSize.Small,
                style = if (r.following) KikoButtonStyle.Soft else KikoButtonStyle.Primary,
                icon = if (r.following) KikoIcons.Check else KikoIcons.Bell,
            )
        }
    }
}

@Composable
private fun RecapTime(r: SalonRecap, hosted: Boolean) {
    val c = Kiko.colors
    val stage = stringResource(Res.string.salon_recap_stage, minutes(r.stageSeconds))
    val text = when {
        hosted -> stringResource(Res.string.salon_recap_hosted, minutes(r.stageSeconds))
        r.stageSeconds > 0 -> stringResource(Res.string.salon_recap_listened, minutes(r.listenedSeconds)) + " · $stage"
        else -> stringResource(Res.string.salon_recap_listened, minutes(r.listenedSeconds))
    }
    Text(text, style = Kiko.type.body, color = c.mid)
}

/** Au moins une minute, pour ne pas afficher « 0 min ». */
private fun minutes(seconds: Int): Int = ((seconds + SECONDS_IN_MINUTE - 1) / SECONDS_IN_MINUTE).coerceAtLeast(1)

private const val SECONDS_IN_MINUTE = 60
