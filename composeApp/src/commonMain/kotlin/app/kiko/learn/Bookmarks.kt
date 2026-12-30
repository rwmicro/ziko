package app.kiko.learn

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import app.kiko.data.AccountException
import app.kiko.data.BookmarkService
import app.kiko.data.NoteDetail
import app.kiko.data.NoteSummary
import app.kiko.data.Post
import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.bookmark_added
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Les signets de la personne connectée, partagés par le Fil, les notes et le Carnet : le dessin se remplit
 * tout de suite, et revient en arrière si le serveur refuse.
 */
@Stable
internal class Bookmarks(
    private val service: BookmarkService,
    private val scope: CoroutineScope,
) {
    /** null tant que rien n'est chargé. */
    var posts by mutableStateOf<List<Post>?>(null)
        private set
    var notes by mutableStateOf<List<NoteSummary>?>(null)
        private set

    /** À montrer un instant : gardé, ou pourquoi ça n'a pas marché. */
    var message by mutableStateOf<UiText?>(null)

    /** Combien de fois on a gardé ou retiré : une liste demandée avant n'est plus à jour. */
    private var changes = 0

    val count: Int? get() = posts?.size?.let { p -> notes?.size?.let { p + it } }

    fun hasPost(id: String) = posts.orEmpty().any { it.id == id }

    fun hasNote(id: String) = notes.orEmpty().any { it.id == id }

    /** Rend l'erreur, s'il y en a une ; ce qui était affiché reste. */
    suspend fun load(): UiText? {
        val asked = changes
        return try {
            val newPosts = service.posts()
            val newNotes = service.notes()
            if (asked == changes) {
                posts = newPosts
                notes = newNotes
            }
            null
        } catch (e: AccountException) {
            e.text
        }
    }

    fun toggle(post: Post) {
        val save = !hasPost(post.id)
        val rest = posts.orEmpty().filterNot { it.id == post.id }
        posts = if (save) listOf(post) + rest else rest
        send(save, undo = {
            val now = posts.orEmpty().filterNot { it.id == post.id }
            posts = if (save) now else listOf(post) + now
        }) { service.savePost(post.id, save) }
    }

    fun toggle(note: NoteDetail) = toggle(note.toSummary())

    fun toggle(note: NoteSummary) {
        val save = !hasNote(note.id)
        val rest = notes.orEmpty().filterNot { it.id == note.id }
        notes = if (save) listOf(note) + rest else rest
        send(save, undo = {
            val now = notes.orEmpty().filterNot { it.id == note.id }
            notes = if (save) now else listOf(note) + now
        }) { service.saveNote(note.id, save) }
    }

    private fun send(save: Boolean, undo: () -> Unit, call: suspend () -> Unit) {
        changes++
        scope.launch {
            try {
                call()
                if (save) message = Res.string.bookmark_added.ui()
            } catch (e: AccountException) {
                undo()
                message = e.text
            }
            changes++
        }
    }
}

private fun NoteDetail.toSummary() =
    NoteSummary(
        id,
        language,
        topic,
        level,
        title,
        summary = null,
        readMinutes = readMinutes,
        author = author,
        reviewers = reviewers,
        contributors = contributors,
        likes = likes,
        read = true,
    )

/** null : pas de compte derrière (aperçus) ; le bouton ne s'affiche pas. */
internal val LocalBookmarks = staticCompositionLocalOf<Bookmarks?> { null }
