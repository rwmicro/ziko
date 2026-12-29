package app.kiko.calls

import platform.UIKit.UIView

/** Les vues vidéo, fournies par KikoCallMedia (Swift) : Kotlin ne connaît pas le SDK LiveKit. */
interface CallVideoViews {
    fun createVideoView(mine: Boolean): UIView
    fun releaseVideoView(view: UIView)
}
