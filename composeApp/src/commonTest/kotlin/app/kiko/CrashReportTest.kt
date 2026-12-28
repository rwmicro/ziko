package app.kiko

import app.kiko.device.CrashReport
import app.kiko.device.crashText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CrashReportTest {
    @Test
    fun theMessageOfTheErrorNeverLeavesThePhone() {
        val error = IllegalStateException("Message privé d'Ayu", RuntimeException("putri@example.com"))
        val text = crashText(error) { listOf("at app.kiko.Chat.send:12") }
        assertTrue("IllegalStateException" in text)
        assertTrue("RuntimeException" in text)
        assertTrue("app.kiko.Chat.send:12" in text)
        assertFalse("Ayu" in text)
        assertFalse("putri" in text)
    }

    @Test
    fun memoryAddressesAreRemoved() {
        val a = crashText(RuntimeException()) { listOf("3 Ziko 0x1049f2c30 kfun:send + 120") }
        val b = crashText(RuntimeException()) { listOf("3 Ziko 0x1055a1c30 kfun:send + 120") }
        assertEquals(a, b)
    }

    @Test
    fun theVersionThatCrashedIsKept() {
        val report = CrashReport("0.2.0", "RuntimeException\n  at a:1")
        assertEquals(report, CrashReport.parse(report.format()))
        assertNull(CrashReport.parse("0.2.0"))
    }
}
