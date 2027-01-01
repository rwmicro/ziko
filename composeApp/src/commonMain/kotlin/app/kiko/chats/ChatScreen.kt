@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.kiko.calls.Calls
import app.kiko.calls.rememberStartCall
import app.kiko.data.ChatBackground
import app.kiko.data.Conversation
import app.kiko.data.ConversationStatus
import app.kiko.data.LearnService
import app.kiko.data.voice
import app.kiko.feed.rememberTranslator
import app.kiko.i18n.uiLanguage
import app.kiko.partners.localClock
import app.kiko.resources.Res
import app.kiko.resources.chat_typing
import app.kiko.resources.common_online
import app.kiko.resources.time_at
import app.kiko.ui.components.KikoChatHeader
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource

/** Une conversation : demande à accepter, demande en attente, ou chat ouvert. */
@Composable
internal fun ChatScreen(
    store: ChatStore,
    learn: LearnService,
    conv: Conversation,
    onBack: (() -> Unit)?,
    onProfile: (() -> Unit)? = null,
) {
    val state = remember(conv.id) { ChatScreenState(conv.id) }
    // « Pratiquer » une note : sa phrase arrive dans la saisie, après ce qui était déjà écrit.
    LaunchedEffect(conv.id, store.suggestedDraft) {
        val (target, phrase) = store.suggestedDraft ?: return@LaunchedEffect
        if (target == conv.id) state.write("${state.draft} $phrase".trim())
        store.draftShown()
    }

    // Appel tout de suite (LiveKit) : le micro, et la caméra en vidéo, puis ça sonne chez l'autre.
    val startCall = rememberStartCall(conv) { state.error = it }
    val canCall = conv.status == ConversationStatus.Accepted && Calls.controller.supported

    // Traduire à la demande : de la langue de l'autre (celle que j'apprends ici) vers la mienne.
    val translator = rememberTranslator()
    val scope = rememberCoroutineScope()
    val myLanguage = uiLanguage()
    val scene = ChatScene(
        store = store,
        conv = conv,
        state = state,
        voice = rememberChatVoice(store, state),
        clock = rememberChatClock(conv.partnerTimeZone),
        languages = ChatLanguages(
            mine = myLanguage,
            theirs = conv.partnerNativeLanguage ?: if (myLanguage == "fr") "id" else "fr",
        ),
        translator = translator,
        translations = remember(conv.id, translator) { ChatTranslations(translator, scope) },
        callNow = if (canCall) {
            {
                state.sheet = null
                startCall(false)
            }
        } else {
            null
        },
    )
    val menu = rememberMessageMenu()
    val background = if (scene.accepted) conv.background else ChatBackground.DoodleSand

    Box(Modifier.fillMaxSize().background(Kiko.colors.paper)) {
        Column(Modifier.fillMaxSize()) {
            ChatHeader(
                scene,
                background,
                onBack = onBack,
                onVideoCall = if (canCall) ({ startCall(true) }) else null,
                onProfile = onProfile,
            )
            // Le petit mot de la semaine quand l'échange penche d'un côté.
            if (scene.accepted) BalanceNudgeCard(conv.id, onProposeCall = { state.sheet = ChatSheet.Call })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                ChatBackdrop(background, scene.clock.period, Modifier.matchParentSize())
                ChatFeed(scene, menu, Modifier.fillMaxSize())
            }
            ChatBottomBar(scene)
        }
        ChatMessageMenu(scene, menu)
        ChatScreenSheets(scene, learn)
    }
}

/** L'heure, remise à jour toutes les trente secondes. */
@Composable
private fun rememberChatClock(partnerTimeZone: String): ChatClock {
    val zone = remember { TimeZone.currentSystemDefault() }
    val partnerZone = remember(partnerTimeZone) { runCatching { TimeZone.of(partnerTimeZone) }.getOrNull() }
    var now by remember { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = Clock.System.now()
        }
    }
    return ChatClock(now, zone, partnerZone)
}

@Composable
private fun ChatHeader(
    scene: ChatScene,
    background: ChatBackground,
    onBack: (() -> Unit)?,
    onVideoCall: (() -> Unit)?,
    onProfile: (() -> Unit)?,
) {
    val conv = scene.conv
    val state = scene.state
    val clock = scene.clock
    val online = conv.partnerLastSeen?.let { clock.now - it < 5.minutes } ?: false
    val theirClock = localClock(conv.partnerTimeZone, clock.now)
    KikoChatHeader(
        name = conv.partnerName,
        status = if (scene.store.partnerTyping) {
            stringResource(Res.string.chat_typing, conv.partnerName) + "…"
        } else {
            listOfNotNull(
                if (online) stringResource(Res.string.common_online) else null,
                theirClock?.let { stringResource(Res.string.time_at, it.time, conv.partnerName) },
            ).joinToString(" · ").ifEmpty { " " }
        },
        verified = conv.partnerVerified,
        online = online,
        onBack = onBack,
        onCall = if (scene.accepted) ({ state.sheet = ChatSheet.Call }) else null,
        onVideoCall = onVideoCall,
        onMore = { state.sheet = ChatSheet.More },
        onProfile = onProfile,
        avatarPath = conv.partnerAvatarPath,
        sky = background.headerBrush(clock.period),
        onDark = background.headerOnDark(clock.period),
        modifier = Modifier.windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        ),
    )
}
