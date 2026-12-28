package app.kiko.device

import android.annotation.SuppressLint
import android.content.Context

/** Garde le plantage, puis laisse Android fermer l'app comme d'habitude. */
@SuppressLint("ApplySharedPref") // Le processus va mourir : il faut écrire tout de suite.
fun installCrashHandler(context: Context) {
    val app = context.applicationContext
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        runCatching {
            val text = crashText(error, name = { it.javaClass.name }) { e -> e.stackTrace.map { "at $it" } }
            // Le même fichier que LocalStore.
            app.getSharedPreferences("kiko", Context.MODE_PRIVATE)
                .edit()
                .putString(CrashReports.PENDING_KEY, CrashReport(appVersion(), text).format())
                .commit()
        }
        previous?.uncaughtException(thread, error)
    }
}
