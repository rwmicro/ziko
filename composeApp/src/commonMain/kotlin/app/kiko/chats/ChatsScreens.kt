@file:OptIn(
    ExperimentalTime::class,
    ExperimentalResourceApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.kiko.calls.Calls
import app.kiko.calls.rememberMicrophoneAccess
import app.kiko.data.ChatBackground
import app.kiko.data.ChatMessage
import app.kiko.data.Conversation
import app.kiko.data.ConversationStatus
import app.kiko.data.LearnService
import androidx.compose.runtime.mutableStateMapOf
import app.kiko.data.ComposeTranslateSettings
import app.kiko.data.LocalGoldenSlot
import app.kiko.data.LocalToneTranslate
import app.kiko.data.Post
import app.kiko.data.WritingTone
import app.kiko.data.LocalThreeRegisters
import app.kiko.data.MessageKind
import app.kiko.data.RegisterContextMessage
import app.kiko.data.ThreeRegistersRequest
import app.kiko.data.ThreeRegistersResult
import app.kiko.data.WordSource
import app.kiko.data.call
import app.kiko.data.correction
import app.kiko.data.voice
import app.kiko.feed.rememberTranslator
import app.kiko.i18n.text
import app.kiko.i18n.uiLanguage
import app.kiko.media.audioType
import app.kiko.media.prepareImage
import app.kiko.media.rememberVoicePlayer
import app.kiko.media.rememberVoiceRecorder
import app.kiko.partners.localClock
import app.kiko.resources.Res
import app.kiko.resources.translate_label
import app.kiko.resources.call_action
import app.kiko.resources.call_noted_both
import app.kiko.resources.call_planned
import app.kiko.resources.call_slot_detail
import app.kiko.resources.call_slot_past
import app.kiko.resources.call_they_propose
import app.kiko.resources.call_they_said_yes
import app.kiko.resources.call_waiting_for
import app.kiko.resources.call_works_for_me
import app.kiko.resources.call_you_propose
import app.kiko.resources.call_you_said_yes
import app.kiko.resources.chat_corrected_you
import app.kiko.resources.chat_input_short
import app.kiko.resources.chat_intro_new
import app.kiko.resources.chat_intro_verified
import app.kiko.resources.chat_intro_wants_to_talk
import app.kiko.resources.chat_offline
import app.kiko.resources.chat_request_read_note
import app.kiko.resources.chat_request_waiting
import app.kiko.resources.chat_thanks_sent
import app.kiko.resources.chat_you_corrected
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
import app.kiko.resources.chats_requests_many
import app.kiko.resources.chats_requests_one
import app.kiko.resources.chats_requests_two
import app.kiko.resources.chats_streak_before_midnight
import app.kiko.resources.common_accept
import app.kiko.resources.common_block
import app.kiko.resources.common_confirm_block
import app.kiko.resources.common_loading
import app.kiko.resources.common_online
import app.kiko.resources.common_refuse
import app.kiko.resources.common_report
import app.kiko.resources.common_retry
import app.kiko.resources.common_search
import app.kiko.resources.common_sending
import app.kiko.resources.filter_requests
import app.kiko.resources.mic_denied_call
import app.kiko.resources.mic_denied_voice
import app.kiko.resources.msg_failed
import app.kiko.resources.msg_queued
import app.kiko.resources.msg_sheet_title
import app.kiko.resources.msg_tap_retry
import app.kiko.resources.photo_invalid
import app.kiko.resources.post_translate_failed
import app.kiko.resources.photo_unreadable
import app.kiko.resources.registers_action
import app.kiko.resources.repeat_action
import app.kiko.resources.repeat_title
import app.kiko.resources.tab_chats
import app.kiko.resources.time_at
import app.kiko.resources.voice_too_short
import app.kiko.resources.you
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCallCard
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoChatHeader
import app.kiko.ui.components.KikoChatInput
import app.kiko.ui.components.KikoConversationRow
import app.kiko.ui.components.KikoCorrectionCard
import app.kiko.ui.components.KikoCountBadge
import app.kiko.ui.components.KikoDayLabel
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoFilterChips
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascotNote
import app.kiko.ui.components.KikoMessageBubble
import app.kiko.ui.components.KikoPhotoBubble
import app.kiko.ui.components.KikoRecordingBar
import app.kiko.ui.components.KikoSearchField
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.KikoTypingIndicator
import app.kiko.ui.components.KikoVoiceBubble
import app.kiko.ui.components.avatarImage
import app.kiko.ui.components.rememberPhoto
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import app.kiko.i18n.UiText
import app.kiko.ui.components.KikoFullScreen
import app.kiko.feed.ProfileActivity
import app.kiko.partners.PartnerProfile
import app.kiko.data.ProfileService
import app.kiko.data.FeedService
import app.kiko.data.PartnerService
import app.kiko.data.Partner
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

/** Onglet Discussions : la liste, ou la conversation ouverte. */
@Composable
fun ChatsTab(
    store: ChatStore,
    learn: LearnService,
    contentPadding: PaddingValues,
    onFindPartners: () -> Unit,
    bottomBar: @Composable () -> Unit = {},
    /** Pour ouvrir la fiche de la personne depuis l'en-tête ; null : l'en-tête ne s'ouvre pas. */
    partners: PartnerService? = null,
    feed: FeedService? = null,
    profile: ProfileService? = null,
    /** Ouvrir une publication de la fiche, avec ses commentaires. */
    onOpenPost: ((Post) -> Unit)? = null,
) {
    Box(Modifier.fillMaxSize()) {
        val open = store.open
        if (store.openId != null && open != null) {
            var shown by remember(open.id) { mutableStateOf<Partner?>(null) }
            var profileError by remember(open.id) { mutableStateOf<UiText?>(null) }
            val scope = rememberCoroutineScope()
            val card = shown
            // Le retour du téléphone : la fiche d'abord, puis la discussion vers la liste.
            KikoBackHandler { if (shown != null) shown = null else store.close() }
            if (card != null) {
                // La fiche par-dessus la discussion ; retour : on revient au chat.
                KikoFullScreen {
                    PartnerProfile(card, onBack = { shown = null }, onGreet = null) {
                        if (feed != null && profile != null) {
                            ProfileActivity(
                                feed,
                                profile,
                                card.id,
                                card.firstName,
                                Modifier.padding(top = 8.dp),
                                onOpenPost = onOpenPost,
                            )
                        }
                    }
                }
            } else {
                ChatScreen(
                    store,
                    learn,
                    open,
                    onProfile = partners?.let { svc ->
                        {
                            scope.launch {
                                profileError = null
                                shown = guarded({ profileError = it }) {
                                    svc.conversationPartner(open.id, open.partnerId, open.partnerName)
                                }
                            }
                        }
                    },
                )
                profileError?.let {
                    LaunchedEffect(it) {
                        delay(3000)
                        profileError = null
                    }
                    KikoToast(
                        it.text(),
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 20.dp, vertical = 90.dp)
                            .safeDrawingPadding(),
                    )
                }
            }
        } else {
            ChatList(store, contentPadding, onFindPartners)
            store.notice?.let {
                KikoToast(
                    it,
                    Modifier.align(
                        Alignment.BottomCenter,
                    ).padding(start = 20.dp, end = 20.dp, bottom = 110.dp).safeDrawingPadding(),
                )
            }
            bottomBar()
        }
    }
}

