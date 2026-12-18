package app.kiko.feed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.ui.theme.Kiko

/**
 * Un compteur d'action sous une publication façon Twitter/X : pictogramme + compteur
 * (masqué à 0 si [showZero] est faux) ou libellé optionnel, zone tactile arrondie.
 */
@Composable
internal fun FeedCounter(
    icon: ImageVector,
    count: Int,
    tint: Color,
    onClick: (() -> Unit)?,
    style: TextStyle = Kiko.type.captionStrong,
    iconSize: Dp = 18.dp,
    label: String? = null,
    showZero: Boolean = false,
) {
    Row(
        Modifier
            .clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(iconSize))
        val text =
            when {
                label != null && count == 0 -> label
                count > 0 || showZero -> count.toString()
                else -> null
            }
        if (text != null) {
            Text(text, style = style, color = tint, maxLines = 1)
        }
    }
}
