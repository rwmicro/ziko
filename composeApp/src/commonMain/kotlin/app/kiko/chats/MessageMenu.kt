package app.kiko.chats

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import app.kiko.data.ChatMessage
import app.kiko.data.MessageKind
import app.kiko.device.LocalReducedMotion
import app.kiko.resources.Res
import app.kiko.resources.chat_correct_action
import app.kiko.resources.common_report
import app.kiko.resources.common_retry
import app.kiko.resources.msg_copy
import app.kiko.resources.msg_delete
import app.kiko.resources.msg_edit
import app.kiko.resources.msg_keep
import app.kiko.resources.msg_menu_close
import app.kiko.resources.msg_reply
import app.kiko.resources.msg_translate_all
import app.kiko.resources.msg_unkeep
import app.kiko.resources.msg_words
import app.kiko.resources.registers_action
import app.kiko.resources.repeat_action
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.LocalKikoSheetHost
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Ce que propose l'appui long sur un message, dans l'ordre du menu. */
internal enum class MessageAction(
    val label: StringResource,
    val icon: ImageVector,
    /** Pour apprendre : son icône est en couleur. */
    val learning: Boolean = false,
    /** Rangé sous « Plus… ». */
    val secondary: Boolean = false,
) {
    Retry(Res.string.common_retry, KikoIcons.Send),
    Reply(Res.string.msg_reply, KikoIcons.Reply),
    Translate(Res.string.msg_translate_all, KikoIcons.Translate, learning = true),
    Correct(Res.string.chat_correct_action, KikoIcons.Pencil, learning = true),
    Repeat(Res.string.repeat_action, KikoIcons.Mic, learning = true),
    Copy(Res.string.msg_copy, KikoIcons.Copy),
    Keep(Res.string.msg_keep, KikoIcons.Bookmark),
    Unkeep(Res.string.msg_unkeep, KikoIcons.Bookmark),
    Edit(Res.string.msg_edit, KikoIcons.Pencil),
    Delete(Res.string.msg_delete, KikoIcons.Trash),
    Words(Res.string.msg_words, KikoIcons.Notebook, learning = true, secondary = true),
    Registers(Res.string.registers_action, KikoIcons.Lightbulb, learning = true, secondary = true),
    Report(Res.string.common_report, KikoIcons.Flag, secondary = true),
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
        MessageAction.Report to (sent && !ctx.mine),
    )
    return MessageAction.entries.filter { possible[it] == true }
}

/** Les actions montrées d'abord, et celles de « Plus… ». */
internal data class MenuPages(val first: List<MessageAction>, val more: List<MessageAction>)

/** Au plus [MENU_ROWS] lignes, « Plus… » compris ; un « Plus… » pour une seule action ne sert à rien. */
internal fun menuPages(actions: List<MessageAction>): MenuPages {
    val (more, first) = actions.partition { it.secondary }
    if (actions.size <= MENU_ROWS && more.size <= 1) return MenuPages(actions, emptyList())
    // Mes messages ont aussi Modifier et Supprimer : c'est Garder qui laisse la place.
    val keep = first.filter { first.size >= MENU_ROWS && (it == MessageAction.Keep || it == MessageAction.Unkeep) }
    return MenuPages(first - keep.toSet(), keep + more)
}

/** Le message dont le menu est ouvert, et sa place dans la fenêtre. */
internal data class MenuTarget(val message: ChatMessage, val bounds: Rect, val anchor: MenuAnchor)

/** Le menu ouvert, un à la fois. [layer] garde le dessin du message, pour le remontrer net par-dessus le voile. */
@Stable
internal class MessageMenuState(val layer: GraphicsLayer) {
    var target by mutableStateOf<MenuTarget?>(null)
        private set

    /** Faux pendant que le menu se referme : le message regagne sa place, puis [closed]. */
    var showing by mutableStateOf(false)
        private set

    /** Le menu dessine le message : la discussion ne le montre plus, pour ne pas le voir deux fois. */
    var lifted by mutableStateOf(false)

    fun open(message: ChatMessage, anchor: MenuAnchor) {
        if (message.deleted) return
        val bounds = anchor.bounds() ?: return
        lifted = false
        target = MenuTarget(message, bounds, anchor)
        showing = true
    }

    fun close() {
        showing = false
    }

