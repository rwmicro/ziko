@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import app.kiko.data.ChatMessage
import app.kiko.data.voice
import app.kiko.media.VoicePlayer
import app.kiko.media.VoiceRecorder
import app.kiko.media.VoiceTranscript
import app.kiko.media.VoiceTranscription
import app.kiko.media.audioType
import app.kiko.media.rememberVoicePlayer
import app.kiko.media.rememberVoiceRecorder
import app.kiko.resources.Res
import app.kiko.resources.mic_denied_voice
import app.kiko.resources.voice_too_short
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Un vocal plus court que ça est un toucher raté. */
private val ShortestVoice = 700.milliseconds

/** Les vocaux d'une discussion : un seul enregistrement et une seule lecture à la fois. */
@Stable
internal class ChatVoice(
    private val store: ChatStore,
    private val state: ChatScreenState,
    private val recorder: VoiceRecorder,
    private val player: VoicePlayer,
    private val scope: CoroutineScope,
) {
    var recordingSince by mutableStateOf<Instant?>(null)
        private set
    private var playing by mutableStateOf<String?>(null)

    /** Le vocal demandé, dont le son arrive encore. */
    var waiting by mutableStateOf<ChatMessage?>(null)
        private set

    // Les vocaux que j'écoute plus lentement, et ceux transcrits sur ce téléphone.
    private val slowed = mutableStateMapOf<String, Boolean>()
    private val transcripts = mutableStateMapOf<String, ShownTranscript>()

    fun isPlaying(m: ChatMessage) = playing == m.id

    fun play(m: ChatMessage) {
        val path = m.mediaPath ?: return
        val bytes = store.media[path]
        if (bytes == null) {
            waiting = m
            store.loadMedia(path)
            return
        }
        waiting = null
        playing = m.id
        player.play(bytes, audioType(path), if (slowed[m.id] == true) SLOW_SPEED else 1f) {
            if (playing == m.id) playing = null
        }
    }

    fun stopPlaying() {
        player.stop()
        playing = null
    }

    /** Écouter moins vite, lire ce qui est dit. */
    fun tools(m: ChatMessage, languages: ChatLanguages) = VoiceTools(
        slow = slowed[m.id] == true,
        onSlow = {
            slowed[m.id] = slowed[m.id] != true
            if (playing == m.id) {
                player.stop()
                play(m)
            }
        },
        transcript = transcripts[m.id],
        languages = listOf(languages.theirs, languages.mine),
        onTranscribe = { transcribe(m, it) },
    )

    private fun transcribe(m: ChatMessage, language: String) {
        val path = m.mediaPath
        val transcriber = VoiceTranscription.transcriber
        if (path == null || transcriber == null || transcripts[m.id]?.result == VoiceTranscript.Working) return
        transcripts[m.id] = ShownTranscript(language, VoiceTranscript.Working)
        scope.launch {
            val audio = store.mediaBytes(path)
            val result = if (audio == null) {
                VoiceTranscript.Nothing
            } else {
                transcriber.transcribe(audio, path.substringAfterLast('.'), language)
            }
            transcripts[m.id] = ShownTranscript(language, result)
        }
    }

    fun startRecording() {
        state.error = null
        stopPlaying()
        scope.launch {
            if (recorder.start()) recordingSince = Clock.System.now() else state.error = Res.string.mic_denied_voice
        }
    }

    fun stopRecording(send: Boolean) {
        val since = recordingSince ?: return
        recordingSince = null
        if (!send) {
            recorder.cancel()
            return
        }
        scope.launch {
            val clip = recorder.stop()
            val length = Clock.System.now() - since
            if (clip == null || length < ShortestVoice) {
                state.error = Res.string.voice_too_short
            } else {
                store.sendVoice(clip, length.inWholeMilliseconds, replyTo = state.replyingTo?.id)
                state.replyTo(null)
            }
        }
    }
}

@Composable
internal fun rememberChatVoice(store: ChatStore, state: ChatScreenState): ChatVoice {
    val recorder = rememberVoiceRecorder()
    val player = rememberVoicePlayer()
    val scope = rememberCoroutineScope()
    val voice = remember(store, state, recorder, player) { ChatVoice(store, state, recorder, player, scope) }

    // Le vocal demandé arrive : on le lit.
    val waiting = voice.waiting
    val loaded = waiting?.mediaPath?.let { store.media[it] != null }
    LaunchedEffect(loaded) {
        if (waiting != null && loaded == true) voice.play(waiting)
    }
    return voice
}
