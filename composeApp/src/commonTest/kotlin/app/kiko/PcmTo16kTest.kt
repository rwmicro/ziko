package app.kiko

import app.kiko.calls.PcmTo16k
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PcmTo16kTest {
    private fun bytes(vararg samples: Int) =
        ByteArray(samples.size * 2) { i -> (if (i % 2 == 0) samples[i / 2] else samples[i / 2] shr 8).toByte() }

    private fun samples(pcm: ByteArray) =
        List(pcm.size / 2) { (pcm[2 * it].toInt() and 0xFF) or (pcm[2 * it + 1].toInt() shl 8) }

    @Test
    fun averagesThreeSamplesAt48k() {
        assertEquals(listOf(200, -300), samples(PcmTo16k().convert(bytes(100, 200, 300, -200, -300, -400), 48_000)))
        val extremes = bytes(32_767, 32_767, 32_767, -32_768, -32_768, -32_768)
        assertEquals(listOf(32_767, -32_768), samples(PcmTo16k().convert(extremes, 48_000)))
    }

    @Test
    fun leaves16kUntouched() {
        val pcm = bytes(1, 2, 3)
        assertContentEquals(pcm, PcmTo16k().convert(pcm, 16_000))
    }

    @Test
    fun blockSizeDoesNotChangeTheResult() {
        val pcm = bytes(*IntArray(4_410) { (8_000 * sin(2 * PI * 440 * it / 44_100)).toInt() })
        val whole = PcmTo16k().convert(pcm, 44_100)
        val cut = PcmTo16k()
        val parts = pcm.toList().chunked(882).flatMap { cut.convert(it.toByteArray(), 44_100).toList() }.toByteArray()
        assertTrue(abs(whole.size / 2 - 1_600) <= 1)
        assertContentEquals(whole, parts)
        // La voix garde son niveau.
        assertTrue(samples(whole).max() in 7_800..8_000)
    }
}
