@file:OptIn(ExperimentalTime::class, ExperimentalCoroutinesApi::class)

package app.kiko

import app.kiko.chats.ChatStore
import app.kiko.chats.MediaFile
import app.kiko.chats.MemoryChatCache
import app.kiko.chats.mergeMessages
import app.kiko.chats.outboxRetryDelay
import app.kiko.data.AccountException
import app.kiko.data.ChatBackground
import app.kiko.data.ChatMessage
import app.kiko.data.ChatService
import app.kiko.data.Conversation
import app.kiko.data.ConversationStatus
import app.kiko.data.MessageKind
import app.kiko.data.ReportReason
import app.kiko.data.isTemporaryFailure
import kotlin.test.assertNotNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Serveur de test : coupé ou non, il peut aussi refuser certains messages. */
private class FakeChatService : ChatService {
    override val myId = "moi"
    var online = true
    val refused = mutableSetOf<String>()
    val sent = mutableListOf<ChatMessage>()
    val uploads = mutableListOf<String>()
    val server = mutableListOf<ChatMessage>()

    /** Trente messages en une minute : la base demande d'attendre. */
    var tooFast = false

    private fun network() {
        if (!online) throw AccountException("Connexion impossible.", RuntimeException("Unable to resolve host"))
    }

    override suspend fun conversations(): List<Conversation> {
        network()
        return listOf(
            Conversation(
                id = "ayu", status = ConversationStatus.Accepted, requestedByMe = true, partnerId = "ayu",
                partnerName = "Ayu", partnerVerified = true, partnerLastSeen = null, partnerTimeZone = "Asia/Jakarta",
                partnerNativeLanguage = "id", lastMessage = null, lastMessageMine = false,
                lastActivity = Instant.parse("2026-11-21T10:00:00Z"), unread = 0,
            ),
        )
    }

    /** Comme le serveur : sans [since], seulement les derniers messages. */
    var recentOnly = Int.MAX_VALUE
    val incoming = MutableSharedFlow<ChatMessage>()

    override suspend fun messages(conversationId: String, since: Instant?): List<ChatMessage> {
        network()
        val all = server.filter { it.conversationId == conversationId }
        return if (since == null) all.takeLast(recentOnly) else all.filter { it.createdAt >= since }
    }

    override suspend fun search(query: String): List<ChatMessage> {
        network()
        return server.filter { query in it.body }
    }

    override suspend fun edit(messageId: String, body: String) {
        network()
        if (body in refused) throw AccountException("Trop tard.")
        val i = server.indexOfFirst { it.id == messageId }
        if (i >= 0) server[i] = server[i].copy(body = body, edited = true)
    }

    val keptIds = mutableListOf<String>()

    private fun change(id: String, transform: (ChatMessage) -> ChatMessage) {
        val i = server.indexOfFirst { it.id == id }
        if (i < 0 || id in refused) throw AccountException("Refusé.")
        server[i] = transform(server[i])
    }

    override suspend fun react(messageId: String, emoji: String?) {
        network()
        change(messageId) {
            it.copy(reactions = if (emoji == null) it.reactions - myId else it.reactions + (myId to emoji))
        }
    }

    override suspend fun delete(messageId: String) {
        network()
        change(messageId) { it.asDeleted() }
    }

    override suspend fun keep(messageId: String, keep: Boolean) {
        network()
        if (messageId in refused) throw AccountException("Refusé.")
        if (keep) keptIds += messageId else keptIds -= messageId
    }

    override suspend fun kept(): List<ChatMessage> {
        network()
        return server.filter { it.id in keptIds }
    }

    override suspend fun send(message: ChatMessage): ChatMessage {
        network()
        // Refus du serveur (règles RLS) : pas de cause réseau, c'est définitif.
        if (tooFast) throw AccountException("Trop vite.", RuntimeException("message rate limit"))
        if (message.body in refused) throw AccountException("Ce message n'a pas pu partir.")
        if (sent.none { it.id == message.id }) sent += message
        return message.copy(pending = false, failed = false)
    }

