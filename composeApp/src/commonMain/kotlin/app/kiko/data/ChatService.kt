@file:OptIn(ExperimentalTime::class, ExperimentalUuidApi::class)

package app.kiko.data

import androidx.compose.runtime.Immutable
import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.bg_aurora
import app.kiko.resources.bg_beach
import app.kiko.resources.bg_desert
import app.kiko.resources.bg_doodle_night
import app.kiko.resources.bg_doodle_sand
import app.kiko.resources.bg_forest
import app.kiko.resources.bg_lagoon
import app.kiko.resources.bg_none
import app.kiko.resources.bg_sakura
import app.kiko.resources.bg_savanna
import app.kiko.resources.bg_sky
import app.kiko.resources.common_session_expired
import app.kiko.resources.err_background_not_allowed
import app.kiko.resources.err_chat_migration
import app.kiko.resources.err_edit_not_allowed
import app.kiko.resources.err_edit_too_late
import app.kiko.resources.err_edit_too_many
import app.kiko.resources.err_empty_message
import app.kiko.resources.err_file_too_large
import app.kiko.resources.err_invalid_report
import app.kiko.resources.err_media_bucket
import app.kiko.resources.err_message_action
import app.kiko.resources.err_message_not_allowed
import app.kiko.resources.err_missing_file
import app.kiko.resources.err_request_already_answered
import app.kiko.resources.err_too_many_reports
import app.kiko.resources.report_fake
import app.kiko.resources.report_harassment
import app.kiko.resources.report_inappropriate
import app.kiko.resources.report_minor
import app.kiko.resources.report_other
import app.kiko.resources.report_spam
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.broadcast
import io.github.jan.supabase.realtime.broadcastFlow
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.StringResource

enum class ConversationStatus { Requested, Accepted, Declined }

/** Type d'un message, comme l'énumération message_kind de la base. */
enum class MessageKind(val wire: String) {
    Text("text"),
    Voice("voice"),
    Photo("photo"),
    Correction("correction"),
    CallProposal("call_proposal"),
    ;

    companion object {
        fun of(wire: String?): MessageKind = entries.firstOrNull { it.wire == wire } ?: Text
    }
}

/** Fond d'une discussion, choisi par l'un et vu par les deux. */
enum class ChatBackground(val wire: String, val label: StringResource) {
    DoodleSand("doodle_sand", Res.string.bg_doodle_sand),
    DoodleNight("doodle_night", Res.string.bg_doodle_night),
    Sky("sky", Res.string.bg_sky),
    Lagoon("lagoon", Res.string.bg_lagoon),
    Beach("beach", Res.string.bg_beach),
    Forest("forest", Res.string.bg_forest),
    Sakura("sakura", Res.string.bg_sakura),
    Desert("desert", Res.string.bg_desert),
    Savanna("savanna", Res.string.bg_savanna),
    Aurora("aurora", Res.string.bg_aurora),
    None("none", Res.string.bg_none),
    ;

    companion object {
        fun of(wire: String?): ChatBackground = entries.firstOrNull { it.wire == wire } ?: DoodleSand
    }
}

/** Motifs de signalement, dans l'ordre où l'écran les propose. */
enum class ReportReason(val wire: String, val label: StringResource) {
    Harassment("harassment", Res.string.report_harassment),
    Inappropriate("inappropriate", Res.string.report_inappropriate),
    Spam("spam", Res.string.report_spam),
    Fake("fake", Res.string.report_fake),
    Minor("minor", Res.string.report_minor),
    Other("other", Res.string.report_other),
}

/** Une ligne de l'onglet Discussions. */
@Immutable
data class Conversation(
    val id: String,
    val status: ConversationStatus,
    /** Vrai si c'est moi qui ai salué en premier. */
    val requestedByMe: Boolean,
    val partnerId: String,
    val partnerName: String,
    val partnerVerified: Boolean,
    val partnerLastSeen: Instant?,
    val partnerTimeZone: String,
    val partnerNativeLanguage: String?,
    val lastMessage: String?,
    val lastMessageMine: Boolean,
    val lastActivity: Instant,
    val unread: Int,
    val lastMessageKind: MessageKind = MessageKind.Text,
    /** Jours d'affilée où chacun a écrit au moins une fois. */
    val streak: Int = 0,
    val background: ChatBackground = ChatBackground.DoodleSand,
    /** Photo de profil de l'autre (bucket des médias du fil) ; jamais gardée dans le cache local. */
    val partnerAvatarPath: String? = null,
    /** Les deux ont écrit aujourd'hui (jour UTC), ou le jour est gelé : la série ne risque rien. */
    val streakSafeToday: Boolean = true,
) {
    /** La série tient encore, mais l'un des deux n'a pas écrit aujourd'hui. */
    val streakInDanger: Boolean get() = status == ConversationStatus.Accepted && streak > 0 && !streakSafeToday

    /** Une demande que j'ai reçue et pas encore acceptée. */
    val isIncomingRequest: Boolean get() = status == ConversationStatus.Requested && !requestedByMe

    /** Une demande que j'ai envoyée et qui attend sa réponse. */
    val isOutgoingRequest: Boolean get() = status == ConversationStatus.Requested && requestedByMe
}

