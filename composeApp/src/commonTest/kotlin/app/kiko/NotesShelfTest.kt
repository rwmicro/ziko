package app.kiko

import app.kiko.data.NoteSummary
import app.kiko.data.NoteTopic
import app.kiko.feed.notesShelf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NotesShelfTest {
    private fun note(id: String, level: String, read: Boolean = false, topic: NoteTopic = NoteTopic.Grammar) =
        NoteSummary(id, "id", topic, level, id, null, 3, null, 0, 0, 0, read)

    @Test
    fun startsAtMyLevelThenGoesUpThenBack() {
        val levels = listOf("A1", "A2", "B1", "B2")
        val shelf = notesShelf(levels.flatMap { listOf(note("$it-1", it), note("$it-2", it)) }, "B1")
        assertEquals(listOf("B1", "B2", "A2", "A1"), shelf.levels.map { it.level })
        assertEquals("B1-1", shelf.next?.id)
    }

    @Test
    fun withoutALevelStartsWithTheSimplest() {
        val shelf = notesShelf(listOf(note("c", "B1"), note("a", "A1"), note("b", "A1")), myLevel = null)
        assertEquals(listOf("A1", "B1"), shelf.levels.map { it.level })
        assertEquals("a", shelf.next?.id)
    }

    @Test
    fun theCurrentStepComesFirstUnlessItIsAlreadyRead() {
        val notes = listOf(note("a", "A2"), note("step", "A2"))
        assertEquals("step", notesShelf(notes, "A2", "step").next?.id)
        val read = listOf(note("a", "A2"), note("step", "A2", read = true))
        assertEquals("a", notesShelf(read, "A2", "step").next?.id)
    }

    @Test
    fun theNextNoteIsNotRepeatedButStillCounts() {
        val level = notesShelf(listOf(note("a", "A2"), note("b", "A2", read = true)), "A2").levels.single()
        assertEquals(listOf("b"), level.notes.map { it.id })
        assertEquals(1, level.read)
        assertEquals(2, level.total)
    }

    @Test
    fun aTopicKeepsOnlyItsNotesAndHighlightsNone() {
        val notes = listOf(note("a", "A2"), note("b", "A2", topic = NoteTopic.Culture))
        val shelf = notesShelf(notes, "A2", topic = NoteTopic.Culture)
        assertNull(shelf.next)
        assertEquals(listOf("b"), shelf.levels.single().notes.map { it.id })
    }

    @Test
    fun aLevelWithOnlyTheNextNoteIsNotListed() {
        val shelf = notesShelf(listOf(note("a", "A2"), note("b", "B1")), "A2")
        assertEquals("a", shelf.next?.id)
        assertEquals(listOf("B1"), shelf.levels.map { it.level })
    }

    @Test
    fun highlightsNothingWhenEverythingIsRead() {
        assertNull(notesShelf(listOf(note("a", "A2", read = true)), "A2").next)
        assertNull(notesShelf(emptyList(), "A2").next)
    }
}
