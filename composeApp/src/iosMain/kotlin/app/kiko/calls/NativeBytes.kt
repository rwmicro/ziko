@file:OptIn(ExperimentalForeignApi::class)

package app.kiko.calls

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.create
import platform.posix.memcpy

/**
 * Passage Data ↔ ByteArray pour le code Swift, en une seule copie. Depuis Swift, il faudrait un appel
 * par octet : trop lent pour le son du micro.
 */
object NativeBytes {
    fun fromData(data: NSData): ByteArray {
        val out = ByteArray(data.length.toInt())
        if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        return out
    }

    @OptIn(BetaInteropApi::class)
    fun toData(bytes: ByteArray): NSData {
        if (bytes.isEmpty()) return NSData()
        return bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
    }
}
