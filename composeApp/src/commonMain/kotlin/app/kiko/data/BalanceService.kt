package app.kiko.data

import androidx.compose.runtime.staticCompositionLocalOf
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.postgrest
import io.ktor.client.statement.bodyAsText
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.add

/** Le minuteur moitié-moitié d'un appel, tel que le serveur le donne aux deux téléphones. */
@Serializable
data class CallPlanInfo(
    @SerialName("answered_at") val answeredAt: String? = null,
    val minutes: Int = 20,
    val first: String? = null,
    val second: String? = null,
)

/** Une idée de sujet « si ça coince » : l'étiquette dans ma langue, la question dans celle de la moitié. */
@Serializable
data class CallTopic(
    @SerialName("etiquette") val label: String,
    val question: String,
)

@Serializable
private data class TopicsResponse(@SerialName("sujets") val topics: List<CallTopic> = emptyList())

enum class NudgeAction { Correct, LeaveHalf, ProposeCall }

/** Le petit mot de la semaine quand l'échange penche d'un côté. */
@Serializable
data class BalanceNudge(
    val id: String,
    val title: String,
    val body: String,
    @SerialName("action") val rawAction: String? = null,
    @SerialName("first_language") val firstLanguage: String? = null,
) {
    val action: NudgeAction?
        get() = when (rawAction) {
            "corriger" -> NudgeAction.Correct
            "laisser_moitie" -> NudgeAction.LeaveHalf
            "proposer_appel" -> NudgeAction.ProposeCall
            else -> null
        }
}

/** L'échange à parts égales : ce qui se compte (serveur) et les deux aides de Claude. */
interface BalanceService {
    suspend fun callPlan(callId: String): CallPlanInfo?

    /** Secondes parlées par langue ; source « speech » (transcription) ou « timer » (minuteur). */
    suspend fun recordSpeech(callId: String, seconds: Map<String, Int>, source: String)

    suspend fun topics(callId: String, halfLanguage: String, alreadyProposed: List<String>): List<CallTopic>

    suspend fun nudge(conversationId: String): BalanceNudge?

    suspend fun dismissNudge(id: String)

    suspend fun setNextCallFirst(conversationId: String, language: String)
}

val LocalBalance = staticCompositionLocalOf<BalanceService?> { null }

class SupabaseBalanceService(private val client: SupabaseClient) : BalanceService {
    override suspend fun callPlan(callId: String): CallPlanInfo? {
        val body = client.postgrest.rpc("call_plan", buildJsonObject { put("p_call", callId) }).data
        return decodeOrNull(body, CallPlanInfo.serializer())
    }

    override suspend fun recordSpeech(callId: String, seconds: Map<String, Int>, source: String) {
        if (seconds.isEmpty()) return
        client.postgrest.rpc(
            "record_call_speech",
            buildJsonObject {
                put("p_call", callId)
                putJsonObject("p_seconds") { seconds.forEach { (k, v) -> put(k, v) } }
                put("p_source", source)
            },
        )
    }

    override suspend fun topics(callId: String, halfLanguage: String, alreadyProposed: List<String>): List<CallTopic> {
        val response = client.functions.invoke(
            "call-topics",
            buildJsonObject {
                put("call_id", callId)
                put("langue_moitie", halfLanguage)
                putJsonArray("deja_proposes") { alreadyProposed.takeLast(MAX_ALREADY).forEach { add(it) } }
            },
        )
        return json.decodeFromString(TopicsResponse.serializer(), response.bodyAsText()).topics.take(TOPICS)
    }

    override suspend fun nudge(conversationId: String): BalanceNudge? {
        val body = client.postgrest.rpc("my_balance_nudge", buildJsonObject { put("p_conv", conversationId) }).data
        return decodeOrNull(body, BalanceNudge.serializer())
    }

    override suspend fun dismissNudge(id: String) {
        client.postgrest.rpc("dismiss_balance_nudge", buildJsonObject { put("p_id", id) })
    }

    override suspend fun setNextCallFirst(conversationId: String, language: String) {
        client.postgrest.rpc(
            "set_next_call_first",
            buildJsonObject {
                put("p_conv", conversationId)
                put("p_language", language)
            },
        )
    }

    private fun <T> decodeOrNull(body: String, serializer: kotlinx.serialization.KSerializer<T>): T? {
        val text = body.trim()
        if (text.isEmpty() || text == "null") return null
        return try {
            json.decodeFromString(serializer, text)
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
            null
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        const val MAX_ALREADY = 20
        const val TOPICS = 3
    }
}

/** Hors ligne : les exemples du prompt. */
class DemoBalanceService : BalanceService {
    override suspend fun callPlan(callId: String): CallPlanInfo? = null

    override suspend fun recordSpeech(callId: String, seconds: Map<String, Int>, source: String) = Unit

    override suspend fun topics(callId: String, halfLanguage: String, alreadyProposed: List<String>): List<CallTopic> =
        listOf(
            CallTopic("Un film qui t'a marqué", "Film apa yang kamu suka?"),
            CallTopic("Noël à Lyon", "Di Jakarta ada Natal juga?"),
            CallTopic("Une rando près de Jakarta", "Ada gunung dekat Jakarta?"),
        ).filter { it.label !in alreadyProposed }

    override suspend fun nudge(conversationId: String): BalanceNudge? = null

    override suspend fun dismissNudge(id: String) = Unit

    override suspend fun setNextCallFirst(conversationId: String, language: String) = Unit
}
