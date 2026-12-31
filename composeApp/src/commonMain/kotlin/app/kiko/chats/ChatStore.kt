@file:OptIn(ExperimentalTime::class)

package app.kiko.chats

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.kiko.data.AccountException
import app.kiko.data.CallPayload
import app.kiko.data.ChatBackground
import app.kiko.data.ChatMessage
import app.kiko.data.ChatService
import app.kiko.data.Conversation
import app.kiko.data.ConversationStatus
import app.kiko.data.CorrectionPayload
import app.kiko.data.MessageKind
import app.kiko.data.ReportReason
import app.kiko.data.VoicePayload
import app.kiko.data.call
import app.kiko.data.describe
import app.kiko.data.encode
import app.kiko.data.isRateLimited
import app.kiko.data.isTemporaryFailure
import app.kiko.data.mediaPath
import app.kiko.data.newMessageId
import app.kiko.partners.LearningTabs
import app.kiko.resources.Res
import app.kiko.resources.err_not_saved_on_device
import app.kiko.resources.report_thanks
import app.kiko.resources.report_thanks_blocked
import app.kiko.resources.search_message_too_old
import app.kiko.resources.thanks_for_correction
import app.kiko.ui.components.clearPhotoCache
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString

/** Une photo ou un vocal choisi sur l'appareil, prêt à partir. */
class MediaFile(val bytes: ByteArray, val contentType: String, val extension: String)

/**
 * État de l'onglet Discussions, partagé par la liste et le chat ouvert.
 * Il vit tant que l'écran principal vit, pour que le compteur de non-lus de l'onglet
 * reste à jour pendant qu'on est ailleurs dans l'app.
 *
 * Hors ligne : la liste et les derniers messages viennent de [cache], et ce que j'écris attend
 * dans sa file. La file part dans l'ordre dès que le serveur répond (voir [flushOutbox]) ;
 * l'identifiant de chaque message est créé par l'app, donc un envoi rejoué ne fait pas de doublon.
 */
