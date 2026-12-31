package app.kiko.feed

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.kiko.data.NoteDetail
import app.kiko.data.NoteSummary
import app.kiko.data.NoteTopic

/** Ce qu'on regarde dans les notes : tout, ou un seul thème. */
@Stable
internal class NotesFilter {
    var topic by mutableStateOf<NoteTopic?>(null)
}

/** Les notes d'un niveau ; [read] et [total] comptent aussi celle mise en avant. */
internal data class NoteLevel(val level: String, val notes: List<NoteSummary>, val read: Int, val total: Int)

/**
 * Les notes d'une langue, rangées pour la lecture : [next], celle à lire maintenant, puis les niveaux à partir
 * du mien. [next] n'est pas répétée dans son niveau ; un niveau qui n'a qu'elle n'est pas listé.
 */
internal data class NotesShelf(val next: NoteSummary?, val levels: List<NoteLevel>)

/**
 * [stepNoteId] : la note de l'étape en cours du parcours, à lire d'abord. Sinon, la première pas encore lue, en
 * partant de [myLevel]. [topic] : ce thème seulement, sans note mise en avant ; null : tous.
 */
internal fun notesShelf(
    notes: List<NoteSummary>,
    myLevel: String?,
    stepNoteId: String? = null,
    topic: NoteTopic? = null,
): NotesShelf {
    // Mon niveau et au-dessus d'abord ; ceux d'avant ensuite, du plus proche au plus simple.
    val (ahead, behind) = notes.map { it.level }.distinct().sorted().partition { myLevel == null || it >= myLevel }
    val order = ahead + behind.reversed()
    val sorted = notes.sortedBy { order.indexOf(it.level) }
    val unread = sorted.filterNot { it.read }
    val next = if (topic == null) unread.firstOrNull { it.id == stepNoteId } ?: unread.firstOrNull() else null
    val levels =
        sorted.filter { topic == null || it.topic == topic }.groupBy { it.level }.map { (level, all) ->
            NoteLevel(level, all.filterNot { it.id == next?.id }, all.count { it.read }, all.size)
        }.filter { it.notes.isNotEmpty() }
    return NotesShelf(next, levels)
}

/** Celle à lire après [current], dans la même langue : l'étape du parcours, sinon la suite à partir de son niveau. */
internal fun noteAfter(current: NoteDetail, notes: List<NoteSummary>, stepNoteId: String?): NoteSummary? =
    notesShelf(notes.filter { it.language == current.language && it.id != current.id }, current.level, stepNoteId).next
