package app.kiko

import androidx.compose.ui.unit.dp
import app.kiko.data.DemoLearnService
import app.kiko.data.DemoProfileService
import app.kiko.data.KeptReview
import app.kiko.data.LearnService
import app.kiko.data.NotebookEntry
import app.kiko.data.PathStep
import app.kiko.data.StepKind
import app.kiko.data.StepStatus
import app.kiko.data.WordSource
import app.kiko.feed.feedSideWidth
import app.kiko.learn.Comeback
import app.kiko.learn.NotebookState
import app.kiko.learn.ReviewItem
import app.kiko.learn.WordFilter
import app.kiko.learn.WordStage
import app.kiko.learn.answered
import app.kiko.learn.comeback
import app.kiko.learn.drillWords
import app.kiko.learn.emphasize
import app.kiko.learn.newestFirst
import app.kiko.learn.reviewSession
import app.kiko.learn.searchWords
import app.kiko.learn.stage
import app.kiko.main.Route
import app.kiko.main.stepRoute
import app.kiko.partners.LearningTabs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone

/** Le Carnet : les mots, leurs marches, et la révision. */
class NotebookTest {
    private val now = Instant.parse("2027-01-10T12:00:00Z")

    private fun word(due: Boolean) = NotebookEntry("w", "id", "makan", "manger", null, null, due)

    private fun message(due: Boolean) = KeptReview("m", "Apa kabar?", "Budi", due = due)

    /** J'apprends l'indonésien, ma langue est le français. */
    private fun notebook(learn: LearnService) = NotebookState(learn, DemoProfileService(), { "id" }, { "fr" })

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
    fun missedCardsCanBeRedoneWithoutCounting() {
        val again = reviewSession(listOf(word(true)), emptyList()).answer(false).again()
        assertTrue(again.retry)
        assertEquals(1, again.items.size)
        assertTrue(again.answer(true).climbed.isEmpty())
    }

    @Test
    fun onlyAChangeOfStageIsAClimb() {
        fun climbed(box: Int) = reviewSession(listOf(word(true).copy(box = box)), emptyList()).answer(true).climbed
        assertEquals(WordStage.Learning, climbed(0).single().stage)
        assertTrue(climbed(1).isEmpty())
        assertEquals(WordStage.Known, climbed(2).single().stage)
    }

    @Test
    fun aWordComesBackLaterEachTimeItIsKnown() {
        val delays = (0..5).map { word(true).copy(box = it).answered(true, now).dueAt!! - now }
        assertEquals(listOf(2.days, 4.days, 8.days, 16.days, 32.days, 32.days), delays)
        val missed = word(true).copy(box = 4).answered(false, now)
        assertEquals(0, missed.box)
        assertEquals(now + 10.minutes, missed.dueAt)
    }

    @Test
    fun comebackIsSaidInDays() {
        fun back(at: Instant) = comeback(at, now, TimeZone.UTC)
        assertEquals(Comeback.Now, back(now))
        assertEquals(Comeback.Soon, back(now + 10.minutes))
        assertEquals(Comeback.LaterToday, back(now + 5.hours))
        assertEquals(Comeback.Tomorrow, back(now + 13.hours))
        assertEquals(Comeback.InDays(4), back(now + 4.days))
    }

    @Test
    fun wordsAreFoundByMeaningWithoutAccents() {
        val pedas = word(false).copy(id = "p", term = "pedas", meaning = "épicé", box = 2)
        val all = listOf(word(true), pedas)
        assertEquals(listOf(pedas), searchWords(all, WordFilter.All, "EPICE"))
        assertEquals(listOf(pedas), searchWords(all, WordFilter.Learning, ""))
        assertEquals(listOf(word(true)), searchWords(all, WordFilter.Due, " "))
        assertEquals(WordFilter.Known, WordFilter.of(WordStage.Known))
        assertEquals(WordFilter.All, WordFilter.of(null))
    }

    @Test
    fun latestWordsComeFirstWhateverTheServerOrder() {
        val words = (1..3).map { word(false).copy(id = "$it", addedAt = Instant.fromEpochSeconds(it.toLong())) }
        assertEquals(listOf("3", "2", "1"), words.newestFirst().map { it.id })
    }

    @Test
    fun aMistakeIsNeverAnExample() {
        val fixed = word(false).copy(example = "phrase fautive", source = WordSource.Correction)
        assertEquals("phrase fautive", fixed.mistake)
        assertTrue(drillWords(listOf(fixed)).isEmpty())
        assertNull(fixed.copy(source = WordSource.Chat).mistake)
    }

    @Test
    fun theTermStandsOutInItsExample() {
        assertEquals("**Kemarin** hujan.", emphasize("Kemarin hujan.", "kemarin"))
        assertEquals("Hujan.", emphasize("Hujan.", "kemarin"))
    }

    @Test
    fun aMeaningCompletesAWordWithoutMovingIt() = runTest {
        val notebook = notebook(DemoLearnService())
        notebook.load(unlocked = true)
        assertTrue(notebook.ready)
        val before = notebook.words!!.first { it.meaning == null }
        assertTrue(notebook.addWord(before.term, "id", "bientôt"))
        assertEquals(before.copy(meaning = "bientôt"), notebook.words!!.first { it.id == before.id })
    }

    @Test
    fun eachLanguageHasItsOwnNotebook() = runTest {
        val spanish = word(true).copy(id = "es", language = "es", term = "comer")
        val french = word(false).copy(id = "fr", language = "fr", term = "manger")
        val learn = object : LearnService by DemoLearnService() {
            override suspend fun notebook(dueOnly: Boolean) = listOf(word(true), spanish, french)

            override suspend fun keptReviews() = listOf(message(true), message(true).copy(id = "e", language = "es"))
        }
        LearningTabs.reset()
        val notebook = notebook(learn)
        notebook.load(unlocked = true)
        assertEquals(listOf("id", "es"), notebook.languages)
        // Un mot dans ma langue et un message sans langue restent visibles, dans le premier onglet.
        assertEquals(listOf("w", "fr"), notebook.words?.map { it.id })
        assertEquals(listOf("m"), notebook.kept?.map { it.id })
        assertEquals(mapOf("id" to 2, "es" to 2), notebook.dueByLanguage)
        assertEquals("id", notebook.path?.language)

        LearningTabs.select("es")
        assertEquals(listOf("es"), notebook.words?.map { it.id })
        assertEquals(listOf("e"), notebook.kept?.map { it.id })
        assertTrue(notebook.corrections!!.isEmpty())
        assertNull(notebook.path)
        notebook.answer(spanish, known = true)
        assertEquals(1, notebook.dueByLanguage["es"])
        LearningTabs.reset()
    }

    @Test
    fun aRefusedAnswerIsPutBackAndExplained() = runTest {
        val demo = DemoLearnService()
        val broken = object : LearnService by demo {
            override suspend fun reviewWord(id: String, known: Boolean): Unit = error("hors ligne")
        }
        val notebook = notebook(broken)
        notebook.loadCards()
        val due = notebook.words!!.first { it.due }
        notebook.answer(due, known = true)
        assertTrue(notebook.words!!.first { it.id == due.id }.due)
        assertNotNull(notebook.error)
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
    fun commentsPaneStaysReadable() {
        assertEquals(420.dp, feedSideWidth(900.dp))
        assertEquals(480.dp, feedSideWidth(1400.dp))
    }
}
