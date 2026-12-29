@file:OptIn(ExperimentalTime::class)

package app.kiko.data

import app.kiko.device.appVersion
import app.kiko.platformKey
import app.kiko.resources.Res
import app.kiko.resources.help_err_too_many
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

enum class SanctionKind(val wire: String) {
    Warning("warning"),
    Hide("hide"),
    Suspension("suspension"),
    Ban("ban"),
    Limit("limit"),
}

/** Une décision de l'équipe sur mon compte, avec son explication. */
data class AccountSanction(
    val id: String,
    val kind: SanctionKind,
    val explanation: String,
    val at: Instant?,
    val endsAt: Instant? = null,
    val lifted: Boolean = false,
)

/** Un message envoyé à l'équipe, et sa réponse quand elle est arrivée. */
data class SupportTicket(
    val id: String,
    val subject: String,
    val message: String,
    val at: Instant?,
    val reply: String? = null,
    val sanctionId: String? = null,
    /** Le recours a annulé la sanction. */
    val overturned: Boolean = false,
)

/** Aide et contact : écrire à l'équipe, signaler un problème, lire et contester une décision. */
interface HelpService {
    suspend fun sanctions(): List<AccountSanction>

    suspend fun tickets(): List<SupportTicket>

    /** Une question ; avec [sanctionId], un recours contre cette décision. */
    suspend fun contact(subject: String, message: String, language: String, sanctionId: String? = null)

    /** Un problème dans l'app. La version et le système partent avec. */
    suspend fun reportBug(title: String, details: String)
}

const val MAX_SUPPORT_SUBJECT = 140
const val MAX_SUPPORT_MESSAGE = 4000

class SupabaseHelpService(private val client: SupabaseClient) : HelpService {
    override suspend fun sanctions(): List<AccountSanction> = guard {
        client.postgrest.from("sanctions")
            .select(Columns.list("id", "kind", "explanation", "created_at", "ends_at", "lifted_at")) {
                // Un membre de l'équipe lit tout le monde : ici, seulement les siennes.
                filter { eq("user_id", myId()) }
                order("created_at", Order.DESCENDING)
                limit(MAX_ROWS)
            }
            .decodeList<SanctionRow>()
            .mapNotNull { it.toSanction() }
    }

    override suspend fun tickets(): List<SupportTicket> = guard {
        client.postgrest.from("support_tickets")
            .select(Columns.list("id", "subject", "message", "created_at", "reply", "sanction_id", "outcome")) {
                filter { eq("user_id", myId()) }
                order("created_at", Order.DESCENDING)
                limit(MAX_ROWS)
            }
            .decodeList<TicketRow>()
            .map { it.toTicket() }
    }

    override suspend fun contact(
        subject: String,
        message: String,
        language: String,
        sanctionId: String?,
    ): Unit = guard {
        client.postgrest.rpc(
            "contact_support",
            buildJsonObject {
                put("p_kind", if (sanctionId == null) "question" else "appeal")
                put("p_subject", subject.trim().take(MAX_SUPPORT_SUBJECT))
                put("p_message", message.trim().take(MAX_SUPPORT_MESSAGE))
                put("p_sanction", sanctionId)
                put("p_language", if (language == "id") "id" else "fr")
            },
        )
    }

    override suspend fun reportBug(title: String, details: String): Unit = guard {
        client.postgrest.rpc(
            "report_bug",
            buildJsonObject {
                put("p_title", title.trim().take(MAX_SUPPORT_SUBJECT))
                put("p_details", details.trim().take(MAX_SUPPORT_MESSAGE))
                put("p_platform", platformKey())
                put("p_version", appVersion())
            },
        )
    }

    private fun myId(): String = client.auth.currentUserOrNull()?.id.orEmpty()

    @Suppress("TooGenericExceptionCaught") // supabase-kt lève des types variés selon la panne
    private inline fun <T> guard(block: () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val raw = e.message.orEmpty()
        if ("too many tickets" in raw || "too many bugs" in raw) throw AccountException(Res.string.help_err_too_many, e)
        throw AccountException(friendlyMessage(e), e)
    }

    private companion object {
        const val MAX_ROWS = 50L
    }
}

@Serializable
private data class SanctionRow(
    val id: String,
    val kind: String,
    val explanation: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("ends_at") val endsAt: String? = null,
    @SerialName("lifted_at") val liftedAt: String? = null,
) {
    fun toSanction(): AccountSanction? = SanctionKind.entries.firstOrNull { it.wire == kind }?.let {
        AccountSanction(id, it, explanation, parseTimestamp(createdAt), endsAt?.let(::parseTimestamp), liftedAt != null)
    }
}

@Serializable
private data class TicketRow(
    val id: String,
    val subject: String,
    val message: String,
    @SerialName("created_at") val createdAt: String = "",
    val reply: String? = null,
    @SerialName("sanction_id") val sanctionId: String? = null,
    val outcome: String? = null,
) {
    fun toTicket() =
        SupportTicket(id, subject, message, parseTimestamp(createdAt), reply, sanctionId, outcome == "overturned")
}

/** La démo : un avertissement à lire et une question déjà répondue ; ce qu'on écrit reste en mémoire. */
class DemoHelpService : HelpService {
    private val now = Clock.System.now()
    private val tickets = mutableListOf(
        SupportTicket(
            "t1",
            "Changer ma date de naissance",
            "Je me suis trompé d'année à l'inscription.",
            now - 3.days,
            reply = "C'est corrigé ! Ferme et rouvre l'app pour voir ton âge à jour.",
        ),
    )

    override suspend fun sanctions(): List<AccountSanction> = listOf(
        AccountSanction(
            "s1",
            SanctionKind.Warning,
            "Tu as demandé un numéro de téléphone dès le premier message. Garde l'échange dans Ziko au début.",
            now - 20.hours,
        ),
    )

    override suspend fun tickets(): List<SupportTicket> = tickets.toList()

    override suspend fun contact(subject: String, message: String, language: String, sanctionId: String?) {
        delay(DEMO_DELAY)
        val id = "t${tickets.size + 1}"
        tickets.add(0, SupportTicket(id, subject, message, Clock.System.now(), sanctionId = sanctionId))
    }

    override suspend fun reportBug(title: String, details: String) = delay(DEMO_DELAY)

    private companion object {
        const val DEMO_DELAY = 300L
    }
}
