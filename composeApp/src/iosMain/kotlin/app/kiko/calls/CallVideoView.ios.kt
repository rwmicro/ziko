package app.kiko.calls

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView

@Composable
actual fun CallVideoView(video: CallVideo, mine: Boolean, modifier: Modifier) {
    val views = video as? CallVideoViews ?: return
    UIKitView(
        factory = { views.createVideoView(mine) },
        modifier = modifier,
        onRelease = views::releaseVideoView,
    )
}
