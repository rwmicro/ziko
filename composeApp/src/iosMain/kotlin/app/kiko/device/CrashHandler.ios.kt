@file:OptIn(ExperimentalNativeApi::class)

package app.kiko.device

import kotlin.experimental.ExperimentalNativeApi
import platform.Foundation.NSUserDefaults

private var installed = false

/** Garde les erreurs Kotlin non rattrapées. Un plantage du code Swift n'est vu que par Xcode Organizer. */
internal fun installCrashHandler() {
    if (installed) return
    installed = true
    var previous: ReportUnhandledExceptionHook? = null
    previous = setUnhandledExceptionHook { error ->
        val defaults = NSUserDefaults.standardUserDefaults
        val report = CrashReport(appVersion(), crashText(error) { it.getStackTrace().toList() })
        defaults.setObject(report.format(), forKey = CrashReports.PENDING_KEY)
        defaults.synchronize()
        previous?.invoke(error)
    }
}
