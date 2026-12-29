package app.kiko.calls

import android.content.Context
import android.view.View

/** Les vues vidéo, fournies par LiveKitMedia (androidApp) : ce module ne connaît pas le SDK. */
interface CallVideoViews {
    fun createVideoView(context: Context, mine: Boolean): View
    fun releaseVideoView(view: View)
}
