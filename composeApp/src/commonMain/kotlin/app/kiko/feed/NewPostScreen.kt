@file:OptIn(ExperimentalTime::class)

package app.kiko.feed

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kiko.Languages
import app.kiko.LocalAppConfig
import app.kiko.chats.MediaFile
import app.kiko.data.FeedService
import app.kiko.data.NewPost
import app.kiko.data.PostKind
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.media.prepareImage
import app.kiko.media.rememberVoicePlayer
import app.kiko.media.rememberVoiceRecorder
import app.kiko.partners.countryFlag
import app.kiko.resources.Res
import app.kiko.resources.common_cancel
import app.kiko.resources.common_photo
import app.kiko.resources.photo_invalid
import app.kiko.resources.post_allow_corrections
import app.kiko.resources.post_allow_corrections_detail
import app.kiko.resources.post_caption
import app.kiko.resources.post_kind_photo
import app.kiko.resources.post_kind_voice
import app.kiko.resources.post_mic_denied
import app.kiko.resources.post_partners_only
import app.kiko.resources.post_publish
import app.kiko.resources.post_record
import app.kiko.resources.post_record_hint
import app.kiko.resources.post_record_stop
import app.kiko.resources.post_show_on_profile
import app.kiko.resources.post_show_on_profile_detail
import app.kiko.resources.post_text_placeholder
import app.kiko.resources.post_title
import app.kiko.resources.voice_too_short
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoCircleButton
import app.kiko.ui.components.KikoErrorText
import app.kiko.ui.components.KikoFullScreen
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoSwitch
import app.kiko.ui.components.breathing
import app.kiko.ui.components.clockDuration
import app.kiko.ui.components.guarded
import app.kiko.ui.components.relief
import app.kiko.ui.components.rememberDecodedBitmap
import app.kiko.ui.theme.Kiko
import app.kiko.ui.theme.KikoDepth
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Écran Nouvelle publication : entre-deux équilibré entre un compositeur unifié fluide
 * (grande carte d'écriture avec Photo/Vocal en un clic, sans onglets rigides) et les réglages
 * structurés et lisibles de Ziko dans une carte groupée dessous.
 */
@Suppress("CyclomaticComplexMethod")
@Composable
internal fun NewPostScreen(
    feed: FeedService,
    language: String,
    prompt: String?,
    onClose: () -> Unit,
    onPublished: () -> Unit,
    authorName: String = "",
) {
    val c = Kiko.colors
    val scope = rememberCoroutineScope()
    var body by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<MediaFile?>(null) }
    var voice by remember { mutableStateOf<MediaFile?>(null) }
    var voiceSeconds by remember { mutableStateOf(0) }
    var showVoiceRecorder by remember { mutableStateOf(false) }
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

    val kind =
        when {
            photo != null -> PostKind.Photo
            voice != null -> PostKind.Voice
            else -> PostKind.Text
        }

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
                    if (prepared == null) {
                        error = UiText.Res(Res.string.photo_invalid, emptyList())
                    } else {
                        recorder.cancel()
                        player.stop()
                        recordingSince = null
                        showVoiceRecorder = false
                        voice = null
                        playing = false
                        photo = prepared
                        error = null
                    }
                }
            }
        }

    fun clearVoice() {
        recorder.cancel()
        player.stop()
        recordingSince = null
        voice = null
        voiceSeconds = 0
        playing = false
        showVoiceRecorder = false
    }

    fun toggleRecording() {
        val since = recordingSince
        if (since == null) {
            scope.launch {
                error = null
                photo = null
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
                    showVoiceRecorder = false
                }
            }
        }
    }

    val ready = !busy && recordingSince == null && (body.isNotBlank() || photo != null || voice != null)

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

    val langInfo = Languages.byCode(language)
    val langFlag = countryFlag(if (language == "id") "ID" else language.uppercase())
    val langBadge = "$langFlag ${langInfo?.displayName() ?: language.uppercase()}"

    KikoBackHandler(onBack = onClose)

    KikoFullScreen {
        Column(
            Modifier
                .fillMaxSize()
                .background(c.paper)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // En-tête clair : fermer circulaire · titre · bouton Publier primaire
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                KikoCircleButton(
                    icon = KikoIcons.Close,
                    contentDescription = stringResource(Res.string.common_cancel),
                    onClick = onClose,
                )
                Text(
                    stringResource(Res.string.post_title),
                    style = Kiko.type.name,
                    color = c.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                KikoButton(
                    text = stringResource(Res.string.post_publish),
                    onClick = ::publish,
                    enabled = ready,
                    size = KikoButtonSize.Small,
                    keepCase = true,
                )
            }

            HorizontalDivider(color = c.hair, thickness = 0.75.dp)

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Question du jour si on y répond
                prompt?.let { q ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.primaryLight)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(3.dp).height(26.dp).clip(CircleShape).background(c.primary))
                        Text(q, style = Kiko.type.captionStrong, color = c.primaryDark)
                    }
                }

                // Carte principale d'écriture : avatar, langue, texte, média et barre Photo/Vocal intégrée.
                KikoCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                KikoAvatar(authorName.ifBlank { "Z" }, size = 36.dp)
                                if (authorName.isNotBlank()) {
                                    Text(
                                        authorName,
                                        style = Kiko.type.bodyStrong,
                                        color = c.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    langBadge,
                                    style = Kiko.type.micro.copy(fontWeight = FontWeight.SemiBold),
                                    color = c.mid,
                                    modifier =
                                        Modifier
                                            .clip(CircleShape)
                                            .background(c.tint)
                                            .padding(horizontal = 9.dp, vertical = 3.dp),
                                )
                            }

                            val placeholder =
                                stringResource(
                                    if (photo != null || voice != null) {
                                        Res.string.post_caption
                                    } else {
                                        Res.string.post_text_placeholder
                                    },
                                )
                            Box(Modifier.fillMaxWidth().heightIn(min = 112.dp)) {
                                if (body.isEmpty()) {
                                    Text(
                                        placeholder,
                                        style = Kiko.type.body.copy(fontSize = 16.5.sp, lineHeight = 23.sp),
                                        color = c.soft,
                                    )
                                }
                                BasicTextField(
                                    value = body,
                                    onValueChange = { body = it.take(MAX_BODY) },
                                    textStyle =
                                        Kiko.type.body.copy(fontSize = 16.5.sp, lineHeight = 23.sp, color = c.ink),
                                    cursorBrush = SolidColor(c.primary),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 112.dp),
                                )
                            }

                            // Aperçu photo attachée
                            photo?.let { attached ->
                                val bitmap = rememberDecodedBitmap(attached.bytes)
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(4f / 3f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(c.tint)
                                        .border(0.75.dp, c.hair, RoundedCornerShape(16.dp))
                                        .clickable(role = Role.Button) { pickPhoto.launch() },
                                ) {
                                    bitmap?.let {
                                        Image(
                                            it,
                                            stringResource(Res.string.common_photo),
                                            Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                        )
                                    }
                                    Box(
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(10.dp)
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.65f))
                                            .clickable(role = Role.Button) { photo = null },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(KikoIcons.Close, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            // Aperçu vocal enregistré
                            voice?.let { clip ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    VoiceRow(
                                        seconds = voiceSeconds,
                                        playing = playing,
                                        onToggle = {
                                            if (playing) {
                                                player.stop()
                                                playing = false
                                            } else {
                                                playing = true
                                                player.play(clip.bytes, clip.contentType) { playing = false }
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    Box(
                                        Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(c.tint)
                                            .clickable(role = Role.Button, onClick = ::clearVoice),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(KikoIcons.Close, null, tint = c.mid, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }

                            // Enregistreur vocal en ligne
                            if (showVoiceRecorder && voice == null) {
                                VoiceRecorderCard(
                                    recording = recordingSince != null,
                                    seconds = if (recordingSince != null) elapsed else voiceSeconds,
                                    onToggle = ::toggleRecording,
                                    onClose = ::clearVoice,
                                )
                            }
                        }

                        HorizontalDivider(color = c.hair, thickness = 0.75.dp)

                        // Barre de pièces jointes intégrée au bas de la carte
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (LocalAppConfig.current.switches.photos) {
                                AttachPill(
                                    icon = KikoIcons.Photo,
                                    label = stringResource(Res.string.post_kind_photo),
                                    active = photo != null,
                                    onClick = { pickPhoto.launch() },
                                )
                            }
                            AttachPill(
                                icon = KikoIcons.Mic,
                                label = stringResource(Res.string.post_kind_voice),
                                active = showVoiceRecorder || voice != null,
                                onClick = {
                                    if (showVoiceRecorder || voice != null) {
                                        clearVoice()
                                    } else {
                                        photo = null
                                        showVoiceRecorder = true
                                    }
                                },
                            )
                            Spacer(Modifier.weight(1f))
                            if (body.isNotEmpty()) {
                                val remaining = MAX_BODY - body.length
                                Text(
                                    if (remaining <= 200) "$remaining" else "${body.length}/$MAX_BODY",
                                    style = Kiko.type.micro.copy(fontWeight = FontWeight.SemiBold),
                                    color =
                                        when {
                                            remaining <= 50 -> c.error
                                            remaining <= 200 -> c.primary
                                            else -> c.soft
                                        },
                                    modifier = Modifier.padding(end = 4.dp),
                                )
                            }
                        }
                    }
                }

                error?.let { KikoErrorText(it.text()) }

                // Carte groupée d'options : lisible, structurée et compacte
                KikoCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                        PostOptionRow(
                            title = stringResource(Res.string.post_allow_corrections),
                            detail = stringResource(Res.string.post_allow_corrections_detail),
                            checked = allowCorrections,
                            onChange = { allowCorrections = it },
                        )
                        HorizontalDivider(color = c.hair, thickness = 0.75.dp)
                        PostOptionRow(
                            title = stringResource(Res.string.post_partners_only),
                            detail = null,
                            checked = partnersOnly,
                            onChange = { partnersOnly = it },
                        )
                        HorizontalDivider(color = c.hair, thickness = 0.75.dp)
                        PostOptionRow(
                            title = stringResource(Res.string.post_show_on_profile),
                            detail = stringResource(Res.string.post_show_on_profile_detail),
                            checked = showOnProfile,
                            onChange = { showOnProfile = it },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val c = Kiko.colors
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (active) c.primaryLight else c.tint)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = if (active) c.primary else c.mid, modifier = Modifier.size(16.dp))
        Text(
            label,
            style = Kiko.type.captionStrong,
            color = if (active) c.primaryDark else c.ink,
            maxLines = 1,
        )
    }
}

