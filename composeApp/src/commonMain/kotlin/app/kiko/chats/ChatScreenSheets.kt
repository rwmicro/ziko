@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import app.kiko.data.ChatMessage
import app.kiko.data.ComposeTranslateSettings
import app.kiko.data.LearnService
import app.kiko.data.LocalGoldenSlot
import app.kiko.data.LocalThreeRegisters
import app.kiko.data.LocalToneTranslate
import app.kiko.data.MessageKind
import app.kiko.data.RegisterContextMessage
import app.kiko.data.ThreeRegistersRequest
import app.kiko.data.WordSource
import app.kiko.data.WritingTone
import app.kiko.i18n.text
import app.kiko.learn.MAX_EXAMPLE
import app.kiko.i18n.uiLanguage
import app.kiko.resources.Res
import app.kiko.resources.common_loading
import app.kiko.resources.repeat_title
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.theme.Kiko
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import org.jetbrains.compose.resources.stringResource

/** Combien de messages avant la phrase aident à trouver le bon registre. */
private const val REGISTER_CONTEXT = 6

/** La feuille ouverte par-dessus la discussion, s'il y en a une. */
@Composable
internal fun BoxScope.ChatScreenSheets(scene: ChatScene, learn: LearnService) {
    val open = scene.state.sheet ?: return
    if (open == ChatSheet.Call) {
        CallSheet(scene)
    } else {
        SheetOverlay(onDismiss = { scene.state.sheet = null }) { OpenSheet(scene, learn, open) }
    }
}

@Composable
private fun CallSheet(scene: ChatScene) {
    val state = scene.state
    val clock = scene.clock
    val goldenSlot = LocalGoldenSlot.current
    WhenToTalkSheet(
        name = scene.conv.partnerName,
        now = clock.now,
        mine = clock.zone,
        theirs = clock.partnerZone ?: clock.zone,
        onCallNow = scene.callNow,
        onSend = { at, minutes ->
            scene.store.proposeCall(at, minutes)
            state.sheet = null
        },
        onCancel = { state.sheet = null },
        partnerId = scene.conv.partnerId,
        uiLanguage = scene.languages.mine,
        goldenService = goldenSlot,
        onEditAvailability = if (goldenSlot != null) ({ state.sheet = ChatSheet.Availability }) else null,
    )
}

@Composable
private fun OpenSheet(scene: ChatScene, learn: LearnService, open: ChatSheet) {
    val state = scene.state
    val close = { state.sheet = null }
    when (open) {
        ChatSheet.Call -> Unit
        ChatSheet.More -> MoreSheet(
            name = scene.conv.partnerName,
            background = if (scene.accepted) scene.conv.background else null,
            onBackground = { state.sheet = ChatSheet.Background },
            onReport = { state.sheet = ChatSheet.Report() },
            onBlock = {
                state.sheet = null
                scene.store.block()
            },
        )
        ChatSheet.Background -> BackgroundSheet(
            name = scene.conv.partnerName,
            current = scene.conv.background,
            period = scene.clock.period,
            busy = scene.store.busy,
            onApply = {
                scene.store.setBackground(it)
                state.sheet = null
            },
            onCancel = close,
        )
        is ChatSheet.Report -> ReportMessage(scene, open.message)
        ChatSheet.Availability -> MyAvailability(scene)
        is ChatSheet.Message -> UnderstandMessage(scene, learn, open.message)
        ChatSheet.WriteHelp -> if (LocalToneTranslate.current != null) TranslateSettings(scene)
        is ChatSheet.Repeat -> RepeatVoice(scene, open.message)
        is ChatSheet.Edit -> EditMessageSheet(
            text = open.message.body,
            maxLength = MAX_DRAFT,
            onSave = {
                scene.store.editMessage(open.message, it)
                state.sheet = null
            },
        )
        is ChatSheet.Correct -> CorrectSheet(
            message = open.message,
            name = scene.conv.partnerName,
            draft = open.draft,
            onSend = { corrected, note, tags ->
                scene.store.sendCorrection(open.message, corrected, note, tags)
                state.stopCorrecting()
                state.sheet = null
            },
            onCancel = close,
        )
        is ChatSheet.ThreeRegisters -> Registers(scene, open)
    }
}

