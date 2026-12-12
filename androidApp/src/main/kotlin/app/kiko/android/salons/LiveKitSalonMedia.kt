package app.kiko.android.salons

import android.content.Context
import app.kiko.salons.SalonCaption
import app.kiko.salons.SalonMedia
import app.kiko.salons.SalonMediaListener
import com.twilio.audioswitch.AudioDevice
import io.livekit.android.LiveKit
import io.livekit.android.events.RoomEvent
import io.livekit.android.room.Room
import io.livekit.android.room.track.DataPublishReliability
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Le son d'un salon sur Android, avec le SDK LiveKit : une salle à plusieurs, micro coupé en
 * entrant. Le haut-parleur d'abord (on écoute comme une radio), ou le casque s'il y en a un.
 * Les sous-titres arrivent en texte sur « lk.transcription » (agent livekit/salon-captions),
 * les applaudissements en messages de données sur « kiko.reaction ».
 */
class LiveKitSalonMedia(context: Context) : SalonMedia {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var room: Room? = null
    private var job: Job? = null

    // Une seule suite d'étapes (salle, sous-titres, événements) ; toute erreur de connexion est rapportée.
    @Suppress("CyclomaticComplexMethod", "TooGenericExceptionCaught")
    override fun connect(url: String, token: String, listener: SalonMediaListener) {
        scope.launch {
            close()
            val room = LiveKit.create(app)
            room.audioSwitchHandler?.preferredDeviceList = listOf(
                AudioDevice.BluetoothHeadset::class.java,
                AudioDevice.WiredHeadset::class.java,
                AudioDevice.Speakerphone::class.java,
                AudioDevice.Earpiece::class.java,
            )
            this@LiveKitSalonMedia.room = room
            room.registerTextStreamHandler(CaptionsTopic) { reader, _ ->
                val attributes = reader.info.attributes
                val segment = attributes["lk.segment_id"] ?: reader.info.id
                val speaker = attributes["kiko.speaker"].orEmpty()
                val final = attributes["lk.transcription_final"] == "true"
                scope.launch {
                    runCatching {
                        val text = reader.readAll().joinToString("")
                        if (text.isNotBlank()) listener.onCaption(SalonCaption(segment, speaker, text, final))
                    }
                }
            }
            var closing = false
            job = launch {
                launch {
                    room.events.events.collect { event ->
                        when (event) {
                            is RoomEvent.ActiveSpeakersChanged ->
                                listener.onSpeaking(event.speakers.mapNotNull { it.identity?.value }.toSet())
                            is RoomEvent.DataReceived ->
                                if (event.topic == ReactionTopic) {
                                    listener.onReaction(event.data.decodeToString().take(MaxReaction))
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
                    listener.onConnected()
                } catch (e: CancellationException) {
                    closing = true
                    throw e
                } catch (e: Exception) {
                    listener.onFailed(e.message ?: "LiveKit")
                }
            }
        }
    }

    override fun setMicOn(on: Boolean) {
        scope.launch { runCatching { room?.localParticipant?.setMicrophoneEnabled(on) } }
    }

    override fun sendReaction(emoji: String) {
        scope.launch {
            runCatching {
                room?.localParticipant
                    ?.publishData(emoji.encodeToByteArray(), DataPublishReliability.LOSSY, ReactionTopic)
            }
        }
    }

    override fun disconnect() {
        scope.launch { close() }
    }

    private fun close() {
        job?.cancel()
        job = null
        room?.let {
            it.unregisterTextStreamHandler(CaptionsTopic)
            it.disconnect()
            it.release()
        }
        room = null
    }

    private companion object {
        const val CaptionsTopic = "lk.transcription"
        const val ReactionTopic = "kiko.reaction"
        const val MaxReaction = 8
    }
}
