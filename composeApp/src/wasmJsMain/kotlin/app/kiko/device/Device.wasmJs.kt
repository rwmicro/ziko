@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package app.kiko.device

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

actual fun appVersion(): String = "web"

actual fun appBuild(): String = ""

actual object Sharing {
    actual fun text(text: String) = jsShare(text)

    actual fun file(name: String, mimeType: String, bytes: ByteArray): Boolean {
        jsDownload(name, mimeType, bytes.decodeToString())
        return true
    }
}

@Composable
actual fun systemReducedMotion(): Boolean = remember { jsReducedMotion() }

@Suppress("UnusedParameter") // lus par le JavaScript
private fun jsShare(text: String): Unit = js(
    """{
        if (navigator.share) navigator.share({ text }).catch(() => {});
        else if (navigator.clipboard) navigator.clipboard.writeText(text).catch(() => {});
    }""",
)

@Suppress("UnusedParameter") // lus par le JavaScript
private fun jsDownload(name: String, type: String, text: String): Unit = js(
    """{
        const url = URL.createObjectURL(new Blob([text], { type }));
        const a = document.createElement('a');
        a.href = url; a.download = name; a.click();
        URL.revokeObjectURL(url);
    }""",
)

private fun jsReducedMotion(): Boolean = js("window.matchMedia('(prefers-reduced-motion: reduce)').matches")
