package app.kiko.learn

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.bookmark_action
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoToast
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** Garder dans le Carnet, ou ne plus garder. */
@Composable
internal fun BookmarkButton(
    saved: Boolean,
    onToggle: () -> Unit,
    iconSize: Dp = 18.dp,
) {
    Box(
        Modifier
            .size(iconSize + 16.dp)
            .clip(CircleShape)
            .toggleable(saved, role = Role.Switch) { onToggle() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (saved) KikoIcons.BookmarkFilled else KikoIcons.Bookmark,
            stringResource(Res.string.bookmark_action),
            tint = if (saved) Kiko.colors.primary else Kiko.colors.mid,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** « Ajouté à ton Carnet », par-dessus l'écran où l'on est. */
@Composable
internal fun BoxScope.BookmarkToast(bookmarks: Bookmarks, bottom: Dp) {
    val message = bookmarks.message ?: return
    LaunchedEffect(message) {
        delay(TOAST_SHOWN_MS)
        bookmarks.message = null
    }
    KikoToast(message.text(), Modifier.align(Alignment.BottomCenter).padding(bottom = bottom))
}

private const val TOAST_SHOWN_MS = 2_000L