@Composable
private fun PostOptionRow(
    title: String,
    detail: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val c = Kiko.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onChange(!checked) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = Kiko.type.bodyStrong, color = c.ink)
            if (detail != null) {
                Text(detail, style = Kiko.type.micro, color = c.mid)
            }
        }
        KikoSwitch(checked = checked)
    }
}

@Composable
private fun VoiceRecorderCard(
    recording: Boolean,
    seconds: Int,
    onToggle: () -> Unit,
    onClose: () -> Unit,
) {
    val c = Kiko.colors
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .relief(shape, c.primaryFill, c.primaryEdge, KikoDepth.large)
            .background(c.primaryFill, shape)
            .padding(horizontal = 16.dp, vertical = 18.dp),
    ) {
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.22f))
                .clickable(role = Role.Button, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(KikoIcons.Close, null, tint = Color.White, modifier = Modifier.size(15.dp))
        }
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RecordingWave(seconds.toFloat() / WAVE_SECONDS, live = recording)
            Text(clockDuration(seconds), style = Kiko.type.name, color = Color.White)
            val halo = if (recording) breathing(HALO_MIN, HALO_MAX, HALO_MS).value else HALO_MIN
            Box(
                Modifier
                    .size(72.dp)
                    .background(Color.White.copy(alpha = halo), CircleShape)
                    .padding(7.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(
                        role = Role.Button,
                        onClickLabel =
                            stringResource(
                                if (recording) Res.string.post_record_stop else Res.string.post_record,
                            ),
                        onClick = onToggle,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (recording) {
                    Box(Modifier.size(22.dp).background(c.error, RoundedCornerShape(6.dp)))
                } else {
                    Icon(KikoIcons.Mic, null, tint = c.primary, modifier = Modifier.size(28.dp))
                }
            }
            Text(
                stringResource(Res.string.post_record_hint),
                style = Kiko.type.caption,
                color = Color.White.copy(alpha = 0.92f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

private const val MAX_BODY = 2000

/** L'onde se remplit en une minute. */
private const val WAVE_SECONDS = 60f

/**
 * Les barres de l'onde : pleines jusqu'à [progress], pâles ensuite. En direct ([live]),
 * la barre qui se remplit bat pour montrer que le micro écoute.
 */
@Composable
private fun RecordingWave(progress: Float, live: Boolean) {
    val filled = (WaveHeights.size * progress.coerceIn(0f, 1f)).toInt()
    val beat = if (live) breathing(LIVE_MIN, 1f, LIVE_MS) else null
    Row(
        Modifier.fillMaxWidth().height(46.dp),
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
