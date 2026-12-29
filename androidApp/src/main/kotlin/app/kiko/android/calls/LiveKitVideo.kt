package app.kiko.android.calls

import android.content.Context
import android.view.View
import app.kiko.calls.CallMediaListener
import app.kiko.calls.CallVideo
import app.kiko.calls.CallVideoViews
import com.twilio.audioswitch.AudioDevice
import io.livekit.android.RoomOptions
import io.livekit.android.events.RoomEvent
import io.livekit.android.renderer.TextureViewRenderer
import io.livekit.android.room.Room
import io.livekit.android.room.participant.VideoTrackPublishDefaults
import io.livekit.android.room.track.CameraPosition
import io.livekit.android.room.track.LocalVideoTrack
import io.livekit.android.room.track.LocalVideoTrackOptions
import io.livekit.android.room.track.RemoteTrackPublication
import io.livekit.android.room.track.Track
import io.livekit.android.room.track.VideoPreset169
import io.livekit.android.room.track.VideoTrack
import io.livekit.android.util.flow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import livekit.org.webrtc.RendererCommon

/** 540p suffit pour un visage sur un téléphone ; à deux, une seule qualité. Ça ménage le forfait de données. */
internal val callRoomOptions = RoomOptions(
    videoTrackCaptureDefaults =
        LocalVideoTrackOptions(position = CameraPosition.FRONT, captureParams = VideoPreset169.H540.capture),
    videoTrackPublishDefaults =
        VideoTrackPublishDefaults(videoEncoding = VideoPreset169.H540.encoding, simulcast = false),
)

/**
 * L'image de l'appel sur Android. [LiveKitMedia] ouvre la salle et la passe ici ; tout se fait sur le
 * fil principal. L'image de l'autre n'est demandée au serveur qu'après « Voir » ([showPartner]).
 */
@Suppress("TooManyFunctions") // les six de CallVideo et CallVideoViews, et de courtes aides
internal class LiveKitVideo(private val scope: CoroutineScope) : CallVideo, CallVideoViews {
    private var room: Room? = null
    private var listener: CallMediaListener? = null
    private var accepted = false
    private var mirror: Job? = null

    /** Les vues à l'écran, et la piste que chacune montre. */
    private class Slot(val mine: Boolean, var track: VideoTrack? = null)
    private val views = mutableMapOf<TextureViewRenderer, Slot>()

    // Allumer et couper très vite : dans l'ordre, et seul le dernier choix compte.
    private val cameraLock = Mutex()
    private var cameraWanted = false

    fun open(room: Room, listener: CallMediaListener) {
        this.room = room
        this.listener = listener
        accepted = false
        cameraWanted = false
    }

    /** À appeler avant de fermer la salle : les vues dépendent d'elle. */
    fun close() {
        mirror?.cancel()
        mirror = null
        views.keys.toList().forEach(::releaseVideoView)
        room = null
        listener = null
        accepted = false
        cameraWanted = false
    }

    fun onEvent(event: RoomEvent) {
        when (event) {
            is RoomEvent.TrackPublished,
            is RoomEvent.TrackUnpublished,
            is RoomEvent.TrackMuted,
            is RoomEvent.TrackUnmuted,
            is RoomEvent.TrackSubscribed,
            is RoomEvent.TrackUnsubscribed,
            -> refresh()
            else -> Unit
        }
    }

    /** Remet l'écran d'accord avec la salle : qui filme, ce qu'on reçoit, quelle vue montre quoi. */
    fun refresh() {
        val room = room ?: return
        val partner = partnerCamera(room)
        if (partner != null && partner.isDesired != accepted) partner.setSubscribed(accepted)
        listener?.onPartnerCamera(partner != null && !partner.muted)
        views.forEach { (view, slot) -> show(view, slot, wanted(room, slot.mine)) }
    }

    private fun partnerCamera(room: Room): RemoteTrackPublication? =
        room.remoteParticipants.values.firstNotNullOfOrNull {
            it.getTrackPublication(Track.Source.CAMERA) as? RemoteTrackPublication
        }

    private fun myTrack(room: Room) =
        room.localParticipant.getTrackPublication(Track.Source.CAMERA)?.track as? LocalVideoTrack

    private fun wanted(room: Room, mine: Boolean): VideoTrack? =
        if (mine) myTrack(room) else partnerCamera(room)?.takeIf { accepted }?.track as? VideoTrack

    private fun show(view: TextureViewRenderer, slot: Slot, track: VideoTrack?) {
        if (slot.track === track) return
        slot.track?.removeRenderer(view)
        slot.track = track
        track?.addRenderer(view)
        if (slot.mine && track is LocalVideoTrack) followMirror(view, track)
    }

    /** Mon image est en miroir avec la caméra avant seulement, comme dans une glace. */
    private fun followMirror(view: TextureViewRenderer, track: LocalVideoTrack) {
        mirror?.cancel()
        mirror = scope.launch {
            track::options.flow.collect { view.setMirror(it.position != CameraPosition.BACK) }
        }
    }

    override fun setCamera(on: Boolean) {
        cameraWanted = on
        val room = room ?: return
        val listener = listener
        scope.launch {
            cameraLock.withLock {
                if (this@LiveKitVideo.room !== room || cameraWanted != on) return@withLock
                val done = try {
                    room.localParticipant.setCameraEnabled(on)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
                if (on && !done) {
                    cameraWanted = false
                    listener?.onCameraFailed()
                }
            }
            refresh()
        }
    }

    override fun switchCamera() {
        val track = room?.let(::myTrack) ?: return
        val next = if (track.options.position == CameraPosition.BACK) CameraPosition.FRONT else CameraPosition.BACK
        track.switchCamera(position = next)
    }

    override fun showPartner(show: Boolean) {
        accepted = show
        refresh()
    }

    override fun speakerForVideo(): Boolean {
        val handler = room?.audioSwitchHandler
        val speaker = handler?.availableAudioDevices?.firstOrNull { it is AudioDevice.Speakerphone }
        if (speaker == null || handler.selectedAudioDevice !is AudioDevice.Earpiece) return false
        handler.selectDevice(speaker)
        return true
    }

    override fun createVideoView(context: Context, mine: Boolean): View {
        val view = TextureViewRenderer(context)
        val room = room ?: return view
        room.initVideoRenderer(view)
        view.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
        // Une image à l'écran : le téléphone ne doit pas s'éteindre.
        view.keepScreenOn = true
        val slot = Slot(mine)
        views[view] = slot
        show(view, slot, wanted(room, mine))
        return view
    }

    override fun releaseVideoView(view: View) {
        val slot = views.remove(view) ?: return
        slot.track?.removeRenderer(view as TextureViewRenderer)
        (view as TextureViewRenderer).release()
    }
}
