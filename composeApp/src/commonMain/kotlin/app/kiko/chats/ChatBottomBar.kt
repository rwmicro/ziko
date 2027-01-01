@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.LocalAppConfig
import app.kiko.data.ChatMessage
import app.kiko.data.LocalToneTranslate
import app.kiko.data.MessageKind
import app.kiko.data.correction
import app.kiko.data.voice
import app.kiko.i18n.text
import app.kiko.media.prepareImage
import app.kiko.resources.Res
import app.kiko.resources.chat_input_short
import app.kiko.resources.chat_offline
import app.kiko.resources.chat_request_read_note
import app.kiko.resources.chat_request_waiting
import app.kiko.resources.common_accept
import app.kiko.resources.common_block
import app.kiko.resources.common_confirm_block
import app.kiko.resources.common_refuse
import app.kiko.resources.common_report
import app.kiko.resources.photo_invalid
import app.kiko.resources.you
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoChatInput
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascotNote
import app.kiko.ui.components.KikoRecordingBar
import app.kiko.ui.theme.Kiko
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val KEPT_NOTE_MS = 6_000L

/** Un vocal dure deux minutes au plus : ensuite il part tout seul. */
private val LongestVoice = 2.minutes

/** Le bas d'une discussion : les avertissements, puis la saisie ou ce qui la remplace. */
@Composable
internal fun ChatBottomBar(scene: ChatScene) {
    val state = scene.state
    val target = state.correcting
    // Ici et pas dans la saisie : une traduction en cours finit même si la saisie laisse sa place.
    val scope = rememberCoroutineScope()
    val pickPhotos = rememberPhotoPicker(scene, scope)
    Column(
        Modifier
            .fillMaxWidth()
            .background(Kiko.colors.paper)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            ),
    ) {
        ChatNotices(scene)
        when {
            target != null -> CorrectionActions(scene, target)
            scene.conv.isIncomingRequest -> RequestActions(scene)
            scene.conv.isOutgoingRequest -> KikoMascotNote(
                stringResource(Res.string.chat_request_waiting, scene.conv.partnerName),
                Modifier.padding(16.dp),
            )
            scene.voice.recordingSince != null -> Recording(scene.voice)
            else -> Composer(scene, scope, pickPhotos)
        }
    }
}

