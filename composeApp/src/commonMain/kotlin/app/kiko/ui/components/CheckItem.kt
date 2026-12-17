package app.kiko.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.kiko.ui.theme.Kiko

/** Une ligne d'une liste à cocher : drapeau, nom, précision et nombre. */
data class CheckItem(
    val key: String,
    val label: String,
    val detail: String? = null,
    /** Un code pour [KikoFlag] (langue en minuscules, pays en majuscules). */
    val flag: String? = null,
    val count: Int? = null,
)

/**
 * Liste à cocher, une ligne par choix : case carrée, ou ronde avec [single] (un seul choix).
 * À poser dans une colonne qui défile.
 */
@Composable
fun KikoCheckList(
    items: List<CheckItem>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    single: Boolean = false,
) {
    val c = Kiko.colors
    items.forEach { item ->
        val on = item.key in selected
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .toggleable(
                        value = on,
                        role = if (single) Role.RadioButton else Role.Checkbox,
                        onValueChange = { onToggle(item.key) },
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item.flag?.let { KikoFlag(it, width = 26.dp) }
                Column(Modifier.weight(1f)) {
                    Text(item.label, style = Kiko.type.bodyStrong, color = c.ink)
                    item.detail?.let { Text(it, style = Kiko.type.micro, color = c.mid) }
                }
                item.count?.let { Text(it.toString(), style = Kiko.type.caption, color = c.soft) }
                val shape = if (single) CircleShape else RoundedCornerShape(8.dp)
                Box(
                    Modifier
                        .size(26.dp)
                        .background(if (on) c.primaryFill else c.surface, shape)
                        .border(2.dp, if (on) c.primary else c.hair, shape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (on) Icon(KikoIcons.Check, null, tint = c.onPrimary, modifier = Modifier.size(16.dp))
                }
            }
            KikoDivider()
        }
    }
}
