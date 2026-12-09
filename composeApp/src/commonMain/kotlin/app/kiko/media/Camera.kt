package app.kiko.media

import androidx.compose.runtime.Composable
import io.github.vinceglb.filekit.PlatformFile

/**
 * Caméra frontale, pour le selfie de vérification. L'appel rendu ouvre la caméra ;
 * [onResult] reçoit la photo, ou null si la personne annule ou refuse l'accès.
 * Null là où il n'y a pas de caméra (aperçu web).
 */
@Composable
expect fun rememberSelfieCamera(onResult: (PlatformFile?) -> Unit): (() -> Unit)?
