package app.kiko.calls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.launch

/** Ce que l'écran d'appel peut faire de l'image. Absent : appel audio seulement. */
internal class CallVideoActions(
    val media: CallVideo,
    val toggleCamera: () -> Unit,
    val switchCamera: () -> Unit,
    val showPartner: (Boolean) -> Unit,
    /** Signaler l'autre : son image disparaît tout de suite. */
    val report: (() -> Unit)?,
)

/** Demande la caméra au premier usage, et la coupe quand l'écran d'appel n'est plus visible. */
@Composable
internal fun rememberCallVideoActions(
    controller: CallController,
    state: CallState,
    onReport: (() -> Unit)?,
): CallVideoActions? {
    val access = rememberCameraAccess()
    val scope = rememberCoroutineScope()
    LifecycleStartEffect(controller) {
        controller.onScreenVisible(true)
        onStopOrDispose { controller.onScreenVisible(false) }
    }
    val media = controller.media as? CallVideo
    if (media == null || !state.video.available) return null
    return remember(controller, media, access, onReport) {
        CallVideoActions(
            media = media,
            toggleCamera = {
                if (controller.state.value.video.camera) {
                    controller.setCamera(false)
                } else {
                    scope.launch { if (access()) controller.setCamera(true) else controller.cameraUnavailable() }
                }
            },
            switchCamera = controller::switchCamera,
            showPartner = controller::showPartner,
            report = onReport,
        )
    }
}