@Immutable
data class ChatMessage(
    val id: String,
    val conversationId: String,
    val senderId: String?,
    /** Le texte ; pour une correction ou une proposition d'appel, le détail en JSON (voir ChatPayloads). */
    val body: String,
    val createdAt: Instant,
    val kind: MessageKind = MessageKind.Text,
    /** Photo ou vocal : chemin du fichier dans le stockage, « <conversation>/<fichier> ». */
    val mediaPath: String? = null,
    /** Le message corrigé, ou la proposition d'appel acceptée. */
    val replyToId: String? = null,
    /** Traduit avant l'envoi : ce que l'auteur avait écrit. */
    val originalText: String? = null,
    /** Le texte a été modifié après l'envoi. */
    val edited: Boolean = false,
    /** Envoyé par l'app mais pas encore confirmé par le serveur. */
    val pending: Boolean = false,
    /** L'envoi a échoué : on peut réessayer. */
    val failed: Boolean = false,
    /** Une réaction par personne : identifiant → émoji, parmi [MessageReactions] et [MoreReactions]. */
    val reactions: Map<String, String> = emptyMap(),
    /** Reçu en temps réel parce qu'il a changé, pas parce qu'il est nouveau. */
    val changed: Boolean = false,
) {
    /** Supprimé par son auteur : le serveur a vidé le texte, il reste la place dans la discussion. */
    val deleted: Boolean get() = kind == MessageKind.Text && body.isEmpty()

    /** Arrivé sur le serveur : on peut y répondre, y réagir, le garder. */
    val sent: Boolean get() = !pending && !failed

    /** Le même message, une fois supprimé. */
    fun asDeleted() = copy(
        body = "", kind = MessageKind.Text, mediaPath = null, replyToId = null, originalText = null,
        edited = false, reactions = emptyMap(),
    )
}

/** Les réactions rapides, dans l'ordre. La base n'accepte qu'elles et [MoreReactions] (is_message_reaction). */
val MessageReactions = listOf("👍", "❤️", "😂", "😮", "😢", "👏", "🙏")

/** Les autres, derrière le « + ». */
val MoreReactions = listOf(
    "😍", "🥰", "😘", "😊", "😁", "😅",
    "🤣", "😉", "😎", "🤩", "🥳", "😋",
    "🤔", "🙄", "😴", "😭", "😡", "🤯",
    "😱", "🤗", "🤭", "😇", "🥺", "🤝",
    "👌", "💪", "🙌", "👋", "🤞", "👀",
    "🔥", "🎉", "✨", "💯", "💡", "✅",
)

/** Discussions et messages, côté serveur. */
interface ChatService {
    /** Identifiant de la personne connectée. */
    val myId: String?
    suspend fun conversations(): List<Conversation>

    /** Les derniers messages ; avec [since], tout ce qui suit cette date (pour rouvrir un message trouvé). */
    suspend fun messages(conversationId: String, since: Instant? = null): List<ChatMessage>

    /** Les messages texte qui contiennent [query], du plus récent au plus ancien, toutes discussions confondues. */
    suspend fun search(query: String): List<ChatMessage>

    /** Change le texte d'un message que j'ai envoyé il y a moins d'une heure. */
    suspend fun edit(messageId: String, body: String)

    /** Ma réaction à un message ; null la retire. */
    suspend fun react(messageId: String, emoji: String?)

    /** Supprime mon message pour les deux, avec sa photo ou son vocal. */
    suspend fun delete(messageId: String)

    /** Garde un message pour moi, ou ne le garde plus ; l'autre ne le sait pas. */
    suspend fun keep(messageId: String, keep: Boolean)

