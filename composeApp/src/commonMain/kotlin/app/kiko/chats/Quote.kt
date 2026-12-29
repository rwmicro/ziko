package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kiko.resources.Res
import app.kiko.resources.msg_reply_cancel
import app.kiko.resources.msg_reply_to
import app.kiko.ui.components.KikoCircleButton
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Le message cité par une réponse ; le toucher y remonte. */
internal data class Quote(val author: String, val text: String, val onClick: (() -> Unit)?)

@Composable
internal fun QuoteView(quote: Quote, outgoing: Boolean, modifier: Modifier = Modifier) {
    val c = Kiko.colors
    val accent = if (outgoing) c.onPrimary else c.primary
    val click = quote.onClick
    Column(
        modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (outgoing) Color.White.copy(alpha = 0.18f) else c.primaryLight)
            .then(if (click != null) Modifier.clickable(role = Role.Button, onClick = click) else Modifier)
            .drawBehind { drawRect(accent, size = Size(3.dp.toPx(), size.height)) }
            .padding(start = 11.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
    ) {
        Text(quote.author, style = Kiko.type.captionStrong, color = if (outgoing) c.onPrimary else c.primaryDark)
        Text(
            quote.text,
            style = Kiko.type.micro,
            color = if (outgoing) c.onPrimary.copy(alpha = 0.9f) else c.mid,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Au-dessus du champ : le message auquel je réponds. */
@Composable
internal fun ReplyBar(name: String, text: String, onCancel: () -> Unit) {
    val c = Kiko.colors
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        QuoteView(
            Quote(stringResource(Res.string.msg_reply_to, name), text, onClick = null),
            outgoing = false,
            modifier = Modifier.weight(1f).border(1.dp, c.hair, RoundedCornerShape(9.dp)),
        )
        KikoCircleButton(
            icon = KikoIcons.Close,
            contentDescription = stringResource(Res.string.msg_reply_cancel),
            onClick = onCancel,
            size = 38.dp,
        )
    }
}
