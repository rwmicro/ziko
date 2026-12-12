@file:OptIn(ExperimentalTime::class)

package app.kiko.feed

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kiko.chats.MediaFile
import app.kiko.data.FeedService
import app.kiko.data.NewPost
import app.kiko.data.PostKind
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.media.prepareImage
import app.kiko.media.rememberVoicePlayer
import app.kiko.media.rememberVoiceRecorder
import app.kiko.resources.Res
import app.kiko.resources.common_cancel
import app.kiko.resources.common_photo
import app.kiko.resources.photo_invalid
import app.kiko.resources.post_allow_corrections
import app.kiko.resources.post_allow_corrections_detail
import app.kiko.resources.post_caption
import app.kiko.resources.post_kind_photo
import app.kiko.resources.post_kind_text
import app.kiko.resources.post_kind_voice
import app.kiko.resources.post_mic_denied
import app.kiko.resources.post_partners_only
import app.kiko.resources.post_photo_pick
import app.kiko.resources.post_publish
import app.kiko.resources.post_record
import app.kiko.resources.post_record_hint
import app.kiko.resources.post_record_stop
import app.kiko.resources.post_show_on_profile
import app.kiko.resources.post_show_on_profile_detail
import app.kiko.resources.post_text_placeholder
import app.kiko.resources.post_title
import app.kiko.resources.voice_too_short
import app.kiko.ui.components.KikoDivider
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoScrollColumn
import app.kiko.ui.components.KikoSegmentedControl
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.components.KikoToggleRow
import app.kiko.ui.components.breathing
import app.kiko.ui.components.clockDuration
import app.kiko.ui.components.guarded
import app.kiko.ui.components.relief
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.KikoDepth
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

/**
 * Nouvelle publication (maquette 33) : une photo, un vocal ou un texte, dans la langue apprise.
 * [prompt] : la question du jour à laquelle on répond.
 */
