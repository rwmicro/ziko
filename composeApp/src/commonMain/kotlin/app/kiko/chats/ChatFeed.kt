@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import app.kiko.data.ChatMessage
import app.kiko.data.Conversation
import app.kiko.data.LocalThreeRegisters
import app.kiko.data.MessageKind
import app.kiko.data.correction
import app.kiko.data.voice
import app.kiko.device.LocalReducedMotion
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.chat_intro_new
import app.kiko.resources.chat_intro_verified
import app.kiko.resources.chat_intro_wants_to_talk
import app.kiko.resources.msg_reply
import app.kiko.resources.msg_reply_unknown
import app.kiko.resources.you
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoDayLabel
import app.kiko.ui.components.KikoTypingIndicator
import app.kiko.ui.theme.Kiko
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Le fil d'une discussion : les jours, les messages, et « … est en train d'écrire ». */
@Composable
internal fun ChatFeed(scene: ChatScene, menu: MessageMenuState, modifier: Modifier = Modifier) {
    val store = scene.store
    val zone = scene.clock.zone
    val days = remember(store.messages, zone) {
        groupByDay(store.messages, zone).map { (day, msgs) -> day to groupChatItems(msgs) }
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    FollowConversation(store, days.map { it.second }, listState)
    KeepCorrectionVisible(scene.state.correcting?.id, listState)

    LazyColumn(
        modifier,
        state = listState,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "intro") { if (scene.conv.isIncomingRequest) RequestIntro(scene.conv) }
        days.forEach { (day, feedItems) ->
            item(key = "day-$day") { KikoDayLabel(dayLabel(day, scene.clock.today), Modifier.padding(vertical = 8.dp)) }
            items(feedItems, key = { it.key }) { item ->
                when (item) {
                    is ChatFeedItem.PhotoGroup -> PhotoGroupItem(
                        store = store,
                        messages = item.messages,
                        zone = zone,
                        readUpTo = store.partnerReadUpTo,
                        menu = menu,
                    )
                    is ChatFeedItem.Single -> FeedMessage(scene, item.message, menu) { id ->
                        store.focusOn(id)
                        feedIndexOf(days.map { it.second }, id)?.let {
                            scope.launch { listState.scrollToItem(it) }
                        }
                    }
                }
            }
        }
        if (store.partnerTyping) {
            item(key = "typing") { KikoTypingIndicator(scene.conv.partnerName, Modifier.padding(top = 4.dp)) }
        }
    }
}

/** Rester en bas de la conversation quand un message arrive, ou quand l'autre écrit. */
@Composable
private fun FollowConversation(store: ChatStore, days: List<List<ChatFeedItem>>, listState: LazyListState) {
    val itemCount = days.sumOf { it.size + 1 } + 1 + if (store.partnerTyping) 1 else 0
    val still = LocalReducedMotion.current
    var landed by remember(store.focusId) { mutableStateOf(false) }
    LaunchedEffect(store.messages.size, store.partnerTyping, store.focusId, store.focusPending) {
        val focus = store.focusId
        val last = (itemCount - 1).coerceAtLeast(0)
        when {
            store.messages.isEmpty() -> Unit
            // Venu de la recherche : on s'arrête sur le message, et on n'en bouge plus tout seul.
            focus != null -> if (!landed) {
                feedIndexOf(days, focus)?.let { listState.scrollToItem(it) }
                landed = !store.focusPending
            }
            still -> listState.scrollToItem(last)
            else -> listState.animateScrollToItem(last)
        }
    }
    // Appareil tourné, plié, ou clavier ouvert : qui lisait la fin de la conversation y reste.
    val lastItem by rememberUpdatedState((itemCount - 1).coerceAtLeast(0))
    LaunchedEffect(listState) {
        var size = listState.layoutInfo.viewportSize
        var atEnd = false
        snapshotFlow { listState.layoutInfo.viewportSize to listState.canScrollForward }.collect { (shown, more) ->
            if (shown == size) atEnd = !more else if (atEnd && more) listState.scrollToItem(lastItem)
            size = shown
        }
    }
}

/** La bulle qu'on corrige grandit avec la phrase : elle reste entière au-dessus de la barre. */
@Composable
private fun KeepCorrectionVisible(id: String?, listState: LazyListState) {
    LaunchedEffect(id) {
        if (id == null) return@LaunchedEffect
        fun bubble() = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
        // Seulement quand une taille change : on peut remonter relire la conversation.
        snapshotFlow { bubble()?.size to listState.layoutInfo.viewportSize }.collect {
            val hidden = bubble()?.let { it.offset + it.size - listState.layoutInfo.viewportEndOffset } ?: 0
            if (hidden > 0) listState.scrollBy(hidden.toFloat())
        }
    }
}