    override suspend fun uploadMedia(path: String, bytes: ByteArray, contentType: String) {
        network()
        uploads += path
    }

    override suspend fun media(path: String) = ByteArray(0)
    override suspend fun respond(conversationId: String, accept: Boolean) = Unit
    override suspend fun block(partnerId: String) = Unit
    override suspend fun report(
        partnerId: String,
        conversationId: String?,
        reason: ReportReason,
        details: String?,
        messageId: String?,
    ) = Unit
    override suspend fun setBackground(conversationId: String, background: ChatBackground) = Unit
    override suspend fun markRead(conversationId: String) = Unit
    override suspend fun partnerReadUpTo(conversationId: String): Instant? = null
    override fun newMessages(): Flow<ChatMessage> = incoming
    // « écrit… » reste ouvert sans rien dire, comme un canal calme.
    override fun typing(conversationId: String): Flow<String> = flow { awaitCancellation() }
    override suspend fun sendTyping(conversationId: String) = Unit
}

class ChatOutboxTest {
    private val service = FakeChatService()
    private val cache = MemoryChatCache()

    private suspend fun TestScope.openStore(): ChatStore {
        cache.open("moi")
        val store = ChatStore(service, backgroundScope, cache)
        store.refresh()
        store.openConversation("ayu")
        runCurrent()
        return store
    }

    @Test
    fun messagesWrittenOfflineLeaveInOrderOnceTheNetworkIsBack() = runTest {
        val store = openStore()
        service.online = false
        store.send("Halo")
        store.send("Apa kabar ?")
        runCurrent()
        assertFalse(store.flushOutbox())
        assertTrue(service.sent.isEmpty())
        assertTrue(store.messages.all { it.pending && !it.failed })
        assertEquals(2, cache.queued().size)

        service.online = true
        assertTrue(store.flushOutbox())
        assertEquals(listOf("Halo", "Apa kabar ?"), service.sent.map { it.body })
        assertTrue(store.messages.none { it.pending || it.failed })
        assertTrue(cache.queued().isEmpty())
        assertFalse(store.offline)
    }

    @Test
    fun writingTooFastWaitsWithoutSayingOffline() = runTest {
        val store = openStore()
        store.start()
        runCurrent()
        service.tooFast = true
        store.send("Halo")
        runCurrent()
        assertTrue(store.messages.single().pending)
        assertFalse(store.offline)

        service.tooFast = false
        assertTrue(store.flushOutbox())
        assertEquals(listOf("Halo"), service.sent.map { it.body })
    }

    @Test
    fun theQueueSurvivesARestartOfTheApp() = runTest {
        val first = openStore()
        service.online = false
        first.send("Écrit dans le métro")
        runCurrent()

        // L'app est relancée : un nouvel état, le même cache sur l'appareil.
        service.online = true
        val second = ChatStore(service, backgroundScope, cache)
        assertTrue(second.flushOutbox())
        assertEquals(listOf("Écrit dans le métro"), service.sent.map { it.body })
    }

    @Test
    fun aRefusedMessageDoesNotHoldBackTheOthers() = runTest {
        val store = openStore()
        service.refused += "refusé"
        store.send("refusé")
        store.send("accepté")
        runCurrent()
        assertTrue(store.flushOutbox())
        assertEquals(listOf("accepté"), service.sent.map { it.body })
        assertTrue(store.messages.first { it.body == "refusé" }.failed)
        assertTrue(cache.queued().isEmpty())

        // Touché, il repart.
        service.refused.clear()
        store.retry(store.messages.first { it.body == "refusé" })
        runCurrent()
        assertTrue(store.flushOutbox())
        assertEquals(listOf("accepté", "refusé"), service.sent.map { it.body })
    }

