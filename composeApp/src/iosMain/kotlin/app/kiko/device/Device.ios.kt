@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package app.kiko.device

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.writeToURL
import platform.UIKit.UIAccessibilityIsReduceMotionEnabled
import platform.UIKit.UIAccessibilityReduceMotionStatusDidChangeNotification
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.popoverPresentationController

actual fun appVersion(): String =
    NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: "?"

actual fun appBuild(): String =
    NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleVersion") as? String ?: ""

actual object Sharing {
    actual fun text(text: String) {
        open(text)
    }

    actual fun file(name: String, mimeType: String, bytes: ByteArray): Boolean {
        val url = NSURL.fileURLWithPath(NSTemporaryDirectory() + name)
        return bytes.toNSData().writeToURL(url, atomically = true) && open(url)
    }

    private fun open(item: Any): Boolean {
        val screen = topScreen() ?: return false
        val sheet = UIActivityViewController(activityItems = listOf(item), applicationActivities = null)
        // Sur iPad, la feuille est une bulle : sans point d'ancrage, l'app plante.
        sheet.popoverPresentationController?.let { bubble ->
            bubble.sourceView = screen.view
            bubble.sourceRect = screen.view.bounds.useContents {
                CGRectMake(size.width / 2, size.height / 2, 1.0, 1.0)
            }
        }
        screen.presentViewController(sheet, animated = true, completion = null)
        return true
    }

    private fun topScreen(): UIViewController? {
        val windows = UIApplication.sharedApplication.windows.filterIsInstance<UIWindow>()
        var screen = (windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull())?.rootViewController
        while (true) screen = screen?.presentedViewController ?: return screen
    }
}

internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

@Composable
actual fun systemReducedMotion(): Boolean {
    var reduced by remember { mutableStateOf(UIAccessibilityIsReduceMotionEnabled()) }
    DisposableEffect(Unit) {
        val center = NSNotificationCenter.defaultCenter
        val observer = center.addObserverForName(
            UIAccessibilityReduceMotionStatusDidChangeNotification,
            null,
            NSOperationQueue.mainQueue,
        ) { reduced = UIAccessibilityIsReduceMotionEnabled() }
        onDispose { center.removeObserver(observer) }
    }
    return reduced
}
