@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import app.kiko.data.ConversationStatus
import app.kiko.data.MessageKind
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.chats_empty_message
import app.kiko.resources.chats_empty_title
import app.kiko.resources.chats_find_partner
import app.kiko.resources.chats_load_failed
import app.kiko.resources.chats_loading
import app.kiko.resources.chats_new
import app.kiko.resources.chats_no_match
import app.kiko.resources.chats_nothing_here
import app.kiko.resources.chats_offline_list
import app.kiko.resources.chats_pending_line
import app.kiko.resources.chats_pending_section
import app.kiko.resources.chats_streak_before_midnight
import app.kiko.resources.common_retry
import app.kiko.resources.common_search
import app.kiko.resources.tab_chats
import app.kiko.ui.components.KikoCircleButton
import app.kiko.ui.components.KikoConversationRow
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoFilterChips
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoPullToRefresh
import app.kiko.ui.components.KikoScrollable
import app.kiko.ui.components.KikoSearchField
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoSkeletonRows
import app.kiko.ui.theme.Kiko
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource

/**
 * Liste des discussions de l'onglet Discussions : recherche, filtres, demandes reçues et demandes en attente.
 */
@Suppress("CyclomaticComplexMethod") // une branche par état de la liste
@Composable
internal fun ChatList(
    store: ChatStore,
    contentPadding: PaddingValues,
    onFindPartners: () -> Unit,
    /** Sur tablette, la discussion ouverte à côté de la liste. */
    selectedId: String? = null,
) {
    var query by remember { mutableStateOf("") }
    val found = rememberMessageSearch(store, query)
    var filter by remember { mutableStateOf(ChatFilter.All) }
    val zone = remember { TimeZone.currentSystemDefault() }
    val now = Clock.System.now()
    val all = store.conversations
    val requests = remember(all) { all.count { it.isIncomingRequest } }
    val unread = remember(all) { all.count { it.unread > 0 } }

    val names = ChatFilter.entries.associateWith { stringResource(it.label) }
    fun labelOf(f: ChatFilter) = when (f) {
        ChatFilter.Unread -> if (unread > 0) "${names.getValue(f)} $unread" else names.getValue(f)
        ChatFilter.Requests -> if (requests > 0) "${names.getValue(f)} $requests" else names.getValue(f)
        else -> names.getValue(f)
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.tab_chats),
                style = Kiko.type.title,
                color = Kiko.colors.ink,
                modifier = Modifier.weight(1f),
            )
            KikoCircleButton(
                icon = KikoIcons.Pencil,
                contentDescription = stringResource(Res.string.chats_new),
                onClick = onFindPartners,
            )
        }
        if (store.offline && all.isNotEmpty()) {
            Text(
                stringResource(Res.string.chats_offline_list),
                style = Kiko.type.captionStrong,
                color = Kiko.colors.mid,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        KikoSearchField(
            query,
            { query = it },
            Modifier.fillMaxWidth(),
            placeholder = stringResource(Res.string.common_search),
        )
        val chips = if (filter == ChatFilter.Requests) ChatFilter.chips + ChatFilter.Requests else ChatFilter.chips
        KikoFilterChips(
            options = chips.map(::labelOf),
            selected = labelOf(filter),
            onSelect = { label -> filter = chips.first { labelOf(it) == label } },
            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
        )
        KikoPullToRefresh(store.refreshing, store::pullToRefresh, Modifier.weight(1f).fillMaxWidth()) {
            when {
                store.loading && all.isEmpty() ->
                    KikoSkeletonRows(stringResource(Res.string.chats_loading), Modifier.padding(top = 4.dp))
                store.error != null && all.isEmpty() -> KikoScrollable {
                    KikoEmptyState(
                        title = stringResource(Res.string.chats_load_failed),
                        message = store.error.orEmpty(),
                        action = stringResource(Res.string.common_retry),
                        onAction = store::reload,
                    )
                }
                all.isEmpty() -> KikoScrollable {
                    KikoEmptyState(
                        title = stringResource(Res.string.chats_empty_title),
                        message = stringResource(Res.string.chats_empty_message),
                        action = stringResource(Res.string.chats_find_partner),
                        onAction = onFindPartners,
                    )
                }
                else -> {
                    val (shown, pending) = remember(all, filter, query) {
                        val matching = all.filtered(filter, query)
                        val pendingApart = filter == ChatFilter.All
                        val main = if (pendingApart) matching.filterNot { it.isOutgoingRequest } else matching
                        val outgoing = if (pendingApart) matching.filter { it.isOutgoingRequest } else emptyList()
                        main to outgoing
                    }
                    val incoming = remember(all) { all.filter { it.isIncomingRequest } }
                    val beforeMidnight = stringResource(Res.string.chats_streak_before_midnight)
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
                        if (filter == ChatFilter.All && requests > 0 && query.isBlank()) {
                            item(key = "requests") {
                                RequestsCard(incoming) { filter = ChatFilter.Requests }
                            }
                        }
                        items(shown, key = { it.id }) { conv ->
                            val icon = when (conv.lastMessageKind) {
                                MessageKind.Voice -> KikoIcons.Mic
                                MessageKind.Photo -> KikoIcons.Photo
                                MessageKind.Correction -> KikoIcons.Pencil
                                MessageKind.CallProposal -> KikoIcons.Phone
                                MessageKind.Text -> null
                            }
                            KikoConversationRow(
                                name = conv.partnerName,
                                preview = conv.listPreview(now, zone).text(),
                                time = listTime(conv.lastActivity, now, zone),
                                unread = conv.unread,
                                verified = conv.partnerVerified,
                                online = conv.partnerLastSeen?.let { now - it < 5.minutes } ?: false,
                                streak = if (conv.status == ConversationStatus.Accepted) conv.streak else 0,
                                streakWarning = beforeMidnight.takeIf { conv.streakInDanger },
                                avatarPath = conv.partnerAvatarPath,
                                flagCode = conv.partnerNativeLanguage,
                                previewIcon = icon,
                                sentByMe = conv.lastMessageMine,
                                modifier = selectedRow(conv.id == selectedId),
                                onClick = { if (conv.id != selectedId) store.openConversation(conv.id) },
                            )
                        }
                        if (pending.isNotEmpty()) {
                            item(key = "pending-label") {
                                KikoSectionLabel(
                                    stringResource(Res.string.chats_pending_section),
                                    Modifier.padding(top = 18.dp, bottom = 4.dp),
                                )
                            }
                            items(pending, key = { it.id }) { conv ->
                                KikoConversationRow(
                                    name = conv.partnerName,
                                    preview = stringResource(
                                        Res.string.chats_pending_line,
                                        listTime(conv.lastActivity, now, zone),
                                    ),
                                    time = "",
                                    verified = conv.partnerVerified,
                                    avatarPath = conv.partnerAvatarPath,
                                    modifier = selectedRow(conv.id == selectedId).alpha(PENDING_ALPHA),
                                    onClick = { if (conv.id != selectedId) store.openConversation(conv.id) },
                                )
                            }
                        }
                        foundMessages(found, all, store.myId, now, zone) {
                            store.openConversation(it.conversationId, it)
                        }
                        if (shown.isEmpty() && pending.isEmpty() && !found.active) {
                            item(key = "empty") {
                                KikoEmptyState(
                                    title = stringResource(Res.string.chats_nothing_here),
                                    message = stringResource(Res.string.chats_no_match),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val PENDING_ALPHA = 0.6f

/** Le fond de la discussion ouverte ; il dépasse un peu la ligne, pour ne pas coller à la photo. */
@Composable
private fun selectedRow(selected: Boolean): Modifier {
    if (!selected) return Modifier
    val color = Kiko.colors.primaryLight
    return Modifier.drawBehind {
        val margin = 10.dp.toPx()
        drawRoundRect(
            color,
            topLeft = Offset(-margin, 0f),
            size = Size(size.width + 2 * margin, size.height),
            cornerRadius = CornerRadius(16.dp.toPx()),
        )
    }
}
