package app.kiko.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitCameraFacing
import io.github.vinceglb.filekit.dialogs.compose.rememberCameraPickerLauncher

@Composable
actual fun rememberSelfieCamera(onResult: (PlatformFile?) -> Unit): (() -> Unit)? {
    val launcher = rememberCameraPickerLauncher(onResult = onResult)
    return remember(launcher) { { launcher.launch(cameraFacing = FileKitCameraFacing.Front) } }
}
