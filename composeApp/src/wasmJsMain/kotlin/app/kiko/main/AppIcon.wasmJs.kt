package app.kiko.main

import app.kiko.notifications.LocalStore

private const val AppIconPrefKey = "app_icon_variant"

actual object AppIconManager {
    actual val supported: Boolean = false

    actual fun current(): AppIconVariant = AppIconVariant.fromKey(LocalStore.get(AppIconPrefKey))

    actual fun apply(
        variant: AppIconVariant,
        onResult: (Boolean) -> Unit,
    ) {
        LocalStore.set(AppIconPrefKey, variant.key)
        onResult(true)
    }
}