@Composable
private fun ChatList(store: ChatStore, contentPadding: PaddingValues, onFindPartners: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(ChatFilter.All) }
    val zone = remember { TimeZone.currentSystemDefault() }
    val now = Clock.System.now()
    val all = store.conversations
    val requests = all.count { it.isIncomingRequest }
    val unread = all.count { it.unread > 0 }

    val names = ChatFilter.entries.associateWith { stringResource(it.label) }
    fun labelOf(f: ChatFilter) = when (f) {
        ChatFilter.Unread -> if (unread > 0) "${names.getValue(f)} $unread" else names.getValue(f)
        ChatFilter.Requests -> if (requests > 0) "${names.getValue(f)} $requests" else names.getValue(f)
        else -> names.getValue(f)
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
        // Maquette 14 : le crayon « nouvelle discussion » seul en haut à droite, au-dessus du titre.
        Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.CenterEnd) {
            val newChat = stringResource(Res.string.chats_new)
            Box(
                Modifier.size(44.dp).clickable(role = Role.Button, onClickLabel = newChat, onClick = onFindPartners),
                contentAlignment = Alignment.Center,
            ) {
                Icon(KikoIcons.Pencil, contentDescription = newChat, tint = Kiko.colors.ink)
            }
        }
        Text(
            stringResource(Res.string.tab_chats),
            style = Kiko.type.title,
            color = Kiko.colors.ink,
            modifier = Modifier.padding(bottom = 12.dp),
        )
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
        // « Demandes » n'est pas une pastille : on y entre par la ligne en tête de liste.
        val chips = if (filter == ChatFilter.Requests) ChatFilter.chips + ChatFilter.Requests else ChatFilter.chips
        KikoFilterChips(
            options = chips.map(::labelOf),
            selected = labelOf(filter),
            onSelect = { label -> filter = chips.first { labelOf(it) == label } },
            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
        )
        when {
            store.loading && all.isEmpty() -> Box(
                Modifier.fillMaxWidth().padding(top = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(Res.string.chats_loading), style = Kiko.type.body, color = Kiko.colors.mid)
            }
            store.error != null && all.isEmpty() -> KikoEmptyState(
                title = stringResource(Res.string.chats_load_failed),
                message = store.error.orEmpty(),
                action = stringResource(Res.string.common_retry),
                onAction = store::reload,
            )
            all.isEmpty() -> KikoEmptyState(
                title = stringResource(Res.string.chats_empty_title),
                message = stringResource(Res.string.chats_empty_message),
                action = stringResource(Res.string.chats_find_partner),
                onAction = onFindPartners,
            )
            else -> {
                val matching = all.filtered(filter, query)
                // Mes demandes envoyées attendent à part, en bas, au lieu de se mêler aux discussions.
                val pendingApart = filter == ChatFilter.All
                val shown = if (pendingApart) matching.filterNot { it.isOutgoingRequest } else matching
                val pending = if (pendingApart) matching.filter { it.isOutgoingRequest } else emptyList()
                val beforeMidnight = stringResource(Res.string.chats_streak_before_midnight)
                LazyColumn(Modifier.weight(1f), contentPadding = contentPadding) {
                    if (filter == ChatFilter.All && requests > 0 && query.isBlank()) {
                        item(key = "requests") {
                            RequestsCard(all.filter { it.isIncomingRequest }) { filter = ChatFilter.Requests }
                        }
                    }
                    items(shown, key = { it.id }) { conv ->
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
                            onClick = { store.openConversation(conv.id) },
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
                                modifier = Modifier.alpha(PENDING_ALPHA),
                                onClick = { store.openConversation(conv.id) },
                            )
                        }
                    }
                    if (shown.isEmpty() && pending.isEmpty()) {
                        item { KikoEmptyState(
                                title = stringResource(Res.string.chats_nothing_here),
                                message = stringResource(Res.string.chats_no_match),
                            ) }
                    }
                }
            }
        }
    }
}

