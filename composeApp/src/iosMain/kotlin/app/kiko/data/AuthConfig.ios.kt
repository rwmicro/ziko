@file:OptIn(
    ExperimentalForeignApi::class,
    ExperimentalSettingsApi::class,
    ExperimentalSettingsImplementation::class,
    SupabaseInternal::class,
)

package app.kiko.data

import com.russhwolf.settings.ExperimentalSettingsApi
import com.russhwolf.settings.ExperimentalSettingsImplementation
import com.russhwolf.settings.KeychainSettings
import com.russhwolf.settings.Settings
import io.github.jan.supabase.annotations.SupabaseInternal
import io.github.jan.supabase.auth.AuthConfig
import io.github.jan.supabase.auth.SettingsSessionManager
import io.github.jan.supabase.auth.createDefaultSettingsKey
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSUserDefaults
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrService

/** La session (jeton de renouvellement compris) est rangée dans le trousseau, plus dans les préférences. */
internal actual fun AuthConfig.platformAuthDefaults(config: SupabaseConfig) {
    // La clé de supabase-kt, une par projet : la session déjà enregistrée est retrouvée.
    val key = "${createDefaultSettingsKey(config.url)}-${SettingsSessionManager.SETTINGS_KEY}"
    sessionManager = SettingsSessionManager(settings = sessionKeychain(key), key = key)
}

private fun sessionKeychain(key: String): Settings {
    val keychain = KeychainSettings(
        // Une seule fois par processus : la chaîne retenue vit aussi longtemps que l'app.
        kSecAttrService to CFBridgingRetain(KEYCHAIN_SERVICE),
        // Lisible écran verrouillé (un appel entrant réveille l'app), mais jamais copié ailleurs.
        kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
    )
    val preferences = NSUserDefaults.standardUserDefaults
    // Trousseau indisponible : rien n'est perdu, on réessaie au prochain lancement.
    runCatching {
        val old = preferences.stringForKey(key)
        if (old != null) {
            // Les versions d'avant : la session change de place, sans se reconnecter.
            keychain.putString(key, old)
            preferences.removeObjectForKey(key)
        } else if (!preferences.boolForKey(INSTALLED)) {
            // Le trousseau survit à la désinstallation : une app réinstallée repart déconnectée.
            preferences.setBool(true, INSTALLED)
            keychain.remove(key)
        }
        preferences.setBool(true, INSTALLED)
    }
    return keychain
}

private const val KEYCHAIN_SERVICE = "app.ziko.session"
private const val INSTALLED = "kiko.session.keychain"