    @Test
    fun aPhotoWrittenOfflineIsUploadedBeforeItsMessage() = runTest {
        val store = openStore()
        service.online = false
        store.sendPhoto(MediaFile(byteArrayOf(1, 2), "image/jpeg", "jpg"))
        runCurrent()
        assertFalse(store.flushOutbox())
        service.online = true
        assertTrue(store.flushOutbox())
        val photo = service.sent.single()
        assertEquals(MessageKind.Photo, photo.kind)
        assertEquals(listOf(photo.mediaPath), service.uploads)
        assertEquals(null, cache.queuedMedia(photo.id))
    }

    @Test
    fun theChatOpensFromTheDeviceWhenOffline() = runTest {
        val online = openStore()
        online.send("Halo")
        runCurrent()
        online.flushOutbox()
        service.server += service.sent

        service.online = false
        val offline = ChatStore(service, backgroundScope, cache)
        offline.refresh()
        offline.openConversation("ayu")
        runCurrent()
        assertEquals(listOf("ayu"), cache.conversations().map { it.id })
        assertEquals(listOf("Halo"), offline.messages.map { it.body })
        assertTrue(offline.offline)
        assertEquals(null, offline.chatError)
    }

    @Test
    fun mergeKeepsWhatHasNotLeftYet() {
        val t = Instant.parse("2026-11-21T10:00:00Z")
        val server = listOf(ChatMessage("s", "ayu", "ayu", "Halo", t))
        val current = listOf(
            ChatMessage("s", "ayu", "ayu", "Halo", t),
            ChatMessage("p", "ayu", "moi", "en route", t + 5.seconds, pending = true),
            ChatMessage("f", "ayu", "moi", "refusé", t + 1.seconds, failed = true),
            ChatMessage("vieux", "ayu", "moi", "déjà parti", t - 5.seconds),
        )
        assertEquals(listOf("s", "f", "p"), mergeMessages(server, current).map { it.id })
    }

    @Test
    fun temporaryFailuresAreTheNetworkNotOurRefusals() {
        assertTrue(AccountException("Connexion impossible.", RuntimeException("timeout")).isTemporaryFailure())
        assertFalse(AccountException("Écris un message avant d'envoyer.").isTemporaryFailure())
    }

    @Test
    fun retriesSpreadOutThenStayAtOneMinute() {
        assertEquals(2.seconds, outboxRetryDelay(0))
        assertEquals(60.seconds, outboxRetryDelay(4))
        assertEquals(60.seconds, outboxRetryDelay(50))
    }

    private fun fromServer(id: String, body: String, at: String, sender: String = "moi") =
        ChatMessage(id, "ayu", sender, body, Instant.parse(at))

    @Test
    fun anEditedMessageChangesOnceTheServerAccepts() = runTest {
        service.server += fromServer("a", "Saya makan nasi kemarin", "2026-11-21T10:00:00Z")
        val store = openStore()
        store.editMessage(store.messages.single(), "  Kemarin saya makan nasi ")
        runCurrent()
        assertEquals("Kemarin saya makan nasi", store.messages.single().body)
        assertTrue(store.messages.single().edited)
        assertTrue(cache.messages("ayu").single().edited)
    }

    @Test
    fun aRefusedEditLeavesTheMessageAsItWas() = runTest {
        service.server += fromServer("a", "Halo", "2026-11-21T10:00:00Z")
        service.refused += "Hai"
        val store = openStore()
        store.editMessage(store.messages.single(), "Hai")
        runCurrent()
        assertEquals("Halo", store.messages.single().body)
        assertFalse(store.messages.single().edited)
        assertNotNull(store.chatError)
    }

    @Test
    fun anEditByTheOtherPersonReplacesTheMessageWithoutAddingOne() = runTest {
        service.server += fromServer("a", "Halo", "2026-11-21T10:00:00Z", sender = "ayu")
        val store = openStore()
        store.start()
        runCurrent()
        val edited = fromServer("a", "Halo Martin", "2026-11-21T10:00:00Z", "ayu").copy(edited = true, changed = true)
        service.incoming.emit(edited)
        // Trop ancien pour être à l'écran : il ne doit pas y apparaître.
        service.incoming.emit(edited.copy(id = "vieux", body = "Lama"))
        runCurrent()
        assertEquals(listOf("Halo Martin"), store.messages.map { it.body })
    }

