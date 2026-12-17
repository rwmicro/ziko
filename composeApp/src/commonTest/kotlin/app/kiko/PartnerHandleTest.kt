package app.kiko

import app.kiko.data.PartnerHandle
import app.kiko.data.formatHandle
import app.kiko.data.parseHandle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PartnerHandleTest {
    @Test
    fun parsesNameAndNumber() {
        assertEquals(PartnerHandle("Putri", 1234), parseHandle("Putri#1234"))
        assertEquals(PartnerHandle("Putri", 42), parseHandle("  @Putri # 0042 "))
        assertEquals(PartnerHandle("Jean Marc", 7), parseHandle("Jean Marc#7"))
    }

    @Test
    fun ignoresOrdinarySearches() {
        assertNull(parseHandle("Jakarta"))
        assertNull(parseHandle("#1234"))
        assertNull(parseHandle("Putri#0"))
        assertNull(parseHandle("Putri#12345"))
    }

    @Test
    fun formatsOnFourDigits() {
        assertEquals("Putri#0042", formatHandle("Putri", 42))
    }
}