/** Hors ligne, erreur, message gardé, message auquel je réponds. */
@Composable
private fun ChatNotices(scene: ChatScene) {
    val state = scene.state
    if (scene.store.offline) {
        Text(
            stringResource(Res.string.chat_offline),
            style = Kiko.type.captionStrong,
            color = Kiko.colors.mid,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
    (state.error?.let { stringResource(it) } ?: scene.store.chatError)?.let {
        Text(
            it,
            style = Kiko.type.captionStrong,
            color = Kiko.colors.error,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { state.error = null }
                .padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
    state.justKept?.let { m ->
        LaunchedEffect(m.id) {
            delay(KEPT_NOTE_MS)
            state.justKept = null
        }
        KeptNote(
            onWords = if (m.kind == MessageKind.Text && !scene.isMine(m)) {
                {
                    state.justKept = null
                    state.sheet = ChatSheet.Message(m)
                }
            } else {
                null
            },
        )
    }
    state.replyingTo?.let { m ->
        ReplyBar(
            if (scene.isMine(m)) stringResource(Res.string.you) else scene.conv.partnerName,
            m.snippet(scene.clock.now, scene.clock.zone).text(),
        ) { state.replyTo(null) }
    }
}

@Composable
private fun CorrectionActions(scene: ChatScene, target: ChatMessage) {
    val state = scene.state
    val corrected = state.correction.text
    KikoBackHandler { state.stopCorrecting() }
    CorrectingBar(
        canSend = corrected.isNotBlank() && corrected.trim() != target.body.trim(),
        onCancel = state::stopCorrecting,
        onExplain = { state.sheet = ChatSheet.Correct(target, corrected) },
        onSend = {
            scene.store.sendCorrection(target, corrected, note = null, tags = emptyList())
            state.stopCorrecting()
        },
    )
}

/** Une demande reçue : accepter, refuser, bloquer ou signaler. */
@Composable
private fun RequestActions(scene: ChatScene) {
    val store = scene.store
    var confirmBlock by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        KikoMascotNote(stringResource(Res.string.chat_request_read_note, scene.conv.partnerName))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KikoButton(
                stringResource(Res.string.common_refuse),
                { store.respond(false) },
                Modifier.weight(1f),
                style = KikoButtonStyle.White,
                enabled = !store.busy,
            )
            KikoButton(
                stringResource(Res.string.common_accept),
                { store.respond(true) },
                Modifier.weight(1f),
                enabled = !store.busy,
            )
        }
        Row(
            Modifier.align(Alignment.CenterHorizontally),
            horizontalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            KikoLinkButton(
                stringResource(if (confirmBlock) Res.string.common_confirm_block else Res.string.common_block),
                { if (confirmBlock) store.block() else confirmBlock = true },
                color = Kiko.colors.error,
            )
            KikoLinkButton(
                stringResource(Res.string.common_report),
                { scene.state.sheet = ChatSheet.Report() },
                color = Kiko.colors.error,
            )
        }
    }
}

@Composable
private fun Recording(voice: ChatVoice) {
    var elapsed by remember { mutableStateOf("0:00") }
    LaunchedEffect(voice.recordingSince) {
        val since = voice.recordingSince ?: return@LaunchedEffect
        do {
            val length = Clock.System.now() - since
            elapsed = voiceDuration(length.inWholeMilliseconds)
            delay(250)
        } while (length < LongestVoice)
        voice.stopRecording(send = true)
    }
    KikoRecordingBar(
        elapsed,
        onCancel = { voice.stopRecording(send = false) },
        onSend = { voice.stopRecording(send = true) },
    )
}

@Composable
private fun Composer(scene: ChatScene, scope: CoroutineScope, pickPhotos: (() -> Unit)?) {
    val state = scene.state
    val toneService = LocalToneTranslate.current
    // Le logo de traduction : les réglages de traduction de ce chat.
    val openHelp: (() -> Unit)? =
        if (toneService != null && scene.accepted) ({ state.sheet = ChatSheet.WriteHelp }) else null
    KikoChatInput(
        value = state.draft,
        onValueChange = {
            state.write(it)
            scene.store.onDraftChanged(state.draft)
        },
        // Tout de suite, sans attendre l'image suivante : un double toucher n'envoie qu'une fois.
        onSend = { scope.launch(start = CoroutineStart.UNDISPATCHED) { state.send(scene.store, toneService) } },
        placeholder = stringResource(Res.string.chat_input_short),
        onHelp = openHelp,
        onHelpLongPress = openHelp,
        helpBusy = state.translating,
        onVoice = scene.voice::startRecording,
        onAttach = pickPhotos,
    )
}

/** Choisir des photos et les envoyer ; null : les photos sont fermées. */
@Composable
private fun rememberPhotoPicker(scene: ChatScene, scope: CoroutineScope): (() -> Unit)? {
    val state = scene.state
    val launcher = rememberFilePickerLauncher(
        type = FileKitType.Image,
        mode = FileKitMode.Multiple(),
    ) { files ->
        if (!files.isNullOrEmpty()) {
            scope.launch {
                var anyFailed = false
                files.forEach { file ->
                    val photo = prepareImage(file)
                    if (photo == null) anyFailed = true else scene.store.sendPhoto(photo)
                }
                if (anyFailed) state.error = Res.string.photo_invalid
            }
        }
    }
    if (!LocalAppConfig.current.switches.photos) return null
    return {
        state.error = null
        launcher.launch()
    }
}
