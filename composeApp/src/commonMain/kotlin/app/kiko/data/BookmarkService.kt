package app.kiko.data

import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.err_post_not_found
import app.kiko.resources.err_too_many_saved
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Les signets : les publications et les notes gardées dans le Carnet. Personne d'autre ne les voit. */
interface BookmarkService {
    /** La dernière gardée d'abord. */
    suspend fun posts(): List<Post>

    suspend fun notes(): List<NoteSummary>

    suspend fun savePost(postId: String, saved: Boolean)

    suspend fun saveNote(noteId: String, saved: Boolean)
}

class SupabaseBookmarkService(
    private val client: SupabaseClient,
) : BookmarkService {
    override suspend fun posts(): List<Post> =
        guard {
            val query = buildJsonObject {
                put("p_tab", "saved")
                put("p_limit", MAX_SAVED)
            }
            client.postgrest.rpc("feed", query).decodeList<PostRow>().map { it.toPost() }
        }

    override suspend fun notes(): List<NoteSummary> =
        guard { client.postgrest.rpc("my_saved_notes").decodeList<NoteRow>().map { it.toSummary() } }

    override suspend fun savePost(postId: String, saved: Boolean): Unit =
        guard {
            client.postgrest.rpc(
                "save_post",
                buildJsonObject {
                    put("p_post", postId)
                    put("p_saved", saved)
                },
            )
        }

    override suspend fun saveNote(noteId: String, saved: Boolean): Unit =
        guard {
            client.postgrest.rpc(
                "save_note",
                buildJsonObject {
                    put("p_note", noteId)
                    put("p_saved", saved)
                },
            )
        }

    @Suppress("TooGenericExceptionCaught") // toute erreur serveur devient un message lisible
    private inline fun <T> guard(block: () -> T): T =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw AccountException(bookmarkMessage(e), e)
        }

    private companion object {
        /** La limite du serveur, par sorte de signet. */
        const val MAX_SAVED = 200
    }
}

internal fun bookmarkMessage(e: Throwable): UiText {
    val raw = (e.message ?: "").lowercase()
    return when {
        "too many saved" in raw -> Res.string.err_too_many_saved.ui()
        "note not found" in raw -> Res.string.err_post_not_found.ui()
        else -> feedMessage(e)
    }
}

/** Les signets de la démo, sur ses propres publications et notes : un de chaque pour commencer. */
class DemoBookmarkService(
    private val feed: FeedService,
    private val learn: LearnService,
) : BookmarkService {
    private var postIds = listOf("d4")
    private var noteIds = listOf("n-kamu")

    override suspend fun posts(): List<Post> {
        val all = feed.feed(FeedTab.ForYou).associateBy { it.id }
        return postIds.mapNotNull { all[it] }
    }

    override suspend fun notes(): List<NoteSummary> {
        val all = learn.notes().associateBy { it.id }
        return noteIds.mapNotNull { all[it] }
    }

    override suspend fun savePost(postId: String, saved: Boolean) {
        delay(DEMO_DELAY)
        postIds = postIds.toggled(postId, saved)
    }

    override suspend fun saveNote(noteId: String, saved: Boolean) {
        delay(DEMO_DELAY)
        noteIds = noteIds.toggled(noteId, saved)
    }

    private fun List<String>.toggled(id: String, saved: Boolean) = if (saved) listOf(id) + (this - id) else this - id

    private companion object {
        const val DEMO_DELAY = 150L
    }
}
