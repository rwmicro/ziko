package app.kiko.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.resources.Res
import app.kiko.resources.chat_read
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** L'heure dans une bulle, avec la double coche si l'autre a lu. */
@Composable
internal fun BubbleTime(time: String, outgoing: Boolean, read: Boolean, modifier: Modifier) {
    val c = Kiko.colors
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            time,
            style = Kiko.type.micro.copy(fontSize = 11.sp),
            color = if (outgoing) c.onPrimary.copy(alpha = 0.78f) else c.soft,
        )
        if (outgoing && read) DoubleCheck(c.onPrimary.copy(alpha = 0.9f))
    }
}

@Composable
internal fun DoubleCheck(color: Color) {
    Box(Modifier.size(width = 19.dp, height = 14.dp)) {
        Icon(KikoIcons.Check, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
        Icon(
            KikoIcons.Check,
            contentDescription = stringResource(Res.string.chat_read),
            tint = color,
            modifier = Modifier.size(14.dp).offset(x = 5.dp),
        )
    }
}
