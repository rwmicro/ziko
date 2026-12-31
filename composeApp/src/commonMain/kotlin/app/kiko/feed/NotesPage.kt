package app.kiko.feed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.data.NoteSummary
import app.kiko.data.NoteTopic
import app.kiko.data.PathView
import app.kiko.learn.BookmarkButton
import app.kiko.learn.LocalBookmarks
import app.kiko.resources.Res
import app.kiko.resources.feed_note_minutes
import app.kiko.resources.feed_note_reviewed
import app.kiko.resources.feed_notes_empty
import app.kiko.resources.feed_tab_notes
import app.kiko.resources.note_not_reviewed
import app.kiko.resources.note_step
import app.kiko.resources.note_team
import app.kiko.resources.notes_all
import app.kiko.resources.notes_all_read
import app.kiko.resources.notes_all_read_detail
import app.kiko.resources.notes_language_empty
import app.kiko.resources.notes_level
import app.kiko.resources.notes_level_read
import app.kiko.resources.notes_my_level
import app.kiko.resources.notes_next
import app.kiko.resources.notes_read
import app.kiko.resources.path_read
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoFilterChips
import app.kiko.ui.components.KikoMascot
import app.kiko.ui.components.KikoMascotMood
import app.kiko.ui.components.KikoTag
import app.kiko.ui.components.KikoTagStyle
import app.kiko.ui.components.relief
import app.kiko.ui.components.richText
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.KikoDepth
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * L'onglet Notes : celle à lire maintenant, puis toutes les autres par niveau, en partant du mien.
 * [language] : la langue montrée ; [path] : son parcours, qui dit mon niveau et la note de l'étape en cours.
 */
internal fun LazyListScope.notesPage(
    notes: List<NoteSummary>,
    path: PathView?,
    language: String,
    filter: NotesFilter,
    onOpen: (String) -> Unit,
) {
    val mine = notes.filter { it.language == language }
    if (mine.isEmpty()) {
        item(key = "notes-empty") {
            KikoEmptyState(
                stringResource(Res.string.feed_tab_notes),
                stringResource(if (notes.isEmpty()) Res.string.feed_notes_empty else Res.string.notes_language_empty),
                Modifier.padding(16.dp),
                mood = KikoMascotMood.Read,
            )
        }
        return
    }
    val topics = NoteTopic.entries.filter { topic -> mine.any { it.topic == topic } }
    val topic = filter.topic?.takeIf { it in topics }
    val step = path?.current?.takeIf { it.noteId != null }
    val shelf = notesShelf(mine, path?.currentLevel, step?.noteId, topic)
    val frame = Modifier.widthIn(max = FeedWidth).fillMaxWidth().padding(horizontal = 16.dp)

    if (topic == null) {
        item(key = "notes-next") {
            val next = shelf.next
            if (next == null) {
                AllReadCard(frame.padding(top = 10.dp))
            } else {
                val place = step?.takeIf { it.noteId == next.id }?.let { it.position to path.level }
                NextNoteCard(next, place, frame.padding(top = 10.dp)) { onOpen(next.id) }
            }
        }
    }
    if (topics.size > 1) {
        item(key = "notes-topics") {
            TopicChips(topics, topic, frame.padding(top = if (topic == null) 22.dp else 10.dp)) { filter.topic = it }
        }
    }
    shelf.levels.forEach { group ->
        item(key = "notes-level-${group.level}") {
            LevelHeading(group, mine = group.level == path?.currentLevel, frame.padding(top = 22.dp, bottom = 4.dp))
        }
        itemsIndexed(group.notes, key = { _, note -> note.id }) { i, note ->
            Column(frame) {
                if (i > 0) HorizontalDivider(color = Kiko.colors.hair)
                NoteRow(note) { onOpen(note.id) }
            }
        }
    }
}

@Composable
private fun TopicChips(
    topics: List<NoteTopic>,
    selected: NoteTopic?,
    modifier: Modifier,
    onSelect: (NoteTopic?) -> Unit,
) {
    val all = stringResource(Res.string.notes_all)
    val names = topics.associateWith { stringResource(topicLabel(it)) }
    KikoFilterChips(
        listOf(all) + names.values,
        names[selected] ?: all,
        { chosen -> onSelect(names.entries.firstOrNull { it.value == chosen }?.key) },
        modifier,
    )
}

