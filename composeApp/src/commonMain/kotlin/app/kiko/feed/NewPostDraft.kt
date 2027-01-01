@file:OptIn(ExperimentalTime::class)

package app.kiko.feed

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import app.kiko.chats.MediaFile
import app.kiko.data.FeedService
import app.kiko.data.NewPost
import app.kiko.data.PostKind
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.media.VoicePlayer
import app.kiko.media.VoiceRecorder
import app.kiko.media.rememberVoicePlayer
import app.kiko.media.rememberVoiceRecorder
import app.kiko.resources.Res
import app.kiko.resources.photo_invalid
import app.kiko.resources.post_mic_denied
import app.kiko.resources.voice_too_short
import app.kiko.ui.components.guarded
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

internal const val MAX_BODY = 2000

/** La publication en cours d'écriture : son texte, sa photo ou son vocal, et ses réglages. */
@Stable
internal class NewPostDraft(
    private val recorder: VoiceRecorder,
    private val player: VoicePlayer,
    private val scope: CoroutineScope,
) {
    var body by mutableStateOf("")
        private set
    var photo by mutableStateOf<MediaFile?>(null)
        private set
    var voice by mutableStateOf<MediaFile?>(null)
        private set
    var voiceSeconds by mutableStateOf(0)
        private set
    var playing by mutableStateOf(false)
        private set

    /** L'enregistreur est ouvert, et depuis quand il enregistre. */
    var recorderOpen by mutableStateOf(false)
        private set
    var recordingSince by mutableStateOf<Instant?>(null)
        private set

    var showOnProfile by mutableStateOf(true)
    var allowCorrections by mutableStateOf(true)
    var partnersOnly by mutableStateOf(false)
    var error by mutableStateOf<UiText?>(null)
        private set
    private var busy by mutableStateOf(false)

    private val kind
        get() = when {
            photo != null -> PostKind.Photo
            voice != null -> PostKind.Voice
            else -> PostKind.Text
        }
    val hasMedia get() = kind != PostKind.Text
    val ready get() = !busy && recordingSince == null && (body.isNotBlank() || hasMedia)

    fun write(text: String) {
        body = text.take(MAX_BODY)
    }

    /** Une photo remplace le vocal ; [file] null : ce n'est pas une image utilisable. */
    fun attach(file: MediaFile?) {
        if (file == null) {
            error = UiText.Res(Res.string.photo_invalid, emptyList())
            return
        }
        clearVoice()
        photo = file
        error = null
    }

    fun removePhoto() {
        photo = null
    }

    /** Ouvre l'enregistreur à la place de la photo, ou retire le vocal. */
    fun toggleRecorder() {
        if (recorderOpen || voice != null) {
            clearVoice()
        } else {
            photo = null
            recorderOpen = true
        }
    }

    fun clearVoice() {
        recorder.cancel()
        player.stop()
        recordingSince = null
        voice = null
        voiceSeconds = 0
        playing = false
        recorderOpen = false
    }

    fun toggleRecording() {
        val since = recordingSince
        // Sans attendre : un second toucher voit déjà le nouvel état.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            if (since == null) startRecording() else keepRecording(since)
        }
    }

    private suspend fun startRecording() {
        error = null
        photo = null
        voice = null
        if (recorder.start()) {
            recordingSince = Clock.System.now()
        } else {
            error = UiText.Res(Res.string.post_mic_denied, emptyList())
        }
    }

    private suspend fun keepRecording(since: Instant) {
        recordingSince = null
        val clip = recorder.stop()
        val seconds = (Clock.System.now() - since).inWholeSeconds.toInt()
        if (clip == null || seconds < 1) {
            error = UiText.Res(Res.string.voice_too_short, emptyList())
        } else {
            voice = clip
            voiceSeconds = seconds
            recorderOpen = false
        }
    }

    fun togglePlaying() {
        val clip = voice ?: return
        if (playing) {
            player.stop()
            playing = false
        } else {
            playing = true
            player.play(clip.bytes, clip.contentType) { playing = false }
        }
    }

    /** Vrai si la publication est partie. */
    suspend fun publish(feed: FeedService, language: String, prompt: String?): Boolean {
        val media = photo ?: voice
        val post = NewPost(
            language = language,
            kind = kind,
            body = body.trim(),
            media = media?.bytes,
            mediaType = media?.contentType,
            mediaExtension = media?.extension,
            voiceSeconds = if (kind == PostKind.Voice) voiceSeconds else null,
            prompt = prompt,
            showOnProfile = showOnProfile,
            allowCorrections = allowCorrections,
            partnersOnly = partnersOnly,
        )
        busy = true
        error = null
        val id = guarded({ error = it }) { feed.publish(post) }
        busy = false
        return id != null
    }
}

/** Quitter l'écran coupe l'enregistrement et la lecture. */
@Composable
internal fun rememberNewPostDraft(): NewPostDraft {
    val recorder = rememberVoiceRecorder()
    val player = rememberVoicePlayer()
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) {
        onDispose {
            recorder.cancel()
            player.stop()
        }
    }
    return remember(recorder, player) { NewPostDraft(recorder, player, scope) }
}