    fun closed() {
        showing = false
        lifted = false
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
            if (!menu.lifted) drawLayer(menu.layer)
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
        key(target.message.id) {
            var page by remember { mutableStateOf(MenuPage.First) }
            // Un deuxième toucher pendant la fermeture ne compte pas.
            val react = onReact?.let { { emoji: String -> if (menu.showing) it(emoji) } }
            MenuInPlace(menu, target, mine, {
                if (react != null) {
                    ReactionBar(reaction, page == MenuPage.Reactions, react) {
                        page = if (page == MenuPage.Reactions) MenuPage.First else MenuPage.Reactions
                    }
                }
            }) {
                if (page == MenuPage.Reactions && react != null) {
                    ReactionGrid(reaction, react)
                } else {
                    ActionList(actions, page, { page = it }, confirmDelete = !target.message.failed) {
                        if (menu.showing) onAction(it)
                    }
                }
            }
        }
    }
    val host = LocalKikoSheetHost.current
    if (host != null) host.Show(content) else content()
}

/** Ce que montre le panneau sous le message. */
internal enum class MenuPage { First, More, Reactions }

/** La plus grande hauteur prise par le panneau : en changer de page ne fait pas redescendre le message. */
private class Tallest(var height: Int = 0)

@Composable
private fun BoxScope.MenuInPlace(
    menu: MessageMenuState,
    target: MenuTarget,
    mine: Boolean,
    reactions: @Composable () -> Unit,
    panel: @Composable () -> Unit,
) {
    val still = LocalReducedMotion.current
    val shown = remember { Animatable(if (still) 1f else 0f) }
    val tallest = remember { Tallest() }
    LaunchedEffect(menu.showing) {
        if (menu.showing) {
            shown.animateTo(1f, tween(APPEAR_MS))
        } else {
            if (!still) shown.animateTo(0f, tween(LEAVE_MS))
            menu.closed()
        }
    }
    // Une fois le message dessiné ici, et pas avant : sinon il disparaîtrait un instant.
    SideEffect { menu.lifted = true }
    KikoBackHandler(enabled = menu.showing, onBack = menu::close)
    Box(
        Modifier
            .matchParentSize()
            .graphicsLayer { alpha = shown.value }
            .background(if (Kiko.colors.isDark) VeilDark else VeilLight)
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
    val resize = if (still) Modifier else Modifier.animateContentSize(tween(APPEAR_MS))
    Layout(
        content = {
            Box(pop) { reactions() }
            Box(Modifier.clipToBounds().drawBehind { drawLayer(menu.layer) })
            Box(pop.then(resize)) { panel() }
        },
        modifier = Modifier.matchParentSize().safeDrawingPadding().padding(vertical = 8.dp),
    ) { parts, constraints ->
        val gap = 8.dp.roundToPx()
        val margin = 12.dp.roundToPx()
        val wide = (constraints.maxWidth - 2 * margin).coerceAtLeast(0)
        val loose = Constraints(maxWidth = wide, maxHeight = constraints.maxHeight)
        val full = target.bounds.height.toInt()
        val smallest = minOf(full, 64.dp.roundToPx())
        val bar = parts[0].measure(loose)
        val above = if (bar.height > 0) bar.height + gap else 0
        val room = constraints.maxHeight - above - gap
        val list = parts[2].measure(loose.copy(maxHeight = (room - smallest).coerceAtLeast(0)))
        tallest.height = maxOf(tallest.height, list.height)
        // Un très long message est coupé en bas : le menu reste entier.
        val cut = minOf(full, (room - tallest.height).coerceAtLeast(smallest))
        val height = lerp(full, cut, shown.value)
        val message = parts[1].measure(Constraints.fixed(target.bounds.width.toInt(), height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            val origin = coordinates?.positionInWindow() ?: Offset.Zero
            // Relu à chaque image : la discussion a pu bouger pendant que le menu était ouvert.
            val place = target.anchor.bounds() ?: target.bounds
            val left = (place.left - origin.x).toInt()
            val from = (place.top - origin.y).toInt()
            val to = menuMessageTop(from, cut, above, tallest.height + gap, constraints.maxHeight)
            // Le message glisse de sa place à celle du menu, et y retourne.
            val top = lerp(from, to, shown.value)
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

/** Brun de l'encre plutôt que noir : le crème et le rouge restent vivants derrière. */
private val VeilLight = Color(0xFF2A1F1A).copy(alpha = 0.36f)
private val VeilDark = Color.Black.copy(alpha = 0.55f)
private const val APPEAR_MS = 200
private const val LEAVE_MS = 150
private const val POP_FROM = 0.9f
internal const val MENU_ROWS = 6