    /** Les messages que je garde, le dernier gardé en premier. */
    suspend fun kept(): List<ChatMessage>

    /** L'identifiant du message est créé par l'app : un envoi rejoué ne crée pas de doublon. */
    suspend fun send(message: ChatMessage): ChatMessage

    /** Range une photo ou un vocal au chemin [path] ; un envoi rejoué ne le duplique pas. */
    suspend fun uploadMedia(path: String, bytes: ByteArray, contentType: String)

    /** Le contenu d'une photo ou d'un vocal. */
    suspend fun media(path: String): ByteArray
    suspend fun respond(conversationId: String, accept: Boolean)
    suspend fun block(partnerId: String)
    /** [messageId] : le message signalé, si c'en est un ; l'équipe le reçoit avec ce qui l'entoure. */
    suspend fun report(
        partnerId: String,
        conversationId: String?,
        reason: ReportReason,
        details: String?,
        messageId: String? = null,
    )
    suspend fun setBackground(conversationId: String, background: ChatBackground)
    suspend fun markRead(conversationId: String)

    /** Jusqu'où l'autre a lu, seulement une fois la demande acceptée. */
    suspend fun partnerReadUpTo(conversationId: String): Instant?

    /** En temps réel, dans toutes mes conversations : les nouveaux messages et ceux qui changent. */
    fun newMessages(): Flow<ChatMessage>

    /** « écrit… » : l'identifiant de qui écrit dans cette conversation, à chaque signal. */
    fun typing(conversationId: String): Flow<String>

    /** Prévient l'autre que j'écris. Sans effet si [typing] n'écoute pas cette conversation. */
    suspend fun sendTyping(conversationId: String)
}

/** Chemin d'un fichier de discussion : un dossier par conversation, le nom suit le message. */
fun mediaPath(conversationId: String, messageId: String, extension: String) = "$conversationId/$messageId.$extension"

fun newMessageId(): String = Uuid.random().toString()

class SupabaseChatService(private val client: SupabaseClient) : ChatService {

    override val myId: String? get() = client.auth.currentUserOrNull()?.id

    override suspend fun conversations(): List<Conversation> = guard {
        client.postgrest.rpc("my_conversations").decodeList<ConversationRow>().map { it.toConversation() }
    }

    override suspend fun messages(conversationId: String, since: Instant?): List<ChatMessage> = guard {
        client.from("messages")
            .select(
                Columns.list(
                    "id",
                    "conversation_id",
                    "sender_id",
                    "kind",
                    "body",
                    "media_path",
                    "reply_to_id",
                    "original_text",
                    "created_at",
                    "edited_at",
                    "deleted_at",
                    "reactions",
                ),
            ) {
                filter {
                    eq("conversation_id", conversationId)
                    if (since != null) gte("created_at", since.toString())
                }
                order("created_at", Order.DESCENDING)
                limit(if (since == null) RECENT_MESSAGES else MESSAGES_SINCE)
            }
            .decodeList<MessageRow>()
            .mapNotNull { it.toMessage() }
            .reversed()
    }

    override suspend fun search(query: String): List<ChatMessage> = guard {
        client.postgrest.rpc("search_messages", buildJsonObject { put("p_query", query.trim().take(MAX_QUERY)) })
            .decodeList<MessageRow>()
            .mapNotNull { it.toMessage() }
    }

    override suspend fun edit(messageId: String, body: String): Unit = guard {
        client.postgrest.rpc(
            "edit_message",
            buildJsonObject {
                put("p_message", messageId)
                put("p_body", body.trim())
            },
        )
    }

    override suspend fun react(messageId: String, emoji: String?): Unit = guard {
        client.postgrest.rpc(
            "react_to_message",
            buildJsonObject {
                put("p_message", messageId)
                put("p_emoji", emoji)
            },
        )
    }

    override suspend fun delete(messageId: String): Unit = guard {
        val path = client.postgrest.rpc("delete_message", buildJsonObject { put("p_message", messageId) })
            .data.trim().trim('"')
        if (path.isEmpty() || path == "null") return@guard
        try {
            client.storage.from(MEDIA_BUCKET).delete(path)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Le message n'existe déjà plus pour personne ; le fichier n'est plus lié à rien.
        }
    }

    override suspend fun keep(messageId: String, keep: Boolean): Unit = guard {
        client.postgrest.rpc(
            "keep_message",
            buildJsonObject {
                put("p_message", messageId)
                put("p_keep", keep)
            },
        )
    }

