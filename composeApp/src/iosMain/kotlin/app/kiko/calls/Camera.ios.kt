package app.kiko.calls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.requestAccessForMediaType
import kotlin.coroutines.resume

/** iOS ne montre la question qu'une fois ; ensuite la réponse revient tout de suite. */
@Composable
actual fun rememberCameraAccess(): suspend () -> Boolean = remember {
    suspend {
        suspendCancellableCoroutine { cont ->
            AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { granted ->
                if (cont.isActive) cont.resume(granted)
            }
        }
    }
}
