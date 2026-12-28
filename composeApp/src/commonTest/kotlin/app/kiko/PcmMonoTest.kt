package app.kiko

import app.kiko.calls.toMono
import kotlin.test.Test
import kotlin.test.assertContentEquals

class PcmMonoTest {
    private fun pcm(vararg samples: Int) =
        samples.flatMap { listOf(it.toByte(), (it shr 8).toByte()) }.toByteArray()

    @Test
    fun stereoBecomesTheAverageOfBothSides() =
        assertContentEquals(pcm(200, -300, 0), toMono(pcm(100, 300, -200, -400, 5, -5), channels = 2))

    @Test
    fun monoIsLeftAlone() = assertContentEquals(pcm(1, -2), toMono(pcm(1, -2), channels = 1))
}