    override suspend fun kept(): List<ChatMessage> = guard {
        client.postgrest.rpc("my_kept_messages").decodeList<MessageRow>().mapNotNull { it.toMessage() }
    }

    override suspend fun send(message: ChatMessage): ChatMessage = guard {
        val body = message.body.trim()
        val media = message.kind == MessageKind.Photo || message.kind == MessageKind.Voice
        if (body.isEmpty() && !media) throw AccountException(Res.string.err_empty_message)
        if (media && message.mediaPath == null) throw AccountException(Res.string.err_missing_file)
        val sender = myId ?: throw AccountException(Res.string.common_session_expired)
        // Pas de created_at : c'est le serveur qui date le message.
        val row = NewMessageRow(
            id = message.id,
            conversationId = message.conversationId,
            senderId = sender,
            kind = message.kind.wire,
            body = body.ifEmpty { null },
            mediaPath = message.mediaPath,
            replyToId = message.replyToId,
            originalText = message.originalText?.trim()?.take(4000)?.ifEmpty { null },
        )
        client.from("messages").upsert(row) { ignoreDuplicates = true }
        message.copy(senderId = sender, body = body, pending = false, failed = false)
    }

    override suspend fun uploadMedia(path: String, bytes: ByteArray, contentType: String): Unit = guard {
        if (contentType.startsWith("image/")) return@guard client.uploadPhoto(MEDIA_BUCKET, path, bytes)
        try {
            client.storage.from(MEDIA_BUCKET).upload(path, bytes) { this.contentType = ContentType.parse(contentType) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Un envoi rejoué retrouve le fichier déjà rangé : c'est un succès.
            val raw = (e.message ?: "").lowercase()
            if ("already exists" !in raw && "duplicate" !in raw) throw e
        }
    }

    override suspend fun media(path: String): ByteArray = guard {
        client.storage.from(MEDIA_BUCKET).downloadAuthenticated(path)
    }

    override suspend fun respond(conversationId: String, accept: Boolean): Unit = guard {
        client.postgrest.rpc(
            "respond_to_request",
            buildJsonObject {
                put("conv", conversationId)
                put("accept", accept)
            },
        )
    }

    override suspend fun block(partnerId: String): Unit = guard {
        val me = myId ?: throw AccountException(Res.string.common_session_expired)
        client.from("blocks").upsert(BlockRow(me, partnerId)) { ignoreDuplicates = true }
    }

    override suspend fun report(
        partnerId: String,
        conversationId: String?,
        reason: ReportReason,
        details: String?,
        messageId: String?,
    ): Unit = guard {
        client.postgrest.rpc(
            "report_user",
            buildJsonObject {
                put("target", partnerId)
                put("reason", reason.wire)
                put("details", details?.trim()?.take(1000))
                put("conv", conversationId)
                // Seulement s'il y en a un : une base pas encore à jour accepte toujours l'autre signalement.
                if (messageId != null) put("p_message", messageId)
            },
        )
    }

    override suspend fun setBackground(conversationId: String, background: ChatBackground): Unit = guard {
        client.postgrest.rpc(
            "set_conversation_background",
            buildJsonObject {
                put("conv", conversationId)
                put("bg", background.wire)
            },
        )
    }

    override suspend fun markRead(conversationId: String) {
        try {
            client.postgrest.rpc("mark_read", buildJsonObject { put("conv", conversationId) })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Le marqueur de lecture est un confort : un échec ne bloque rien.
        }
    }

    override suspend fun partnerReadUpTo(conversationId: String): Instant? = try {
        val raw = client.postgrest.rpc("partner_read_up_to", buildJsonObject { put("conv", conversationId) })
            .data.trim().trim('"')
        if (raw.isEmpty() || raw == "null") null else parseTimestamp(raw)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    override fun newMessages(): Flow<ChatMessage> = flow {
        // Un seul canal pour toutes les conversations : les règles RLS ne laissent passer
        // que les messages des conversations dont je suis membre.
        val channel = client.channel("messages-${Uuid.random()}")
        val inserts = channel.postgresChangeFlow<PostgresAction.Insert>(schema = "public") { table = "messages" }
        val updates = channel.postgresChangeFlow<PostgresAction.Update>(schema = "public") { table = "messages" }
        channel.subscribe()
        try {
            merge(
                inserts.map { change -> runCatching { change.decodeRecord<MessageRow>().toMessage() }.getOrNull() },
                // Texte modifié, message supprimé, réaction : le message revient en entier.
                updates.map { change ->
                    runCatching { change.decodeRecord<MessageRow>().toMessage()?.copy(changed = true) }.getOrNull()
                },
            ).filterNotNull().collect { emit(it) }
        } finally {
            withContext(NonCancellable) { runCatching { client.realtime.removeChannel(channel) } }
        }
    }

    /** Canaux « écrit… » ouverts, par conversation : [sendTyping] passe par le même canal. */
    private val typingChannels = mutableMapOf<String, RealtimeChannel>()

    override fun typing(conversationId: String): Flow<String> = flow {
        // Canal privé : les règles de realtime.messages le réservent aux deux membres.
        val channel = client.channel("chat:$conversationId") { isPrivate = true }
        val signals = channel.broadcastFlow<TypingSignal>(TYPING_EVENT)
        channel.subscribe()
        typingChannels[conversationId] = channel
        try {
            signals.collect { emit(it.userId) }
        } finally {
            typingChannels.remove(conversationId)
            withContext(NonCancellable) { runCatching { client.realtime.removeChannel(channel) } }
        }
    }

    override suspend fun sendTyping(conversationId: String) {
        val me = myId ?: return
        val channel = typingChannels[conversationId] ?: return
        try {
            channel.broadcast(TYPING_EVENT, TypingSignal(me))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // « écrit… » est un confort : un signal perdu ne gêne personne.
        }
    }

    private inline fun <T> guard(block: () -> T): T = try {
        block()
    } catch (e: AccountException) {
        throw e
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw AccountException(chatMessage(e), e)
    }
}

private const val MEDIA_BUCKET = "chat-media"
private const val TYPING_EVENT = "typing"
private const val RECENT_MESSAGES = 200L
private const val MESSAGES_SINCE = 1000L
private const val MAX_QUERY = 100

@Serializable
private data class TypingSignal(@SerialName("user_id") val userId: String)

/** Erreurs des discussions, en phrases claires. */
internal fun chatMessage(e: Throwable): UiText {
    val raw = (e.message ?: "").lowercase()
    return when {
        "no pending request" in raw -> Res.string.err_request_already_answered.ui()
        "row-level security" in raw && "messages" in raw ->
            Res.string.err_message_not_allowed.ui()
        "could not find the function" in raw || "pgrst202" in raw ->
            Res.string.err_chat_migration.ui()
        "too many reports" in raw -> Res.string.err_too_many_reports.ui()
        "invalid report" in raw -> Res.string.err_invalid_report.ui()
        "edit too late" in raw -> Res.string.err_edit_too_late.ui()
        "too many edits" in raw -> Res.string.err_edit_too_many.ui()
        listOf("reaction not", "invalid reaction", "delete not", "keep not").any { it in raw } ->
            Res.string.err_message_action.ui()
        "edit not allowed" in raw || "invalid message" in raw -> Res.string.err_edit_not_allowed.ui()
        "not allowed" in raw -> Res.string.err_background_not_allowed.ui()
        "payload too large" in raw || "maximum allowed size" in raw || "413" in raw ->
            Res.string.err_file_too_large.ui()
        "bucket not found" in raw -> Res.string.err_media_bucket.ui()
        else -> friendlyMessage(e)
    }
}

/**
 * Vrai si l'échec ne dit rien du message lui-même : pas de réseau, délai dépassé, serveur
 * momentanément indisponible. Le message reste dans la file et repartira tout seul.
 * Faux si le serveur l'a refusé (règles RLS, fichier trop lourd…) : réessayer ne changerait rien.
 */
fun Throwable.isTemporaryFailure(): Boolean {
    var e: Throwable? = this
    var fromOutside = false
    while (e != null) {
        if (e is RestException) return e.statusCode >= 500 || e.statusCode == 408 || e.statusCode == 429
        // Nos propres refus (message vide, session expirée) n'ont pas de cause : ils sont définitifs.
        if (e !is AccountException) fromOutside = true
        e = e.cause
    }
    return fromOutside
}

/** Trop de messages en une minute : la connexion va bien, il faut seulement attendre un peu. */
fun Throwable.isRateLimited(): Boolean =
    generateSequence(this) { it.cause }.any {
        (it is RestException && it.statusCode == 429) || "message rate limit" in it.message.orEmpty()
    }

/** Lit un horodatage Postgres, avec ou sans « T », et avec un décalage court (+00). */
fun parseTimestamp(raw: String): Instant? {
    var s = raw.trim().replace(' ', 'T')
    if (Regex("[+-]\\d{2}$").containsMatchIn(s)) s += ":00"
    if (!s.endsWith("Z") && !Regex("[+-]\\d{2}:\\d{2}$").containsMatchIn(s)) s += "Z"
    return runCatching { Instant.parse(s) }.getOrNull()
}

@Serializable
private data class ConversationRow(
    val id: String,
    val status: String,
    @SerialName("requested_by_me") val requestedByMe: Boolean,
    @SerialName("partner_id") val partnerId: String,
    @SerialName("partner_first_name") val partnerFirstName: String,
    @SerialName("partner_verified") val partnerVerified: Boolean = false,
    @SerialName("partner_last_seen") val partnerLastSeen: String? = null,
    @SerialName("partner_time_zone") val partnerTimeZone: String = "UTC",
    @SerialName("partner_native_language") val partnerNativeLanguage: String? = null,
    @SerialName("last_message_body") val lastMessageBody: String? = null,
    @SerialName("last_message_kind") val lastMessageKind: String? = null,
    @SerialName("last_message_mine") val lastMessageMine: Boolean? = null,
    @SerialName("last_activity") val lastActivity: String,
    val unread: Int = 0,
    val streak: Int = 0,
    val background: String? = null,
    @SerialName("partner_avatar_path") val partnerAvatarPath: String? = null,
    @SerialName("streak_safe_today") val streakSafeToday: Boolean = true,
) {
    fun toConversation() = Conversation(
        id = id,
        status = when (status) {
            "accepted" -> ConversationStatus.Accepted
            "declined" -> ConversationStatus.Declined
            else -> ConversationStatus.Requested
        },
        requestedByMe = requestedByMe,
        partnerId = partnerId,
        partnerName = partnerFirstName,
        partnerVerified = partnerVerified,
        partnerLastSeen = partnerLastSeen?.let(::parseTimestamp),
        partnerTimeZone = partnerTimeZone,
        partnerNativeLanguage = partnerNativeLanguage,
        lastMessage = lastMessageBody,
        lastMessageMine = lastMessageMine ?: false,
        lastActivity = parseTimestamp(lastActivity) ?: Instant.fromEpochSeconds(0),
        unread = unread,
        lastMessageKind = MessageKind.of(lastMessageKind),
        streak = streak,
        background = ChatBackground.of(background),
        partnerAvatarPath = partnerAvatarPath,
        streakSafeToday = streakSafeToday,
    )
}

@Serializable
private data class MessageRow(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String? = null,
    val kind: String? = null,
    val body: String? = null,
    @SerialName("media_path") val mediaPath: String? = null,
    @SerialName("reply_to_id") val replyToId: String? = null,
    @SerialName("original_text") val originalText: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("edited_at") val editedAt: String? = null,
    @SerialName("deleted_at") val deletedAt: String? = null,
    val reactions: Map<String, String> = emptyMap(),
) {
    fun toMessage(): ChatMessage? {
        val type = MessageKind.of(kind)
        val text = body?.takeIf { it.isNotBlank() }
        val hasMedia = type == MessageKind.Photo || type == MessageKind.Voice
        val empty = if (hasMedia) mediaPath == null else text == null
        if (empty && deletedAt == null) return null
        return ChatMessage(
            id = id,
            conversationId = conversationId,
            senderId = senderId,
            body = text.orEmpty(),
            createdAt = createdAt?.let(::parseTimestamp) ?: kotlin.time.Clock.System.now(),
            kind = type,
            mediaPath = mediaPath,
            replyToId = replyToId,
            originalText = originalText?.takeIf { it.isNotBlank() },
            edited = editedAt != null && deletedAt == null,
            reactions = reactions,
        )
    }
}

@Serializable
private data class NewMessageRow(
    val id: String,
    @SerialName("conversation_id") val conversationId: String,
    @SerialName("sender_id") val senderId: String,
    val kind: String,
    val body: String?,
    @SerialName("media_path") val mediaPath: String?,
    @SerialName("reply_to_id") val replyToId: String?,
    // Absent du JSON quand il n'y a rien : un serveur sans la colonne accepte encore les messages.
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    @SerialName("original_text") val originalText: String? = null,
)

@Serializable
private data class BlockRow(
    @SerialName("blocker_id") val blockerId: String,
    @SerialName("blocked_id") val blockedId: String,
)