@Suppress("CyclomaticComplexMethod") // photo, vocal ou texte : une branche par sorte de publication
@Composable
internal fun NewPostScreen(
    feed: FeedService,
    language: String,
    prompt: String?,
    onClose: () -> Unit,
    onPublished: () -> Unit,
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf(PostKind.Text) }
    var body by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<MediaFile?>(null) }
    var voice by remember { mutableStateOf<MediaFile?>(null) }
    var voiceSeconds by remember { mutableStateOf(0) }
    var recordingSince by remember { mutableStateOf<Instant?>(null) }
    var elapsed by remember { mutableStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var showOnProfile by remember { mutableStateOf(true) }
    var allowCorrections by remember { mutableStateOf(true) }
    var partnersOnly by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiText?>(null) }
    val recorder = rememberVoiceRecorder()
    val player = rememberVoicePlayer()

    DisposableEffect(Unit) {
        onDispose {
            recorder.cancel()
            player.stop()
        }
    }
    LaunchedEffect(recordingSince) {
        val since = recordingSince ?: return@LaunchedEffect
        while (true) {
            elapsed = (Clock.System.now() - since).inWholeSeconds.toInt()
            delay(250)
        }
    }

    val pickPhoto =
        rememberFilePickerLauncher(type = FileKitType.Image) { file ->
            if (file != null) {
                scope.launch {
                    val prepared = prepareImage(file)
                    if (prepared ==
                        null
                    ) {
                        error = UiText.Res(Res.string.photo_invalid, emptyList())
                    } else {
                        photo = prepared
                    }
                }
            }
        }

    fun toggleRecording() {
        val since = recordingSince
        if (since == null) {
            scope.launch {
                error = null
                voice = null
                if (recorder.start()) {
                    recordingSince = Clock.System.now()
                    elapsed = 0
                } else {
                    error = UiText.Res(Res.string.post_mic_denied, emptyList())
                }
            }
        } else {
            recordingSince = null
            scope.launch {
                val clip = recorder.stop()
                val seconds = (Clock.System.now() - since).inWholeSeconds.toInt()
                if (clip == null || seconds < 1) {
                    error = UiText.Res(Res.string.voice_too_short, emptyList())
                } else {
                    voice = clip
                    voiceSeconds = seconds
                }
            }
        }
    }

    val ready =
        !busy &&
            recordingSince == null &&
            when (kind) {
                PostKind.Text -> body.isNotBlank()
                PostKind.Photo -> photo != null
                PostKind.Voice -> voice != null
            }

    fun publish() {
        val media =
            when (kind) {
                PostKind.Photo -> photo
                PostKind.Voice -> voice
                PostKind.Text -> null
            }
        busy = true
        error = null
        scope.launch {
            val id =
                guarded({ error = it }) {
                    feed.publish(
                        NewPost(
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
                        ),
                    )
                }
            busy = false
            if (id != null) onPublished()
        }
    }

    KikoFullScreen {
        Column(Modifier.fillMaxSize()) {
            PostHeader(ready = ready, onCancel = onClose, onPublish = ::publish)
            KikoScrollColumn(Modifier.weight(1f)) {
                val labels =
                    listOf(
                        PostKind.Photo to stringResource(Res.string.post_kind_photo),
                        PostKind.Voice to stringResource(Res.string.post_kind_voice),
                        PostKind.Text to stringResource(Res.string.post_kind_text),
                    )
                KikoSegmentedControl(
                    options = labels.map { it.second },
                    selected = labels.first { it.first == kind }.second,
                    onSelect = { label -> kind = labels.first { it.second == label }.first },
                    icons = labels.associate { (k, label) -> label to k.icon },
                )
                prompt?.let {
                    Text(it, style = Kiko.type.bodyStrong, color = c.primaryDark)
                }
                when (kind) {
                    PostKind.Photo -> {
                        val bitmap =
                            remember(
                                photo,
                            ) { photo?.bytes?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() } }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(22.dp))
                                .background(c.tint)
                                .clickable(role = Role.Button) { pickPhoto.launch() },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (bitmap != null) {
                                Image(
                                    bitmap,
                                    stringResource(Res.string.common_photo),
                                    Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(KikoIcons.Photo, null, tint = c.mid, modifier = Modifier.size(36.dp))
                                    Text(
                                        stringResource(Res.string.post_photo_pick),
                                        style = Kiko.type.captionStrong,
                                        color = c.mid,
                                    )
                                }
                            }
                        }
                    }
                    PostKind.Voice -> {
                        val recording = recordingSince != null
                        val seconds = if (recording) elapsed else voiceSeconds
                        // Maquette 33 : la carte rouge, l'onde qui se remplit, le minuteur et le gros bouton blanc.
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .relief(RoundedCornerShape(26.dp), c.primaryFill, c.primaryEdge, KikoDepth.large)
                                .background(c.primaryFill, RoundedCornerShape(26.dp))
                                .padding(horizontal = 18.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            RecordingWave(seconds.toFloat() / WAVE_SECONDS, live = recording)
                            Text(clockDuration(seconds), style = Kiko.type.title, color = Color.White)
                            // Le halo du bouton respire pendant l'enregistrement.
                            val halo = if (recording) breathing(HALO_MIN, HALO_MAX, HALO_MS).value else HALO_MIN
                            Box(
                                Modifier
                                    .size(84.dp)
                                    .background(Color.White.copy(alpha = halo), CircleShape)
                                    .padding(8.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .clickable(
                                        role = Role.Button,
                                        onClickLabel =
                                            stringResource(
                                                if (recording) Res.string.post_record_stop else Res.string.post_record,
                                            ),
                                        onClick = ::toggleRecording,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (recording) {
                                    Box(Modifier.size(26.dp).background(c.error, RoundedCornerShape(7.dp)))
                                } else {
                                    Icon(KikoIcons.Mic, null, tint = c.primary, modifier = Modifier.size(32.dp))
                                }
                            }
                            Text(
                                stringResource(Res.string.post_record_hint),
                                style = Kiko.type.caption,
                                color = Color.White.copy(alpha = 0.92f),
                                textAlign = TextAlign.Center,
                            )
                        }
                        voice?.let { clip ->
                            VoiceRow(voiceSeconds, playing, onToggle = {
                                if (playing) {
                                    player.stop()
                                    playing = false
                                } else {
                                    playing = true
                                    player.play(clip.bytes, clip.contentType) { playing = false }
                                }
                            })
                        }
                    }
                    PostKind.Text -> Unit
                }
                KikoTextField(
                    body,
                    { body = it.take(MAX_BODY) },
                    placeholder =
                        stringResource(
                            if (kind == PostKind.Text) Res.string.post_text_placeholder else Res.string.post_caption,
                        ),
                    singleLine = false,
                )
                error?.let { KikoErrorText(it.text()) }
                Column {
                    KikoToggleRow(
                        stringResource(Res.string.post_show_on_profile),
                        showOnProfile,
                        { showOnProfile = it },
                        detail = stringResource(Res.string.post_show_on_profile_detail),
                    )
                    KikoDivider()
                    KikoToggleRow(
                        stringResource(Res.string.post_allow_corrections),
                        allowCorrections,
                        { allowCorrections = it },
                        detail = stringResource(Res.string.post_allow_corrections_detail),
                    )
                    KikoDivider()
                    KikoToggleRow(stringResource(Res.string.post_partners_only), partnersOnly, { partnersOnly = it })
                }
            }
        }
    }
}

