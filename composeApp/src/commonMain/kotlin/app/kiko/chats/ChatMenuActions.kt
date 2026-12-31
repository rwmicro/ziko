@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import app.kiko.data.ChatMessage
import app.kiko.data.LocalThreeRegisters
import app.kiko.data.correction
import app.kiko.data.voice
import kotlin.time.ExperimentalTime

/** Le menu du message appuyé longuement, et ce que fait chaque choix. */
@Composable
internal fun BoxScope.ChatMessageMenu(scene: ChatScene, menu: MessageMenuState) {
    val target = menu.target ?: return
    val store = scene.store
    // Relu à chaque fois : le message a pu changer pendant que le menu est ouvert.
    val m = store.message(target.message.id)?.takeUnless { it.deleted }
    if (m == null) {
        LaunchedEffect(Unit) { menu.closed() }
        return
    }
    @Suppress("DEPRECATION") // LocalClipboard demande un ClipEntry propre à chaque plateforme.
    val clipboard = LocalClipboardManager.current
    val mine = scene.isMine(m)
    MessageMenu(
        menu = menu,
        target = target.copy(message = m),
        mine = mine,
        actions = messageActions(
            m,
            MenuContext(
                mine = mine,
                accepted = scene.accepted,
                canEdit = scene.accepted && m.canStillEdit(store.myId, scene.clock.now),
                kept = store.isKept(m.id),
                canTranslate = scene.translations.available,
                canRegisters = LocalThreeRegisters.current != null,
            ),
        ),
        reaction = m.reactions[store.myId],
        onReact = if (scene.accepted && m.sent) {
            {
                menu.close()
                store.react(m, it)
            }
        } else {
            null
        },
    ) { action ->
        menu.close()
        runAction(scene, action, m) { clipboard.setText(AnnotatedString(it)) }
    }
}

@Suppress("CyclomaticComplexMethod") // une ligne par action du menu
private fun runAction(scene: ChatScene, action: MessageAction, m: ChatMessage, onCopy: (String) -> Unit) {
    val store = scene.store
    val state = scene.state
    when (action) {
        MessageAction.Retry -> store.retry(m)
        MessageAction.Reply -> state.replyTo(m)
        MessageAction.Copy -> onCopy(m.correction()?.corrected ?: m.body)
        MessageAction.Keep -> {
            store.toggleKept(m)
            state.justKept = m
        }
        MessageAction.Unkeep -> store.toggleKept(m)
        MessageAction.Edit -> state.sheet = ChatSheet.Edit(m)
        MessageAction.Delete -> {
            if (state.replyingTo?.id == m.id) state.replyTo(null)
            store.delete(m)
        }
        MessageAction.Translate -> translate(scene, m)
        MessageAction.Correct -> state.startCorrecting(m)
        MessageAction.Words -> state.sheet = ChatSheet.Message(m)
        MessageAction.Report -> state.sheet = ChatSheet.Report(m)
        MessageAction.Registers -> state.sheet = ChatSheet.ThreeRegisters(m.body, null, m.id)
        MessageAction.Repeat -> {
            scene.voice.stopPlaying()
            m.mediaPath?.let(store::loadMedia)
            state.sheet = ChatSheet.Repeat(m)
        }
    }
}

private fun translate(scene: ChatScene, m: ChatMessage) {
    val mine = scene.isMine(m)
    val original = m.originalText ?: scene.state.originals[m.id]
    val (myLanguage, theirLanguage) = scene.languages
    if (mine && original != null) {
        scene.translations.toggleOriginal(m.textKey, original)
    } else {
        scene.translations.toggle(m.textKey, m.body, theirLanguage, myLanguage, orReverse = mine)
    }
}
