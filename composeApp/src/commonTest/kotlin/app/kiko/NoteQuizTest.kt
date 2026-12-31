package app.kiko

import app.kiko.data.DemoLearnService
import app.kiko.data.DemoProfileService
import app.kiko.data.NoteBlock
import app.kiko.data.NoteExample
import app.kiko.data.PathPartner
import app.kiko.data.StepStatus
import app.kiko.feed.noteAfter
import app.kiko.learn.NotebookState
import app.kiko.learn.noteQuestions
import app.kiko.learn.practicePartners
import app.kiko.notifications.NotificationTap
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class NoteQuizTest {
    private fun examples(vararg rows: Pair<String, String>) =
        listOf(NoteBlock.Paragraph("…"), NoteBlock.Examples(rows.map { NoteExample(it.first, it.second) }))

    @Test
    fun eachQuestionHasOneRightAnswer() {
        val rows =
            arrayOf(
                "Saya makan" to "je mange",
                "Kita makan" to "nous mangeons",
                "Dia makan" to "il mange",
                "kemarin" to "hier",
            )
        repeat(20) { seed ->
            val questions = noteQuestions(examples(*rows), Random(seed))
            assertEquals(3, questions.size)
            assertEquals(3, questions.map { it.clue }.distinct().size)
            questions.forEach { q ->
                assertEquals(3, q.choices.distinct().size)
                assertEquals(rows.toMap()[q.choices[q.answer]], q.clue)
            }
        }
    }

    @Test
    fun withoutEnoughDifferentExamplesThereIsNothingToAsk() {
        assertTrue(noteQuestions(listOf(NoteBlock.Paragraph("…")), Random(1)).isEmpty())
        // Deux fois le même sens : il y aurait deux bonnes réponses.
        assertTrue(noteQuestions(examples("a" to "oui", "b" to "Oui", "c" to "non"), Random(1)).isEmpty())
        assertTrue(noteQuestions(examples("a" to "oui", "b" to "", "c" to "non"), Random(1)).isEmpty())
    }

    @Test
    fun openingANoteIsNotFinishingIt() = runTest {
        val learn = DemoLearnService()
        suspend fun status() = learn.path("id", null).steps.first { it.noteId == "n-kamu" }.status
        learn.markRead("n-kamu")
        assertEquals(StepStatus.Started, status())
        learn.finishNote("n-kamu")
        assertEquals(StepStatus.Done, status())
    }

    @Test
    fun theNextNoteIsTheStepThenTheRestOfTheSameLanguage() = runTest {
        val learn = DemoLearnService()
        val current = learn.note("n-kamu")
        assertEquals("n-dong", noteAfter(current, learn.notes(), stepNoteId = "n-dong")?.id)
        assertEquals("n-kemarin", noteAfter(current, learn.notes(), stepNoteId = null)?.id)
        assertEquals(null, noteAfter(current.copy(language = "es"), learn.notes(), stepNoteId = null))
    }

    @Test
    fun practiceGoesToSomeoneWhoSpeaksTheLanguage() = runTest {
        val ayu = PathPartner("a", "Ayu", "c-a", native = "id")
        val lucia = PathPartner("l", "Lucia", "c-l", native = "es")
        assertEquals(listOf(ayu), practicePartners(DemoLearnService().note("n-kamu"), listOf(lucia, ayu)))
    }

    @Test
    fun theBadgeFollowsTheCardsAndKeptExamplesAreKnown() = runTest {
        val notebook = NotebookState(DemoLearnService(), DemoProfileService(), { "id" }, { "fr" })
        assertEquals(0, notebook.dueTotal)
        notebook.loadCards()
        val before = notebook.dueTotal
        assertTrue(before > 0)
        assertFalse(notebook.has("Kamu mau ke mana ?", "id"))
        assertTrue(notebook.addWord("Kamu mau ke mana ?", "id", "amis, même âge"))
        assertTrue(notebook.has("kamu mau ke mana ?", "id"))
        assertFalse(notebook.has("Kamu mau ke mana ?", "fr"))
        assertEquals(before + 1, notebook.dueTotal)
    }

    @Test
    fun theReviewReminderOpensTheNotebook() {
        assertTrue(NotificationTap(null, null, "review").opensNotebook)
        assertFalse(NotificationTap(null, null, "reengage").opensNotebook)
    }
}
