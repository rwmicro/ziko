package app.kiko.device

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import app.kiko.notifications.KikoAndroid
import java.io.File
import java.io.IOException

actual fun appVersion(): String {
    val context = KikoAndroid.context
    return runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
}

actual fun appBuild(): String {
    val context = KikoAndroid.context
    return runCatching {
        PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0)).toString()
    }.getOrDefault("")
}

actual object Sharing {
    actual fun text(text: String) {
        open(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text))
    }

    actual fun file(name: String, mimeType: String, bytes: ByteArray): Boolean {
        val context = KikoAndroid.context
        return try {
            // Un seul export à la fois sur le téléphone : le précédent est effacé.
            val folder = File(context.cacheDir, "partage").apply {
                deleteRecursively()
                mkdirs()
            }
            val file = File(folder, name).apply { writeBytes(bytes) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.partage", file)
            open(
                Intent(Intent.ACTION_SEND)
                    .setType(mimeType)
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
        } catch (_: IOException) {
            false
        }
    }

    private fun open(intent: Intent): Boolean =
        try {
            KikoAndroid.context.startActivity(
                Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
}

/** « Supprimer les animations » d'Android met cette échelle à zéro. */
@Composable
actual fun systemReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}
