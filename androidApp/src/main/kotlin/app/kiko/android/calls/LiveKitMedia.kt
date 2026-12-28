package app.kiko.android.calls

import android.content.Context
import app.kiko.calls.CallMedia
import app.kiko.calls.CallMediaListener
import app.kiko.calls.CallPlanChannel
import app.kiko.calls.CallTranscriptChannel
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
 * Le son de l'appel sur Android, avec le SDK LiveKit. Une salle par appel, micro seulement.
 * L'audio passe par l'écouteur au départ (comme un appel téléphonique), ou par le casque
 * Bluetooth ou filaire s'il y en a un.
 */
class LiveKitMedia(context: Context) : CallMedia, CallTranscriptChannel, CallPlanChannel {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var room: Room? = null
    private var job: Job? = null

    // Sous-titres : le son du micro (déjà capté par WebRTC) et les lignes échangées avec l'autre.
    @Volatile private var micListener: ((ByteArray, Int) -> Unit)? = null
    @Volatile private var transcriptListener: ((ByteArray) -> Unit)? = null
    @Volatile private var planListener: ((ByteArray) -> Unit)? = null

    override fun connect(url: String, token: String, listener: CallMediaListener) {
        scope.launch {
            close()
            val room = LiveKit.create(
                app,
                overrides = LiveKitOverrides(
                    audioOptions = AudioOptions(
                        javaAudioDeviceModuleCustomizer = { builder ->
                            builder.setSamplesReadyCallback { samples ->
                                val listener = micListener ?: return@setSamplesReadyCallback
                                // Mono seulement : la transcription attend une seule voix.
                                if (samples.channelCount == 1) listener(samples.data, samples.sampleRate)
                            }
                        },
                    ),
                ),
            )
            room.audioSwitchHandler?.preferredDeviceList = listOf(
                AudioDevice.BluetoothHeadset::class.java,
                AudioDevice.WiredHeadset::class.java,
                AudioDevice.Earpiece::class.java,
                AudioDevice.Speakerphone::class.java,
            )
            this@LiveKitMedia.room = room
            var closing = false
            job = launch {
                launch {
                    room.events.events.collect { event ->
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
                            is RoomEvent.Disconnected -> if (!closing) listener.onFailed(event.error?.message ?: event.reason.name)
                            else -> Unit
                        }
                    }
                }
                try {
                    room.connect(url, token)
                    room.localParticipant.setMicrophoneEnabled(true)
                    listener.onConnected(room.remoteParticipants.isNotEmpty())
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
