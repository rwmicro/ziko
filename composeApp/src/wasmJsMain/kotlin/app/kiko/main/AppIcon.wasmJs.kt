package app.kiko.main

import app.kiko.notifications.LocalStore

private const val APP_ICON_PREF_KEY = "app_icon_variant"

actual object AppIconManager {
    actual val supported: Boolean = false

    actual fun current(): AppIconVariant = AppIconVariant.fromKey(LocalStore.get(APP_ICON_PREF_KEY))

    actual fun apply(
        variant: AppIconVariant,
        onResult: (Boolean) -> Unit,
    ) {
        LocalStore.set(APP_ICON_PREF_KEY, variant.key)
        onResult(true)
    }
}