/** En tête d'une demande reçue : qui veut me parler. */
@Composable
private fun RequestIntro(conv: Conversation) {
    KikoCard(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Text(
            stringResource(Res.string.chat_intro_wants_to_talk, conv.partnerName),
            style = Kiko.type.bodyStrong,
            color = Kiko.colors.ink,
        )
        Text(
            stringResource(if (conv.partnerVerified) Res.string.chat_intro_verified else Res.string.chat_intro_new),
            style = Kiko.type.micro,
            color = Kiko.colors.mid,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Un message du fil, ou sa bulle à corriger. */
@Composable
private fun FeedMessage(scene: ChatScene, m: ChatMessage, menu: MessageMenuState, onQuote: (String) -> Unit) {
    val state = scene.state
    if (m.id == state.correcting?.id) {
        CorrectingBubble(state.correction, state::correct)
        return
    }
    val store = scene.store
    val clock = scene.clock
    // Modifié : l'ancien texte d'origine et l'ancienne traduction ne valent plus.
    val translatedFrom = if (m.kind == MessageKind.Text && !m.edited) {
        m.originalText ?: state.originals.getOrPut(m.id) { TranslatedOriginals.get(m.id) }
    } else {
        null
    }
    val focused = Modifier.background(Kiko.colors.primary.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
    MessageItem(
        modifier = if (m.id == store.focusId) focused else Modifier,
        store = store,
        conv = scene.conv,
        m = m,
        zone = clock.zone,
        partnerZone = clock.partnerZone ?: clock.zone,
        now = clock.now,
        readUpTo = store.partnerReadUpTo,
        playing = scene.voice.isPlaying(m),
        onPlay = { if (scene.voice.isPlaying(m)) scene.voice.stopPlaying() else scene.voice.play(m) },
        menu = menu,
        quote = quoteOf(scene, m, onQuote),
        onReply = if (scene.accepted && m.sent && !m.deleted) ({ state.replyTo(m) }) else null,
        translation = scene.translations[m.textKey],
        translatedFrom = translatedFrom,
        onToggleTranslation = toggleTranslation(scene, m, translatedFrom),
        voice = scene.voice.tools(m, scene.languages),
        onCallNow = scene.callNow,
        onThreeRegisters = if (LocalThreeRegisters.current != null) {
            { phrase, correction, anchorId ->
                state.sheet = ChatSheet.ThreeRegisters(phrase, correction, anchorId)
            }
        } else {
            null
        },
    )
}

/**
 * Double toucher sur une bulle : la traduction, puis l'original. Mon message traduit montre ce que j'avais écrit ;
 * le sien porte la mention « Traduit » et se traduit comme d'habitude.
 */
private fun toggleTranslation(scene: ChatScene, m: ChatMessage, translatedFrom: String?): (() -> Unit)? {
    val mine = scene.isMine(m)
    val original = translatedFrom?.takeIf { mine }
    val (myLanguage, theirLanguage) = scene.languages
    return when {
        original != null -> ({ scene.translations.toggleOriginal(m.textKey, original) })
        scene.translations.available && m.kind == MessageKind.Text -> ({
            scene.translations.toggle(m.textKey, m.body, theirLanguage, myLanguage, orReverse = mine)
        })
        else -> null
    }
}

/** Le message que [m] cite, s'il répond à un autre (une correction ou un appel accepté le montrent déjà). */
@Composable
private fun quoteOf(scene: ChatScene, m: ChatMessage, onOpen: (String) -> Unit): Quote? {
    val id = m.replyToId?.takeIf { m.kind == MessageKind.Text || m.kind == MessageKind.Voice } ?: return null
    val cited = scene.store.message(id)
    return if (cited == null) {
        Quote(stringResource(Res.string.msg_reply), stringResource(Res.string.msg_reply_unknown), onClick = null)
    } else {
        Quote(
            author = if (scene.isMine(cited)) stringResource(Res.string.you) else scene.conv.partnerName,
            text = cited.snippet(scene.clock.now, scene.clock.zone).text(),
            onClick = { onOpen(id) },
        )
    }
}
