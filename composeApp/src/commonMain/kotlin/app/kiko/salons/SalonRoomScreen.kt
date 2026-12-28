package app.kiko.salons

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.Languages
import app.kiko.calls.rememberMicrophoneAccess
import app.kiko.chats.SheetOverlay
import app.kiko.data.SalonMember
import app.kiko.data.SalonPin
import app.kiko.data.SalonRole
import app.kiko.data.SalonRoom
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.salon_audience
import app.kiko.resources.salon_hand_down
import app.kiko.resources.salon_hand_up
import app.kiko.resources.salon_host_tag
import app.kiko.resources.salon_joining
import app.kiko.resources.salon_leave
import app.kiko.resources.salon_listeners
import app.kiko.resources.salon_mic_off
import app.kiko.resources.salon_mic_on
import app.kiko.resources.salon_minimize
import app.kiko.resources.salon_no_audio
import app.kiko.resources.salon_pin_saved
import app.kiko.resources.salon_pin_title
import app.kiko.resources.salon_reconnecting
import app.kiko.resources.salon_step_down
import app.kiko.resources.salon_to_notebook
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoIconButton
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.LocalKikoWindow
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** La salle : la scène, le mot épinglé, les sous-titres, la salle et les gestes du bas. */
@Suppress("CyclomaticComplexMethod") // la salle et ses feuilles, à plat comme dans la maquette
@Composable
internal fun SalonRoomScreen(state: SalonState, controller: SalonController) {
    val room = state.room
    var sheet by remember { mutableStateOf<HostSheet?>(null) }
    val askMic = rememberMicrophoneAccess()
    val scope = rememberCoroutineScope()
    val micThen: (() -> Unit) -> Unit = { then -> scope.launch { if (askMic()) then() } }

    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            RoomTopBar(
                state,
                room,
                controller::minimize,
                onMenu = { sheet = HostSheet.Menu },
                onLeave = controller::leave,
            )
            if (room == null) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(stringResource(Res.string.salon_joining), style = Kiko.type.body, color = Kiko.colors.mid)
                }
            } else {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    RoomTitle(room)
                    if (!state.audio) Banner(stringResource(Res.string.salon_no_audio))
                    if (state.phase == SalonPhase.Reconnecting) Banner(stringResource(Res.string.salon_reconnecting))
                    Stage(room, state.speaking) { m ->
                        if (state.isHost && m.id != room.myId) sheet = HostSheet.Member(m)
                    }
                    room.pins.firstOrNull()?.let { pin ->
                        PinCard(pin, saved = pin.id in state.savedPins) { controller.savePin(pin) }
                    }
                    if (room.info.captions) Captions(state, room)
                    Audience(room, state.isHost, onHands = { sheet = HostSheet.Hands }) { m ->
                        if (state.isHost) sheet = HostSheet.Member(m)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Dock(
                    state,
                    room,
                    controller,
                    onMic = { on -> if (on) micThen { controller.setMic(true) } else controller.setMic(false) },
                )
            }
        }
        Reactions(state.reactions, Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 96.dp))
        state.notice?.let { KikoToast(it.text(), Modifier.align(Alignment.TopCenter).padding(top = 64.dp)) }

        if (room != null && room.invited && !room.myRole.onStage) {
            SheetOverlay(onDismiss = { controller.answerInvite(false) }) {
                InviteSheet(
                    host = room.members.firstOrNull { it.role == SalonRole.Host }?.name.orEmpty(),
                    // Le micro reste coupé en montant : la permission n'est demandée qu'en l'ouvrant.
                    onAccept = { controller.answerInvite(true) },
                    onDecline = { controller.answerInvite(false) },
                )
            }
        }
        val open = sheet
        if (room != null && open != null) {
            SheetOverlay(onDismiss = { sheet = null }) {
                HostSheetContent(open, room, controller) { sheet = it }
            }
        }
    }
}