private const val MAX_BODY = 2000

/** L'onde se remplit en une minute. */
private const val WAVE_SECONDS = 60f

private val PostKind.icon: ImageVector
    get() = when (this) {
        PostKind.Photo -> KikoIcons.Photo
        PostKind.Voice -> KikoIcons.Voice
        PostKind.Text -> KikoIcons.Text
    }

/** « Annuler · Nouvelle publication · Publier », comme la maquette 33 : deux liens de part et d'autre du titre. */
@Composable
private fun PostHeader(ready: Boolean, onCancel: () -> Unit, onPublish: () -> Unit) {
    val c = Kiko.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.common_cancel),
            style = Kiko.type.body,
            color = c.ink,
            modifier = Modifier.clickable(role = Role.Button, onClick = onCancel).padding(12.dp),
        )
        Text(
            stringResource(Res.string.post_title),
            style = Kiko.type.bodyStrong,
            color = c.ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            stringResource(Res.string.post_publish),
            style = Kiko.type.bodyStrong,
            color = if (ready) c.primary else c.soft,
            modifier = Modifier.clickable(enabled = ready, role = Role.Button, onClick = onPublish).padding(12.dp),
        )
    }
}

/**
 * Les barres de l'onde : pleines jusqu'à [progress], pâles ensuite. En direct ([live]),
 * la barre qui se remplit bat pour montrer que le micro écoute.
 */
@Composable
private fun RecordingWave(progress: Float, live: Boolean) {
    val filled = (WaveHeights.size * progress.coerceIn(0f, 1f)).toInt()
    val beat = if (live) breathing(LIVE_MIN, 1f, LIVE_MS) else null
    Row(
        Modifier.fillMaxWidth().height(54.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WaveHeights.forEachIndexed { i, h ->
            Box(
                Modifier
                    .width(5.dp)
                    .fillMaxHeight(h)
                    .graphicsLayer { if (beat != null && i == filled) scaleY = beat.value }
                    .background(
                        Color.White.copy(alpha = if (i < filled || beat != null && i == filled) 1f else 0.45f),
                        CircleShape,
                    ),
            )
        }
    }
}

private const val HALO_MIN = 0.28f
private const val HALO_MAX = 0.5f
private const val HALO_MS = 700
private const val LIVE_MIN = 0.4f
private const val LIVE_MS = 320

private val WaveHeights =
    listOf(
        0.30f, 0.55f, 0.40f, 0.80f, 0.65f, 0.45f, 0.90f, 0.60f, 0.35f, 0.75f, 0.50f, 0.85f, 0.40f, 0.70f,
        0.30f, 0.55f, 0.45f, 0.65f, 0.35f, 0.50f, 0.30f, 0.45f, 0.35f, 0.50f, 0.40f, 0.30f, 0.45f, 0.35f,
    )
