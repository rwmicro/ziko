package app.kiko.feed

import androidx.compose.runtime.Composable

/** Pas de traduction dans le navigateur : tout passe par le serveur (LocalRemoteTranslator). */
@Composable
actual fun rememberLocalTranslator(): Translator? = null
