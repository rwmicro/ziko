package app.kiko.calls

/** Mélange les canaux d'un son PCM 16 bits (petit-boutiste) en un seul. */
fun toMono(pcm: ByteArray, channels: Int): ByteArray {
    if (channels <= 1) return pcm
    val frames = pcm.size / (2 * channels)
    val out = ByteArray(frames * 2)
    for (frame in 0 until frames) {
        var sum = 0
        for (channel in 0 until channels) {
            val at = 2 * (frame * channels + channel)
            sum += (pcm[at].toInt() and 0xFF) or (pcm[at + 1].toInt() shl 8)
        }
        val value = sum / channels
        out[2 * frame] = value.toByte()
        out[2 * frame + 1] = (value shr 8).toByte()
    }
    return out
}
