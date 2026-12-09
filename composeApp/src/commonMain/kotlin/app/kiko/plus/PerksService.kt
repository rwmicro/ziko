package app.kiko.plus

import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.err_invalid_date
import app.kiko.resources.err_no_freezes
import app.kiko.resources.err_no_streak
import app.kiko.resources.err_plus_migration
import app.kiko.resources.err_server_no_answer
import app.kiko.resources.err_streak_safe
import app.kiko.resources.err_travel_plus
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Le voyage prévu : la ville et le jour d'arrivée. */
data class TravelPlan(
    val city: String,
    val arrives: LocalDate,
)

/**
 * Les avantages qui vivent sur le serveur : les gels de série (maquette 12) et le mode voyage
 * (maquette 13). Les comptes sont tenus par la base, jamais par le téléphone.
 */
interface PerksService {
    /** Gels restants ce mois-ci : 1 sans Plus, 3 avec. */
    suspend fun freezesLeft(): Int

    /** Gèle aujourd'hui pour cette discussion : la série tient sans message. Renvoie les gels restants. */
    suspend fun useFreeze(conversationId: String): Int

    suspend fun travel(): TravelPlan?

    /** Partenaires possibles (même paire de langues) qui vivent dans [city]. */
    suspend fun travelPartners(city: String): Int

    /** Enregistre le voyage (Plus), ou le coupe avec une ville nulle. */
    suspend fun setTravel(
        city: String?,
        arrives: LocalDate?,
    )

    /**
     * Qui a vu ma fiche cette semaine (maquette 14), la visite la plus récente d'abord.
     * Sans Plus, le serveur ne nomme que la plus récente ; les autres sont [ProfileVisit.hidden].
     */
    suspend fun profileVisits(): List<ProfileVisit>
}

@OptIn(ExperimentalTime::class)
class SupabasePerksService(
    private val client: SupabaseClient,
) : PerksService {
    override suspend fun freezesLeft(): Int =
        guard {
            client.postgrest
                .rpc("freezes_left")
                .data
                .trim()
                .toIntOrNull() ?: 0
        }

    override suspend fun useFreeze(conversationId: String): Int =
        guard {
            client.postgrest
                .rpc("use_streak_freeze", buildJsonObject { put("conv", conversationId) })
                .data
                .trim()
                .toIntOrNull() ?: 0
        }

    override suspend fun travel(): TravelPlan? =
        guard {
            val row = perksJson.decodeFromString(TravelRow.serializer(), client.postgrest.rpc("my_travel").data)
            val city = row.city ?: return@guard null
            row.arrives?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.let { TravelPlan(city, it) }
        }

    override suspend fun travelPartners(city: String): Int =
        guard {
            client.postgrest
                .rpc("travel_partners", buildJsonObject { put("city", city) })
                .data
                .trim()
                .toIntOrNull() ?: 0
        }

    override suspend fun setTravel(
        city: String?,
        arrives: LocalDate?,
    ): Unit =
        guard {
            client.postgrest.rpc(
                "set_travel",
                buildJsonObject {
                    if (city == null) put("city", JsonNull) else put("city", city)
                    if (arrives == null) put("arrives", JsonNull) else put("arrives", arrives.toString())
                },
            )
        }

    override suspend fun profileVisits(): List<ProfileVisit> =
        guard {
            val rows = client.postgrest.rpc("my_profile_visits").decodeList<ProfileVisitRow>()
            visitsFrom(rows, Clock.System.now(), TimeZone.currentSystemDefault())
        }

    // Toute erreur du réseau ou du serveur devient une phrase claire.
    @Suppress("TooGenericExceptionCaught")
    private inline fun <T> guard(block: () -> T): T =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw PlusException(perksMessage(e))
        }
}

private val perksJson = Json { ignoreUnknownKeys = true }

@Serializable
private data class TravelRow(
    val city: String? = null,
    val arrives: String? = null,
)

/** Les refus du serveur, en phrases claires. */
internal fun perksMessage(e: Throwable): UiText {
    val raw = (e.message ?: "").lowercase()
    return when {
        "no freezes left" in raw -> Res.string.err_no_freezes.ui()
        "streak safe" in raw -> Res.string.err_streak_safe.ui()
        "no streak" in raw -> Res.string.err_no_streak.ui()
        "plus required" in raw -> Res.string.err_travel_plus.ui()
        "invalid date" in raw -> Res.string.err_invalid_date.ui()
        "could not find the function" in raw || "pgrst202" in raw -> Res.string.err_plus_migration.ui()
        else -> Res.string.err_server_no_answer.ui()
    }
}

/** La démo : un gel par mois, et une destination gardée en mémoire. */
class DemoPerksService(
    private val plus: () -> Boolean,
) : PerksService {
    private var used = 0
    private var plan: TravelPlan? = null

    override suspend fun freezesLeft(): Int =
        (if (plus()) PlusLimits.PlusStreakFreezesPerMonth else PlusLimits.FreeStreakFreezesPerMonth) - used

    override suspend fun useFreeze(conversationId: String): Int {
        if (freezesLeft() <= 0) throw PlusException(Res.string.err_no_freezes.ui())
        used++
        return freezesLeft()
    }

    override suspend fun travel(): TravelPlan? = plan

    override suspend fun travelPartners(city: String): Int = if (city.isBlank()) 0 else DEMO_TRAVEL_PARTNERS

    override suspend fun setTravel(
        city: String?,
        arrives: LocalDate?,
    ) {
        plan = if (city.isNullOrBlank() || arrives == null) null else TravelPlan(city.trim(), arrives)
    }

    /** La démo floute elle-même sans Plus : l'écran montre les mêmes quatre visiteurs. */
    override suspend fun profileVisits(): List<ProfileVisit> = DemoVisits
}

private const val DEMO_TRAVEL_PARTNERS = 86
