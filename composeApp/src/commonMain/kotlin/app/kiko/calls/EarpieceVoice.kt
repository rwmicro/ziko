package app.kiko.calls

import androidx.compose.runtime.Composable

/**
 * La voix du souffleur : lit une proposition dans l'écouteur de l'apprenant seulement,
 * jamais dans l'appel. [language] : code ISO, « id » ou « fr ».
 */
@Composable
expect fun rememberEarpieceVoice(): (text: String, language: String) -> Unit
