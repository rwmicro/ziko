package app.kiko.calls

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** L'image elle-même, dessinée par le SDK LiveKit : la mienne ([mine]) ou celle de l'autre. */
@Composable
expect fun CallVideoView(video: CallVideo, mine: Boolean, modifier: Modifier = Modifier)
