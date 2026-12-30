package app.kiko.i18n

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import app.kiko.notifications.KikoAndroid

/** Notre langue a pris la place de celle du téléphone : il faudra la rendre. */
private var imposed = false

@Composable
internal actual fun ApplyAppLocale(language: String?) {
    // Android remet ses propres langues à chaque changement de configuration (rotation, thème…).
    val configuration = LocalConfiguration.current
    remember(language, configuration) {
        if (language != null) {
            LocaleList.setDefault(LocaleList.forLanguageTags(language))
        } else if (imposed) {
            LocaleList.setDefault(configuration.locales)
        }
        imposed = language != null
        language
    }
}

/** Depuis Android 13, le système retient une langue par app : les notifications et les widgets la suivent. */
internal actual fun rememberAppLocale(language: String?) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { rememberInSystem(language) }
}

/** La langue choisie pour Ziko dans les réglages d'Android (13 et plus). */
internal actual fun systemAppLanguage(): String? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    return runCatching { AppLanguage.of(localeManager().applicationLocales.toLanguageTags()) }.getOrNull()?.code
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun rememberInSystem(language: String?) {
    localeManager().applicationLocales = LocaleList.forLanguageTags(language.orEmpty())
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun localeManager() = KikoAndroid.context.getSystemService(LocaleManager::class.java)
