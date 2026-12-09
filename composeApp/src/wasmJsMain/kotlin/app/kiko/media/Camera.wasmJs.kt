package app.kiko.media

import androidx.compose.runtime.Composable
import io.github.vinceglb.filekit.PlatformFile

@Composable
actual fun rememberSelfieCamera(onResult: (PlatformFile?) -> Unit): (() -> Unit)? = null