/**
 * Carte « Demandes » en tête de liste : les visages et les prénoms de ceux qui veulent discuter,
 * avec le début du premier message, plutôt qu'un simple compteur.
 */
@Composable
private fun RequestsCard(requests: List<Conversation>, onClick: () -> Unit) {
    val c = Kiko.colors
    val names = requests.map { it.partnerName }
    val title = when (names.size) {
        1 -> stringResource(Res.string.chats_requests_one, names[0])
        2 -> stringResource(Res.string.chats_requests_two, names[0], names[1])
        else -> stringResource(Res.string.chats_requests_many, names[0], names[1], names.size - 2)
    }
    val excerpt = requests.firstNotNullOfOrNull { conv ->
        conv.lastMessage?.takeIf { conv.lastMessageKind == MessageKind.Text && !conv.lastMessageMine }
    }
    Row(
        Modifier
            .padding(top = 8.dp, bottom = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(c.apricotLight)
            .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.filter_requests), onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RequestFaces(requests.take(2))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = Kiko.type.captionStrong, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (excerpt != null) {
                Text(
                    "« $excerpt »",
                    style = Kiko.type.caption,
                    color = c.mid,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        KikoCountBadge(requests.size, color = c.apricotDark)
        Icon(KikoIcons.Chevron, contentDescription = null, tint = c.apricotDark, modifier = Modifier.size(18.dp))
    }
}

/** Deux visages qui se chevauchent, cerclés du fond de la carte. */
@Composable
private fun RequestFaces(people: List<Conversation>) {
    val c = Kiko.colors
    Row {
        people.forEachIndexed { i, conv ->
            KikoAvatar(
                conv.partnerName,
                Modifier
                    .offset(x = (-12 * i).dp)
                    .border(2.5.dp, c.apricotLight, CircleShape),
                size = 38.dp,
                image = avatarImage(rememberPhoto(conv.partnerAvatarPath)),
            )
        }
    }
}

private const val PENDING_ALPHA = 0.6f

/** Une conversation : demande à accepter, demande en attente, ou chat ouvert. */
@Composable
private fun ChatScreen(store: ChatStore, learn: LearnService, conv: Conversation, onProfile: (() -> Unit)? = null) {
    val c = Kiko.colors
    val zone = remember { TimeZone.currentSystemDefault() }
    val partnerZone = remember(conv.partnerTimeZone) { runCatching { TimeZone.of(conv.partnerTimeZone) }.getOrNull() }
    var now by remember { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = Clock.System.now()
        }
    }
    val online = conv.partnerLastSeen?.let { now - it < 5.minutes } ?: false
    val theirClock = localClock(conv.partnerTimeZone, now)
    val period = SkyPeriod.at(partnerZone?.let { now.toLocalDateTime(it).hour } ?: 12)
    val accepted = conv.status == ConversationStatus.Accepted
    var draft by remember(conv.id) { mutableStateOf("") }
    var confirmBlock by remember(conv.id) { mutableStateOf(false) }
    var sheet by remember(conv.id) { mutableStateOf<ChatSheet?>(null) }
    var localError by remember(conv.id) { mutableStateOf<StringResource?>(null) }
    val listState = rememberLazyListState()
    val groups = groupByDay(store.messages, zone)
    val today = now.toLocalDateTime(zone).date
    val readUpTo = store.partnerReadUpTo
    val scope = rememberCoroutineScope()

    // Traduire à la demande : de la langue de l'autre (celle que j'apprends ici) vers la mienne.
    val translator = rememberTranslator()
    val translations = remember(conv.id, translator) { ChatTranslations(translator, scope) }
    val threeRegisters = LocalThreeRegisters.current
    val goldenSlot = LocalGoldenSlot.current
    // Traduire mes messages : langue et ton réglés une fois pour ce chat.
    val toneService = LocalToneTranslate.current
    var composeSettings by remember(conv.id) { mutableStateOf(ComposeTranslateSettings.load(conv.id)) }
    var composeBusy by remember(conv.id) { mutableStateOf(false) }
    val registersCache = remember(conv.id) { mutableStateMapOf<String, ThreeRegistersResult>() }
    // Textes d'origine de mes messages traduits, lus une fois depuis le téléphone puis gardés ici.
    val originals = remember(conv.id) { mutableStateMapOf<String, String?>() }
    val myLanguage = uiLanguage()
    val theirLanguage = conv.partnerNativeLanguage ?: if (myLanguage == "fr") "id" else "fr"

    // Appel audio tout de suite (LiveKit) : le micro d'abord, puis ça sonne chez l'autre.
    val microphone = rememberMicrophoneAccess()
    val callNow: (() -> Unit)? = if (accepted && Calls.controller.supported) {
        {
            sheet = null
            scope.launch {
                if (microphone()) {
                    localError = null
                    Calls.controller.call(conv.id, conv.partnerName)
                } else {
                    localError = Res.string.mic_denied_call
                }
            }
        }
    } else {
        null
    }

    // Vocaux : un seul enregistrement et une seule lecture à la fois.
    val recorder = rememberVoiceRecorder()
    val player = rememberVoicePlayer()
    var recordingSince by remember(conv.id) { mutableStateOf<Instant?>(null) }
    var playing by remember(conv.id) { mutableStateOf<String?>(null) }
    var wantToPlay by remember(conv.id) { mutableStateOf<ChatMessage?>(null) }

    fun play(m: ChatMessage) {
        val path = m.mediaPath ?: return
        val bytes = store.media[path]
        if (bytes == null) {
            wantToPlay = m
            store.loadMedia(path)
            return
        }
        wantToPlay = null
        playing = m.id
        player.play(bytes, audioType(path)) { if (playing == m.id) playing = null }
    }

    // Le vocal demandé arrive : on le lit.
    val waiting = wantToPlay
    LaunchedEffect(waiting?.mediaPath?.let { store.media[it] != null }) {
        if (waiting != null && waiting.mediaPath?.let { store.media[it] } != null) play(waiting)
    }

    fun stopRecording(send: Boolean) {
        val since = recordingSince ?: return
        recordingSince = null
        if (!send) {
            recorder.cancel()
            return
        }
        scope.launch {
            val clip = recorder.stop()
            val length = Clock.System.now() - since
            when {
                clip == null || length < 700.milliseconds -> localError = Res.string.voice_too_short
                else -> store.sendVoice(clip, length.inWholeMilliseconds)
            }
        }
    }

    val pickPhoto = rememberFilePickerLauncher(type = FileKitType.Image) { file ->
        if (file != null) {
            scope.launch {
                val photo = prepareImage(file)
                if (photo == null) localError = Res.string.photo_invalid else store.sendPhoto(photo)
            }
        }
    }

    // Rester en bas de la conversation quand un message arrive, ou quand l'autre écrit.
    val itemCount = groups.sumOf { it.second.size + 1 } + 1 + if (store.partnerTyping) 1 else 0
    LaunchedEffect(store.messages.size, store.partnerTyping) {
        if (store.messages.isNotEmpty()) listState.animateScrollToItem(itemCount - 1)
    }

    Box(Modifier.fillMaxSize().background(c.paper)) {
        Column(Modifier.fillMaxSize()) {
            KikoChatHeader(
                name = conv.partnerName,
                status = listOfNotNull(
                    if (online) stringResource(Res.string.common_online) else null,
                    theirClock?.let { stringResource(Res.string.time_at, it.time, conv.partnerName) },
                ).joinToString(" · ").ifEmpty { " " },
                verified = conv.partnerVerified,
                online = online,
                onBack = store::close,
                onCall = if (accepted) ({ sheet = ChatSheet.Call }) else null,
                onMore = { sheet = ChatSheet.More },
                onProfile = onProfile,
                sky = period.brush,
                onDark = period.onDark,
                modifier = Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ),
            )
            // Le petit mot de la semaine quand l'échange penche d'un côté.
            if (accepted) BalanceNudgeCard(conv.id, onProposeCall = { sheet = ChatSheet.Call })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                ChatBackdrop(if (accepted) conv.background else ChatBackground.None, period, Modifier.matchParentSize())
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item(key = "intro") {
                        if (conv.isIncomingRequest) {
                            KikoCard(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                                Text(
                                    stringResource(Res.string.chat_intro_wants_to_talk, conv.partnerName),
                                    style = Kiko.type.bodyStrong,
                                    color = c.ink,
                                )
                                Text(
                                    stringResource(
                                        if (conv.partnerVerified) {
                                            Res.string.chat_intro_verified
                                        } else {
                                            Res.string.chat_intro_new
                                        },
                                    ),
                                    style = Kiko.type.micro,
                                    color = c.mid,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                    groups.forEach { (day, messages) ->
                        item(key = "day-$day") { KikoDayLabel(dayLabel(day, today), Modifier.padding(vertical = 6.dp)) }
                        items(messages, key = { it.id }) { m ->
                            val translatedFrom = if (m.kind == MessageKind.Text) {
                                m.originalText ?: originals.getOrPut(m.id) { TranslatedOriginals.get(m.id) }
                            } else {
                                null
                            }
                            // Mon message traduit : le double toucher montre ce que j'avais écrit.
                            // Le sien : seulement la mention « Traduit », le double toucher traduit comme d'habitude.
                            val original = translatedFrom?.takeIf { m.senderId == store.myId }
                            MessageItem(
                                store = store,
                                conv = conv,
                                m = m,
                                zone = zone,
                                partnerZone = partnerZone ?: zone,
                                now = now,
                                readUpTo = readUpTo,
                                playing = playing == m.id,
                                onPlay = { if (playing == m.id) { player.stop(); playing = null } else play(m) },
                                onLongPress = {
                                    when {
                                        m.kind == MessageKind.Voice -> {
                                            player.stop()
                                            playing = null
                                            m.mediaPath?.let(store::loadMedia)
                                            sheet = ChatSheet.Repeat(m)
                                        }
                                        m.senderId == store.myId && m.kind == MessageKind.Text && threeRegisters != null -> {
                                            sheet = ChatSheet.ThreeRegisters(
                                                phrase = m.body,
                                                nativeCorrection = null,
                                                anchorId = m.id,
                                            )
                                        }
                                        else -> sheet = ChatSheet.Message(m)
                                    }
                                },
                                translation = translations[m.id],
                                // Double toucher sur une bulle : la traduction, puis l'original.
                                translatedFrom = translatedFrom,
                                onToggleTranslation = when {
                                    original != null -> ({ translations.toggleOriginal(m.id, original) })
                                    translations.available && m.kind == MessageKind.Text -> ({
                                        translations.toggle(
                                            m.id, m.body, theirLanguage, myLanguage,
                                            orReverse = m.senderId == store.myId,
                                        )
                                    })
                                    else -> null
                                },
                                onCallNow = callNow,
                                onThreeRegisters = if (threeRegisters != null) {
                                    { phrase, correction, anchorId ->
                                        sheet = ChatSheet.ThreeRegisters(phrase, correction, anchorId)
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                    if (store.partnerTyping) {
                        item(key = "typing") { KikoTypingIndicator(conv.partnerName, Modifier.padding(top = 4.dp)) }
                    }
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .background(c.paper)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                    ),
            ) {
                if (store.offline) {
                    Text(
                        stringResource(Res.string.chat_offline),
                        style = Kiko.type.captionStrong,
                        color = c.mid,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                (localError?.let { stringResource(it) } ?: store.chatError)?.let {
                    Text(
                        it,
                        style = Kiko.type.captionStrong,
                        color = c.error,
                        modifier = Modifier.fillMaxWidth().clickable { localError = null }.padding(
                            horizontal = 16.dp,
                            vertical = 6.dp,
                        ),
                    )
                }
                when {
                    conv.isIncomingRequest -> Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        KikoMascotNote(stringResource(Res.string.chat_request_read_note, conv.partnerName))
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
                                stringResource(
                                    if (confirmBlock) Res.string.common_confirm_block else Res.string.common_block,
                                ),
                                { if (confirmBlock) store.block() else confirmBlock = true },
                                color = c.error,
                            )
                            KikoLinkButton(
                                stringResource(Res.string.common_report),
                                { sheet = ChatSheet.Report },
                                color = c.error,
                            )
                        }
                    }
                    conv.isOutgoingRequest -> KikoMascotNote(
                        stringResource(Res.string.chat_request_waiting, conv.partnerName),
                        Modifier.padding(16.dp),
                    )
                    recordingSince != null -> {
                        var elapsed by remember { mutableStateOf("0:00") }
                        LaunchedEffect(recordingSince) {
                            while (true) {
                                val since = recordingSince ?: break
                                val length = Clock.System.now() - since
                                elapsed = voiceDuration(length.inWholeMilliseconds)
                                // Deux minutes au plus : le vocal part tout seul.
                                if (length >= 2.minutes) {
                                    stopRecording(send = true)
                                    break
                                }
                                delay(250)
                            }
                        }
                        KikoRecordingBar(
                            elapsed,
                            onCancel = { stopRecording(send = false) },
                            onSend = { stopRecording(send = true) },
                        )
                    }
                    else -> KikoChatInput(
                        value = draft,
                        onValueChange = {
                            draft = it.take(MAX_DRAFT)
                            store.onDraftChanged(draft)
                        },
                        // Traduction activée pour ce chat : l'envoi traduit d'abord, puis envoie la traduction.
                        // Si elle échoue, le brouillon reste là, rien ne part.
                        onSend = send@{
                            if (composeBusy) return@send
                            val settings = composeSettings
                            val service = toneService
                            if (settings == null || service == null || draft.isBlank()) {
                                store.send(draft)
                                draft = ""
                                return@send
                            }
                            val source = draft
                            composeBusy = true
                            localError = null
                            scope.launch {
                                val out = guarded({ localError = Res.string.post_translate_failed }) {
                                    service.translate(source.trim(), settings.language, settings.tone)
                                }
                                composeBusy = false
                                if (out != null && draft == source) {
                                    val translated = out.take(MAX_DRAFT)
                                    val original = source.trim().takeIf { it != translated.trim() }
                                    val id = store.send(translated, original)
                                    if (id != null && original != null) originals[id] = original
                                    draft = ""
                                }
                            }
                        },
                        placeholder = stringResource(Res.string.chat_input_short),
                        // Le logo de traduction : les réglages de traduction de ce chat.
                        onHelp = if (toneService != null && accepted) ({ sheet = ChatSheet.WriteHelp }) else null,
                        onHelpLongPress = if (toneService != null && accepted) ({ sheet = ChatSheet.WriteHelp }) else null,
                        helpBusy = composeBusy,
                        onVoice = {
                            localError = null
                            player.stop()
                            playing = null
                            scope.launch {
                                if (recorder.start()) {
                                    recordingSince = Clock.System.now()
                                } else {
                                    localError = Res.string.mic_denied_voice
                                }
                            }
                        },
                        onAttach = {
                            localError = null
                            pickPhoto.launch()
                        },
                    )
                }
            }
        }

        sheet?.let { open ->
            if (open == ChatSheet.Call) {
                WhenToTalkSheet(
                    name = conv.partnerName,
                    now = now,
                    mine = zone,
                    theirs = partnerZone ?: zone,
                    onCallNow = callNow,
                    onSend = { at, minutes ->
                        store.proposeCall(at, minutes)
                        sheet = null
                    },
                    onCancel = { sheet = null },
                    partnerId = conv.partnerId,
                    uiLanguage = myLanguage,
                    goldenService = goldenSlot,
                    onEditAvailability = if (goldenSlot != null) {
                        { sheet = ChatSheet.Availability }
                    } else {
                        null
                    },
                )
            } else {
                SheetOverlay(onDismiss = { sheet = null }) {
                    when (open) {
                        ChatSheet.Call -> Unit
                        ChatSheet.More -> MoreSheet(
                            name = conv.partnerName,
                            background = if (accepted) conv.background else null,
                            onBackground = { sheet = ChatSheet.Background },
                            onReport = { sheet = ChatSheet.Report },
                            onBlock = {
                                sheet = null
                                store.block()
                            },
                        )
                        ChatSheet.Background -> BackgroundSheet(
                            name = conv.partnerName,
                            current = conv.background,
                            period = period,
                            busy = store.busy,
                            onApply = {
                                store.setBackground(it)
                                sheet = null
                            },
                            onCancel = { sheet = null },
                        )
                        ChatSheet.Report -> ReportSheet(
                            name = conv.partnerName,
                            busy = store.busy,
                            onSend = { reason, details, block ->
                                store.report(reason, details, block)
                                sheet = null
                            },
                            onCancel = { sheet = null },
                        )
                        ChatSheet.Availability -> goldenSlot?.let { svc ->
                        AvailabilitySheet(
                            service = svc,
                            timeZone = zone,
                            uiLanguage = myLanguage,
                            onSaved = { sheet = ChatSheet.Call },
                            onClose = { sheet = ChatSheet.Call },
                        )
                    }
                    is ChatSheet.Message -> MessageSheet(
                        text = open.message.body,
                        from = theirLanguage,
                        to = myLanguage,
                        translator = translator,
                        onAddWord = { term, meaning ->
                            learn.addWord(
                                term,
                                theirLanguage,
                                meaning,
                                example = open.message.body.take(MAX_EXAMPLE),
                                source = WordSource.Chat,
                                sourceName = conv.partnerName,
                            )
                        },
                        onTranslate = if (translations.available) {
                            {
                                translations.toggle(open.message.id, open.message.body, theirLanguage, myLanguage)
                                sheet = null
                            }
                        } else {
                            null
                        },
                        onCorrect = if (accepted) ({ sheet = ChatSheet.Correct(open.message) }) else null,
                        onCancel = { sheet = null },
                    )
                    ChatSheet.WriteHelp -> if (toneService != null) {
                        ComposeTranslateSheet(
                            initial = composeSettings ?: ComposeTranslateSettings(theirLanguage, WritingTone.Everyday),
                            enabled = composeSettings != null,
                            onSave = { settings ->
                                if (settings == null) {
                                    ComposeTranslateSettings.clear(conv.id)
                                } else {
                                    ComposeTranslateSettings.save(conv.id, settings)
                                }
                                composeSettings = settings
                                sheet = null
                            },
                        )
                    }
                    is ChatSheet.Repeat -> {
                        val path = open.message.mediaPath.orEmpty()
                        val bytes = store.media[path]
                        if (bytes == null) {
                            KikoSheet(stringResource(Res.string.repeat_title)) {
                                Text(
                                    stringResource(Res.string.common_loading),
                                    style = Kiko.type.caption,
                                    color = c.mid,
                                )
                            }
                        } else {
                            RepeatSheet(
                                name = conv.partnerName,
                                original = bytes,
                                originalPath = path,
                                onSend = { clip, ms ->
                                    store.sendVoice(clip, ms)
                                    sheet = null
                                },
                                onClose = { sheet = null },
                            )
                        }
                    }
                    is ChatSheet.Correct -> CorrectSheet(
                        message = open.message,
                        name = conv.partnerName,
                        onSend = { corrected, note, tags ->
                            store.sendCorrection(open.message, corrected, note, tags)
                            sheet = null
                        },
                        onCancel = { sheet = null },
                    )
                    is ChatSheet.ThreeRegisters -> threeRegisters?.let { svc ->
                        val anchorIndex = store.messages.indexOfFirst { it.id == open.anchorId }
                        val prior = if (anchorIndex > 0) store.messages.subList(0, anchorIndex) else store.messages
                        val context = prior
                            .filter { it.kind == MessageKind.Text && it.body.isNotBlank() }
                            .takeLast(6)
                            .map { msg ->
                                RegisterContextMessage(
                                    author = if (msg.senderId == store.myId) "Moi" else conv.partnerName,
                                    text = msg.body,
                                )
                            }
                        val cacheKey = "${open.phrase}|${open.nativeCorrection.orEmpty()}"
                        ThreeRegistersSheet(
                            request = ThreeRegistersRequest(
                                learnedLanguage = theirLanguage,
                                uiLanguage = myLanguage,
                                phrase = open.phrase,
                                nativeCorrection = open.nativeCorrection,
                                context = context,
                            ),
                            service = svc,
                            cached = registersCache[cacheKey],
                            onCached = { registersCache[cacheKey] = it },
                            onClose = { sheet = null },
                        )
                    }
                }
            }
            }
        }
    }
}

/** Un message du fil, selon son type. Un envoi raté se relance d'un toucher. */
@Composable
private fun MessageItem(
    store: ChatStore,
    conv: Conversation,
    m: ChatMessage,
    zone: TimeZone,
    partnerZone: TimeZone,
    now: Instant,
    readUpTo: Instant?,
    playing: Boolean,
    onPlay: () -> Unit,
    onLongPress: () -> Unit,
    translation: MessageTranslation?,
    /** Mon message traduit avant l'envoi : ce que j'avais écrit. */
    translatedFrom: String?,
    onToggleTranslation: (() -> Unit)?,
    onCallNow: (() -> Unit)? = null,
    onThreeRegisters: ((phrase: String, correction: String?, anchorId: String) -> Unit)? = null,
) {
    val mine = m.senderId == store.myId
    val time = when {
        m.failed -> stringResource(Res.string.msg_failed)
        m.pending -> stringResource(if (store.offline) Res.string.msg_queued else Res.string.common_sending)
        else -> clockTime(m.createdAt, zone)
    }
    val read = mine && !m.pending && readUpTo != null && m.createdAt <= readUpTo
    val retry = if (m.failed) Modifier.clickable(role = Role.Button) { store.retry(m) } else Modifier

    when (m.kind) {
        MessageKind.Photo -> {
            val path = m.mediaPath.orEmpty()
            val bytes = store.media[path]
            LaunchedEffect(path) { if (path.isNotEmpty()) store.loadMedia(path) }
            val image = remember(bytes) { bytes?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() } }
            val failed = path in store.mediaErrors
            KikoPhotoBubble(
                image = image,
                outgoing = mine,
                time = time,
                status = when {
                    failed -> stringResource(Res.string.msg_tap_retry)
                    bytes != null && image == null -> stringResource(Res.string.photo_unreadable)
                    else -> stringResource(Res.string.common_loading)
                },
                onClick = when {
                    m.failed -> ({ store.retry(m) })
                    failed -> ({ store.loadMedia(path) })
                    else -> null
                },
            )
        }
        MessageKind.Voice -> KikoVoiceBubble(
            durationMs = m.voice().durationMs,
            outgoing = mine,
            playing = playing,
            onToggle = onPlay,
            time = time,
            read = read,
            // Appui long sur un vocal de l'autre : écouter et répéter.
            modifier = if (!mine && !m.failed && m.mediaPath != null) {
                Modifier.combinedClickable(
                    onLongClickLabel = stringResource(Res.string.repeat_action),
                    onLongClick = onLongPress,
                    onClick = {},
                )
            } else {
                retry
            },
        )
        MessageKind.Correction -> {
            val fix = m.correction()
            if (fix == null) {
                TextBubble(m, mine, time, read, null, retry)
            } else {
                val thanked = m.id in store.thanked
                KikoCorrectionCard(
                    author = if (mine) stringResource(Res.string.you) else conv.partnerName,
                    title = stringResource(
                        if (mine) Res.string.chat_you_corrected else Res.string.chat_corrected_you,
                        conv.partnerName,
                    ),
                    original = fix.original,
                    corrected = fix.corrected,
                    changes = changedRanges(fix.original, fix.corrected),
                    explanation = fix.note,
                    important = fix.important,
                    alignEnd = !mine,
                    footer = when {
                        m.failed || m.pending -> time
                        thanked -> stringResource(Res.string.chat_thanks_sent)
                        else -> null
                    },
                    onThanks = if (!mine && !thanked) ({ store.thank(m) }) else null,
                    onThreeRegisters = if (!mine && onThreeRegisters != null) {
                        { onThreeRegisters(fix.original, fix.corrected, m.id) }
                    } else {
                        null
                    },
                    modifier = retry,
                )
            }
        }
        MessageKind.CallProposal -> {
            val call = m.call()
            val at = call?.time
            if (call == null || at == null) {
                TextBubble(m, mine, time, read, null, retry)
            } else {
                val acceptance = store.acceptance(m)
                val slotText = stringResource(
                    Res.string.call_slot_detail,
                    slotTitle(at, now, zone),
                    clockTime(at, partnerZone),
                    conv.partnerName,
                )
                when {
                    call.acceptedAt != null -> {
                        // C'est l'heure (15 minutes avant, jusqu'à la fin prévue) : on peut appeler d'ici.
                        val due = now >= at - 15.minutes && now <= at + call.minutes.minutes
                        KikoCallCard(
                            title = stringResource(Res.string.call_planned),
                            detail = slotText,
                            outgoing = mine,
                            status = if (mine) stringResource(
                                Res.string.call_you_said_yes,
                            ) else stringResource(Res.string.call_they_said_yes, conv.partnerName),
                            action = if (due && onCallNow != null && !m.pending) stringResource(
                                Res.string.call_action,
                            ) else null,
                            onAction = { onCallNow?.invoke() },
                            confirmed = true,
                            modifier = retry,
                        )
                    }
                    else -> KikoCallCard(
                        title = if (mine) {
                            stringResource(Res.string.call_you_propose, call.minutes)
                        } else {
                            stringResource(Res.string.call_they_propose, conv.partnerName, call.minutes)
                        },
                        detail = slotText,
                        outgoing = mine,
                        status = when {
                            m.failed || m.pending -> time
                            acceptance != null -> stringResource(Res.string.call_noted_both)
                            at < now -> stringResource(Res.string.call_slot_past)
                            mine -> stringResource(Res.string.call_waiting_for, conv.partnerName)
                            else -> null
                        },
                        action = if (!mine && acceptance == null && at >= now && !m.pending) stringResource(
                            Res.string.call_works_for_me,
                        ) else null,
                        onAction = { store.acceptCall(m) },
                        confirmed = acceptance != null,
                        modifier = retry,
                    )
                }
            }
        }
        MessageKind.Text -> Column {
            TextBubble(
                m, mine, time, read, translation,
                if (m.failed) {
                    retry
                } else if (!mine) {
                    // Appui long : comprendre un mot, traduire, corriger.
                    Modifier.combinedClickable(
                        onLongClickLabel = stringResource(Res.string.msg_sheet_title),
                        onLongClick = onLongPress,
                        onDoubleClick = onToggleTranslation,
                        onClick = {},
                    )
                } else if (onThreeRegisters != null) {
                    // Appui long sur mon message : voir les trois registres.
                    Modifier.combinedClickable(
                        onLongClickLabel = stringResource(Res.string.registers_action),
                        onLongClick = onLongPress,
                        onDoubleClick = onToggleTranslation,
                        onClick = {},
                    )
                } else if (onToggleTranslation != null) {
                    Modifier.combinedClickable(onDoubleClick = onToggleTranslation, onClick = {})
                } else {
                    Modifier
                },
                translated = translatedFrom != null,
            )
        }
    }
}

private const val MAX_DRAFT = 4000
private const val MAX_EXAMPLE = 500

@Composable
private fun TextBubble(
    m: ChatMessage,
    mine: Boolean,
    time: String,
    read: Boolean,
    translation: MessageTranslation?,
    modifier: Modifier,
    translated: Boolean = false,
) {
    KikoMessageBubble(
        text = m.body,
        outgoing = mine,
        time = time,
        read = read,
        modifier = modifier,
        below = if (translation == null && !translated) {
            null
        } else {
            {
                if (translated) TranslatedTag(outgoing = mine)
                translation?.let { BubbleTranslation(it, outgoing = mine) }
            }
        },
    )
}
