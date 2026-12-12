package app.kiko.salons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.data.SalonMember
import app.kiko.data.SalonRoom
import app.kiko.resources.Res
import app.kiko.resources.salon_end_for_all
import app.kiko.resources.salon_hands_empty
import app.kiko.resources.salon_hands_title
import app.kiko.resources.salon_host_menu
import app.kiko.resources.salon_invite
import app.kiko.resources.salon_invite_accept
import app.kiko.resources.salon_invite_body
import app.kiko.resources.salon_invite_later
import app.kiko.resources.salon_invite_title
import app.kiko.resources.salon_move_to_audience
import app.kiko.resources.salon_pin_action
import app.kiko.resources.salon_pin_meaning
import app.kiko.resources.salon_pin_term
import app.kiko.resources.salon_pin_word
import app.kiko.resources.salon_remove
import app.kiko.resources.salon_stage_full_note
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Ce que l'animateur a ouvert par-dessus la salle. */
internal sealed interface HostSheet {
    data object Menu : HostSheet

    data object Pin : HostSheet

    data object Hands : HostSheet

    data class Member(val member: SalonMember) : HostSheet
}

/** « Ayu t'invite sur scène » : accepter demande le micro. */
@Composable
internal fun InviteSheet(host: String, onAccept: () -> Unit, onDecline: () -> Unit) {
    val c = Kiko.colors
    KikoSheet(stringResource(Res.string.salon_invite_title, host)) {
        Text(stringResource(Res.string.salon_invite_body), style = Kiko.type.body, color = c.mid)
        KikoButton(
            stringResource(Res.string.salon_invite_accept),
            onAccept,
            Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        KikoButton(
            stringResource(Res.string.salon_invite_later),
            onDecline,
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.Plain,
        )
    }
}

/** Les feuilles de l'animateur : menu, mot à épingler, mains levées, une personne. */
@Composable
internal fun HostSheetContent(
    sheet: HostSheet,
    room: SalonRoom,
    controller: SalonController,
    onSheet: (HostSheet?) -> Unit,
) {
    when (sheet) {
        HostSheet.Menu -> HostMenu(room, onSheet) {
            onSheet(null)
            controller.endForAll()
        }
        HostSheet.Pin -> PinSheet { term, meaning ->
            controller.pin(term, meaning)
            onSheet(null)
        }
        HostSheet.Hands -> HandsSheet(room) { m -> controller.invite(m.id) }
        is HostSheet.Member -> MemberSheet(sheet.member, room.stageFull, onInvite = {
            controller.invite(sheet.member.id)
            onSheet(null)
        }, onAudience = {
            controller.moveToAudience(sheet.member.id)
            onSheet(null)
        }, onRemove = {
            controller.remove(sheet.member.id)
            onSheet(null)
        })
    }
}

@Composable
private fun HostMenu(room: SalonRoom, onSheet: (HostSheet?) -> Unit, onEnd: () -> Unit) {
    KikoSheet(stringResource(Res.string.salon_host_menu)) {
        KikoButton(
            "📌 " + stringResource(Res.string.salon_pin_word),
            { onSheet(HostSheet.Pin) },
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.White,
        )
        KikoButton(
            "✋ " + stringResource(Res.string.salon_hands_title) + " (${room.hands.size})",
            { onSheet(HostSheet.Hands) },
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.White,
        )
        KikoButton(
            stringResource(Res.string.salon_end_for_all),
            onEnd,
            Modifier.fillMaxWidth().padding(top = 8.dp),
            style = KikoButtonStyle.Primary,
        )
    }
}

@Composable
private fun PinSheet(onPin: (String, String?) -> Unit) {
    var term by remember { mutableStateOf("") }
    var meaning by remember { mutableStateOf("") }
    KikoSheet(stringResource(Res.string.salon_pin_word)) {
        KikoTextField(term, { term = it.take(TERM_MAX) }, label = stringResource(Res.string.salon_pin_term))
        KikoTextField(meaning, { meaning = it.take(TERM_MAX) }, label = stringResource(Res.string.salon_pin_meaning))
        KikoButton(
            stringResource(Res.string.salon_pin_action),
            { onPin(term.trim(), meaning.trim().ifBlank { null }) },
            Modifier.fillMaxWidth().padding(top = 8.dp),
            enabled = term.isNotBlank(),
        )
    }
}

@Composable
private fun HandsSheet(room: SalonRoom, onInvite: (SalonMember) -> Unit) {
    val c = Kiko.colors
    KikoSheet(stringResource(Res.string.salon_hands_title)) {
        if (room.hands.isEmpty()) {
            Text(stringResource(Res.string.salon_hands_empty), style = Kiko.type.body, color = c.mid)
        }
        if (room.stageFull) {
            Text(stringResource(Res.string.salon_stage_full_note), style = Kiko.type.caption, color = c.sunInk)
        }
        room.hands.forEach { m ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SalonAvatar(m.name, m.avatarPath, 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(m.name, style = Kiko.type.name, color = c.ink)
                    m.city?.let { Text(it, style = Kiko.type.caption, color = c.mid) }
                }
                KikoButton(
                    stringResource(Res.string.salon_invite),
                    { onInvite(m) },
                    size = KikoButtonSize.Small,
                    enabled = !room.stageFull,
                )
            }
        }
    }
}

@Composable
private fun MemberSheet(
    m: SalonMember,
    stageFull: Boolean,
    onInvite: () -> Unit,
    onAudience: () -> Unit,
    onRemove: () -> Unit,
) {
    val c = Kiko.colors
    KikoSheet(m.name) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SalonAvatar(m.name, m.avatarPath, 48.dp)
            m.city?.let { Text(it, style = Kiko.type.caption, color = c.mid) }
        }
        if (m.role.onStage) {
            KikoButton(
                stringResource(Res.string.salon_move_to_audience),
                onAudience,
                Modifier.fillMaxWidth(),
                style = KikoButtonStyle.White,
            )
        } else {
            KikoButton(
                stringResource(Res.string.salon_invite),
                onInvite,
                Modifier.fillMaxWidth(),
                enabled = !stageFull && !m.invited,
            )
        }
        KikoButton(
            stringResource(Res.string.salon_remove),
            onRemove,
            Modifier.fillMaxWidth(),
            style = KikoButtonStyle.Plain,
        )
    }
}

private const val TERM_MAX = 60
