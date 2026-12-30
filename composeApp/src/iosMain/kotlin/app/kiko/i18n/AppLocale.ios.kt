package app.kiko.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.Foundation.NSUserDefaults

/** La clé où iOS lit les langues d'une app (celle de Réglages > Ziko > Langue). */
private const val APPLE_LANGUAGES = "AppleLanguages"

@Composable
internal actual fun ApplyAppLocale(language: String?) {
    // null : on ne touche à rien, la langue peut avoir été choisie dans les réglages de l'iPhone.
    remember(language) { language?.also(::rememberAppLocale) }
}

internal actual fun rememberAppLocale(language: String?) {
    val defaults = NSUserDefaults.standardUserDefaults
    if (language == null) {
        defaults.removeObjectForKey(APPLE_LANGUAGES)
    } else {
        defaults.setObject(listOf(language), forKey = APPLE_LANGUAGES)
    }
}

/** iOS mélange ce choix aux langues de l'iPhone : on ne peut pas les distinguer. */
internal actual fun systemAppLanguage(): String? = null
