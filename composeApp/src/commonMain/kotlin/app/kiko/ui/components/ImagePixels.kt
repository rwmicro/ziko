package app.kiko.ui.components

/**
 * Combien de pixels aura cette image une fois décodée, lu dans son en-tête, ou null si ce n'est ni un JPEG, ni un PNG,
 * ni un WebP. Un fichier de quelques kilo-octets peut annoncer des milliards de pixels et faire tomber l'app : on
 * regarde avant de décoder.
 */
internal fun imagePixels(bytes: ByteArray): Long? = when {
    bytes.at(0) == 0xFF && bytes.at(1) == 0xD8 -> jpegPixels(bytes)
    bytes.hasText(1, "PNG") && bytes.hasText(12, "IHDR") -> bytes.big(16, 4) * bytes.big(20, 4)
    bytes.hasText(0, "RIFF") && bytes.hasText(8, "WEBP") -> webpPixels(bytes)
    else -> null
}?.takeIf { it > 0 }

/** Le plus grand cadre annoncé avant les données : un fichier piégé peut en contenir plusieurs. */
private fun jpegPixels(bytes: ByteArray): Long {
    var at = 2
    var most = 0L
    while (at + 4 <= bytes.size && bytes.at(at) == 0xFF) {
        val marker = bytes.at(at + 1)
        when (marker) {
            0xFF -> at++
            0xDA, 0xD9 -> return most
            else -> {
                if (marker in JPEG_FRAMES && marker !in JPEG_NOT_FRAMES) {
                    most = maxOf(most, bytes.big(at + 5, 2) * bytes.big(at + 7, 2))
                }
                at += 2 + bytes.big(at + 2, 2).toInt()
            }
        }
    }
    return most
}

private fun webpPixels(bytes: ByteArray): Long = when {
    bytes.hasText(12, "VP8X") -> (bytes.little(24, 3) + 1) * (bytes.little(27, 3) + 1)
    bytes.hasText(12, "VP8L") -> bytes.little(21, 4).let { ((it and 0x3FFF) + 1) * (((it shr 14) and 0x3FFF) + 1) }
    bytes.hasText(12, "VP8 ") -> (bytes.little(26, 2) and 0x3FFF) * (bytes.little(28, 2) and 0x3FFF)
    else -> 0
}

private fun ByteArray.at(i: Int): Int = if (i in indices) this[i].toInt() and 0xFF else 0

private fun ByteArray.hasText(from: Int, text: String): Boolean = text.indices.all { at(from + it) == text[it].code }

private fun ByteArray.big(from: Int, count: Int): Long =
    (0 until count).fold(0L) { sum, i -> (sum shl 8) or at(from + i).toLong() }

private fun ByteArray.little(from: Int, count: Int): Long =
    (count - 1 downTo 0).fold(0L) { sum, i -> (sum shl 8) or at(from + i).toLong() }

private val JPEG_FRAMES = 0xC0..0xCF

/** Dans la même plage, mais ce sont des tables : DHT, JPG, DAC. */
private val JPEG_NOT_FRAMES = setOf(0xC4, 0xC8, 0xCC)
