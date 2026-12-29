@file:OptIn(ExperimentalCoroutinesApi::class)

package app.kiko

import app.kiko.data.AccountException
import app.kiko.data.BookmarkService
import app.kiko.data.DemoBookmarkService
import app.kiko.data.DemoFeedService
import app.kiko.data.DemoLearnService
import app.kiko.data.FeedTab
import app.kiko.i18n.UiText
import app.kiko.learn.Bookmarks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

/** Les signets : gardés tout de suite à l'écran, et défaits si le serveur refuse. */
class BookmarksTest {
    private val feed = DemoFeedService()
    private val learn = DemoLearnService()
    private val demo = DemoBookmarkService(feed, learn)

    @Test
    fun keepsAndRemovesAPost() = runTest {
        val bookmarks = Bookmarks(demo, this)
        assertNull(bookmarks.count)
        assertNull(bookmarks.load())
        assertEquals(2, bookmarks.count)
        val post = feed.feed(FeedTab.ForYou).first { it.id == "d1" }
        bookmarks.toggle(post)
        assertTrue(bookmarks.hasPost("d1"), "rempli sans attendre le serveur")
        advanceUntilIdle()
        assertEquals("d1", demo.posts().first().id)
        assertNotNull(bookmarks.message)
        bookmarks.toggle(post)
        advanceUntilIdle()
        assertFalse(bookmarks.hasPost("d1"))
        assertEquals(1, demo.posts().size)
    }

    @Test
    fun undoesWhatTheServerRefuses() = runTest {
        val refusing =
            object : BookmarkService by demo {
                override suspend fun savePost(postId: String, saved: Boolean): Unit =
                    throw AccountException(UiText.Plain("non"))

                override suspend fun saveNote(noteId: String, saved: Boolean): Unit =
                    throw AccountException(UiText.Plain("non"))
            }
        val bookmarks = Bookmarks(refusing, this)
        bookmarks.load()
        bookmarks.toggle(feed.feed(FeedTab.ForYou).first { it.id == "d1" })
        bookmarks.toggle(learn.note("n-kamu"))
        assertFalse(bookmarks.hasNote("n-kamu"))
        advanceUntilIdle()
        assertFalse(bookmarks.hasPost("d1"))
        assertTrue(bookmarks.hasNote("n-kamu"), "la note retirée revient")
        assertEquals(UiText.Plain("non"), bookmarks.message)
    }

    @Test
    fun aListAskedBeforeATapDoesNotUndoIt() = runTest {
        val bookmarks = Bookmarks(demo, this)
        bookmarks.load()
        val reload = async { bookmarks.load() }
        testScheduler.runCurrent()
        bookmarks.toggle(learn.note("n-kamu"))
        reload.await()
        assertFalse(bookmarks.hasNote("n-kamu"))
        advanceUntilIdle()
    }
}
