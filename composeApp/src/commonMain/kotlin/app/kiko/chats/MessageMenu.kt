package app.kiko.chats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import app.kiko.data.ChatMessage
import app.kiko.data.MessageKind
import app.kiko.data.MessageReactions
import app.kiko.device.LocalReducedMotion
import app.kiko.resources.Res
import app.kiko.resources.chat_correct_action
import app.kiko.resources.common_retry
import app.kiko.resources.msg_copy
import app.kiko.resources.msg_delete
import app.kiko.resources.msg_delete_confirm
import app.kiko.resources.msg_edit
import app.kiko.resources.msg_keep
import app.kiko.resources.msg_menu_close
import app.kiko.resources.msg_menu_learn
import app.kiko.resources.msg_reply
import app.kiko.resources.msg_translate_all
import app.kiko.resources.msg_unkeep
import app.kiko.resources.msg_words
import app.kiko.resources.registers_action
import app.kiko.resources.repeat_action
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoDivider
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.LocalKikoSheetHost
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Ce que propose l'appui long sur un message, dans l'ordre du menu. */
internal enum class MessageAction(
    val label: StringResource,
    val icon: ImageVector,
    /** Rangé sous « Pour apprendre ». */
    val learning: Boolean = false,
) {
    Retry(Res.string.common_retry, KikoIcons.Send),
    Reply(Res.string.msg_reply, KikoIcons.Reply),
    Copy(Res.string.msg_copy, KikoIcons.Copy),
    Keep(Res.string.msg_keep, KikoIcons.Bookmark),
    Unkeep(Res.string.msg_unkeep, KikoIcons.Bookmark),
    Edit(Res.string.msg_edit, KikoIcons.Pencil),
    Delete(Res.string.msg_delete, KikoIcons.Trash),
    Translate(Res.string.msg_translate_all, KikoIcons.Translate, learning = true),
    Correct(Res.string.chat_correct_action, KikoIcons.Pencil, learning = true),
    Words(Res.string.msg_words, KikoIcons.Notebook, learning = true),
    Registers(Res.string.registers_action, KikoIcons.Lightbulb, learning = true),
    Repeat(Res.string.repeat_action, KikoIcons.Mic, learning = true),
}

/** Ce qui décide des actions, en dehors du message lui-même. */
internal data class MenuContext(
    val mine: Boolean,
    /** La demande est acceptée ; sinon on ne fait que lire. */
    val accepted: Boolean,
    val canEdit: Boolean = false,
    val kept: Boolean = false,
    val canTranslate: Boolean = false,
    val canRegisters: Boolean = false,
)

/** Les actions possibles sur [m] ; vide s'il n'y a rien à ouvrir. */
@Suppress("CyclomaticComplexMethod") // une condition par action
internal fun messageActions(m: ChatMessage, ctx: MenuContext): List<MessageAction> {
    if (m.deleted) return emptyList()
    val sent = m.sent
    val text = m.kind == MessageKind.Text
    val call = m.kind == MessageKind.CallProposal
    val possible = mapOf(
        MessageAction.Retry to m.failed,
        MessageAction.Reply to (sent && ctx.accepted),
        MessageAction.Copy to (text || m.kind == MessageKind.Correction),
        MessageAction.Keep to (sent && !call && !ctx.kept),
        MessageAction.Unkeep to (sent && ctx.kept),
        MessageAction.Edit to (text && ctx.canEdit),
        // Une proposition d'appel ne se supprime pas : l'autre a pu l'accepter.
        MessageAction.Delete to (ctx.mine && (m.failed || sent && ctx.accepted && !call)),
        MessageAction.Translate to (text && sent && ctx.canTranslate),
        MessageAction.Correct to (text && !ctx.mine && ctx.accepted),
        MessageAction.Words to (text && !ctx.mine),
        MessageAction.Registers to (text && sent && ctx.accepted && ctx.canRegisters),
        MessageAction.Repeat to (m.kind == MessageKind.Voice && !ctx.mine && ctx.accepted),
    )
    return MessageAction.entries.filter { possible[it] == true }
}

/** Le message dont le menu est ouvert, et sa place dans la fenêtre. */
internal data class MenuTarget(val message: ChatMessage, val bounds: Rect)

/** Le menu ouvert, un à la fois. [layer] garde le dessin du message, pour le remontrer net par-dessus le voile. */
@Stable
internal class MessageMenuState(val layer: GraphicsLayer) {
    var target by mutableStateOf<MenuTarget?>(null)
        private set

    fun open(message: ChatMessage, anchor: MenuAnchor) {
        if (message.deleted) return
        anchor.bounds()?.let { target = MenuTarget(message, it) }
    }

    fun close() {
        target = null
    }
}

@Composable
internal fun rememberMessageMenu(): MessageMenuState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { MessageMenuState(layer) }
}

/** Où se trouve un message à l'écran, lu seulement quand on ouvre son menu. */
internal class MenuAnchor {
    var coordinates: LayoutCoordinates? = null

    fun bounds(): Rect? = coordinates?.takeIf { it.isAttached }?.let { Rect(it.positionInWindow(), it.size.toSize()) }
}

internal fun Modifier.menuAnchor(menu: MessageMenuState, anchor: MenuAnchor, messageId: String): Modifier =
    onGloballyPositioned { anchor.coordinates = it }.drawWithContent {
        if (menu.target?.message?.id == messageId) {
            menu.layer.record { this@drawWithContent.drawContent() }
            drawLayer(menu.layer)
        } else {
            drawContent()
        }
    }

