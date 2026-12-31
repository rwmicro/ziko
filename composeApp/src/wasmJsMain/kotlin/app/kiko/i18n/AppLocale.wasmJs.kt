package app.kiko.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
internal actual fun ApplyAppLocale(language: String?) {
    remember(language) { setPageLanguage(language) }
}

/** Rien d'autre à prévenir dans un navigateur. */
internal actual fun rememberAppLocale(language: String?) = Unit

/**
 * Lu par index.html, qui le fait passer devant les langues du navigateur.
 * Compose garde ces langues en mémoire : l'événement lui dit de les relire.
 */
@Suppress("UnusedParameter") // lu par le JavaScript
private fun setPageLanguage(language: String?): Unit =
    js("{ window.zikoLanguage = language; window.dispatchEvent(new Event('languagechange')); }")

internal actual fun systemAppLanguage(): String? = null
