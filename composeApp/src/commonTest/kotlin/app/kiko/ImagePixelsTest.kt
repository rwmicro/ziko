package app.kiko

import app.kiko.ui.components.decodeBitmapAsync
import app.kiko.ui.components.imagePixels
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class ImagePixelsTest {
    private fun bytes(vararg parts: Any): ByteArray = parts.flatMap { part ->
        if (part is String) part.map { it.code.toByte() } else listOf((part as Int).toByte())
    }.toByteArray()

    private fun jpegFrame(w: Int, h: Int, marker: Int = 0xC0) =
        bytes(0xFF, marker, 0, 11, 8, h shr 8, h and 0xFF, w shr 8, w and 0xFF, 1, 1, 0x11, 0)

    private val soi = bytes(0xFF, 0xD8)
    private val exif = bytes(0xFF, 0xE1, 0, 8, "Exif", 0, 0)
    private val scan = bytes(0xFF, 0xDA, 0, 8, 1, 1, 0, 0, 63, 0)

    @Test
    fun jpeg() {
        assertEquals(1600L * 1200, imagePixels(soi + exif + jpegFrame(1600, 1200) + scan))
        assertEquals(65_000L * 65_000, imagePixels(soi + jpegFrame(65_000, 65_000, marker = 0xC2) + scan))
    }

    @Test
    fun aJpegAnnouncingTwoSizesCountsForTheLargest() {
        assertEquals(60_000L * 60_000, imagePixels(soi + jpegFrame(10, 10) + jpegFrame(60_000, 60_000) + scan))
    }

    @Test
    fun png() {
        val head = bytes(0x89, "PNG", 13, 10, 26, 10, 0, 0, 0, 13, "IHDR")
        assertEquals(256L * 3, imagePixels(head + bytes(0, 0, 1, 0, 0, 0, 0, 3)))
        assertEquals(100_000L * 100_000, imagePixels(head + bytes(0, 1, 0x86, 0xA0, 0, 1, 0x86, 0xA0)))
    }

    @Test
    fun webp() {
        val riff = bytes("RIFF", 0, 0, 0, 0, "WEBP")
        assertEquals(1600L * 1200, imagePixels(riff + bytes("VP8X", 10, 0, 0, 0, 0, 0, 0, 0, 0x3F, 6, 0, 0xAF, 4, 0)))
        assertEquals(3L * 2, imagePixels(riff + bytes("VP8L", 0, 0, 0, 0, 0x2F, 0x02, 0x40, 0, 0)))
        assertEquals(
            640L * 480,
            imagePixels(riff + bytes("VP8 ", 0, 0, 0, 0, 0, 0, 0, 0x9D, 1, 0x2A, 0x80, 2, 0xE0, 1)),
        )
    }

    @Test
    fun unknownOrBrokenFilesAreNotDecoded() = runTest {
        assertNull(imagePixels(ByteArray(0)))
        assertNull(imagePixels(bytes("GIF89a", 0xFF, 0xFF, 0xFF, 0xFF)))
        assertNull(imagePixels(bytes("<svg/>")))
        assertNull(imagePixels(soi))
        assertNull(imagePixels(soi + jpegFrame(0, 10)))
        assertNull(decodeBitmapAsync(soi + jpegFrame(65_000, 65_000) + scan))
    }
}
