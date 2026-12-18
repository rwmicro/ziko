package app.kiko.main

import android.content.ComponentName
import android.content.pm.PackageManager
import app.kiko.notifications.KikoAndroid
import app.kiko.notifications.LocalStore

private const val APP_ICON_PREF_KEY = "app_icon_variant"

actual object AppIconManager {
    actual val supported: Boolean = true

    actual fun current(): AppIconVariant {
        val context = runCatching { KikoAndroid.context }.getOrNull()
        if (context != null) {
            val pm = context.packageManager
            val active =
                AppIconVariant.entries.firstOrNull { variant ->
                    val component = ComponentName(context.packageName, variant.androidAliasClass)
                    pm.getComponentEnabledSetting(component) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                }
            if (active != null) return active
        }
        return AppIconVariant.fromKey(LocalStore.get(APP_ICON_PREF_KEY))
    }

    actual fun apply(
        variant: AppIconVariant,
        onResult: (Boolean) -> Unit,
    ) {
        val context = runCatching { KikoAndroid.context }.getOrNull()
        if (context == null) {
            onResult(false)
            return
        }
        val ok =
            runCatching {
                val pm = context.packageManager
                // Toujours activer le nouvel alias avant de désactiver les anciens pour éviter
                // qu'un lanceur ne voie 0 entrée LAUNCHER pendant la bascule.
                pm.setComponentEnabledSetting(
                    ComponentName(context.packageName, variant.androidAliasClass),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
                AppIconVariant.entries.filter { it != variant }.forEach { other ->
                    pm.setComponentEnabledSetting(
                        ComponentName(context.packageName, other.androidAliasClass),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }
                LocalStore.set(APP_ICON_PREF_KEY, variant.key)
            }.isSuccess
        onResult(ok)
    }
}
