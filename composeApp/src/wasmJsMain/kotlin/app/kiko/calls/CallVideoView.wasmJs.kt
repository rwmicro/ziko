package app.kiko.calls

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** L'aperçu web ne passe pas d'appels. */
@Composable
actual fun CallVideoView(video: CallVideo, mine: Boolean, modifier: Modifier) = Unit