/** Le haut du message dans le menu : à sa place, ou décalé juste assez pour que tout tienne. */
internal fun menuMessageTop(wanted: Int, message: Int, above: Int, below: Int, height: Int): Int =
    wanted.coerceIn(above, (height - below - message).coerceAtLeast(above))

/** Le menu d'un message, par-dessus toute la fenêtre : réactions, message net, actions. */
@Suppress("LongParameterList") // ce que montre le menu, et ce qu'il fait
@Composable
internal fun BoxScope.MessageMenu(
    menu: MessageMenuState,
    target: MenuTarget,
    mine: Boolean,
    actions: List<MessageAction>,
    /** Ma réaction actuelle. */
    reaction: String?,
    onReact: ((String) -> Unit)?,
    onAction: (MessageAction) -> Unit,
) {
    val content: @Composable BoxScope.() -> Unit = {
        MenuInPlace(menu, target, mine, {
            if (onReact != null) ReactionBar(reaction, onReact)
        }) {
            ActionList(actions, confirmDelete = !target.message.failed, onAction)
        }
    }
    val host = LocalKikoSheetHost.current
    if (host != null) host.Show(content) else content()
}

@Composable
private fun BoxScope.MenuInPlace(
    menu: MessageMenuState,
    target: MenuTarget,
    mine: Boolean,
    reactions: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    val still = LocalReducedMotion.current
    val shown = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(APPEAR_MS)) }
    KikoBackHandler(onBack = menu::close)
    Box(
        Modifier
            .matchParentSize()
            .graphicsLayer { alpha = shown.value }
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = stringResource(Res.string.msg_menu_close),
                onClick = menu::close,
            ),
    )
    val pop = Modifier.graphicsLayer {
        alpha = shown.value
        val scale = POP_FROM + (1f - POP_FROM) * shown.value
        scaleX = scale
        scaleY = scale
        transformOrigin = TransformOrigin(if (mine) 1f else 0f, 0f)
    }
    Layout(
        content = {
            Box(pop) { reactions() }
            Box(Modifier.clipToBounds().drawBehind { drawLayer(menu.layer) })
            Box(pop) { actions() }
        },
        modifier = Modifier.matchParentSize().safeDrawingPadding().padding(vertical = 8.dp),
    ) { parts, constraints ->
        val gap = 8.dp.roundToPx()
        val margin = 12.dp.roundToPx()
        val loose = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
        val wanted = target.bounds
        val smallest = minOf(wanted.height.toInt(), 64.dp.roundToPx())
        val bar = parts[0].measure(loose)
        val above = if (bar.height > 0) bar.height + gap else 0
        val room = constraints.maxHeight - above - gap
        val list = parts[2].measure(loose.copy(maxHeight = (room - smallest).coerceAtLeast(0)))
        // Un très long message est coupé en bas : le menu reste entier.
        val height = minOf(wanted.height.toInt(), (room - list.height).coerceAtLeast(smallest))
        val message = parts[1].measure(Constraints.fixed(wanted.width.toInt(), height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            val origin = coordinates?.positionInWindow() ?: Offset.Zero
            val left = (wanted.left - origin.x).toInt()
            val top = menuMessageTop(
                wanted = (wanted.top - origin.y).toInt(),
                message = height,
                above = above,
                below = list.height + gap,
                height = constraints.maxHeight,
            )
            fun side(width: Int): Int {
                val x = if (mine) left + message.width - width else left
                return x.coerceIn(margin, (constraints.maxWidth - width - margin).coerceAtLeast(margin))
            }
            bar.place(side(bar.width), top - above)
            message.place(left, top)
            list.place(side(list.width), top + height + gap)
        }
    }
}

@Composable
private fun ReactionBar(mine: String?, onReact: (String) -> Unit) {
    val c = Kiko.colors
    Row(
        Modifier
            .background(c.surface, CircleShape)
            .border(1.dp, c.hair, CircleShape)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        MessageReactions.forEach { emoji ->
            val chosen = emoji == mine
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (chosen) c.primaryLight else Color.Transparent)
                    .clickable(role = Role.Button) { onReact(emoji) }
                    .semantics { selected = chosen },
                contentAlignment = Alignment.Center,
            ) {
                Text(emoji, fontSize = 24.sp)
            }
        }
    }
}

@Composable
private fun ActionList(actions: List<MessageAction>, confirmDelete: Boolean, onAction: (MessageAction) -> Unit) {
    val c = Kiko.colors
    var confirming by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .width(264.dp)
            .clip(shape)
            .background(c.surface)
            .border(1.dp, c.hair, shape)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 6.dp),
    ) {
        val (learning, everyday) = actions.partition { it.learning }
        everyday.forEach { action ->
            val delete = action == MessageAction.Delete
            ActionRow(
                label = stringResource(if (delete && confirming) Res.string.msg_delete_confirm else action.label),
                icon = action.icon,
                tint = if (delete) c.error else c.ink,
            ) {
                // Supprimer se confirme : l'autre ne le verra plus non plus.
                if (delete && confirmDelete && !confirming) confirming = true else onAction(action)
            }
        }
        if (learning.isNotEmpty()) {
            if (everyday.isNotEmpty()) KikoDivider(Modifier.padding(vertical = 4.dp))
            Text(
                stringResource(Res.string.msg_menu_learn),
                style = Kiko.type.micro,
                color = c.mid,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            learning.forEach { action ->
                ActionRow(stringResource(action.label), action.icon, c.primaryDark) { onAction(action) }
            }
        }
    }
}

@Composable
private fun ActionRow(label: String, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 46.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
        Text(label, style = Kiko.type.body, color = if (tint == Kiko.colors.error) tint else Kiko.colors.ink)
    }
}

private const val APPEAR_MS = 150
private const val POP_FROM = 0.9f
