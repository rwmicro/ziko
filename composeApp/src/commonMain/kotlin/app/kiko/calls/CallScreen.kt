@file:OptIn(ExperimentalTime::class)

package app.kiko.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kiko.Languages
import app.kiko.chats.ReportSheet
import app.kiko.chats.SheetOverlay
import app.kiko.data.ReportReason
import androidx.compose.runtime.snapshotFlow
import app.kiko.data.CallPrompterRequest
import app.kiko.data.SubtitleTranslateRequest
import app.kiko.data.CallPerson
import app.kiko.data.TranscriptionAccess
import androidx.compose.runtime.DisposableEffect
import app.kiko.ui.components.LocalKikoWindow
import app.kiko.ui.components.kikoCentered
import app.kiko.ui.components.kikoFormFrame
import kotlinx.coroutines.launch
import app.kiko.data.CallTranscriptLine
import app.kiko.data.DemoCallAssistService
import app.kiko.data.LocalCallAssist
import app.kiko.data.PrompterResult
import app.kiko.i18n.text
import app.kiko.resources.Res
import app.kiko.resources.call_answer
import app.kiko.resources.call_camera
import app.kiko.resources.call_camera_on
import app.kiko.resources.call_connecting
import app.kiko.resources.call_ended
import app.kiko.resources.call_half
import app.kiko.resources.call_half_left
import app.kiko.resources.call_hang_up
import app.kiko.resources.call_incoming
import app.kiko.resources.call_mic
import app.kiko.resources.call_muted
import app.kiko.resources.call_note_added
import app.kiko.resources.call_note_placeholder
import app.kiko.resources.call_note_word
import app.kiko.resources.call_prompter_button
import app.kiko.resources.call_reconnecting
import app.kiko.resources.call_ringing
import app.kiko.resources.call_ringing_video
import app.kiko.resources.call_speaker
import app.kiko.resources.call_status_a11y
import app.kiko.resources.call_subtitles_toggle
import app.kiko.resources.common_cancel
import app.kiko.resources.common_close
import app.kiko.resources.common_online
import app.kiko.resources.common_refuse
import app.kiko.ui.components.KikoAvatar
import app.kiko.ui.components.KikoButton
import app.kiko.ui.components.KikoButtonSize
import app.kiko.ui.components.KikoButtonStyle
import app.kiko.ui.components.KikoIcons
import app.kiko.ui.components.KikoTextField
import app.kiko.ui.theme.Kiko
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import androidx.compose.runtime.mutableStateMapOf
import app.kiko.data.CallTopic
import app.kiko.data.LocalBalance
import app.kiko.resources.call_half_over
import app.kiko.resources.call_half_plus_two
import app.kiko.resources.call_half_skip
import app.kiko.resources.call_topics_failed
import app.kiko.resources.call_topics_loading
import app.kiko.resources.call_topics_more
import app.kiko.resources.call_topics_open
import kotlin.random.Random
import kotlin.time.Instant

/**
 * L'écran d'appel, par-dessus toute l'app tant qu'un appel est en cours. Sur iPhone, CallKit montre
 * aussi le sien (écran verrouillé, îlot dynamique) ; sur Android, la notification d'appel.
 */