    @Test
    fun anOldMessageFoundBySearchLoadsTheHistoryFromItsDate() = runTest {
        repeat(5) { service.server += fromServer("m$it", "message $it", "2026-11-2${it}T10:00:00Z") }
        service.recentOnly = 2
        val store = openStore()
        assertEquals(listOf("m3", "m4"), store.messages.map { it.id })
        val found = store.search("message 1").single()
        store.openConversation("ayu", found)
        runCurrent()
        assertEquals(listOf("m1", "m2", "m3", "m4"), store.messages.map { it.id })
        assertEquals("m1", store.focusId)
        assertFalse(store.focusPending)
    }

    @Test
    fun aReactionShowsAtOnceAndIsTakenBackWhenRefused() = runTest {
        service.server += fromServer("a", "Halo", "2026-11-21T10:00:00Z", sender = "ayu")
        val store = openStore()
        store.react(store.messages.single(), "👏")
        assertEquals(mapOf("moi" to "👏"), store.messages.single().reactions)
        runCurrent()
        assertEquals(mapOf("moi" to "👏"), service.server.single().reactions)

        // La même une deuxième fois : retirée.
        store.react(store.messages.single(), "👏")
        runCurrent()
        assertTrue(service.server.single().reactions.isEmpty())

        service.refused += "a"
        store.react(store.messages.single(), "😂")
        runCurrent()
        assertTrue(store.messages.single().reactions.isEmpty())
        assertNotNull(store.chatError)
    }

    @Test
    fun aReactionFromTheOtherPersonNeverAddsAMessage() = runTest {
        service.server += fromServer("a", "Halo", "2026-11-21T10:00:00Z")
        val store = openStore()
        store.start()
        runCurrent()
        val liked = service.server.single().copy(reactions = mapOf("ayu" to "🙏"), changed = true)
        service.incoming.emit(liked)
        service.incoming.emit(liked.copy(id = "vieux"))
        runCurrent()
        assertEquals(listOf("a"), store.messages.map { it.id })
        assertEquals(mapOf("ayu" to "🙏"), store.messages.single().reactions)
        assertEquals(listOf("a"), cache.messages("ayu").map { it.id })
    }

    @Test
    fun aDeletedMessageLeavesItsPlaceButNotItsText() = runTest {
        service.server += fromServer("a", "Halo", "2026-11-21T10:00:00Z")
        val store = openStore()
        store.toggleKept(store.messages.single())
        store.delete(store.messages.single())
        runCurrent()
        assertTrue(store.messages.single().deleted)
        assertEquals("", cache.messages("ayu").single().body)
        assertTrue(store.kept.isEmpty())
    }

    @Test
    fun aMessageThatNeverLeftIsSimplyForgotten() = runTest {
        val store = openStore()
        service.refused += "refusé"
        store.send("refusé")
        runCurrent()
        store.flushOutbox()
        store.delete(store.messages.single())
        runCurrent()
        assertTrue(store.messages.isEmpty())
        assertTrue(cache.messages("ayu").isEmpty())
    }

    @Test
    fun aKeptMessageIsFoundAgainLater() = runTest {
        service.server += fromServer("a", "Halo", "2026-11-21T10:00:00Z", sender = "ayu")
        val store = openStore()
        store.toggleKept(store.messages.single())
        runCurrent()
        val later = ChatStore(service, backgroundScope, cache)
        later.loadKept()
        assertEquals(listOf("a"), later.kept.map { it.id })
        later.toggleKept(later.kept.single())
        runCurrent()
        assertTrue(later.kept.isEmpty() && service.keptIds.isEmpty())
    }

    @Test
    fun aReplyCarriesTheMessageItAnswers() = runTest {
        service.server += fromServer("a", "Halo", "2026-11-21T10:00:00Z", sender = "ayu")
        val store = openStore()
        store.send("Hai", replyTo = "a")
        runCurrent()
        store.flushOutbox()
        assertEquals("a", service.sent.single().replyToId)
    }
}
