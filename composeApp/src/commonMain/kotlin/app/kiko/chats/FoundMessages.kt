@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kiko.data.ChatMessage
import app.kiko.data.Conversation
import app.kiko.i18n.UiText
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.common_loading
import app.kiko.resources.kept_empty_message
import app.kiko.resources.kept_empty_title
import app.kiko.resources.search_messages
import app.kiko.resources.search_messages_none
import app.kiko.ui.components.KikoConversationRow
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource

/** Les messages qui contiennent la recherche ; [messages] est null tant que le serveur n'a pas répondu. */
@Immutable
internal data class FoundMessages(
    val active: Boolean = false,
    val messages: List<ChatMessage>? = null,
    val error: UiText? = null,
)

/** Cherche dans les messages dès deux lettres, une fois la frappe finie. */
@Composable
internal fun rememberMessageSearch(store: ChatStore, query: String): FoundMessages {
    val wanted = query.trim()
    var found by remember { mutableStateOf(FoundMessages()) }
    LaunchedEffect(wanted) {
        if (wanted.length < MIN_QUERY) {
            found = FoundMessages()
            return@LaunchedEffect
        }
        found = FoundMessages(active = true)
        delay(TYPING_PAUSE)
        var error: UiText? = null
        val list = guarded({ error = it }) { store.search(wanted) }
        found = FoundMessages(active = true, messages = list, error = error)
    }
    return found
}

/** La section « Messages », sous les discussions dont le nom correspond. */
@Suppress("LongParameterList") // ce que montre une ligne, sans objet intermédiaire
internal fun LazyListScope.foundMessages(
    found: FoundMessages,
    conversations: List<Conversation>,
    myId: String?,
    now: Instant,
    zone: TimeZone,
    onOpen: (ChatMessage) -> Unit,
) {
    if (!found.active) return
    item(key = "found-label") {
        KikoSectionLabel(stringResource(Res.string.search_messages), Modifier.padding(top = 18.dp, bottom = 4.dp))
    }
    val byId = conversations.associateBy { it.id }
    val shown = found.messages.orEmpty().filter { it.conversationId in byId }
    if (shown.isEmpty()) {
        item(key = "found-none") {
            Text(
                when {
                    found.error != null -> found.error.text()
                    found.messages == null -> stringResource(Res.string.common_loading)
                    else -> stringResource(Res.string.search_messages_none)
                },
                style = Kiko.type.caption,
                color = Kiko.colors.mid,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
    }
    messageRows(shown, byId, myId, now, zone, onOpen)
}

/** Les messages que je garde : un toucher rouvre la discussion à cet endroit. */
@Suppress("LongParameterList") // ce que montre une ligne, sans objet intermédiaire
internal fun LazyListScope.keptMessages(
    kept: List<ChatMessage>,
    query: String,
    conversations: List<Conversation>,
    myId: String?,
    now: Instant,
    zone: TimeZone,
    onOpen: (ChatMessage) -> Unit,
) {
    val byId = conversations.associateBy { it.id }
    val wanted = query.trim()
    val shown = kept.filter { it.conversationId in byId && it.body.contains(wanted, ignoreCase = true) }
    if (shown.isEmpty()) {
        item(key = "kept-empty") {
            KikoEmptyState(
                title = stringResource(Res.string.kept_empty_title),
                message = stringResource(Res.string.kept_empty_message),
            )
        }
    }
    messageRows(shown, byId, myId, now, zone, onOpen)
}

@Suppress("LongParameterList") // ce que montre une ligne, sans objet intermédiaire
private fun LazyListScope.messageRows(
    shown: List<ChatMessage>,
    byId: Map<String, Conversation>,
    myId: String?,
    now: Instant,
    zone: TimeZone,
    onOpen: (ChatMessage) -> Unit,
) {
    items(shown, key = { "found-${it.id}" }) { m ->
        val conv = byId.getValue(m.conversationId)
        KikoConversationRow(
            name = conv.partnerName,
            preview = m.snippet(now, zone).text(),
            time = listTime(m.createdAt, now, zone),
            verified = conv.partnerVerified,
            avatarPath = conv.partnerAvatarPath,
            sentByMe = m.senderId == myId,
            onClick = { onOpen(m) },
        )
    }
}

private const val MIN_QUERY = 2
private val TYPING_PAUSE = 300.milliseconds