@Composable
fun CallOverlay(
    controller: CallController = Calls.controller,
    /** Langue apprise et langue natale : l'appel alterne de l'une à l'autre (50/50). */
    languages: Pair<String, String>? = null,
    /** Un mot entendu pendant l'appel part au carnet. */
    onNoteWord: ((CallWord) -> Unit)? = null,
    /** Un appel où l'on s'est vraiment parlé vient de finir : le résumé peut s'ouvrir. */
    onTalkEnded: (callId: String) -> Unit = {},
    /** Sous-titres et souffleur : réservés à Ziko Plus. */
    assistAllowed: Boolean = true,
    /** Signaler l'autre pendant l'appel (vidéo) : l'appel s'arrête à l'envoi. */
    onReport: ((conversationId: String, reason: ReportReason, details: String, block: Boolean) -> Unit)? = null,
) {
    val state by controller.state.collectAsState()
    val balance = LocalBalance.current
    val scope = rememberCoroutineScope()
    var talked by remember { mutableStateOf<String?>(null) }

    // Le minuteur moitié-moitié, partagé avec l'autre téléphone.
    val callId = state.callId
    val deviceTag = remember { Random.nextLong().toString(36) }
    val sync = remember(callId, controller.media) {
        callId?.let { HalfSync(controller.media as? CallPlanChannel, deviceTag) }
    }
    DisposableEffect(sync) {
        sync?.start()
        onDispose { sync?.stop() }
    }
    val active = state.phase == CallPhase.Active
    LaunchedEffect(sync, active) {
        if (sync == null || callId == null || !active) return@LaunchedEffect
        val info = balance?.let { runCatching { it.callPlan(callId) }.getOrNull() }
        val started = info?.answeredAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
            ?: state.startedAt ?: Clock.System.now()
        val first = info?.first ?: languages?.first ?: return@LaunchedEffect
        val second = info?.second ?: languages?.second ?: return@LaunchedEffect
        sync.base(HalfPlan.of(first, second, started.toEpochMilliseconds(), info?.minutes ?: DEFAULT_CALL_MINUTES))
    }
    val plan = sync?.plan?.collectAsState()?.value
    var lastPlan by remember { mutableStateOf<HalfPlan?>(null) }
    LaunchedEffect(plan) { if (plan != null) lastPlan = plan }

    LaunchedEffect(state.phase, state.callId) {
        if (state.phase == CallPhase.Active && state.callId != null) talked = state.callId
        if (state.phase == CallPhase.Ended || state.phase == CallPhase.Idle) {
            talked?.let { id ->
                // Sans sous-titres, le temps de chaque langue vient du minuteur.
                val seconds = lastPlan?.timerSeconds(Clock.System.now().toEpochMilliseconds()).orEmpty()
                if (balance != null && seconds.isNotEmpty()) {
                    scope.launch { runCatching { balance.recordSpeech(id, seconds, "timer") } }
                }
                onTalkEnded(id)
            }
            talked = null
        }
    }
    // La personne qu'on signale : la feuille reste ouverte même si l'autre raccroche.
    var reported by remember { mutableStateOf<CallState?>(null) }
    val video = rememberCallVideoActions(
        controller,
        state,
        onReport = remember(controller, onReport != null) {
            {
                controller.showPartner(false)
                reported = controller.state.value
            }.takeIf { onReport != null }
        },
    )
    // Un mot tapé à la main n'a pas de langue : celle de la moitié en cours, jamais la mienne.
    val noteWord: ((CallWord) -> Unit)? = onNoteWord?.let { note ->
        { word ->
            val now = Clock.System.now().toEpochMilliseconds()
            note(word.copy(language = word.language ?: plan?.noteLanguage(now, languages?.second)))
        }
    }
    if (state.phase != CallPhase.Idle) CallScreen(
        state = state,
        video = video,
        onAnswer = { state.callId?.let(controller::answer) },
        onHangUp = { if (state.phase == CallPhase.Ended) controller.dismiss() else controller.hangUp() },
        onMute = controller::toggleMute,
        onSpeaker = controller::toggleSpeaker,
        onNoteWord = noteWord,
        transcriptChannel = controller.media as? CallTranscriptChannel,
        languages = languages,
        assistAllowed = assistAllowed,
        plan = plan,
        onSpokenSeconds = { id, seconds ->
            if (balance != null && seconds.isNotEmpty()) {
                scope.launch { runCatching { balance.recordSpeech(id, seconds, "speech") } }
            }
        },
        extra = {
            if (state.phase == CallPhase.Active) {
                CallHelpers(
                    state = state,
                    plan = plan,
                    onPlusTwo = {
                        sync?.change { it.plusTwoMinutes(Clock.System.now().toEpochMilliseconds(), deviceTag) }
                    },
                    onSkip = { sync?.change { it.skipNow(Clock.System.now().toEpochMilliseconds(), deviceTag) } },
                    onNoteWord = noteWord,
                )
            }
        },
    )
    val target = reported
    val conversation = target?.conversationId
    if (onReport != null && conversation != null) {
        Box(Modifier.fillMaxSize()) {
            SheetOverlay(onDismiss = { reported = null }) {
                ReportSheet(
                    name = target.partnerName,
                    busy = false,
                    quote = null,
                    onSend = { reason, details, block ->
                        reported = null
                        // Pas de « Comment s'est passé l'appel ? » après un signalement.
                        talked = null
                        if (controller.state.value.callId == target.callId) controller.hangUp()
                        onReport(conversation, reason, details, block)
                    },
                    onCancel = { reported = null },
                )
            }
        }
    }
}

