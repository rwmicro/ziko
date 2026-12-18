package app.kiko.main

import app.kiko.notifications.LocalStore

private const val APP_ICON_PREF_KEY = "app_icon_variant"

/** Pont natif iOS installé par KikoBridge.swift pour basculer l'icône d'application (UIKit). */
interface IosAppIconBridge {
    val supported: Boolean

    fun activeIconName(): String?

    fun setIconName(name: String?, completion: (Boolean) -> Unit)
}

actual object AppIconManager {
    private var bridge: IosAppIconBridge? = null

    fun install(bridge: IosAppIconBridge) {
        this.bridge = bridge
    }

    actual val supported: Boolean
        get() = bridge?.supported == true

    actual fun current(): AppIconVariant {
        val activeName = bridge?.activeIconName()
        return if (activeName != null) {
            AppIconVariant.fromIosName(activeName)
        } else {
            AppIconVariant.fromKey(LocalStore.get(APP_ICON_PREF_KEY))
        }
    }

    actual fun apply(
        variant: AppIconVariant,
        onResult: (Boolean) -> Unit,
    ) {
        val activeBridge = bridge
        if (activeBridge == null || !activeBridge.supported) {
            onResult(false)
            return
        }
        activeBridge.setIconName(variant.iosIconName) { ok ->
            if (ok) LocalStore.set(APP_ICON_PREF_KEY, variant.key)
            onResult(ok)
        }
    }
}
