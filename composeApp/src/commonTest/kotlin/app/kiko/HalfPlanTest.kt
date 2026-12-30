package app.kiko

import app.kiko.calls.HalfPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HalfPlanTest {
    private val min = 60_000L
    private val plan = HalfPlan.of("id", "fr", startedAt = 0, minutes = 20)

    @Test
    fun theReservedTimeIsSplitInTwo() {
        assertEquals("id", plan.languageAt(9 * min))
        assertEquals("fr", plan.languageAt(10 * min))
        assertEquals(4 * min, plan.leftMillis(6 * min))
        assertTrue(plan.isOver(20 * min))
    }

    @Test
    fun plusTwoExtendsTheCurrentHalfOnly() {
        val p = plan.plusTwoMinutes(5 * min, "a")
        assertEquals(12 * min, p.switchAt)
        assertEquals(22 * min, p.endAt)
        assertEquals(1, p.version)
        val q = p.plusTwoMinutes(15 * min, "a")
        assertEquals(12 * min, q.switchAt)
        assertEquals(24 * min, q.endAt)
    }

    @Test
    fun skipStartsTheSecondHalfWithItsFullLength() {
        val p = plan.skipNow(3 * min, "a")
        assertEquals("fr", p.languageAt(3 * min))
        assertEquals(13 * min, p.endAt)
    }

    @Test
    fun theNewestChangeWins() {
        val a = plan.plusTwoMinutes(min, "a")
        val b = plan.skipNow(min, "b")
        assertTrue(b.isNewerThan(a))
        assertFalse(a.isNewerThan(b))
        assertTrue(a.isNewerThan(plan))
    }

    @Test
    fun timerSecondsPerLanguage() {
        assertEquals(mapOf("id" to 600, "fr" to 180), plan.timerSeconds(13 * min))
        assertEquals(mapOf("id" to 240), plan.timerSeconds(4 * min))
    }

    @Test
    fun aNotedWordGoesToTheLanguageOfTheCall() {
        assertEquals("id", plan.noteLanguage(0, native = "fr"))
        // Pendant ma moitié, le mot que je note est celui qui me manque : dans l'autre langue.
        assertEquals("id", plan.noteLanguage(plan.switchAt, native = "fr"))
        assertEquals("fr", plan.noteLanguage(0, native = "id"))
        // Deux langues que j'apprends : celle du moment.
        assertEquals("fr", plan.noteLanguage(plan.switchAt, native = "en"))
    }
}
