package app.kiko.android.calls

import android.content.Context
import app.kiko.calls.CallMedia
import app.kiko.calls.CallMediaListener
import app.kiko.calls.CallPlanChannel
import app.kiko.calls.CallTranscriptChannel
import app.kiko.calls.CallVideo
import app.kiko.calls.CallVideoViews
import io.livekit.android.AudioOptions
import io.livekit.android.LiveKitOverrides
import io.livekit.android.room.track.DataPublishReliability
import com.twilio.audioswitch.AudioDevice
import io.livekit.android.LiveKit
import io.livekit.android.events.RoomEvent
import io.livekit.android.room.Room
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * L'appel sur Android, avec le SDK LiveKit. Une salle par appel : le micro, et l'image si on
 * l'allume (voir [LiveKitVideo]).
 * L'audio passe par l'écouteur au départ (comme un appel téléphonique), ou par le casque
 * Bluetooth ou filaire s'il y en a un.
 */
class LiveKitMedia private constructor(
    private val app: Context,
    private val scope: CoroutineScope,
    private val video: LiveKitVideo,
) : CallMedia, CallTranscriptChannel, CallPlanChannel, CallVideo by video, CallVideoViews by video {
    private constructor(app: Context, scope: CoroutineScope) : this(app, scope, LiveKitVideo(scope))
    constructor(context: Context) : this(
        context.applicationContext,
        CoroutineScope(SupervisorJob() + Dispatchers.Main),
    )

    private var room: Room? = null
    private var job: Job? = null

    // Sous-titres : le son du micro (déjà capté par WebRTC) et les lignes échangées avec l'autre.
    @Volatile private var micListener: ((ByteArray, Int) -> Unit)? = null
    @Volatile private var transcriptListener: ((ByteArray) -> Unit)? = null
    @Volatile private var planListener: ((ByteArray) -> Unit)? = null

    override fun connect(url: String, token: String, listener: CallMediaListener) {
        scope.launch {
            close()
            val room = createCallRoom(app) { micListener }
            room.audioSwitchHandler?.preferredDeviceList = listOf(
                AudioDevice.BluetoothHeadset::class.java,
                AudioDevice.WiredHeadset::class.java,
                AudioDevice.Earpiece::class.java,
                AudioDevice.Speakerphone::class.java,
            )
            this@LiveKitMedia.room = room
            video.open(room, listener)
            var closing = false
            job = launch {
                launch {
                    room.events.events.collect { event ->
                        video.onEvent(event)
                        when (event) {
                            is RoomEvent.ParticipantConnected -> listener.onPartnerJoined()
                            is RoomEvent.ParticipantDisconnected -> listener.onPartnerLeft()
                            is RoomEvent.DataReceived ->
                                when (event.topic) {
                                    TRANSCRIPT_TOPIC -> transcriptListener?.invoke(event.data)
                                    PLAN_TOPIC -> planListener?.invoke(event.data)
                                }
                            is RoomEvent.Reconnecting -> listener.onReconnecting()
                            is RoomEvent.Reconnected -> listener.onReconnected()
                            is RoomEvent.Disconnected ->
                                if (!closing) listener.onFailed(event.error?.message ?: event.reason.name)
                            else -> Unit
                        }
                    }
                }
                try {
                    room.connect(url, token)
                    room.localParticipant.setMicrophoneEnabled(true)
                    listener.onConnected(room.remoteParticipants.isNotEmpty())
                    // L'autre filmait peut-être déjà avant qu'on entre.
                    video.refresh()
                } catch (e: CancellationException) {
                    closing = true
                    throw e
                } catch (e: Exception) {
                    listener.onFailed(e.message ?: "LiveKit")
                }
            }
        }
    }

    override fun setMuted(muted: Boolean) {
        scope.launch { runCatching { room?.localParticipant?.setMicrophoneEnabled(!muted) } }
    }

    override fun setSpeaker(on: Boolean) {
        scope.launch {
            val handler = room?.audioSwitchHandler ?: return@launch
            val target = handler.availableAudioDevices.firstOrNull {
                if (on) it is AudioDevice.Speakerphone else it !is AudioDevice.Speakerphone
            }
            handler.selectDevice(target)
        }
    }

    /** Transcrit sur le téléphone quand ML Kit sait le faire (voir [MlKitTranscriber]). */
    override val deviceTranscriber = MlKitTranscriber(app, scope, ::setMicListener)

    override fun setMicListener(listener: ((pcm: ByteArray, sampleRate: Int) -> Unit)?) {
        micListener = listener
    }

    override fun setTranscriptListener(listener: ((payload: ByteArray) -> Unit)?) {
        transcriptListener = listener
    }

    override fun sendTranscript(payload: ByteArray) {
        scope.launch {
            room?.localParticipant?.publishData(payload, DataPublishReliability.RELIABLE, TRANSCRIPT_TOPIC)
        }
    }

    override fun setPlanListener(listener: ((payload: ByteArray) -> Unit)?) {
        planListener = listener
    }

    override fun sendPlan(payload: ByteArray) {
        scope.launch {
            room?.localParticipant?.publishData(payload, DataPublishReliability.RELIABLE, PLAN_TOPIC)
        }
    }

    override fun disconnect() {
        scope.launch { close() }
    }

    /** Ferme la salle seulement : les écouteurs sont posés par l'écran d'appel, avant [connect], et retirés par lui. */
    private fun close() {
        job?.cancel()
        job = null
        video.close()
        room?.let {
            it.disconnect()
            it.release()
        }
        room = null
    }
}

private const val TRANSCRIPT_TOPIC = "kiko-subtitles"

/** Le minuteur moitié-moitié (« +2 min », « Passer maintenant »). */
private const val PLAN_TOPIC = "kiko-halves"

/** [onMic] : qui écoute mon micro, relu à chaque morceau de son. */
private fun createCallRoom(app: Context, onMic: () -> ((ByteArray, Int) -> Unit)?): Room = LiveKit.create(
    app,
    options = callRoomOptions,
    overrides = LiveKitOverrides(
        audioOptions = AudioOptions(
            javaAudioDeviceModuleCustomizer = { builder ->
                builder.setSamplesReadyCallback { samples ->
                    val listener = onMic() ?: return@setSamplesReadyCallback
                    // Mono seulement : la transcription attend une seule voix.
                    if (samples.channelCount == 1) listener(samples.data, samples.sampleRate)
                }
            },
        ),
    ),
)
