package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.data.MessageReactions
import app.kiko.data.MoreReactions
import app.kiko.resources.Res
import app.kiko.resources.common_back
import app.kiko.resources.msg_delete_confirm
import app.kiko.resources.msg_menu_more
import app.kiko.resources.msg_react_other
import app.kiko.ui.components.KikoDivider
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Les réactions rapides ; la mienne y est toujours, même choisie dans la grille. */
internal fun quickReactions(mine: String?): List<String> =
    if (mine == null || mine in MessageReactions) MessageReactions else MessageReactions.dropLast(1) + mine

@Composable
internal fun ReactionBar(mine: String?, more: Boolean, onReact: (String) -> Unit, onMore: () -> Unit) {
    val c = Kiko.colors
    Row(
        Modifier
            .widthIn(max = 356.dp)
            .background(c.surface, CircleShape)
            .border(1.dp, c.hair, CircleShape)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // La barre se partage la largeur : elle tient aussi sur un petit téléphone.
        quickReactions(mine).forEach { ReactionButton(it, it == mine, Modifier.weight(1f), onReact) }
        Box(
            Modifier
                .weight(1f)
                .aspectRatio(1f)
                .padding(3.dp)
                .clip(CircleShape)
                .background(if (more) c.primaryLight else c.tint)
                .clickable(role = Role.Button, onClick = onMore)
                .semantics { selected = more },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                KikoIcons.Plus,
                contentDescription = stringResource(Res.string.msg_react_other),
                tint = if (more) c.primaryDark else c.mid,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ReactionButton(emoji: String, chosen: Boolean, modifier: Modifier, onReact: (String) -> Unit) = Box(
    modifier
        .aspectRatio(1f)
        .clip(CircleShape)
        .background(if (chosen) Kiko.colors.primaryLight else Color.Transparent)
        .clickable(role = Role.Button) { onReact(emoji) }
        .semantics { selected = chosen },
    contentAlignment = Alignment.Center,
) {
    Text(emoji, fontSize = 24.sp)
}

/** Les autres réactions, à la place des actions. */
@Composable
internal fun ReactionGrid(mine: String?, onReact: (String) -> Unit) = MenuPanel {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 6.dp)) {
        MoreReactions.chunked(GRID_COLUMNS).forEach { line ->
            Row {
                line.forEach { ReactionButton(it, it == mine, Modifier.weight(1f), onReact) }
                repeat(GRID_COLUMNS - line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun MenuPanel(content: @Composable ColumnScope.() -> Unit) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .width(264.dp)
            .clip(shape)
            .background(c.surface)
            .border(1.dp, c.hair, shape)
            .padding(vertical = 6.dp),
        content = content,
    )
}

@Composable
internal fun ActionList(
    actions: List<MessageAction>,
    page: MenuPage,
    onPage: (MenuPage) -> Unit,
    confirmDelete: Boolean,
    onAction: (MessageAction) -> Unit,
) = MenuPanel {
    val c = Kiko.colors
    var confirming by remember { mutableStateOf(false) }
    val pages = menuPages(actions)
    val more = page == MenuPage.More
    Column(Modifier.verticalScroll(rememberScrollState())) {
        if (more) {
            ActionRow(stringResource(Res.string.common_back), KikoIcons.Back, c.mid) { onPage(MenuPage.First) }
            KikoDivider(Modifier.padding(vertical = 4.dp))
        }
        (if (more) pages.more else pages.first).forEach { action ->
            val delete = action == MessageAction.Delete
            ActionRow(
                label = stringResource(if (delete && confirming) Res.string.msg_delete_confirm else action.label),
                icon = action.icon,
                tint = when {
                    delete -> c.error
                    action.learning -> c.primaryDark
                    else -> c.ink
                },
            ) {
                // Supprimer se confirme : l'autre ne le verra plus non plus.
                if (delete && confirmDelete && !confirming) confirming = true else onAction(action)
            }
        }
        if (!more && pages.more.isNotEmpty()) {
            KikoDivider(Modifier.padding(vertical = 4.dp))
            ActionRow(stringResource(Res.string.msg_menu_more), KikoIcons.More, c.mid) { onPage(MenuPage.More) }
        }
    }
}

@Composable
private fun ActionRow(label: String, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        Text(label, style = Kiko.type.body, color = if (tint == Kiko.colors.error) tint else Kiko.colors.ink)
    }
}

private const val GRID_COLUMNS = 6
