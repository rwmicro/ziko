package app.kiko.calls

import androidx.compose.runtime.Composable

/**
 * Demande la caméra, au premier usage (ensuite le système se souvient).
 * Rend vrai si l'app peut s'en servir.
 */
@Composable
expect fun rememberCameraAccess(): suspend () -> Boolean