@Composable
private fun RoomTopBar(
    state: SalonState,
    room: SalonRoom?,
    onMinimize: () -> Unit,
    onMenu: () -> Unit,
    onLeave: () -> Unit,
) {
    val c = Kiko.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        KikoIconButton(
            KikoIcons.Chevron,
            stringResource(Res.string.salon_minimize),
            onMinimize,
            Modifier.rotate(90f),
            style = KikoButtonStyle.Plain,
        )
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (room != null) {
                OnAirBadge()
                Text(
                    pluralStringResource(Res.plurals.salon_listeners, room.listeners, room.listeners),
                    style = Kiko.type.micro,
                    color = c.mid,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        if (state.isHost) {
            KikoIconButton(
                KikoIcons.More,
                stringResource(Res.string.salon_host_tag),
                onMenu,
                style = KikoButtonStyle.Plain,
            )
        }
        KikoButton(
            stringResource(Res.string.salon_leave),
            onLeave,
            size = KikoButtonSize.Small,
            style = KikoButtonStyle.White,
        )
    }
}

@Composable
private fun RoomTitle(room: SalonRoom) {
    val c = Kiko.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        KindLabel(room.info.kind, room.info.level)
        Text(room.info.title, style = Kiko.type.title.copy(fontSize = 24.sp, lineHeight = 28.sp), color = c.ink)
        Text(
            listOfNotNull(Languages.byCode(room.info.language)?.displayName(), levelLabel(room.info.level))
                .joinToString(" · "),
            style = Kiko.type.caption,
            color = c.mid,
        )
    }
}

@Composable
private fun Banner(text: String) {
    val c = Kiko.colors
    Text(
        text,
        style = Kiko.type.caption,
        color = c.sunInk,
        modifier = Modifier.fillMaxWidth().background(c.sunLight, RoundedCornerShape(14.dp)).padding(12.dp),
    )
}

/** Jusqu'à six personnes sur scène ; celle qui parle a un anneau vert. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Stage(room: SalonRoom, speaking: Set<String>, onTap: (SalonMember) -> Unit) {
    val c = Kiko.colors
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        maxItemsInEachRow = 3,
    ) {
        room.stage.forEach { m ->
            val talking = m.id in speaking
            val ring by animateFloatAsState(if (talking) 1f else 0f, label = "ring")
            Column(
                Modifier.width(96.dp).clickable { onTap(m) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier.size(76.dp).border(3.dp, c.ok.copy(alpha = ring), CircleShape).padding(5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    SalonAvatar(m.name, m.avatarPath, 66.dp)
                }
                Text(
                    m.name,
                    style = Kiko.type.captionStrong,
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (m.role == SalonRole.Host) {
                    Text(stringResource(Res.string.salon_host_tag), style = Kiko.type.micro, color = c.primaryDark)
                } else if (m.city != null) {
                    Text(m.city, style = Kiko.type.micro, color = c.mid, maxLines = 1)
                }
            }
        }
    }
}

/** Le dernier mot épinglé par l'animateur, à mettre au carnet. */
@Composable
private fun PinCard(pin: SalonPin, saved: Boolean, onSave: () -> Unit) {
    val c = Kiko.colors
    KikoCard(Modifier.fillMaxWidth(), color = c.sunLight) {
        Text("📌 " + stringResource(Res.string.salon_pin_title).uppercase(), style = Kiko.type.label, color = c.sunInk)
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(pin.term, style = Kiko.type.name.copy(fontSize = 20.sp), color = c.ink)
                pin.meaning?.let { Text(it, style = Kiko.type.caption, color = c.mid) }
            }
            KikoButton(
                stringResource(if (saved) Res.string.salon_pin_saved else Res.string.salon_to_notebook),
                onSave,
                size = KikoButtonSize.Small,
                style = if (saved) KikoButtonStyle.Soft else KikoButtonStyle.White,
                icon = if (saved) KikoIcons.Check else KikoIcons.Notebook,
                enabled = !saved,
            )
        }
    }
}

