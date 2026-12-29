package app.kiko.learn

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kiko.data.Post
import app.kiko.data.PostKind
import app.kiko.feed.NoteCard
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.bookmark_empty_message
import app.kiko.resources.bookmark_empty_title
import app.kiko.resources.bookmark_photo
import app.kiko.resources.bookmark_section_notes
import app.kiko.resources.bookmark_section_posts
import app.kiko.resources.bookmark_voice
import app.kiko.resources.notebook_section_saved
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoBackHeader
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFlag
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoScrollColumn
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.theme.Kiko
import org.jetbrains.compose.resources.stringResource

/** Les signets du Carnet : les notes, puis les publications gardées. */
@Composable
internal fun SavedScreen(
    onBack: () -> Unit,
    onOpenNote: (String) -> Unit,
    onOpenPost: (Post) -> Unit,
) {
    val bookmarks = LocalBookmarks.current ?: return
    var error by remember { mutableStateOf<UiText?>(null) }
    LaunchedEffect(bookmarks) { error = bookmarks.load() }
    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            KikoBackHeader(stringResource(Res.string.notebook_section_saved), onBack)
            KikoScrollColumn(Modifier.weight(1f)) {
                error?.let { KikoErrorText(it.text()) }
                val notes = bookmarks.notes.orEmpty()
                val posts = bookmarks.posts.orEmpty()
                if (bookmarks.count == 0) {
                    KikoEmptyState(
                        stringResource(Res.string.bookmark_empty_title),
                        stringResource(Res.string.bookmark_empty_message),
                    )
                }
                if (notes.isNotEmpty()) {
                    KikoSectionLabel(stringResource(Res.string.bookmark_section_notes))
                    notes.forEach { NoteCard(it, Modifier.fillMaxWidth()) { onOpenNote(it.id) } }
                }
                if (posts.isNotEmpty()) {
                    KikoSectionLabel(stringResource(Res.string.bookmark_section_posts))
                    posts.forEach { SavedPost(it, { bookmarks.toggle(it) }) { onOpenPost(it) } }
                }
            }
        }
    }
}

/** Qui, dans quelle langue, et le début du texte : la publication entière s'ouvre au toucher. */
@Composable
private fun SavedPost(post: Post, onRemove: () -> Unit, onOpen: () -> Unit) {
    val c = Kiko.colors
    KikoCard(Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KikoAvatar(post.authorName, size = 32.dp)
            KikoFlag(post.language)
            Text(
                post.authorName,
                style = Kiko.type.bodyStrong,
                color = c.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            BookmarkButton(saved = true, onRemove)
        }
        val kind =
            when (post.kind) {
                PostKind.Photo -> stringResource(Res.string.bookmark_photo)
                PostKind.Voice -> stringResource(Res.string.bookmark_voice)
                PostKind.Text -> null
            }
        Text(
            listOfNotNull(kind, post.body?.takeIf { it.isNotBlank() }).joinToString(" · "),
            style = Kiko.type.body,
            color = c.ink,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
