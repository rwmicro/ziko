package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kiko.data.Conversation
import app.kiko.data.MessageKind
import app.kiko.resources.Res
import app.kiko.resources.chats_requests_many
import app.kiko.resources.chats_requests_one
import app.kiko.resources.chats_requests_two
import app.kiko.resources.filter_requests
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoCountBadge
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.rememberPhoto
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun RequestsCard(requests: List<Conversation>, onClick: () -> Unit) {
    val c = Kiko.colors
    val names = requests.map { it.partnerName }
    val title = when (names.size) {
        1 -> stringResource(Res.string.chats_requests_one, names[0])
        2 -> stringResource(Res.string.chats_requests_two, names[0], names[1])
        else -> stringResource(Res.string.chats_requests_many, names[0], names[1], names.size - 2)
    }
    val excerpt = requests.firstNotNullOfOrNull { conv ->
        conv.lastMessage?.takeIf { conv.lastMessageKind == MessageKind.Text && !conv.lastMessageMine }
    }
    Row(
        Modifier
            .padding(top = 8.dp, bottom = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.apricotLight)
            .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.filter_requests), onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RequestFaces(requests.take(2))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = Kiko.type.captionStrong, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (excerpt != null) {
                Text(
                    "« $excerpt »",
                    style = Kiko.type.caption,
                    color = c.mid,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        KikoCountBadge(requests.size, color = c.apricotDark)
        Icon(KikoIcons.Chevron, contentDescription = null, tint = c.apricotDark, modifier = Modifier.size(18.dp))
    }
}

/** Deux visages qui se chevauchent, cerclés du fond de la carte. */
@Composable
internal fun RequestFaces(people: List<Conversation>) {
    val c = Kiko.colors
    Row {
        people.forEachIndexed { i, conv ->
            KikoAvatar(
                conv.partnerName,
                Modifier
                    .offset(x = (-12 * i).dp)
                    .border(2.5.dp, c.apricotLight, CircleShape),
                size = 38.dp,
                image = rememberPhoto(conv.partnerAvatarPath),
            )
        }
    }
}
