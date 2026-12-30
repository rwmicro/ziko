package app.kiko

import androidx.compose.ui.unit.dp
import app.kiko.data.KeptReview
import app.kiko.data.NotebookEntry
import app.kiko.data.PathStep
import app.kiko.data.StepKind
import app.kiko.data.StepStatus
import app.kiko.feed.feedSideWidth
import app.kiko.learn.ReviewItem
import app.kiko.learn.latestWords
import app.kiko.learn.notebookToday
import app.kiko.learn.reviewSession
import app.kiko.main.Route
import app.kiko.main.stepRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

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
    fun countsOnlyWhatIsDue() {
        val today = notebookToday(listOf(word(true), word(false)), listOf(message(true)))!!
        assertEquals(2, today.due)
    }

    @Test
    fun reviewGoesThroughWordsThenMessages() {
        var session = reviewSession(listOf(word(true), word(false)), listOf(message(true), message(false)))
        assertEquals(2, session.items.size)
        assertTrue(session.current is ReviewItem.Word)
        session = session.answer(false)
        assertTrue(session.current is ReviewItem.Kept)
        session = session.answer(true)
        assertNull(session.current)
        assertEquals(1, session.known)
        assertEquals(listOf<ReviewItem>(ReviewItem.Word(word(true))), session.missed)
        assertEquals(session, session.answer(true))
    }

    @Test
    fun latestWordsComeFirstWhateverTheServerOrder() {
        val words = (1..5).map { word(false).copy(id = "$it", addedAt = Instant.fromEpochSeconds(it.toLong())) }
        assertEquals(listOf("5", "4", "3"), latestWords(words).map { it.id })
    }

    @Test
    fun aWordIsMasteredAfterSeveralGoodAnswers() {
        assertFalse(word(false).copy(box = 2).mastered)
        assertTrue(word(false).copy(box = 3).mastered)
    }

    @Test
    fun continueOpensTheCurrentStep() {
        val step = PathStep("s", 1, StepKind.Note, "n1", null, null, 5, StepStatus.Todo, null)
        assertEquals(Route.Note("n1"), stepRoute(step, "id"))
        assertEquals(Route.Mission("m1"), stepRoute(step.copy(noteId = null, missionId = "m1"), "id"))
        assertEquals(Route.Path("id", null), stepRoute(step.copy(noteId = null), "id"))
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
