package app.kiko.calls

import androidx.compose.runtime.Composable

/** Pas d'appel dans l'aperçu web : rien à lire. */
@Composable
actual fun rememberEarpieceVoice(): (text: String, language: String) -> Unit = { _, _ -> }
