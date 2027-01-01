@file:OptIn(
    ExperimentalTime::class,
    ExperimentalResourceApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package app.kiko.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import app.kiko.LocalAppConfig
import app.kiko.calls.Calls
import app.kiko.calls.rememberStartCall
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
import app.kiko.resources.chat_input_short
import app.kiko.resources.chat_intro_new
import app.kiko.resources.chat_intro_verified
import app.kiko.resources.chat_intro_wants_to_talk
import app.kiko.resources.chat_offline
import app.kiko.resources.chat_request_read_note
import app.kiko.resources.chat_request_waiting
import app.kiko.resources.chat_typing
import app.kiko.resources.common_accept
import app.kiko.resources.common_block
import app.kiko.resources.common_confirm_block
import app.kiko.resources.common_loading
import app.kiko.resources.common_online
import app.kiko.resources.common_refuse
import app.kiko.resources.common_report
import app.kiko.resources.mic_denied_voice
import app.kiko.resources.msg_reply
import app.kiko.resources.msg_reply_unknown
import app.kiko.resources.photo_invalid
import app.kiko.resources.post_translate_failed
import app.kiko.resources.repeat_title
import app.kiko.resources.time_at
import app.kiko.resources.voice_too_short
import app.kiko.resources.you
import app.kiko.ui.components.KikoBackHandler
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoCard
import app.kiko.ui.components.KikoChatHeader
import app.kiko.ui.components.KikoChatInput
import app.kiko.ui.components.KikoDayLabel
import app.kiko.ui.components.KikoEmptyState
import app.kiko.ui.components.KikoLinkButton
import app.kiko.ui.components.KikoMascotNote
import app.kiko.ui.components.KikoRecordingBar
import app.kiko.ui.components.KikoSheet
import app.kiko.ui.components.KikoToast
import app.kiko.ui.components.KikoTwoPane
import app.kiko.ui.components.KikoTypingIndicator
import app.kiko.ui.components.guarded
import app.kiko.ui.theme.Kiko
import app.kiko.i18n.UiText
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
    val open = store.open
    KikoTwoPane(
        detailOpen = open != null,
        list = { wide ->
            ChatList(store, contentPadding, onFindPartners, selectedId = store.openId.takeIf { wide })
            store.notice?.let {
                KikoToast(
                    it,
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 20.dp, end = 20.dp, bottom = 110.dp)
                        .safeDrawingPadding(),
                )
            }
            bottomBar()
        },
        placeholder = {
            KikoEmptyState(
                title = stringResource(Res.string.chats_pick),
                message = stringResource(Res.string.chats_pick_detail),
            )
        },
        detail = { wide ->
            open?.let { key(it.id) { OpenChat(store, learn, it, wide, partners, feed, profile, onOpenPost) } }
        },
        roomyList = true,
    )
}

