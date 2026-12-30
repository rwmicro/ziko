package app.kiko.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

/** Change quand on choisit une autre langue : tout ce qui est dessous relit alors ses textes, sans perdre son état. */
private val LocalAppLanguage = staticCompositionLocalOf<String?> { null }

/**
 * Affiche l'app dans la langue choisie dans les réglages. Les textes de Compose suivent la langue du système :
 * on impose donc la nôtre à l'app seulement, avant de dessiner ce qui est dessous.
 */
@Composable
fun ProvideAppLanguage(content: @Composable () -> Unit) {
    val manual = manualUiLanguage()
    ApplyAppLocale(manual)
    CompositionLocalProvider(LocalAppLanguage provides manual, content = content)
}

/** Impose [language] aux textes de l'app pendant qu'elle tourne ; null rend celle de l'appareil. */
@Composable
internal expect fun ApplyAppLocale(language: String?)

/** Retient le choix côté système, pour ce qui s'affiche hors de l'app (notifications, widgets). */
internal expect fun rememberAppLocale(language: String?)

/** La langue choisie pour Ziko dans les réglages du téléphone, quand le système sait le dire. */
internal expect fun systemAppLanguage(): String?
