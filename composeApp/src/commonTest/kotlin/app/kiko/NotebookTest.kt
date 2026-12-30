package app.kiko

import androidx.compose.ui.unit.dp
import app.kiko.data.KeptReview
import app.kiko.data.NotebookEntry
import app.kiko.feed.feedSideWidth
import app.kiko.learn.TAB_MESSAGES
import app.kiko.learn.TAB_WORDS
import app.kiko.learn.notebookToday
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** L'onglet Carnet : ce qu'il y a à revoir, et par où commencer. */
class NotebookTest {
    private fun word(due: Boolean) = NotebookEntry("w", "id", "makan", "manger", null, null, due)

    private fun message(due: Boolean) = KeptReview("m", "Apa kabar?", "Budi", due = due)

    @Test
    fun waitsForBothLists() {
        assertNull(notebookToday(null, emptyList()))
        assertNull(notebookToday(emptyList(), null))
    }

    @Test
    fun countsOnlyWhatIsDueAndStartsWithWords() {
        val today = notebookToday(listOf(word(true), word(false)), listOf(message(true)))!!
        assertEquals(2, today.due)
        assertEquals(TAB_WORDS, today.startTab)
    }

    @Test
    fun startsWithKeptMessagesWhenNoWordIsDue() {
        assertEquals(TAB_MESSAGES, notebookToday(listOf(word(false)), listOf(message(true)))!!.startTab)
    }

    @Test
    fun emptyIsNotTheSameAsUpToDate() {
        assertEquals(true, notebookToday(emptyList(), emptyList())!!.empty)
        assertEquals(false, notebookToday(listOf(word(false)), emptyList())!!.empty)
    }

    @Test
    fun commentsPaneStaysReadable() {
        assertEquals(420.dp, feedSideWidth(900.dp))
        assertEquals(480.dp, feedSideWidth(1400.dp))
    }
}