/** La discussion ouverte, ou la fiche de la personne par-dessus. */
@Composable
private fun BoxScope.OpenChat(
    store: ChatStore,
    learn: LearnService,
    open: Conversation,
    /** La liste est à côté : pas de flèche de retour. */
    wide: Boolean,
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
        Box(Modifier.fillMaxSize().background(Kiko.colors.paper)) {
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
        onBack = if (wide) null else store::close,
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
private const val KEPT_NOTE_MS = 6_000L

/** La clé d'une traduction affichée : un message modifié en demande une nouvelle. */
private val ChatMessage.textKey get() = if (edited) "$id:${body.hashCode()}" else id

/** Le message que [m] cite, s'il répond à un autre (une correction ou un appel accepté le montrent déjà). */
@Composable
private fun quoteOf(
    m: ChatMessage,
    store: ChatStore,
    partnerName: String,
    now: Instant,
    zone: TimeZone,
    onOpen: (String) -> Unit,
): Quote? {
    val id = m.replyToId?.takeIf { m.kind == MessageKind.Text || m.kind == MessageKind.Voice } ?: return null
    val cited = store.message(id)
    return if (cited == null) {
        Quote(stringResource(Res.string.msg_reply), stringResource(Res.string.msg_reply_unknown), onClick = null)
    } else {
        Quote(
            author = if (cited.senderId == store.myId) stringResource(Res.string.you) else partnerName,
            text = cited.snippet(now, zone).text(),
            onClick = { onOpen(id) },
        )
    }
}

/** Une conversation : demande à accepter, demande en attente, ou chat ouvert. */
@Composable
private fun ChatScreen(
    store: ChatStore,
    learn: LearnService,
    conv: Conversation,
    onBack: (() -> Unit)?,
    onProfile: (() -> Unit)? = null,
) {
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
    // « Pratiquer » une note : sa phrase arrive dans la saisie, après ce qui était déjà écrit.
    LaunchedEffect(conv.id, store.suggestedDraft) {
        val (target, phrase) = store.suggestedDraft ?: return@LaunchedEffect
        if (target == conv.id) draft = "$draft $phrase".trim().take(MAX_DRAFT)
        store.draftShown()
    }
    var confirmBlock by remember(conv.id) { mutableStateOf(false) }
    var sheet by remember(conv.id) { mutableStateOf<ChatSheet?>(null) }
    var localError by remember(conv.id) { mutableStateOf<StringResource?>(null) }
    val menu = rememberMessageMenu()

    @Suppress("DEPRECATION") // LocalClipboard demande un ClipEntry propre à chaque plateforme.
    val clipboard = LocalClipboardManager.current
    // Le message auquel je réponds, celui que je corrige dans sa bulle, celui que je viens de garder.
    var replyingTo by remember(conv.id) { mutableStateOf<ChatMessage?>(null) }
    var correcting by remember(conv.id) { mutableStateOf<ChatMessage?>(null) }
    var correction by remember(conv.id) { mutableStateOf(correctionDraft("")) }
    var justKept by remember(conv.id) { mutableStateOf<ChatMessage?>(null) }
    fun startCorrecting(m: ChatMessage) {
        sheet = null
        replyingTo = null
        correction = correctionDraft(m.body)
        correcting = m
    }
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

    // Appel tout de suite (LiveKit) : le micro, et la caméra en vidéo, puis ça sonne chez l'autre.
    val startCall = rememberStartCall(conv) { localError = it }
    val canCall = accepted && Calls.controller.supported
    val callNow: (() -> Unit)? = if (canCall) {
        {
            sheet = null
            startCall(false)
        }
    } else {
        null
    }
    val videoCallNow: (() -> Unit)? = if (canCall) ({ startCall(true) }) else null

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
                else -> {
                    store.sendVoice(clip, length.inWholeMilliseconds, replyTo = replyingTo?.id)
                    replyingTo = null
                }
            }
        }
    }

    val photosOpen = LocalAppConfig.current.switches.photos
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

    // La bulle qu'on corrige grandit avec la phrase : elle reste entière au-dessus de la barre.
    LaunchedEffect(correcting?.id) {
        val id = correcting?.id ?: return@LaunchedEffect
        fun bubble() = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }
        // Seulement quand une taille change : on peut remonter relire la conversation.
        snapshotFlow { bubble()?.size to listState.layoutInfo.viewportSize }.collect {
            val hidden = bubble()?.let { it.offset + it.size - listState.layoutInfo.viewportEndOffset } ?: 0
            if (hidden > 0) listState.scrollBy(hidden.toFloat())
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
                onBack = onBack,
                onCall = if (accepted) ({ sheet = ChatSheet.Call }) else null,
                onVideoCall = videoCallNow,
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
                                    menu = menu,
                                )
                                is ChatFeedItem.Single -> {
                                    val m = item.message
                                    // Modifié : l'ancien texte d'origine et l'ancienne traduction ne valent plus.
                                    val textKey = m.textKey
                                    val translatedFrom = if (m.kind == MessageKind.Text && !m.edited) {
                                        m.originalText ?: originals.getOrPut(m.id) { TranslatedOriginals.get(m.id) }
                                    } else {
                                        null
                                    }
                                    // Mon message traduit : le double toucher montre ce que j'avais écrit.
                                    // Le sien : mention « Traduit », double toucher traduit comme d'habitude.
                                    val original = translatedFrom?.takeIf { m.senderId == store.myId }
                                    if (m.id == correcting?.id) {
                                        CorrectingBubble(correction) {
                                            if (it.text.length <= MAX_DRAFT) correction = it
                                        }
                                        return@items
                                    }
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
                                        menu = menu,
                                        quote = quoteOf(m, store, conv.partnerName, now, zone) { id ->
                                            store.focusOn(id)
                                            feedIndexOf(groupedByDay.map { it.second }, id)?.let {
                                                scope.launch { listState.scrollToItem(it) }
                                            }
                                        },
                                        onReply = if (accepted && m.sent && !m.deleted) {
                                            {
                                                correcting = null
                                                replyingTo = m
                                            }
                                        } else {
                                            null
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
                justKept?.let { m ->
                    LaunchedEffect(m.id) {
                        delay(KEPT_NOTE_MS)
                        justKept = null
                    }
                    KeptNote(
                        onWords = if (m.kind == MessageKind.Text && m.senderId != store.myId) {
                            {
                                justKept = null
                                sheet = ChatSheet.Message(m)
                            }
                        } else {
                            null
                        },
                    )
                }
                replyingTo?.let { m ->
                    ReplyBar(
                        if (m.senderId == store.myId) stringResource(Res.string.you) else conv.partnerName,
                        m.snippet(now, zone).text(),
                    ) { replyingTo = null }
                }
                val target = correcting
                when {
                    target != null -> {
                        KikoBackHandler { correcting = null }
                        CorrectingBar(
                            canSend = correction.text.isNotBlank() && correction.text.trim() != target.body.trim(),
                            onCancel = { correcting = null },
                            onExplain = { sheet = ChatSheet.Correct(target, correction.text) },
                            onSend = {
                                store.sendCorrection(target, correction.text, note = null, tags = emptyList())
                                correcting = null
                            },
                        )
                    }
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
                                { sheet = ChatSheet.Report() },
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
                                store.send(draft, replyTo = replyingTo?.id)
                                replyingTo = null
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
                                    val id = store.send(translated, original, replyTo = replyingTo?.id)
                                    replyingTo = null
                                    if (id != null && original != null) originals[id] = original
                                    draft = ""
                                }
                            }
                        },
                        placeholder = stringResource(Res.string.chat_input_short),
                        // Le logo de traduction : les réglages de traduction de ce chat.
                        onHelp = if (toneService != null && accepted) ({ sheet = ChatSheet.WriteHelp }) else null,
                        onHelpLongPress =
                            if (toneService != null && accepted) ({ sheet = ChatSheet.WriteHelp }) else null,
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
                        onAttach = if (photosOpen) {
                            {
                                localError = null
                                pickPhoto.launch()
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }

        menu.target?.let { target ->
            // Relu à chaque fois : le message a pu changer pendant que le menu est ouvert.
            val m = store.message(target.message.id)?.takeUnless { it.deleted }
            if (m == null) {
                LaunchedEffect(Unit) { menu.closed() }
                return@let
            }
            val mine = m.senderId == store.myId
            MessageMenu(
                menu = menu,
                target = target.copy(message = m),
                mine = mine,
                actions = messageActions(
                    m,
                    MenuContext(
                        mine = mine,
                        accepted = accepted,
                        canEdit = accepted && m.canStillEdit(store.myId, now),
                        kept = store.isKept(m.id),
                        canTranslate = translations.available,
                        canRegisters = threeRegisters != null,
                    ),
                ),
                reaction = m.reactions[store.myId],
                onReact = if (accepted && m.sent) {
                    {
                        menu.close()
                        store.react(m, it)
                    }
                } else {
                    null
                },
            ) { action ->
                menu.close()
                when (action) {
                    MessageAction.Retry -> store.retry(m)
                    MessageAction.Reply -> {
                        correcting = null
                        replyingTo = m
                    }
                    MessageAction.Copy -> clipboard.setText(AnnotatedString(m.correction()?.corrected ?: m.body))
                    MessageAction.Keep -> {
                        store.toggleKept(m)
                        justKept = m
                    }
                    MessageAction.Unkeep -> store.toggleKept(m)
                    MessageAction.Edit -> sheet = ChatSheet.Edit(m)
                    MessageAction.Delete -> {
                        if (replyingTo?.id == m.id) replyingTo = null
                        store.delete(m)
                    }
                    MessageAction.Translate -> {
                        val original = m.originalText ?: originals[m.id]
                        if (mine && original != null) {
                            translations.toggleOriginal(m.textKey, original)
                        } else {
                            translations.toggle(m.textKey, m.body, theirLanguage, myLanguage, orReverse = mine)
                        }
                    }
                    MessageAction.Correct -> startCorrecting(m)
                    MessageAction.Words -> sheet = ChatSheet.Message(m)
                    MessageAction.Report -> sheet = ChatSheet.Report(m)
                    MessageAction.Registers -> sheet = ChatSheet.ThreeRegisters(m.body, null, m.id)
                    MessageAction.Repeat -> {
                        player.stop()
                        playing = null
                        m.mediaPath?.let(store::loadMedia)
                        sheet = ChatSheet.Repeat(m)
                    }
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
                            onReport = { sheet = ChatSheet.Report() },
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
                        is ChatSheet.Report -> ReportSheet(
                            name = conv.partnerName,
                            busy = store.busy,
                            quote = open.message?.let { Quote(conv.partnerName, it.snippet(now, zone).text(), null) },
                            onSend = { reason, details, block ->
                                store.report(reason, details, block, open.message?.id)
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
                                    translations.toggle(m.textKey, m.body, theirLanguage, myLanguage)
                                    sheet = null
                                }
                            } else {
                                null
                            },
                            onCorrect = if (accepted) ({ startCorrecting(open.message) }) else null,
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
                            draft = open.draft,
                            onSend = { corrected, note, tags ->
                                store.sendCorrection(open.message, corrected, note, tags)
                                correcting = null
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
