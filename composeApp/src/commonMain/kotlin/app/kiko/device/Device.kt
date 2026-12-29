package app.kiko.device

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/** Version de l'app, « 0.2.0 ». */
expect fun appVersion(): String

/** Numéro de build, « 37 » : il change à chaque envoi aux testeurs, pas la version. Vide sur le web. */
expect fun appBuild(): String

/** « 0.2.0 (37) » */
fun appVersionLabel(): String = appBuild().let { if (it.isEmpty()) appVersion() else "${appVersion()} ($it)" }

/** La feuille de partage du téléphone. */
expect object Sharing {
    fun text(text: String)

    /** Vrai si la feuille s'est ouverte (ou si le navigateur enregistre le fichier). */
    fun file(name: String, mimeType: String, bytes: ByteArray): Boolean
}

/** La personne a demandé au téléphone de réduire les animations. */
@Composable
expect fun systemReducedMotion(): Boolean

/** Fourni par KikoTheme : les animations sans fin s'arrêtent, les glissements deviennent des fondus. */
val LocalReducedMotion = staticCompositionLocalOf { false }
