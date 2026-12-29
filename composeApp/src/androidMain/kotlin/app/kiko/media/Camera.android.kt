package app.kiko.media

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import app.kiko.calls.rememberCameraAccess
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitCameraFacing
import io.github.vinceglb.filekit.dialogs.compose.rememberCameraPickerLauncher
import kotlinx.coroutines.launch

@Composable
actual fun rememberSelfieCamera(onResult: (PlatformFile?) -> Unit): (() -> Unit)? {
    val launcher = rememberCameraPickerLauncher(onResult = onResult)
    // Les appels vidéo déclarent la permission caméra : Android refuse alors d'ouvrir l'appareil photo
    // (SecurityException) tant qu'elle n'est pas accordée. Refusée : comme une photo annulée.
    val access = rememberCameraAccess()
    val scope = rememberCoroutineScope()
    return remember(launcher, access) {
        {
            scope.launch {
                if (access()) launcher.launch(cameraFacing = FileKitCameraFacing.Front) else onResult(null)
            }
        }
    }
}
