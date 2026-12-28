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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import app.kiko.device.LocalReducedMotion
import app.kiko.feed.rememberTranslator
import app.kiko.i18n.text
import app.kiko.i18n.uiLanguage
import app.kiko.media.VoiceTranscript
import app.kiko.media.VoiceTranscription
import app.kiko.media.audioType
import app.kiko.media.prepareImage
import app.kiko.media.rememberVoicePlayer
import app.kiko.media.rememberVoiceRecorder
import app.kiko.partners.localClock
import app.kiko.resources.Res
import app.kiko.resources.chats_pick
import app.kiko.resources.chats_pick_detail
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
import app.kiko.resources.chat_typing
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
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoChatHeader
import app.kiko.ui.components.KikoChatInput
import app.kiko.ui.components.KikoConversationRow
import app.kiko.ui.components.KikoCountBadge
import app.kiko.ui.components.KikoDayLabel
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoFilterChips
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascotNote
import app.kiko.ui.components.KikoRecordingBar
import app.kiko.ui.components.KikoSearchField
import app.kiko.ui.components.KikoSectionLabel
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.KikoTypingIndicator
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
import io.github.vinceglb.filekit.dialogs.FileKitMode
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
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Tablette ou pliant ouvert : la liste reste à gauche. La discussion est toujours le deuxième
        // enfant de la rangée : plier ou tourner l'appareil ne lui fait pas perdre le brouillon.
        val wide = maxWidth >= TwoPaneWidth
        val open = store.open
        Row(Modifier.fillMaxSize()) {
            if (wide || open == null) {
                val pane = if (wide) {
                    Modifier
                        .width(ListPaneWidth)
                        .consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                } else {
                    Modifier.weight(1f)
                }
                Box(pane.fillMaxHeight()) {
                    ChatList(store, contentPadding, onFindPartners, selectedId = store.openId.takeIf { wide })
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
            if (open != null) {
                val inset = if (wide) {
                    Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))
                } else {
                    Modifier
                }
                Box(Modifier.weight(1f).fillMaxHeight().then(inset).clipToBounds()) {
                    key(open.id) { OpenChat(store, learn, open, partners, feed, profile, onOpenPost) }
                }
            } else if (wide) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    KikoEmptyState(
                        title = stringResource(Res.string.chats_pick),
                        message = stringResource(Res.string.chats_pick_detail),
                    )
                }
            }
        }
    }
}

private val TwoPaneWidth = 720.dp
private val ListPaneWidth = 360.dp

/** La discussion ouverte, ou la fiche de la personne par-dessus. */
@Composable
private fun BoxScope.OpenChat(
    store: ChatStore,
    learn: LearnService,
    open: Conversation,
    partners: PartnerService?,
    feed: FeedService?,
    profile: ProfileService?,
    onOpenPost: ((Post) -> Unit)?,
) {
    var shown by remember { mutableStateOf<Partner?>(null) }
    var profileError by remember { mutableStateOf<UiText?>(null) }
    val scope = rememberCoroutineScope()
    // Le retour du téléphone : la fiche d'abord, puis la discussion vers la liste.
    KikoBackHandler { if (shown != null) shown = null else store.close() }
    val card = shown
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
        return
    }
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

