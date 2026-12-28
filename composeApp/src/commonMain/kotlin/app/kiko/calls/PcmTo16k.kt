package app.kiko.calls

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Ramène le micro de l'appel (48 kHz en général) aux 16 kHz qu'attend la reconnaissance du téléphone.
 * PCM 16 bits petit-boutiste mono. Chaque échantillon rendu est la moyenne de ceux qu'il remplace :
 * cela suffit pour la voix et évite le repliement des aigus. Garde le reste d'un bloc à l'autre.
 */
class PcmTo16k {
    private var rate = 0
    private var sum = 0.0
    private var filled = 0.0

    fun convert(pcm: ByteArray, sampleRate: Int): ByteArray {
        if (sampleRate == TARGET_RATE) return pcm
        if (sampleRate != rate) {
            rate = sampleRate
            sum = 0.0
            filled = 0.0
        }
        val step = sampleRate.toDouble() / TARGET_RATE
        val out = ByteArray(((pcm.size / 2 / step).toInt() + 2) * 2)
        var size = 0
        for (i in 0 until pcm.size / 2) {
            val sample = (pcm[2 * i].toInt() and 0xFF) or (pcm[2 * i + 1].toInt() shl 8)
            var left = 1.0
            while (left > EPSILON) {
                val part = min(left, step - filled)
                sum += sample * part
                filled += part
                left -= part
                if (filled >= step - EPSILON) {
                    val value = (sum / step).roundToInt()
                    out[size++] = value.toByte()
                    out[size++] = (value shr 8).toByte()
                    sum = 0.0
                    filled = 0.0
                }
            }
        }
        return out.copyOf(size)
    }

    companion object {
        const val TARGET_RATE = 16_000
        private const val EPSILON = 1e-9
    }
}
