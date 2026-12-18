package app.kiko.main

import app.kiko.notifications.LocalStore
import platform.UIKit.UIApplication

private const val AppIconPrefKey = "app_icon_variant"

actual object AppIconManager {
    actual val supported: Boolean
        get() = UIApplication.sharedApplication.supportsAlternateIcons

    actual fun current(): AppIconVariant {
        val activeName = UIApplication.sharedApplication.alternateIconName
        return if (activeName != null) {
            AppIconVariant.fromIosName(activeName)
        } else {
            AppIconVariant.fromKey(LocalStore.get(AppIconPrefKey))
        }
    }

    actual fun apply(
        variant: AppIconVariant,
        onResult: (Boolean) -> Unit,
    ) {
        val app = UIApplication.sharedApplication
        if (!app.supportsAlternateIcons) {
            onResult(false)
            return
        }
        app.setAlternateIconName(variant.iosIconName) { error ->
            val ok = error == null
            if (ok) LocalStore.set(AppIconPrefKey, variant.key)
            onResult(ok)
        }
    }
}