/** La seule note mise en avant. [place] : l'étape du parcours et son niveau, si elle en est une. */
@Composable
private fun NextNoteCard(note: NoteSummary, place: Pair<Int, String>?, modifier: Modifier, onOpen: () -> Unit) {
    val c = Kiko.colors
    HighlightCard(modifier, onOpen) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(Res.string.notes_next), style = Kiko.type.captionStrong, color = c.sunInk)
            Text(note.title, style = Kiko.type.titleSmall, color = c.ink, modifier = Modifier.semantics { heading() })
        }
        note.summary?.let {
            Text(richText(it), style = Kiko.type.body, color = c.ink, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                val minutes = stringResource(Res.string.feed_note_minutes, note.readMinutes)
                val first =
                    place?.let { (position, level) -> stringResource(Res.string.note_step, position, level) }
                        ?: stringResource(Res.string.notes_level, note.level)
                Text("$first, $minutes", style = Kiko.type.caption, color = c.mid)
                note.author?.let { Text(reviewedBy(it, note.reviewers), style = Kiko.type.caption, color = c.mid) }
            }
            KikoButton(stringResource(Res.string.path_read), onOpen, size = KikoButtonSize.Small, keepCase = true)
        }
    }
}

/** Qui l'a écrite, et si des natifs l'ont relue : on le dit aussi quand ce n'est pas le cas. */
@Composable
internal fun reviewedBy(author: String, reviewers: Int): String {
    val name = noteAuthor(author)
    return if (reviewers > 0) {
        pluralStringResource(Res.plurals.feed_note_reviewed, reviewers, name, reviewers)
    } else {
        "$name · ${stringResource(Res.string.note_not_reviewed)}"
    }
}

/** Les notes livrées avec l'app sont signées « Ziko » : c'est l'équipe, pas une personne. */
@Composable
internal fun noteAuthor(author: String): String =
    if (author == TEAM_LABEL) stringResource(Res.string.note_team) else author

/** `author_label` des notes de l'équipe, dans les migrations. */
private const val TEAM_LABEL = "Ziko"

@Composable
private fun AllReadCard(modifier: Modifier) {
    HighlightCard(modifier, onClick = null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KikoMascot(size = 56.dp, mood = KikoMascotMood.Read)
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.notes_all_read), style = Kiko.type.name, color = Kiko.colors.ink)
                Text(
                    stringResource(Res.string.notes_all_read_detail),
                    style = Kiko.type.caption,
                    color = Kiko.colors.mid,
                )
            }
        }
    }
}

/** La même surface que « Aujourd'hui » dans le Carnet : ce qu'il y a à faire maintenant. */
@Composable
private fun HighlightCard(modifier: Modifier, onClick: (() -> Unit)?, content: @Composable () -> Unit) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(24.dp)
    val edge = c.sunEdge.copy(alpha = 0.45f)
    Column(
        modifier
            .relief(shape, c.sunLight, edge, KikoDepth.large, borderColor = edge)
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

/** « Niveau A2 », si c'est le mien, et combien de ses notes sont lues. */
@Composable
private fun LevelHeading(group: NoteLevel, mine: Boolean, modifier: Modifier) {
    val c = Kiko.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(Res.string.notes_level, group.level),
            style = Kiko.type.titleSmall.copy(fontSize = 21.sp, lineHeight = 25.sp),
            color = c.ink,
            modifier = Modifier.semantics { heading() },
        )
        if (mine) KikoTag(stringResource(Res.string.notes_my_level), style = KikoTagStyle.Ok)
        Text(
            stringResource(Res.string.notes_level_read, group.read, group.total),
            style = Kiko.type.caption,
            color = c.mid,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
        )
    }
}

/** Une note de la liste. Lue, elle s'efface un peu ; le signet la garde pour plus tard. */
@Composable
private fun NoteRow(note: NoteSummary, onOpen: () -> Unit) {
    val c = Kiko.colors
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(note.title, style = Kiko.type.name, color = if (note.read) c.mid else c.ink)
            note.summary?.let {
                Text(
                    richText(it),
                    style = Kiko.type.caption,
                    color = c.mid,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KikoTag(stringResource(topicLabel(note.topic)))
                Text(
                    stringResource(Res.string.feed_note_minutes, note.readMinutes),
                    style = Kiko.type.micro,
                    color = c.mid,
                )
                if (note.read) Text(stringResource(Res.string.notes_read), style = Kiko.type.micro, color = c.okInk)
            }
        }
        LocalBookmarks.current?.let { bookmarks ->
            BookmarkButton(bookmarks.hasNote(note.id), { bookmarks.toggle(note) })
        }
    }
}
