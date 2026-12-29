package app.kiko.chats

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.resources.Res
import app.kiko.resources.common_cancel
import app.kiko.resources.common_send
import app.kiko.resources.msg_correct_here
import app.kiko.resources.msg_correct_more
import app.kiko.resources.msg_deleted
import app.kiko.resources.msg_kept
import app.kiko.resources.msg_kept_words
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.LocalKikoWindow
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Les réactions posées sur un message, à cheval sur le bas de la bulle. */
@Composable
internal fun ReactionsPill(reactions: Collection<String>, outgoing: Boolean, onClick: () -> Unit) {
    if (reactions.isEmpty()) return
    val c = Kiko.colors
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        contentAlignment = if (outgoing) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Row(
            Modifier
                .offset(y = (-5).dp)
                .clip(CircleShape)
                .background(c.surface)
                .border(1.dp, c.hair, CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            reactions.distinct().forEach { Text(it, fontSize = 14.sp) }
            if (reactions.size > 1) Text("${reactions.size}", style = Kiko.type.micro, color = c.mid)
        }
    }
}

/** La place d'un message supprimé : on sait qu'il y en avait un, pas ce qu'il disait. */
@Composable
internal fun DeletedBubble(outgoing: Boolean, time: String) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(18.dp)
    Box(Modifier.fillMaxWidth(), contentAlignment = if (outgoing) Alignment.CenterEnd else Alignment.CenterStart) {
        Row(
            Modifier
                .background(c.surface.copy(alpha = 0.85f), shape)
                .border(1.dp, c.hair, shape)
                .padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(Res.string.msg_deleted),
                style = Kiko.type.caption.copy(fontStyle = FontStyle.Italic),
                color = c.mid,
            )
            Text(time, style = Kiko.type.micro.copy(fontSize = 11.sp), color = c.mid)
        }
    }
}

/** Glisser un message vers la droite pour y répondre : une flèche apparaît, le téléphone vibre au bon endroit. */
@Composable
internal fun Modifier.swipeToReply(onReply: (() -> Unit)?): Modifier {
    if (onReply == null) return this
    val reply by rememberUpdatedState(onReply)
    val haptics = LocalHapticFeedback.current
    val limit = with(LocalDensity.current) { SwipeLimit.toPx() }
    var shift by remember { mutableFloatStateOf(0f) }
    val arrow = rememberVectorPainter(KikoIcons.Reply)
    val tint = ColorFilter.tint(Kiko.colors.primaryDark)
    val drag = rememberDraggableState { delta ->
        val next = (shift + delta).coerceIn(0f, limit * OVERSHOOT)
        if (shift < limit && next >= limit) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        shift = next
    }
    return draggable(
        state = drag,
        orientation = Orientation.Horizontal,
        onDragStopped = {
            if (shift >= limit) reply()
            animate(shift, 0f) { value, _ -> shift = value }
        },
    ).drawWithContent {
        translate(left = shift) { this@drawWithContent.drawContent() }
        if (shift > 0f) {
            val side = 22.dp.toPx()
            translate(left = shift / 2 - side / 2, top = (size.height - side) / 2) {
                with(arrow) { draw(Size(side, side), alpha = (shift / limit).coerceAtMost(1f), colorFilter = tint) }
            }
        }
    }
}

/** Je viens de garder un message : [onWords] ouvre ses mots, à ranger dans le carnet. */
@Composable
internal fun KeptNote(onWords: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(Res.string.msg_kept),
            style = Kiko.type.captionStrong,
            color = Kiko.colors.mid,
            modifier = Modifier.weight(1f),
        )
        if (onWords != null) KikoLinkButton(stringResource(Res.string.msg_kept_words), onWords)
    }
}

/** Corriger sur place : la phrase de l'autre devient modifiable, dans sa bulle. */
@Composable
internal fun CorrectingBubble(draft: TextFieldValue, onDraft: (TextFieldValue) -> Unit) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 5.dp)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        Modifier
            .widthIn(max = LocalKikoWindow.current.bubbleMax)
            .fillMaxWidth()
            .background(c.surface, shape)
            .border(2.dp, c.primary, shape)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicTextField(
            value = draft,
            onValueChange = onDraft,
            textStyle = Kiko.type.body.copy(color = c.ink),
            cursorBrush = SolidColor(c.primary),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        Text(stringResource(Res.string.msg_correct_here), style = Kiko.type.micro, color = c.mid)
    }
}

/** À la place du champ, pendant une correction sur place. */
@Composable
internal fun CorrectingBar(canSend: Boolean, onCancel: () -> Unit, onExplain: () -> Unit, onSend: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        KikoButton(
            stringResource(Res.string.common_cancel),
            onCancel,
            Modifier.weight(1f),
            style = KikoButtonStyle.White,
            size = KikoButtonSize.Small,
        )
        KikoButton(
            stringResource(Res.string.msg_correct_more),
            onExplain,
            Modifier.weight(1f),
            style = KikoButtonStyle.White,
            size = KikoButtonSize.Small,
        )
        KikoButton(
            stringResource(Res.string.common_send),
            onSend,
            Modifier.weight(1f),
            size = KikoButtonSize.Small,
            enabled = canSend,
        )
    }
}

/** La phrase à corriger, curseur à la fin. */
internal fun correctionDraft(text: String) = TextFieldValue(text, TextRange(text.length))

private val SwipeLimit = 56.dp
private const val OVERSHOOT = 1.3f