/**
 * Pendant l'appel (maquette 20) : la langue du moment et le temps qui reste, « +2 min » et
 * « Passer maintenant », les idées de sujets « si ça coince », et les mots notés.
 */
@Composable
private fun CallHelpers(
    state: CallState,
    plan: HalfPlan?,
    onPlusTwo: () -> Unit,
    onSkip: () -> Unit,
    onNoteWord: ((CallWord) -> Unit)?,
) {
    var now by remember { mutableStateOf(Clock.System.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Clock.System.now()
            delay(1000)
        }
    }
    var word by remember { mutableStateOf("") }
    val noted = remember { mutableStateListOf<String>() }
    Column(
        Modifier.fillMaxWidth().padding(top = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (plan != null) {
            val t = now.toEpochMilliseconds()
            val code = plan.languageAt(t)
            HalfPill(plan, t)
            if (!plan.isOver(t)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KikoButton(
                        stringResource(Res.string.call_half_plus_two),
                        onPlusTwo,
                        size = KikoButtonSize.Small,
                        style = KikoButtonStyle.White,
                        keepCase = true,
                    )
                    KikoButton(
                        stringResource(Res.string.call_half_skip),
                        onSkip,
                        size = KikoButtonSize.Small,
                        style = KikoButtonStyle.White,
                        keepCase = true,
                    )
                }
            }
            state.callId?.let { TopicIdeas(it, code, plan.halfIndex(t)) }
        }
        if (onNoteWord != null) {
            noted.forEach {
                Text(
                    "$it · " + stringResource(Res.string.call_note_added) + " ✓",
                    style = Kiko.type.caption,
                    color = Color.White,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KikoTextField(
                    word,
                    { word = it.take(80) },
                    Modifier.weight(1f),
                    placeholder = stringResource(Res.string.call_note_placeholder),
                )
                KikoButton(
                    stringResource(Res.string.call_note_word),
                    {
                        val w = word.trim()
                        if (w.isNotEmpty()) {
                            onNoteWord(CallWord(w, state.partnerName))
                            noted.add(w)
                            word = ""
                        }
                    },
                    size = KikoButtonSize.Small,
                    style = KikoButtonStyle.White,
                    keepCase = true,
                )
            }
        }
    }
}

/** « Moitié en indonésien · 4:12 » : la langue du moment et ce qu'il en reste. */
@Composable
private fun HalfPill(
    plan: HalfPlan,
    atMillis: Long,
    modifier: Modifier = Modifier,
    face: Color = Color.White.copy(alpha = 0.2f),
) {
    val code = plan.languageAt(atMillis)
    val label = if (plan.isOver(atMillis)) {
        stringResource(Res.string.call_half_over)
    } else {
        stringResource(Res.string.call_half, Languages.byCode(code)?.inSentence() ?: code) + " · " +
            stringResource(Res.string.call_half_left, elapsed(plan.leftMillis(atMillis) / 1000))
    }
    Text(
        label,
        style = Kiko.type.captionStrong,
        color = Color.White,
        modifier = modifier.background(face, CircleShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/**
 * « Si ça coince » : 3 idées de sujets pour la moitié en cours, demandées au début de chaque moitié
 * et gardées jusqu'à la suivante ; « Autres idées » en redemande sans répéter les précédentes.
 */
@Composable
private fun TopicIdeas(callId: String, halfLanguage: String, halfIndex: Int) {
    val balance = LocalBalance.current ?: return
    val scope = rememberCoroutineScope()
    val cache = remember(callId) { mutableStateMapOf<Int, List<CallTopic>>() }
    val proposed = remember(callId) { mutableStateListOf<String>() }
    var open by remember(callId) { mutableStateOf(false) }
    var loading by remember(callId) { mutableStateOf(false) }
    var failed by remember(callId) { mutableStateOf(false) }

    fun load(force: Boolean) {
        if (loading || (!force && cache.containsKey(halfIndex))) return
        val half = halfIndex
        scope.launch {
            loading = true
            failed = false
            val topics = runCatching { balance.topics(callId, halfLanguage, proposed.toList()) }.getOrNull()
            loading = false
            if (topics.isNullOrEmpty()) {
                failed = true
            } else {
                cache[half] = topics
                proposed.addAll(topics.map { it.label })
            }
        }
    }
    LaunchedEffect(callId, halfIndex) { load(force = false) }

    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(Res.string.call_topics_open),
            style = Kiko.type.captionStrong,
            color = Color.White,
            modifier = Modifier.fillMaxWidth().clickable { open = !open },
        )
        if (open) {
            val topics = cache[halfIndex].orEmpty()
            when {
                loading && topics.isEmpty() -> Text(
                    stringResource(Res.string.call_topics_loading),
                    style = Kiko.type.caption,
                    color = Color.White.copy(alpha = 0.8f),
                )
                failed && topics.isEmpty() -> Text(
                    stringResource(Res.string.call_topics_failed),
                    style = Kiko.type.caption,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }
            topics.forEach { topic ->
                Column {
                    Text(topic.label, style = Kiko.type.bodyStrong, color = Color.White)
                    Text(topic.question, style = Kiko.type.body, color = Color.White.copy(alpha = 0.85f))
                }
            }
            KikoButton(
                stringResource(Res.string.call_topics_more),
                { load(force = true) },
                size = KikoButtonSize.Small,
                style = KikoButtonStyle.White,
                keepCase = true,
            )
        }
    }
}

/** Durée réservée quand le serveur ne répond pas. */
private const val DEFAULT_CALL_MINUTES = 20

/** L'appel alterne de langue toutes les cinq minutes. */
private const val HALF_SECONDS = 300L

/** Le souffleur reçoit les 30 dernières secondes de transcription. */
private const val PROMPTER_WINDOW_MS = 30_000L

/** « Ayu, natif id, apprend fr, niveau B1 » : ce que les prompts attendent. */
private fun describe(person: CallPerson, fallbackName: String): String = buildList {
    add(person.firstName.ifBlank { fallbackName }.ifBlank { "Partenaire" })
    person.native?.let { add("natif $it") }
    person.learning?.let { add("apprend $it") }
    person.level?.let { add("niveau $it") }
}.joinToString(", ")

@Composable
internal fun CallScreen(
    state: CallState,
    onAnswer: () -> Unit,
    onHangUp: () -> Unit,
    onMute: () -> Unit,
    onSpeaker: () -> Unit,
    onNoteWord: ((CallWord) -> Unit)? = null,
    /** Le son de l'appel, s'il sait transcrire : sinon, pas de sous-titres réels. */
    transcriptChannel: CallTranscriptChannel? = null,
    /** Langue apprise et langue natale, pour savoir dans quelle langue on parle (50/50). */
    languages: Pair<String, String>? = null,
    /** Sous-titres et souffleur : réservés à Ziko Plus. */
    assistAllowed: Boolean = true,
    /** Le minuteur moitié-moitié partagé ; sans lui, l'alternance toutes les 5 minutes. */
    plan: HalfPlan? = null,
    /** À la fin : les secondes que j'ai parlées dans chaque langue, mesurées par la transcription. */
    onSpokenSeconds: (callId: String, seconds: Map<String, Int>) -> Unit = { _, _ -> },
    /** L'image, quand le téléphone et le serveur le permettent. */
    video: CallVideoActions? = null,
    extra: @Composable () -> Unit = {},
) {
    val c = Kiko.colors
    val service = LocalCallAssist.current
    val callAssist = service.takeIf { assistAllowed }
    val scope = rememberCoroutineScope()
    var now by remember { mutableStateOf(Clock.System.now()) }
    var subtitlesOn by remember(state.callId) { mutableStateOf(false) }
    var prompterOpen by remember(state.callId) { mutableStateOf(false) }
    var prompterLoading by remember(state.callId) { mutableStateOf(false) }
    var prompterResult by remember(state.callId) { mutableStateOf<PrompterResult?>(null) }
    var spokenIndex by remember(state.callId) { mutableStateOf<Int?>(null) }
    val transcriptLines = remember(state.callId) { mutableStateListOf<CallTranscriptLine>() }
    val speak = rememberEarpieceVoice()

    // Qui parle : rempli par call-transcribe-token (prénoms, langues, niveaux).
    var people by remember(state.callId) { mutableStateOf<TranscriptionAccess?>(null) }
    val me = people?.me ?: CallPerson(native = languages?.second, learning = languages?.first)
    val partner = people?.partner ?: CallPerson(
        firstName = state.partnerName,
        native = languages?.first,
        learning = languages?.second,
    )
    val halfLanguage = plan?.languageAt(now.toEpochMilliseconds()) ?: languages?.let { (learning, native) ->
        state.startedAt?.let { started ->
            val seconds = (now - started).inWholeSeconds.coerceAtLeast(0)
            if ((seconds / HALF_SECONDS) % 2 == 0L) learning else native
        }
    }

    // Transcription réelle, lignes échangées avec l'autre. Elle existe même sans Ziko Plus : c'est
    // l'autre qui peut l'avoir, et me demander mon accord.
    val callId = state.callId
    val live = remember(callId, transcriptChannel, service) {
        if (callId == null || transcriptChannel == null || service == null) {
            null
        } else {
            LiveTranscription(
                channel = transcriptChannel,
                access = { local -> service.transcriptionAccess(callId, local)?.also { people = it } },
                partnerName = state.partnerName,
                meName = me.firstName.ifBlank { "Moi" },
                scope = scope,
                now = { Clock.System.now().toEpochMilliseconds() },
            )
        }
    }
    DisposableEffect(live) {
        live?.start()
        onDispose {
            live?.stop()
            if (live != null && callId != null) onSpokenSeconds(callId, live.spokenSeconds())
        }
    }
    LaunchedEffect(live, halfLanguage) {
        if (halfLanguage != null) live?.setLanguage(halfLanguage)
    }
    LaunchedEffect(live, subtitlesOn) {
        if (subtitlesOn) live?.want()
    }
    val turnSubtitlesOff = {
        subtitlesOn = false
        live?.leave()
        Unit
    }
    val subtitles = live?.status?.collectAsState()?.value ?: SubtitlesStatus()
    val sharingUnseen = subtitles.sharing && !subtitlesOn
    LaunchedEffect(live) {
        live ?: return@LaunchedEffect
        live.lines.collect { incoming ->
            incoming.forEach { line ->
                val at = transcriptLines.indexOfFirst { it.id == line.id }
                if (at < 0) {
                    transcriptLines.add(line)
                } else if (!transcriptLines[at].isFinal) {
                    transcriptLines[at] = line.copy(
                        translation = transcriptLines[at].translation,
                        words = transcriptLines[at].words,
                        language = transcriptLines[at].language,
                    )
                }
            }
        }
    }

    LaunchedEffect(subtitlesOn, state.callId, callAssist) {
        if (subtitlesOn && transcriptLines.isEmpty() && callAssist is DemoCallAssistService) {
            transcriptLines.addAll(DemoCallAssistService.demoLines(state.partnerName))
        }
    }

    // Seuls les résultats finaux partent à la traduction ; la transcription s'affiche
    // tout de suite et la traduction la rejoint quand elle arrive.
    val pendingTranslations = remember(state.callId) { mutableSetOf<String>() }
    LaunchedEffect(subtitlesOn, callAssist) {
        if (!subtitlesOn || callAssist == null) return@LaunchedEffect
        val effectScope = this
        snapshotFlow { transcriptLines.filter { it.isFinal && it.translation == null }.map { it.id } }
            .collect { ids ->
                ids.filter { pendingTranslations.add(it) }.forEach { id ->
                    effectScope.launch {
                        val index = transcriptLines.indexOfFirst { it.id == id }
                        if (index < 0) return@launch
                        val line = transcriptLines[index]
                        val context = transcriptLines.take(index).filter { it.isFinal }.takeLast(4)
                            .map { it.speakerName to it.text }
                        val speaker = if (line.isMe) me else partner
                        // La phrase est dans la langue de la moitié en cours : son apprenant est
                        // celui des deux qui apprend cette langue.
                        val spoken = halfLanguage ?: speaker.native
                        val learner = if (spoken != null && partner.learning == spoken) partner else me
                        val result = runCatching {
                            callAssist.translateSubtitle(
                                SubtitleTranslateRequest(
                                    callLanguages = listOfNotNull(me.native, me.learning).distinct()
                                        .joinToString(", ").ifBlank { "fr, id" },
                                    speakerLabel = describe(speaker, line.speakerName),
                                    readerNativeLanguage = me.native ?: "fr",
                                    learnerDescription = describe(learner, learner.firstName),
                                    learnerLevel = learner.level ?: "inconnu",
                                    context = context,
                                    phrase = line.text,
                                ),
                            )
                        }.getOrNull() ?: return@launch
                        val at = transcriptLines.indexOfFirst { it.id == id }
                        if (at >= 0 && result.traduction != null) {
                            transcriptLines[at] = transcriptLines[at].copy(
                                translation = result.traduction,
                                words = result.mots,
                                language = spoken,
                            )
                        }
                    }
                }
            }
    }

    LaunchedEffect(state.phase) {
        while (state.phase == CallPhase.Active || state.phase == CallPhase.Reconnecting) {
            now = Clock.System.now()
            delay(1000)
        }
    }
    val status =
        when (state.phase) {
            CallPhase.Calling -> stringResource(
                if (state.video.wanted) Res.string.call_ringing_video else Res.string.call_ringing,
                state.partnerName,
            )
            CallPhase.Incoming -> stringResource(Res.string.call_incoming)
            CallPhase.Connecting -> stringResource(Res.string.call_connecting)
            CallPhase.Active ->
                state.startedAt?.let { elapsed((now - it).inWholeSeconds) } ?: stringResource(
                    Res.string.common_online,
                )
            CallPhase.Reconnecting -> stringResource(Res.string.call_reconnecting)
            CallPhase.Ended -> state.message?.text() ?: stringResource(Res.string.call_ended)
            CallPhase.Idle -> ""
        }
    val a11y = stringResource(Res.string.call_status_a11y, state.partnerName, status)
    val showLiveAssist = state.phase == CallPhase.Active && (subtitlesOn || prompterOpen)
    val talking = state.phase == CallPhase.Active || state.phase == CallPhase.Reconnecting
    // Une image à montrer : la scène vidéo, avec le même en-tête et les mêmes boutons que les sous-titres.
    val stage = video.takeIf { talking && state.video.onScreen }
    val sky = if (showLiveAssist || stage != null) {
        Brush.verticalGradient(listOf(CallNavyTop, CallNavyBottom))
    } else {
        Brush.verticalGradient(listOf(c.primaryDark, c.primary))
    }
    val tablet = LocalKikoWindow.current.isTablet
    val togglePrompter: () -> Unit = {
        val next = !prompterOpen
        prompterOpen = next
        if (next && callAssist != null) {
            val unfinished = transcriptLines.lastOrNull { it.isMe && !it.isFinal }?.text.orEmpty()
            val since = Clock.System.now().toEpochMilliseconds() - PROMPTER_WINDOW_MS
            // Les 30 dernières secondes (les lignes de démo n'ont pas d'heure : toutes comptent).
            val history = transcriptLines
                .filter { it.isFinal && (it.atMillis == 0L || it.atMillis >= since) }
                .takeLast(8)
                .map { it.speakerName to it.text }
            scope.launch {
                prompterLoading = true
                prompterResult = runCatching {
                    callAssist.askPrompter(
                        CallPrompterRequest(
                            learnerDescription = describe(me, me.firstName.ifBlank { "Moi" }),
                            partnerDescription = describe(partner, state.partnerName),
                            transcript30s = history,
                            unfinishedPhrase = unfinished,
                        ),
                    )
                }.getOrNull()
                prompterLoading = false
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(sky)
            // L'écran d'appel arrête les touchers destinés à l'app en dessous.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
    ) {
        if (stage != null) PartnerVideoBackdrop(state, stage)
        if (showLiveAssist || stage != null) {
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .kikoCentered()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    KikoAvatar(state.partnerName, size = 40.dp, ring = true)
                    Column(Modifier.weight(1f)) {
                        Text(state.partnerName, style = Kiko.type.bodyStrong, color = Color.White)
                        Text(
                            status,
                            style = Kiko.type.caption,
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.semantics { contentDescription = a11y },
                        )
                    }
                    if (callAssist != null) {
                        Text(
                            stringResource(Res.string.call_subtitles_toggle),
                            style = Kiko.type.captionStrong,
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White.copy(alpha = if (subtitlesOn) 0.22f else 0.12f))
                                .clickable { if (subtitlesOn) turnSubtitlesOff() else subtitlesOn = true }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }

                if (sharingUnseen) SharingVoicePill(turnSubtitlesOff, Modifier.align(Alignment.CenterHorizontally))
                if (stage != null) {
                    plan?.let {
                        HalfPill(
                            it,
                            now.toEpochMilliseconds(),
                            Modifier.align(Alignment.CenterHorizontally),
                            face = OnVideo,
                        )
                    }
                    VideoStageArea(state, stage, Modifier.weight(1f).fillMaxWidth())
                }
                if (showLiveAssist) {
                    SubtitlesTranscriptList(
                        lines = transcriptLines,
                        partnerName = state.partnerName,
                        onNoteWord = onNoteWord,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                            .then(if (stage != null) OnVideoPanel else Modifier),
                        answer = subtitles.partner,
                    )
                } else if (state.video.missing) {
                    CameraMissingNote(state.video, Modifier.align(Alignment.CenterHorizontally))
                }

                if (prompterOpen) {
                    SouffleurCard(
                        loading = prompterLoading,
                        result = prompterResult,
                        spokenIndex = spokenIndex,
                        onSpeak = { idx, text ->
                            spokenIndex = idx
                            (me.learning ?: languages?.first)?.let { speak(text, it) }
                        },
                    )
                }

                // Avec la caméra, cinq boutons : leurs noms ne tiennent plus, le lecteur d'écran les dit.
                val labels = video == null
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    RoundButton(
                        KikoIcons.Mic,
                        stringResource(if (state.muted) Res.string.call_muted else Res.string.call_mic),
                        if (state.muted) Color.White else Color.White.copy(alpha = 0.18f),
                        onMute,
                        tint = if (state.muted) CallNavyTop else Color.White,
                        size = 58.dp,
                        labelled = labels,
                    )
                    RoundButton(
                        KikoIcons.Speaker,
                        stringResource(Res.string.call_speaker),
                        if (state.speaker) Color.White else Color.White.copy(alpha = 0.18f),
                        onSpeaker,
                        tint = if (state.speaker) CallNavyTop else Color.White,
                        size = 58.dp,
                        labelled = labels,
                    )
                    if (video != null) {
                        CameraButton(state.video.camera, video.toggleCamera, CallNavyTop, 58.dp, labels)
                    }
                    if (callAssist != null) {
                        RoundButton(
                            KikoIcons.Lightbulb,
                            stringResource(Res.string.call_prompter_button),
                            CallPrompterAmber,
                            togglePrompter,
                            tint = CallNavyTop,
                            size = 58.dp,
                            labelled = labels,
                        )
                    }
                    RoundButton(
                        KikoIcons.Phone,
                        stringResource(Res.string.call_hang_up),
                        c.error,
                        onHangUp,
                        size = 58.dp,
                        labelled = labels,
                    )
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .kikoFormFrame()
                    .padding(horizontal = 28.dp, vertical = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Sur un petit écran, c'est le haut qui défile : « Raccrocher » reste toujours entier.
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (state.phase == CallPhase.Active && callAssist != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Text(
                                stringResource(Res.string.call_subtitles_toggle),
                                style = Kiko.type.captionStrong,
                                color = Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.White.copy(alpha = 0.2f))
                                    .clickable { subtitlesOn = true }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    } else {
                        Spacer(Modifier.height(40.dp))
                    }
                    KikoAvatar(
                        state.partnerName,
                        size = if (tablet) 176.dp else 132.dp,
                        ring = state.phase == CallPhase.Active,
                    )
                    Spacer(Modifier.height(22.dp))
                    Text(state.partnerName, style = Kiko.type.title, color = Color.White, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        status,
                        style = Kiko.type.body,
                        color = Color.White.copy(alpha = 0.85f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { contentDescription = a11y },
                    )
                    if (sharingUnseen) SharingVoicePill(turnSubtitlesOff, Modifier.padding(top = 14.dp))
                    if (talking && video != null && state.video.asksToShow) {
                        PartnerCameraCard(state.partnerName, video.showPartner, Modifier.padding(top = 14.dp))
                    }
                    if (talking && state.video.missing) CameraMissingNote(state.video, Modifier.padding(top = 14.dp))
                    extra()
                }
                Spacer(Modifier.height(12.dp))
                // Quatre boutons avec la caméra : un peu plus petits, pour tenir sur un petit téléphone.
                val roundSize = if (video != null) 58.dp else 72.dp
                when (state.phase) {
                    CallPhase.Incoming ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            RoundButton(KikoIcons.Close, stringResource(Res.string.common_refuse), c.error, onHangUp)
                            RoundButton(KikoIcons.Phone, stringResource(Res.string.call_answer), c.ok, onAnswer)
                        }
                    CallPhase.Ended ->
                        RoundButton(
                            KikoIcons.Check,
                            stringResource(Res.string.common_close),
                            Color.White.copy(alpha = 0.22f),
                            onHangUp,
                        )
                    else ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(28.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                RoundButton(
                                    KikoIcons.Mic,
                                    stringResource(if (state.muted) Res.string.call_muted else Res.string.call_mic),
                                    if (state.muted) Color.White else Color.White.copy(alpha = 0.22f),
                                    onMute,
                                    tint = if (state.muted) c.primaryDark else Color.White,
                                    size = roundSize,
                                )
                                RoundButton(
                                    KikoIcons.Speaker,
                                    stringResource(Res.string.call_speaker),
                                    if (state.speaker) Color.White else Color.White.copy(alpha = 0.22f),
                                    onSpeaker,
                                    tint = if (state.speaker) c.primaryDark else Color.White,
                                    size = roundSize,
                                )
                                if (video != null && talking) {
                                    CameraButton(state.video.camera, video.toggleCamera, c.primaryDark, roundSize)
                                }
                                if (state.phase == CallPhase.Active && callAssist != null) {
                                    RoundButton(
                                        KikoIcons.Lightbulb,
                                        stringResource(Res.string.call_prompter_button),
                                        CallPrompterAmber,
                                        togglePrompter,
                                        tint = CallNavyTop,
                                        size = roundSize,
                                    )
                                }
                            }
                            RoundButton(
                                KikoIcons.Phone,
                                stringResource(
                                    if (state.phase ==
                                        CallPhase.Calling
                                    ) {
                                        Res.string.common_cancel
                                    } else {
                                        Res.string.call_hang_up
                                    },
                                ),
                                c.error,
                                onHangUp,
                            )
                        }
                }
            }
        }
        if (subtitles.asked) {
            SubtitlesRequestCard(
                partnerName = state.partnerName,
                onAccept = { live?.accept() },
                onRefuse = { live?.refuse() },
                modifier = Modifier.align(Alignment.TopCenter).safeDrawingPadding()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun CameraButton(
    on: Boolean,
    onClick: () -> Unit,
    onTint: Color,
    size: androidx.compose.ui.unit.Dp,
    labelled: Boolean = true,
) {
    RoundButton(
        KikoIcons.Video,
        stringResource(if (on) Res.string.call_camera_on else Res.string.call_camera),
        if (on) Color.White else Color.White.copy(alpha = 0.2f),
        onClick,
        tint = if (on) onTint else Color.White,
        size = size,
        labelled = labelled,
    )
}

@Composable
private fun RoundButton(
    icon: ImageVector,
    label: String,
    face: Color,
    onClick: () -> Unit,
    tint: Color = Color.White,
    size: androidx.compose.ui.unit.Dp = 72.dp,
    labelled: Boolean = true,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(face)
                .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(size * 0.42f))
        }
        if (labelled) Text(label, style = Kiko.type.micro, color = Color.White)
    }
}

internal fun elapsed(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = (s % 60).toString().padStart(2, '0')
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$sec" else "$m:$sec"
}