private const val MAX_DRAFT = 4000
private const val SLOW_SPEED = 0.75f
private const val MAX_EXAMPLE = 500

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
    val groupedByDay = remember(store.messages, zone) {
        groupByDay(store.messages, zone).map { (day, msgs) -> day to groupChatItems(msgs) }
    }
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
    // Les vocaux que j'écoute plus lentement, et ceux transcrits sur ce téléphone.
    val slowed = remember(conv.id) { mutableStateMapOf<String, Boolean>() }
    val transcripts = remember(conv.id) { mutableStateMapOf<String, ShownTranscript>() }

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
        player.play(bytes, audioType(path), if (slowed[m.id] == true) SLOW_SPEED else 1f) {
            if (playing == m.id) playing = null
        }
    }

    fun transcribe(m: ChatMessage, language: String) {
        val path = m.mediaPath
        val transcriber = VoiceTranscription.transcriber
        if (path == null || transcriber == null || transcripts[m.id]?.result == VoiceTranscript.Working) return
        transcripts[m.id] = ShownTranscript(language, VoiceTranscript.Working)
        scope.launch {
            val audio = store.mediaBytes(path)
            val result = if (audio == null) {
                VoiceTranscript.Nothing
            } else {
                transcriber.transcribe(audio, path.substringAfterLast('.'), language)
            }
            transcripts[m.id] = ShownTranscript(language, result)
        }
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

    val pickPhoto = rememberFilePickerLauncher(
        type = FileKitType.Image,
        mode = FileKitMode.Multiple(),
    ) { files ->
        if (!files.isNullOrEmpty()) {
            scope.launch {
                var anyFailed = false
                files.forEach { file ->
                    val photo = prepareImage(file)
                    if (photo == null) anyFailed = true else store.sendPhoto(photo)
                }
                if (anyFailed) localError = Res.string.photo_invalid
            }
        }
    }

    // Rester en bas de la conversation quand un message arrive, ou quand l'autre écrit.
    val itemCount = remember(groupedByDay, store.partnerTyping) {
        groupedByDay.sumOf { it.second.size + 1 } + 1 + if (store.partnerTyping) 1 else 0
    }
    val still = LocalReducedMotion.current
    var landed by remember(store.focusId) { mutableStateOf(false) }
    LaunchedEffect(store.messages.size, store.partnerTyping, store.focusId, store.focusPending) {
        val focus = store.focusId
        val last = (itemCount - 1).coerceAtLeast(0)
        when {
            store.messages.isEmpty() -> Unit
            // Venu de la recherche : on s'arrête sur le message, et on n'en bouge plus tout seul.
            focus != null -> if (!landed) {
                feedIndexOf(groupedByDay.map { it.second }, focus)?.let { listState.scrollToItem(it) }
                landed = !store.focusPending
            }
            still -> listState.scrollToItem(last)
            else -> listState.animateScrollToItem(last)
        }
    }

    Box(Modifier.fillMaxSize().background(c.paper)) {
        val activeBg = if (accepted) conv.background else ChatBackground.DoodleSand
        Column(Modifier.fillMaxSize()) {
            KikoChatHeader(
                name = conv.partnerName,
                status = if (store.partnerTyping) {
                    stringResource(Res.string.chat_typing, conv.partnerName) + "…"
                } else {
                    listOfNotNull(
                        if (online) stringResource(Res.string.common_online) else null,
                        theirClock?.let { stringResource(Res.string.time_at, it.time, conv.partnerName) },
                    ).joinToString(" · ").ifEmpty { " " }
                },
                verified = conv.partnerVerified,
                online = online,
                onBack = store::close,
                onCall = if (accepted) ({ sheet = ChatSheet.Call }) else null,
                onMore = { sheet = ChatSheet.More },
                onProfile = onProfile,
                avatarPath = conv.partnerAvatarPath,
                sky = activeBg.headerBrush(period),
                onDark = activeBg.headerOnDark(period),
                modifier = Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ),
            )
            // Le petit mot de la semaine quand l'échange penche d'un côté.
            if (accepted) BalanceNudgeCard(conv.id, onProposeCall = { sheet = ChatSheet.Call })
            Box(Modifier.weight(1f).fillMaxWidth()) {
                ChatBackdrop(activeBg, period, Modifier.matchParentSize())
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
                    groupedByDay.forEach { (day, feedItems) ->
                        item(key = "day-$day") { KikoDayLabel(dayLabel(day, today), Modifier.padding(vertical = 8.dp)) }
                        items(feedItems, key = { it.key }) { item ->
                            when (item) {
                                is ChatFeedItem.PhotoGroup -> PhotoGroupItem(
                                    store = store,
                                    messages = item.messages,
                                    zone = zone,
                                    readUpTo = readUpTo,
                                )
                                is ChatFeedItem.Single -> {
                                    val m = item.message
                                    // Modifié : l'ancien texte d'origine et l'ancienne traduction ne valent plus.
                                    val textKey = if (m.edited) "${m.id}:${m.body.hashCode()}" else m.id
                                    val canEdit = accepted && m.canStillEdit(store.myId, now)
                                    val translatedFrom = if (m.kind == MessageKind.Text && !m.edited) {
                                        m.originalText ?: originals.getOrPut(m.id) { TranslatedOriginals.get(m.id) }
                                    } else {
                                        null
                                    }
                                    // Mon message traduit : le double toucher montre ce que j'avais écrit.
                                    // Le sien : mention « Traduit », double toucher traduit comme d'habitude.
                                    val original = translatedFrom?.takeIf { m.senderId == store.myId }
                                    MessageItem(
                                        modifier = if (m.id == store.focusId) {
                                            Modifier.background(
                                                c.primary.copy(alpha = 0.14f),
                                                RoundedCornerShape(18.dp),
                                            )
                                        } else {
                                            Modifier
                                        },
                                        store = store,
                                        conv = conv,
                                        m = m,
                                        zone = zone,
                                        partnerZone = partnerZone ?: zone,
                                        now = now,
                                        readUpTo = readUpTo,
                                        playing = playing == m.id,
                                        onPlay = {
                                            if (playing == m.id) {
                                                player.stop()
                                                playing = null
                                            } else {
                                                play(m)
                                            }
                                        },
                                        onLongPress = {
                                            when {
                                                m.kind == MessageKind.Voice -> {
                                                    player.stop()
                                                    playing = null
                                                    m.mediaPath?.let(store::loadMedia)
                                                    sheet = ChatSheet.Repeat(m)
                                                }
                                                canEdit -> sheet = ChatSheet.Mine(m)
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
                                        translation = translations[textKey],
                                        // Double toucher sur une bulle : la traduction, puis l'original.
                                        translatedFrom = translatedFrom,
                                        onToggleTranslation = when {
                                            original != null -> ({ translations.toggleOriginal(textKey, original) })
                                            translations.available && m.kind == MessageKind.Text -> ({
                                                translations.toggle(
                                                    textKey, m.body, theirLanguage, myLanguage,
                                                    orReverse = m.senderId == store.myId,
                                                )
                                            })
                                            else -> null
                                        },
                                        canEdit = canEdit,
                                        voice = VoiceTools(
                                            slow = slowed[m.id] == true,
                                            onSlow = {
                                                slowed[m.id] = slowed[m.id] != true
                                                if (playing == m.id) {
                                                    player.stop()
                                                    play(m)
                                                }
                                            },
                                            transcript = transcripts[m.id],
                                            languages = listOf(theirLanguage, myLanguage),
                                            onTranscribe = { transcribe(m, it) },
                                        ),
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
                                    val m = open.message
                                    val textKey = if (m.edited) "${m.id}:${m.body.hashCode()}" else m.id
                                    translations.toggle(textKey, m.body, theirLanguage, myLanguage)
                                    sheet = null
                                }
                            } else {
                                null
                            },
                            onCorrect = if (accepted) ({ sheet = ChatSheet.Correct(open.message) }) else null,
                            onCancel = { sheet = null },
                        )
                        ChatSheet.WriteHelp -> if (toneService != null) {
                            val initialSettings =
                                composeSettings ?: ComposeTranslateSettings(theirLanguage, WritingTone.Everyday)
                            ComposeTranslateSheet(
                                initial = initialSettings,
                                enabled = composeSettings != null,
                                suggestedLanguages = listOf(theirLanguage, myLanguage),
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
                        is ChatSheet.Mine -> MyMessageSheet(
                            onEdit = { sheet = ChatSheet.Edit(open.message) },
                            onThreeRegisters = if (threeRegisters != null) {
                                { sheet = ChatSheet.ThreeRegisters(open.message.body, null, open.message.id) }
                            } else {
                                null
                            },
                        )
                        is ChatSheet.Edit -> EditMessageSheet(
                            text = open.message.body,
                            maxLength = MAX_DRAFT,
                            onSave = {
                                store.editMessage(open.message, it)
                                sheet = null
                            },
                        )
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
