package app.kiko

import app.kiko.data.DuoStreak
import app.kiko.data.DuoView
import app.kiko.data.KeptReview
import app.kiko.data.NotebookEntry
import app.kiko.data.PathStep
import app.kiko.data.PathView
import app.kiko.data.StepKind
import app.kiko.data.StepStatus
import app.kiko.learn.DayFacts
import app.kiko.learn.DayStep
import app.kiko.learn.dayPlan
import app.kiko.learn.wordToUse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

/** « Aujourd'hui », dans le Carnet : quelles étapes, dans quel ordre, et lesquelles sont faites. */
class DayPlanTest {
    private val now = Instant.parse("2027-01-10T12:00:00Z")

    private fun word(id: String, due: Boolean = false, box: Int = 1, term: String = "makan") =
        NotebookEntry(id, "id", term, "manger", null, null, due, box, dueAt = now + if (due) (-1).days else 3.days)

    private fun step(id: String, status: StepStatus, at: Instant? = null) =
        PathStep(id, 1, StepKind.Note, "n$id", null, "Note $id", 5, status, null, at)

    private fun path(vararg steps: PathStep, language: String = "id"): PathView {
        val done = steps.count { it.status == StepStatus.Done }
        return PathView(language, "A2", "A2", "B1", done, steps.size, steps.toList(), emptyList())
    }

    private fun duo(meToday: Boolean) =
        DuoView(DuoStreak("c", "ayu", "Ayu", 6, meToday, partnerToday = false), 0, 0, 0, emptyList())

    private fun facts(
        words: List<NotebookEntry>? = listOf(word("1")),
        kept: List<KeptReview>? = emptyList(),
        paths: List<PathView> = emptyList(),
        duo: DuoView? = null,
        unlocked: Boolean = true,
    ) = DayFacts(words, kept, paths, duo, listOf("id"), unlocked)

    private fun plan(facts: DayFacts) = dayPlan(facts, now, TimeZone.UTC)

    @Test
    fun reviewThenAdvanceThenTalk() {
        val kept = listOf(KeptReview("m", "Apa kabar?", "Budi", due = true))
        val paths = listOf(path(step("a", StepStatus.Todo)))
        val steps = plan(facts(listOf(word("1", due = true)), kept, paths, duo(false)))
        val review = assertIs<DayStep.Review>(steps[0])
        assertEquals(2, review.due)
        assertIs<DayStep.Advance>(steps[1])
        assertIs<DayStep.Write>(steps[2])
        assertEquals(3, steps.size)
        assertTrue(steps.none { it.done })
    }

    @Test
    fun theDayCanBeFinished() {
        val done = path(step("a", StepStatus.Done, now), step("b", StepStatus.Todo))
        assertTrue(plan(facts(paths = listOf(done), duo = duo(true))).all { it.done })
    }

    @Test
    fun aStepDoneYesterdayDoesNotCountToday() {
        val yesterday = path(step("a", StepStatus.Done, now - 1.days), step("b", StepStatus.Todo))
        assertFalse(plan(facts(paths = listOf(yesterday))).first { it is DayStep.Advance }.done)
    }

    @Test
    fun aFinishedPathLeavesRoomForTheNextLanguage() {
        val finished = path(step("a", StepStatus.Done, now - 9.days))
        val other = path(step("b", StepStatus.Todo), language = "en")
        val advance = plan(facts(paths = listOf(finished, other))).filterIsInstance<DayStep.Advance>().single()
        assertEquals("en", advance.path.language)
        assertFalse(advance.done)
    }

    @Test
    fun theFirstDayStartsWithSomeoneToTalkTo() {
        val steps = plan(facts(emptyList(), emptyList(), listOf(path(step("a", StepStatus.Todo))), unlocked = false))
        assertEquals(listOf<DayStep>(DayStep.FindPartner, DayStep.FirstWord), steps)
    }

    @Test
    fun withoutTheServerNothingIsInvented() {
        assertTrue(plan(facts(words = null, kept = null)).isEmpty())
    }

    @Test
    fun theNextCardIsTheSoonest() {
        val later = word("2").copy(dueAt = now + 8.days)
        val review = plan(facts(listOf(later, word("1")))).filterIsInstance<DayStep.Review>().single()
        assertTrue(review.done)
        assertEquals(now + 3.days, review.next)
    }

    @Test
    fun theWordToUseChangesEachDayAndNeverGivesAnAnswerAway() {
        val today = LocalDate(2027, 1, 10)
        val words = listOf(word("1", term = "akhirnya"), word("2", term = "pedas"))
        assertNotEquals(wordToUse(words, "id", today), wordToUse(words, "id", today.plus(DatePeriod(days = 1))))
        assertNull(wordToUse(listOf(word("1", due = true)), "id", today))
        assertNull(wordToUse(listOf(word("1", box = 4)), "id", today))
        assertNull(wordToUse(listOf(word("1", term = "Saya sangat suka film itu.")), "id", today))
        assertNull(wordToUse(words, "fr", today))
    }
}