/** Mes horaires, puis retour à la proposition d'appel. */
@Composable
private fun MyAvailability(scene: ChatScene) {
    AvailabilitySheet(
        service = LocalGoldenSlot.current ?: return,
        timeZone = scene.clock.zone,
        uiLanguage = scene.languages.mine,
        onSaved = { scene.state.sheet = ChatSheet.Call },
        onClose = { scene.state.sheet = ChatSheet.Call },
    )
}

/** Signaler la personne, ou [message]. */
@Composable
private fun ReportMessage(scene: ChatScene, message: ChatMessage?) {
    val name = scene.conv.partnerName
    ReportSheet(
        name = name,
        busy = scene.store.busy,
        quote = message?.let { Quote(name, it.snippet(scene.clock.now, scene.clock.zone).text(), null) },
        onSend = { reason, details, block ->
            scene.store.report(reason, details, block, message?.id)
            scene.state.sheet = null
        },
        onCancel = { scene.state.sheet = null },
    )
}

/** Comprendre un message de l'autre, et ranger ses mots dans le carnet. */
@Composable
private fun UnderstandMessage(scene: ChatScene, learn: LearnService, m: ChatMessage) {
    val state = scene.state
    val (myLanguage, theirLanguage) = scene.languages
    MessageSheet(
        text = m.body,
        from = theirLanguage,
        to = myLanguage,
        translator = scene.translator,
        onAddWord = { term, meaning ->
            learn.addWord(
                term,
                theirLanguage,
                meaning,
                example = m.body.take(MAX_EXAMPLE),
                source = WordSource.Chat,
                sourceName = scene.conv.partnerName,
            )
        },
        onTranslate = if (scene.translations.available) {
            {
                scene.translations.toggle(m.textKey, m.body, theirLanguage, myLanguage)
                state.sheet = null
            }
        } else {
            null
        },
        onCorrect = if (scene.accepted) ({ state.startCorrecting(m) }) else null,
        onCancel = { state.sheet = null },
    )
}

/** Traduire mes messages avant de les envoyer : la langue et le ton. */
@Composable
private fun TranslateSettings(scene: ChatScene) {
    val state = scene.state
    val (myLanguage, theirLanguage) = scene.languages
    ComposeTranslateSheet(
        initial = state.translateSettings ?: ComposeTranslateSettings(theirLanguage, WritingTone.Everyday),
        enabled = state.translateSettings != null,
        suggestedLanguages = listOf(theirLanguage, myLanguage),
        onSave = { settings ->
            state.saveTranslateSettings(settings)
            state.sheet = null
        },
    )
}

/** Écouter et répéter un vocal de l'autre, une fois le son arrivé. */
@Composable
private fun RepeatVoice(scene: ChatScene, m: ChatMessage) {
    val path = m.mediaPath.orEmpty()
    val bytes = scene.store.media[path]
    if (bytes == null) {
        KikoSheet(stringResource(Res.string.repeat_title)) {
            Text(stringResource(Res.string.common_loading), style = Kiko.type.caption, color = Kiko.colors.mid)
        }
        return
    }
    RepeatSheet(
        name = scene.conv.partnerName,
        original = bytes,
        originalPath = path,
        onSend = { clip, ms ->
            scene.store.sendVoice(clip, ms)
            scene.state.sheet = null
        },
        onClose = { scene.state.sheet = null },
    )
}

/** Trois façons de le dire, avec les derniers messages pour contexte. */
@Composable
private fun Registers(scene: ChatScene, open: ChatSheet.ThreeRegisters) {
    val service = LocalThreeRegisters.current ?: return
    val state = scene.state
    val messages = scene.store.messages
    val anchor = messages.indexOfFirst { it.id == open.anchorId }
    val context = (if (anchor > 0) messages.subList(0, anchor) else messages)
        .filter { it.kind == MessageKind.Text && it.body.isNotBlank() }
        .takeLast(REGISTER_CONTEXT)
        .map { RegisterContextMessage(if (scene.isMine(it)) "Moi" else scene.conv.partnerName, it.body) }
    val cacheKey = "${open.phrase}|${open.nativeCorrection.orEmpty()}"
    ThreeRegistersSheet(
        request = ThreeRegistersRequest(
            learnedLanguage = scene.languages.theirs,
            uiLanguage = scene.languages.mine,
            phrase = open.phrase,
            nativeCorrection = open.nativeCorrection,
            context = context,
        ),
        service = service,
        cached = state.registers[cacheKey],
        onCached = { state.registers[cacheKey] = it },
        onClose = { state.sheet = null },
    )
}