/** La salle : quelques visages, le nombre, et pour l'animateur les mains levées. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Audience(room: SalonRoom, isHost: Boolean, onHands: () -> Unit, onTap: (SalonMember) -> Unit) {
    val c = Kiko.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.salon_audience).uppercase(),
                style = Kiko.type.label,
                color = c.mid,
                modifier = Modifier.weight(1f),
            )
            if (isHost && room.hands.isNotEmpty()) {
                KikoButton(
                    "✋ ${room.hands.size}",
                    onHands,
                    size = KikoButtonSize.Small,
                    style = KikoButtonStyle.Sun,
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            room.audience.take(AUDIENCE_SHOWN).forEach { m ->
                Column(
                    Modifier.width(56.dp).clickable { onTap(m) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box {
                        SalonAvatar(m.name, m.avatarPath, 44.dp)
                        if (m.handRaised) Text("✋", Modifier.align(Alignment.BottomEnd), fontSize = 14.sp)
                    }
                    Text(m.name, style = Kiko.type.micro, color = c.mid, maxLines = 1, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** Les gestes du bas : main levée ou micro, réactions, sous-titres. */
@Composable
private fun Dock(state: SalonState, room: SalonRoom, controller: SalonController, onMic: (Boolean) -> Unit) {
    val c = Kiko.colors
    // La salle est centrée sur grand écran : la barre flotte, au lieu de s'arrêter net au milieu.
    val frame =
        if (LocalKikoWindow.current.hasRail) {
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp).background(c.surface, RoundedCornerShape(28.dp))
        } else {
            Modifier.background(c.surface)
        }
    Row(
        Modifier.fillMaxWidth().then(frame).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (room.myRole.onStage) {
            KikoButton(
                stringResource(if (state.micOn) Res.string.salon_mic_on else Res.string.salon_mic_off),
                { onMic(!state.micOn) },
                size = KikoButtonSize.Small,
                style = if (state.micOn) KikoButtonStyle.Primary else KikoButtonStyle.Ink,
                icon = KikoIcons.Mic,
            )
            if (room.myRole == SalonRole.Speaker) {
                KikoButton(
                    stringResource(Res.string.salon_step_down),
                    controller::stepDown,
                    size = KikoButtonSize.Small,
                    style = KikoButtonStyle.White,
                )
            }
        } else {
            KikoButton(
                stringResource(if (room.handRaised) Res.string.salon_hand_down else Res.string.salon_hand_up),
                controller::toggleHand,
                size = KikoButtonSize.Small,
                style = if (room.handRaised) KikoButtonStyle.Sun else KikoButtonStyle.Ink,
            )
        }
        Spacer(Modifier.weight(1f))
        Salons.Reactions.forEach { e ->
            Text(e, fontSize = 22.sp, modifier = Modifier.clickable { controller.react(e) }.padding(4.dp))
        }
        Text(
            "CC",
            style = Kiko.type.label,
            color = if (state.captionsOn) Color.White else c.mid,
            modifier = Modifier
                .background(if (state.captionsOn) c.ink else c.tint, RoundedCornerShape(10.dp))
                .clickable(onClick = controller::toggleCaptions)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}

/** Les emojis envoyés montent le long du bord. */
@Composable
private fun Reactions(list: List<FloatingReaction>, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        list.forEach { r ->
            val rise = remember(r.id) { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(r.id) { rise.animateTo(1f, androidx.compose.animation.core.tween(REACTION_RISE_MS)) }
            Text(
                r.emoji,
                fontSize = 26.sp,
                modifier = Modifier.padding(bottom = (rise.value * REACTION_RISE_DP).dp),
            )
        }
    }
}

private const val AUDIENCE_SHOWN = 15
private const val REACTION_RISE_MS = 2600
private const val REACTION_RISE_DP = 60