class ChatStore(
    private val service: ChatService,
    private val scope: CoroutineScope,
    private val cache: ChatCache = MemoryChatCache(),
) {
    var conversations by mutableStateOf<List<Conversation>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** La conversation ouverte, ou null sur la liste. */
    var openId by mutableStateOf<String?>(null)
        private set
    var messages by mutableStateOf<List<ChatMessage>>(emptyList())
        private set
    var loadingMessages by mutableStateOf(false)
        private set

    /** Le message ouvert depuis la recherche : l'écran s'y arrête au lieu d'aller en bas. */
    var focusId by mutableStateOf<String?>(null)
        private set

    /** Le serveur n'a pas encore répondu : la place du message trouvé peut encore bouger. */
    var focusPending by mutableStateOf(false)
        private set

    /** Rechargement demandé en tirant la liste. */
    var refreshing by mutableStateOf(false)
        private set

    /** Jusqu'où l'autre a lu : mes messages jusqu'à cette date ont la double coche. */
    var partnerReadUpTo by mutableStateOf<Instant?>(null)
        private set

    /** Erreur d'une action dans le chat (envoi, réponse à une demande). */
    var chatError by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    /** « Ayu écrit… » dans la conversation ouverte. */
    var partnerTyping by mutableStateOf(false)
        private set

    /** Le serveur ne répond pas : on montre ce que l'appareil a gardé, la file attend. */
    var offline by mutableStateOf(false)
        private set

    /** Message bref après une action (signalement envoyé…), sur la liste. */
    var notice by mutableStateOf<String?>(null)
        private set

    /** Le filtre de la liste : il reste en place quand on revient d'une discussion. */
    var filter by mutableStateOf(ChatFilter.All)

    /** Les messages que je garde, le dernier gardé en premier. */
    var kept by mutableStateOf<List<ChatMessage>>(emptyList())
        private set

    /** Photos et vocaux déjà chargés, par chemin (cache LRU borné en nombre et en octets). */
    val media = mutableStateMapOf<String, ByteArray>()

    /** Chemins dont le chargement a échoué : un toucher relance. */
    val mediaErrors = mutableStateListOf<String>()

    /** Corrections déjà remerciées pendant cette session. */
    val thanked = mutableStateListOf<String>()

    /** Photos reçues que j'ai déjà découvertes ; les autres sont floutées. */
    val revealed = RevealedPhotos()

    private val mediaOrder = ArrayDeque<String>()
    private var mediaTotalBytes: Long = 0L
    private val mediaLoading = mutableSetOf<String>()
    private val pendingUploads = mutableMapOf<String, MediaFile>()
    private val outboxWake = Channel<Unit>(Channel.CONFLATED)

    /** Le serveur demande de ralentir : la file attend, mais on n'est pas « hors ligne ». */
    private var slowedDown = false
    private var typingJob: Job? = null
    private var typingReset: Job? = null
    private var startJob: Job? = null
    private var lastTypingSent = Instant.DISTANT_PAST

    /** Enregistre un média en mémoire tout en bornant la RAM (éviction LRU des plus anciens). */
    private fun putMedia(path: String, bytes: ByteArray) {
        media[path]?.let { old ->
            mediaTotalBytes -= old.size
            mediaOrder.remove(path)
        }
        media[path] = bytes
        mediaOrder.addLast(path)
        mediaTotalBytes += bytes.size
        while (mediaOrder.size > 1 && (mediaOrder.size > MAX_MEDIA_ENTRIES || mediaTotalBytes > MAX_MEDIA_BYTES)) {
            val oldest = mediaOrder.removeFirst()
            media.remove(oldest)?.let { mediaTotalBytes -= it.size }
        }
    }

    val myId: String? get() = service.myId
    val open: Conversation? get() = conversations.firstOrNull { it.id == openId }
    val unreadTotal: Int get() = conversations.sumOf { it.unread }

    /**
     * Montre la liste gardée sur l'appareil, la recharge, écoute les nouveaux messages et
     * vide la file d'envoi. Se reconnecte si le temps réel tombe. Idempotent : sans effet si déjà démarré.
     */
    fun start() {
        if (startJob?.isActive == true) return
        startJob = scope.launch {
            myId?.let { me -> local(Unit) { open(me) } }
            val saved = local(emptyList()) { conversations() }
            if (saved.isNotEmpty() && conversations.isEmpty()) {
                conversations = saved
                loading = false
            }
            launch { runOutbox() }
            launch { loadKept() }
            refresh()
            while (true) {
                try {
                    service.newMessages().collect { onIncoming(it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Réseau coupé : on réessaie un peu plus tard.
                }
                delay(5_000)
                refresh()
            }
        }
    }

    suspend fun refresh() {
        try {
            val list = service.conversations()
            conversations = list
            error = null
            offline = false
            local(Unit) { saveConversations(list) }
            wakeOutbox()
        } catch (e: AccountException) {
            if (e.isTemporaryFailure()) offline = true
            // Avec une liste gardée sur l'appareil, on la montre plutôt qu'une erreur.
            if (conversations.isEmpty()) error = e.describe()
        } finally {
            loading = false
        }
    }

    /** Retour au premier plan, réseau revenu… : la file retente tout de suite. */
    fun wakeOutbox() {
        outboxWake.trySend(Unit)
    }

    /** Déconnexion ou suppression du compte : l'appareil oublie les discussions et libère la RAM. */
    suspend fun forgetDevice() {
        startJob?.cancel()
        startJob = null
        typingJob?.cancel()
        typingJob = null
        typingReset?.cancel()
        typingReset = null
        openId = null
        conversations = emptyList()
        messages = emptyList()
        kept = emptyList()
        filter = ChatFilter.All
        media.clear()
        mediaOrder.clear()
        mediaTotalBytes = 0L
        mediaErrors.clear()
        mediaLoading.clear()
        pendingUploads.clear()
        thanked.clear()
        revealed.clear()
        LearningTabs.reset()
        clearPhotoCache()
        local(Unit) { clear() }
    }

    fun reload() {
        loading = true
        scope.launch { refresh() }
    }

    /** La liste tirée vers le bas. */
    fun pullToRefresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            try {
                refresh()
            } finally {
                refreshing = false
            }
        }
    }

    /** Cherche dans tous les messages ; lève une [AccountException] sans réseau. */
    suspend fun search(query: String): List<ChatMessage> = service.search(query)

    /** Une phrase à placer dans la saisie d'une discussion (identifiant, texte), jusqu'à ce qu'elle s'affiche. */
    var suggestedDraft by mutableStateOf<Pair<String, String>?>(null)
        private set

    fun suggestDraft(conversationId: String, text: String) {
        suggestedDraft = conversationId to text
    }

    fun draftShown() {
        suggestedDraft = null
    }

    /** [focus] : le message trouvé par la recherche, à montrer à l'ouverture. */
    fun openConversation(id: String, focus: ChatMessage? = null) {
        openId = id
        focusId = focus?.id
        focusPending = focus != null
        messages = emptyList()
        partnerReadUpTo = null
        chatError = null
        loadingMessages = true
        listenTyping()
        scope.launch {
            val saved = local(emptyList()) { messages(id) }
            if (openId != id) return@launch
            if (saved.isNotEmpty()) {
                messages = saved
                loadingMessages = false
                restoreQueuedMedia(saved)
            }
            try {
                val server = history(id, focus)
                rememberOriginals(server)
                local(Unit) { saveServerMessages(id, server) }
                if (openId != id) return@launch
                messages = mergeMessages(server, messages)
                offline = false
                focus?.let { checkFound(it, server) }
            } catch (e: AccountException) {
                if (e.isTemporaryFailure()) offline = true
                if (openId == id && (saved.isEmpty() || !e.isTemporaryFailure())) chatError = e.describe()
            } finally {
                if (openId == id) {
                    loadingMessages = false
                    focusPending = false
                }
            }
            if (openId != id) return@launch
            service.markRead(id)
            conversations = conversations.map { if (it.id == id) it.copy(unread = 0) else it }
            partnerReadUpTo = service.partnerReadUpTo(id)
        }
    }

    private suspend fun checkFound(focus: ChatMessage, server: List<ChatMessage>) {
        if (server.any { it.id == focus.id }) return
        focusId = null
        chatError = getString(Res.string.search_message_too_old)
    }

    /** Les derniers messages ; si [focus] est plus ancien, tout depuis sa date. */
    private suspend fun history(id: String, focus: ChatMessage?): List<ChatMessage> {
        val recent = service.messages(id)
        return if (focus == null || recent.any { it.id == focus.id }) recent else service.messages(id, focus.createdAt)
    }

    fun close() {
        openId = null
        messages = emptyList()
        stopTyping()
        scope.launch { refresh() }
    }

    /** Modifie un message envoyé il y a peu ; l'écran change quand le serveur a dit oui. */
    fun editMessage(message: ChatMessage, text: String) {
        val body = text.trim()
        if (body.isEmpty() || body == message.body) return
        act {
            service.edit(message.id, body)
            onChanged(message.copy(body = body, originalText = null, edited = true))
        }
    }

    /** Un message déjà envoyé a changé : texte modifié, message supprimé, réaction. */
    private suspend fun onChanged(message: ChatMessage) {
        val newText = message.edited || message.deleted
        if (newText) TranslatedOriginals.forget(message.id)
        messages = messages.map { if (it.id == message.id) message.copy(createdAt = it.createdAt) else it }
        kept = if (message.deleted) {
            kept.filterNot { it.id == message.id }
        } else {
            kept.map { if (it.id == message.id) it.copy(body = message.body) else it }
        }
        // L'appareil ne garde que les derniers messages : un plus ancien n'a pas à y revenir.
        local(Unit) { if (messages(message.conversationId).any { it.id == message.id }) saveSent(message) }
        if (newText) refresh()
    }

    /** Ma réaction : la même une deuxième fois la retire. Visible tout de suite, annulée si le serveur refuse. */
    fun react(message: ChatMessage, emoji: String) {
        val me = myId ?: return
        val before = message(message.id)?.reactions ?: return
        val mine = emoji.takeIf { before[me] != it }
        setReactions(message.id, if (mine == null) before - me else before + (me to mine))
        scope.launch {
            try {
                service.react(message.id, mine)
            } catch (e: AccountException) {
                setReactions(message.id, before)
                chatError = e.describe()
            }
        }
    }

    private fun setReactions(id: String, reactions: Map<String, String>) {
        messages = messages.map { if (it.id == id) it.copy(reactions = reactions) else it }
    }

    /** Supprime mon message pour les deux ; s'il n'est jamais parti, l'appareil l'oublie. */
    fun delete(message: ChatMessage) {
        act {
            if (message.failed) {
                local(Unit) { remove(message.id) }
                pendingUploads.remove(message.id)
                messages = messages.filterNot { it.id == message.id }
            } else {
                service.delete(message.id)
                onChanged(message.asDeleted())
            }
        }
    }

    fun isKept(id: String): Boolean = kept.any { it.id == id }

    /** Garde un message, ou ne le garde plus. */
    fun toggleKept(message: ChatMessage) {
        val before = kept
        val keep = !isKept(message.id)
        kept = if (keep) listOf(message) + before else before.filterNot { it.id == message.id }
        scope.launch {
            try {
                service.keep(message.id, keep)
            } catch (e: AccountException) {
                kept = before
                chatError = e.describe()
            }
        }
    }

    suspend fun loadKept() {
        try {
            kept = service.kept()
        } catch (_: AccountException) {
            // Sans réseau : on garde ce qu'on a déjà.
        }
    }

    /** Montre un message déjà chargé : celui qu'une réponse cite. */
    fun focusOn(id: String) {
        focusId = id
    }

    fun message(id: String?): ChatMessage? = id?.let { wanted -> messages.firstOrNull { it.id == wanted } }

    /** Affiche le message tout de suite, puis le confirme ou le marque en échec. */
    /** Envoie un texte ; renvoie l'identifiant du message (null si rien à envoyer). */
    /** [original] : ce que j'avais écrit, si [text] en est la traduction. */
    /** [replyTo] : le message auquel je réponds. */
    fun send(text: String, original: String? = null, replyTo: String? = null): String? {
        val body = text.trim()
        if (body.isEmpty()) return null
        return post(MessageKind.Text, body, replyTo = replyTo, original = original?.trim()?.ifEmpty { null })
    }

    /** Corrige un message de l'autre (maquette 18). */
    fun sendCorrection(target: ChatMessage, corrected: String, note: String?, tags: List<String>) {
        val payload = CorrectionPayload(target.body, corrected.trim(), note?.trim()?.ifEmpty { null }, tags.distinct())
        post(MessageKind.Correction, payload.encode(), replyTo = target.id)
    }

    fun thank(correction: ChatMessage) {
        if (correction.id in thanked) return
        thanked += correction.id
        scope.launch { send(getString(Res.string.thanks_for_correction)) }
    }

    /** Propose un appel à une heure donnée (maquette 19). */
    fun proposeCall(at: Instant, minutes: Int = 15) {
        post(MessageKind.CallProposal, CallPayload(at = at.toString(), minutes = minutes).encode())
    }

    fun acceptCall(proposal: ChatMessage) {
        val call = proposal.call() ?: return
        if (acceptance(proposal) != null) return
        post(
            MessageKind.CallProposal,
            CallPayload(acceptedAt = call.time.toString(), minutes = call.minutes).encode(),
            replyTo = proposal.id,
        )
    }

    /** La réponse « d'accord » à une proposition d'appel, s'il y en a une. */
    fun acceptance(proposal: ChatMessage): ChatMessage? =
        messages.firstOrNull { it.replyToId == proposal.id && it.call()?.acceptedAt != null }

    fun sendPhoto(file: MediaFile) = postMedia(MessageKind.Photo, file, body = "")

    fun sendVoice(file: MediaFile, durationMs: Long, replyTo: String? = null) =
        postMedia(MessageKind.Voice, file, body = VoicePayload(durationMs).encode(), replyTo = replyTo)

    private fun postMedia(kind: MessageKind, file: MediaFile, body: String, replyTo: String? = null) {
        val conv = openId ?: return
        val id = newMessageId()
        val path = mediaPath(conv, id, file.extension)
        putMedia(path, file.bytes)
        pendingUploads[id] = file
        post(kind, body, replyTo = replyTo, attached = Attached(id, path, file))
    }

    /** La photo ou le vocal d'un message : son identifiant fixe le chemin du fichier. */
    private class Attached(val id: String, val path: String, val file: MediaFile)

    private fun post(
        kind: MessageKind,
        body: String,
        replyTo: String? = null,
        attached: Attached? = null,
        original: String? = null,
    ): String? {
        val conv = openId ?: return null
        val id = attached?.id ?: newMessageId()
        // Le cache de l'appareil ne garde pas l'original : il attend ici que le message parte.
        original?.let { TranslatedOriginals.save(id, it) }
        val draft = ChatMessage(
            id, conv, myId, body, Clock.System.now(), kind, attached?.path, replyTo,
            originalText = original, pending = true,
        )
        focusId = null
        messages = messages + draft
        scope.launch { queue(draft, attached?.file) }
        return id
    }

    /** Le cache de l'appareil ne garde pas les textes d'origine : on les range à part, pour rouvrir hors ligne. */
    private fun rememberOriginals(list: List<ChatMessage>) {
        list.forEach { m ->
            m.originalText?.let { if (TranslatedOriginals.get(m.id) != it) TranslatedOriginals.save(m.id, it) }
        }
    }

    /** Range le message dans la file de l'appareil, puis réveille l'envoi. */
    private suspend fun queue(message: ChatMessage, file: MediaFile?) {
        try {
            cache.enqueue(message, file)
            wakeOutbox()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            setState(message.id, pending = false, failed = true)
            chatError = getString(Res.string.err_not_saved_on_device)
        }
    }

    /** Charge une photo ou un vocal, une seule fois. */
    fun loadMedia(path: String) {
        if (media.containsKey(path) || !mediaLoading.add(path)) return
        mediaErrors.remove(path)
        scope.launch {
            try {
                putMedia(path, service.media(path))
            } catch (_: AccountException) {
                mediaErrors += path
            } finally {
                mediaLoading.remove(path)
            }
        }
    }

    /** Le son d'un vocal, déjà chargé ou non ; null s'il n'arrive pas. */
    suspend fun mediaBytes(path: String): ByteArray? = media[path] ?: try {
        service.media(path).also { putMedia(path, it) }
    } catch (_: AccountException) {
        null
    }

    /** Mes photos et vocaux pas encore partis : ils sont sur l'appareil, pas encore sur le serveur. */
    private suspend fun restoreQueuedMedia(list: List<ChatMessage>) {
        list.filter { (it.pending || it.failed) && it.mediaPath != null }.forEach { m ->
            val path = m.mediaPath ?: return@forEach
            if (media.containsKey(path)) return@forEach
            local(null) { queuedMedia(m.id) }?.let { putMedia(path, it.bytes) }
        }
    }

    /** Le texte du champ a changé : on prévient l'autre, au plus une fois toutes les 2,5 s. */
    fun onDraftChanged(text: String) {
        val conv = openId ?: return
        val now = Clock.System.now()
        if (text.isBlank() || now - lastTypingSent < 2_500.milliseconds) return
        lastTypingSent = now
        scope.launch { service.sendTyping(conv) }
    }

    private fun listenTyping() {
        stopTyping()
        val conv = open ?: return
        if (conv.status != ConversationStatus.Accepted) return
        typingJob = scope.launch {
            while (true) {
                try {
                    service.typing(conv.id).collect { sender -> if (sender != myId) showTyping() }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Canal coupé : on se reconnecte plus tard.
                }
                delay(5_000)
            }
        }
    }

    private fun showTyping() {
        partnerTyping = true
        typingReset?.cancel()
        typingReset = scope.launch {
            delay(4_000)
            partnerTyping = false
        }
    }

    private fun stopTyping() {
        typingJob?.cancel()
        typingReset?.cancel()
        partnerTyping = false
    }

    /** Un message refusé, touché : il retourne dans la file. */
    fun retry(message: ChatMessage) {
        setState(message.id, pending = true, failed = false)
        chatError = null
        scope.launch {
            val file = local(null) { queuedMedia(message.id) } ?: pendingUploads[message.id]
            queue(message.copy(pending = true, failed = false), file)
        }
    }

    /** Tourne tant que l'écran principal vit : vide la file, attend, réessaie de plus en plus loin. */
    private suspend fun runOutbox() {
        var attempt = 0
        while (true) {
            if (flushOutbox()) {
                attempt = 0
                outboxWake.receive()
            } else {
                offline = !slowedDown
                withTimeoutOrNull(outboxRetryDelay(attempt++)) { outboxWake.receive() }
            }
        }
    }

    /**
     * Envoie la file dans l'ordre où les messages ont été écrits. S'arrête au premier échec
     * de réseau (faux : la suite attend son tour) ; un message refusé par le serveur est
     * marqué « non envoyé » et n'empêche pas les suivants de partir.
     */
    internal suspend fun flushOutbox(): Boolean {
        for (m in local(emptyList()) { queued() }) {
            try {
                deliver(m)
            } catch (e: AccountException) {
                slowedDown = e.isRateLimited()
                if (e.isTemporaryFailure()) return false
                local(Unit) { markFailed(m.id) }
                setState(m.id, pending = false, failed = true)
                if (m.conversationId == openId) chatError = e.describe()
            }
        }
        return true
    }

    /** Range la photo ou le vocal s'il y en a un, puis envoie le message. */
    private suspend fun deliver(m: ChatMessage) {
        val path = m.mediaPath
        val file = if (path != null) local(null) { queuedMedia(m.id) } ?: pendingUploads[m.id] else null
        if (path != null && file != null) service.uploadMedia(path, file.bytes, file.contentType)
        val sent = service.send(
            if (m.kind == MessageKind.Text && m.originalText == null) {
                m.copy(originalText = TranslatedOriginals.get(m.id))
            } else {
                m
            },
        )
        local(Unit) { saveSent(sent) }
        pendingUploads.remove(m.id)
        offline = false
        messages = messages.map {
            if (it.id == m.id) sent.copy(createdAt = it.createdAt, reactions = it.reactions) else it
        }
    }

    private fun setState(id: String, pending: Boolean, failed: Boolean) {
        messages = messages.map { if (it.id == id) it.copy(pending = pending, failed = failed) else it }
    }

    /** Le cache est un confort : s'il échoue (disque plein…), le chat continue sans lui. */
    private suspend fun <T> local(fallback: T, block: suspend ChatCache.() -> T): T = try {
        cache.block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        fallback
    }

    fun respond(accept: Boolean) {
        val conv = open ?: return
        act {
            service.respond(conv.id, accept)
            if (accept) {
                conversations = conversations.map { if (it.id == conv.id) {
                    it.copy(status = ConversationStatus.Accepted)
                } else {
                    it
                }}
                listenTyping()
            } else {
                conversations = conversations.filterNot { it.id == conv.id }
                local(Unit) { saveConversations(conversations) }
                openId = null
            }
        }
    }

    fun block() {
        val conv = open ?: return
        act {
            service.block(conv.partnerId)
            conversations = conversations.filterNot { it.id == conv.id }
            local(Unit) { saveConversations(conversations) }
            openId = null
            stopTyping()
        }
    }

    /** Signale la personne de la conversation ouverte, ou son message [messageId] ; bloque aussi si [alsoBlock]. */
    fun report(reason: ReportReason, details: String?, alsoBlock: Boolean, messageId: String? = null) {
        reportIn(open ?: return, reason, details, alsoBlock, messageId)
    }

    /** Signaler pendant un appel : la discussion n'est pas forcément ouverte. */
    fun reportFromCall(conversationId: String, reason: ReportReason, details: String, alsoBlock: Boolean) {
        val conv = conversations.firstOrNull { it.id == conversationId } ?: return
        reportIn(conv, reason, details, alsoBlock, null)
    }

    private fun reportIn(
        conv: Conversation,
        reason: ReportReason,
        details: String?,
        alsoBlock: Boolean,
        messageId: String?,
    ) {
        act {
            service.report(conv.partnerId, conv.id, reason, details, messageId)
            if (alsoBlock) {
                service.block(conv.partnerId)
                conversations = conversations.filterNot { it.id == conv.id }
                local(Unit) { saveConversations(conversations) }
                if (openId == conv.id) {
                    openId = null
                    stopTyping()
                }
            }
            showNotice(
                if (alsoBlock) {
                    getString(Res.string.report_thanks_blocked, conv.partnerName)
                } else {
                    getString(Res.string.report_thanks)
                },
            )
        }
    }

    fun setBackground(background: ChatBackground) {
        val conv = open ?: return
        act {
            service.setBackground(conv.id, background)
            conversations = conversations.map { if (it.id == conv.id) it.copy(background = background) else it }
        }
    }

    private fun showNotice(text: String) {
        notice = text
        scope.launch {
            delay(4_000)
            if (notice == text) notice = null
        }
    }

    private fun act(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        chatError = null
        scope.launch {
            try {
                block()
            } catch (e: AccountException) {
                chatError = e.describe()
            } finally {
                busy = false
            }
        }
    }

    private suspend fun onIncoming(message: ChatMessage) {
        if (message.changed) {
            onChanged(message.copy(changed = false))
            return
        }
        local(Unit) { saveSent(message) }
        if (message.conversationId == openId) {
            rememberOriginals(listOf(message))
            if (messages.none { it.id == message.id }) messages = messages + message
            if (message.senderId != myId) partnerTyping = false
            if (message.senderId != myId) service.markRead(message.conversationId)
            partnerReadUpTo = service.partnerReadUpTo(message.conversationId)
        }
        refresh()
        if (message.conversationId == openId) {
            conversations = conversations.map { if (it.id == openId) it.copy(unread = 0) else it }
        }
    }
}

/** Ce qui vient du serveur, plus mes messages pas encore partis (ou refusés), dans l'ordre. */
internal fun mergeMessages(server: List<ChatMessage>, current: List<ChatMessage>): List<ChatMessage> {
    val known = server.map { it.id }.toSet()
    val waiting = current.filter { (it.pending || it.failed) && it.id !in known }
    return (server + waiting).sortedBy { it.createdAt }
}

/** 2 s, 5 s, 10 s, 30 s, puis une fois par minute. */
internal fun outboxRetryDelay(attempt: Int): Duration =
    listOf(2, 5, 10, 30, 60)[attempt.coerceIn(0, 4)].seconds

private const val MAX_MEDIA_ENTRIES = 48
private const val MAX_MEDIA_BYTES = 24L * 1024L * 1024L
