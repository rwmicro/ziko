package app.kiko.main

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import app.kiko.FeatureFlags

/**
 * Variantes d'icône d'application Ziko (« Nuages en relief »).
 * [Sun] est l'icône par défaut (elle bascule automatiquement en mode nuit selon le thème du téléphone).
 * Les 4 autres variantes sont des nuances déblocables avec Ziko Plus.
 */
@Immutable
enum class AppIconVariant(
    val key: String,
    val iosIconName: String?,
    val androidAliasClass: String,
    val plusOnly: Boolean,
    val bg: Color,
    val zColor: Color,
    val zEdge: Color,
    val cloud: Color,
    val cloudEdge: Color,
) {
    Sun(
        key = "sun",
        iosIconName = null,
        androidAliasClass = "app.kiko.android.LauncherSun",
        plusOnly = false,
        bg = Color(0xFFF6B93B),
        zColor = Color(0xFFDD3F1A),
        zEdge = Color(0xFFA82C0E),
        cloud = Color(0xFFFFF9EC),
        cloudEdge = Color(0xFFC98A12),
    ),
    Sunset(
        key = "sunset",
        iosIconName = "AppIconSunset",
        androidAliasClass = "app.kiko.android.LauncherSunset",
        plusOnly = true,
        bg = Color(0xFFC8381A),
        zColor = Color(0xFFF6B93B),
        zEdge = Color(0xFFC98A12),
        cloud = Color(0xFFFFF9EC),
        cloudEdge = Color(0xFF8E2A12),
    ),
    Lagoon(
        key = "lagoon",
        iosIconName = "AppIconLagoon",
        androidAliasClass = "app.kiko.android.LauncherLagoon",
        plusOnly = true,
        bg = Color(0xFF0E9594),
        zColor = Color(0xFFF6B93B),
        zEdge = Color(0xFFC98A12),
        cloud = Color(0xFFFFF9EC),
        cloudEdge = Color(0xFF0A5E5D),
    ),
    Paper(
        key = "paper",
        iosIconName = "AppIconPaper",
        androidAliasClass = "app.kiko.android.LauncherPaper",
        plusOnly = true,
        bg = Color(0xFFFFF9EC),
        zColor = Color(0xFFDD3F1A),
        zEdge = Color(0xFFA82C0E),
        cloud = Color(0xFFF6B93B),
        cloudEdge = Color(0xFFC98A12),
    ),
    Night(
        key = "night",
        iosIconName = "AppIconNight",
        androidAliasClass = "app.kiko.android.LauncherNight",
        plusOnly = true,
        bg = Color(0xFF232A5C),
        zColor = Color(0xFFF6B93B),
        zEdge = Color(0xFFC98A12),
        cloud = Color(0xFFFFF9EC),
        cloudEdge = Color(0xFF141938),
    ),
    ;

    fun isLocked(isPlus: Boolean): Boolean = plusOnly && FeatureFlags.PLUS_ENABLED && !isPlus

    companion object {
        fun fromKey(key: String?): AppIconVariant = entries.firstOrNull { it.key == key } ?: Sun

        fun fromIosName(name: String?): AppIconVariant =
            if (name.isNullOrBlank()) Sun else entries.firstOrNull { it.iosIconName == name } ?: Sun
    }
}

/** Pont plateforme pour lire et changer l'icône Ziko sur l'écran d'accueil. */
expect object AppIconManager {
    val supported: Boolean

    fun current(): AppIconVariant

    fun apply(
        variant: AppIconVariant,
        onResult: (Boolean) -> Unit,
    )
}
