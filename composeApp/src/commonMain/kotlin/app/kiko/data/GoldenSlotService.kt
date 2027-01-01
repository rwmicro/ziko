package app.kiko.data

import androidx.compose.runtime.staticCompositionLocalOf
import app.kiko.resources.Res
import app.kiko.resources.golden_err_failed
import app.kiko.resources.golden_err_quota
import app.kiko.resources.golden_err_unavailable
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.postgrest
import io.ktor.client.statement.bodyAsText
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.ExperimentalTime
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.jetbrains.compose.resources.StringResource

@Serializable
enum class AvailabilityDay(val wire: String) {
    @SerialName("lun")
    Lun("lun"),

    @SerialName("mar")
    Mar("mar"),

    @SerialName("mer")
    Mer("mer"),

    @SerialName("jeu")
    Jeu("jeu"),

    @SerialName("ven")
    Ven("ven"),

    @SerialName("sam")
    Sam("sam"),

    @SerialName("dim")
    Dim("dim"),
}

@Serializable
data class AvailabilityRange(
    val jour: AvailabilityDay,
    val debut: String,
    val fin: String,
)

@Serializable
data class ParsedAvailabilityResult(
    val plages: List<AvailabilityRange> = emptyList(),
    @SerialName("a_preciser")
    val aPreciser: String? = null,
)

@Serializable
data class CommonCallSlot(
    @SerialName("slot_id")
    val slotId: String,
    @SerialName("starts_at")
    val startsAt: String,
    @SerialName("ends_at")
    val endsAt: String,
    @SerialName("duration_minutes")
    val durationMinutes: Int,
    @SerialName("my_local_date")
    val myLocalDate: String,
    @SerialName("my_start")
    val myStart: String,
    @SerialName("my_end")
    val myEnd: String,
    @SerialName("partner_local_date")
    val partnerLocalDate: String,
    @SerialName("partner_start")
    val partnerStart: String,
    @SerialName("partner_end")
    val partnerEnd: String,
)

@Serializable
data class GoldenSlotChoice(
    val id: String,
    @SerialName("duree_min")
    val dureeMin: Int,
    val raison: String,
)

@Serializable
data class GoldenSlotResult(
    val slots: List<CommonCallSlot> = emptyList(),
    val choix: List<GoldenSlotChoice> = emptyList(),
    val conseil: String? = null,
    val cached: Boolean = false,
)

class GoldenSlotException(res: StringResource, cause: Throwable? = null) :
    AccountException(res, cause)

interface GoldenSlotService {
    suspend fun myAvailabilities(): List<AvailabilityRange>
    suspend fun saveAvailabilities(slots: List<AvailabilityRange>): List<AvailabilityRange>
    suspend fun parseAvailability(
        phrase: String,
        timeZone: String,
        uiLanguage: String,
    ): ParsedAvailabilityResult

    suspend fun suggestGoldenSlots(
        partnerId: String,
        uiLanguage: String,
        ramadan: Boolean = false,
    ): GoldenSlotResult
}

/** Service « Le créneau doré » fourni par l'app ; null si non initialisé. */
val LocalGoldenSlot = staticCompositionLocalOf<GoldenSlotService?> { null }

private val HHMM_REGEX = Regex("^([01]\\d|2[0-3]):([0-5]\\d)$")

internal fun timeStringToMinutes(value: String): Int? {
    val m = HHMM_REGEX.matchEntire(value.trim()) ?: return null
    return m.groupValues[1].toInt() * MINUTES_PER_HOUR + m.groupValues[2].toInt()
}

/** Vérifie le format HH:MM et que debut < fin. */
internal fun isValidAvailabilityRange(range: AvailabilityRange): Boolean {
    val start = timeStringToMinutes(range.debut) ?: return false
    val end = timeStringToMinutes(range.fin) ?: return false
    return start < end
}

/** Garde uniquement les 3 premiers choix dont l'id existe et dont la durée tient dans le créneau. */
internal fun sanitizeGoldenResult(result: GoldenSlotResult): GoldenSlotResult {
    val byId = result.slots.associateBy { it.slotId }
    val seen = mutableSetOf<String>()
    val validChoices = result.choix.filter { choice ->
        val slot = byId[choice.id] ?: return@filter false
        choice.id !in seen &&
            choice.dureeMin in ALLOWED_DURATIONS &&
            choice.dureeMin <= slot.durationMinutes &&
            choice.raison.isNotBlank() &&
            seen.add(choice.id)
    }.take(MAX_CHOICES)
    return result.copy(choix = validChoices)
}

private const val MINUTES_PER_HOUR = 60
private const val MAX_CHOICES = 3
private val ALLOWED_DURATIONS = setOf(15, 30, 45)

@Serializable
private data class DbAvailabilityRow(
    val jour: AvailabilityDay,
    val debut: String,
    val fin: String,
) {
    fun toRange() = AvailabilityRange(
        jour = jour,
        debut = debut.take(5),
        fin = fin.take(5),
    )
}

class SupabaseGoldenSlotService(private val client: SupabaseClient) : GoldenSlotService {
    override suspend fun myAvailabilities(): List<AvailabilityRange> {
        val rows = client.postgrest["user_availabilities"]
            .select()
            .decodeList<DbAvailabilityRow>()
        return rows.map { it.toRange() }.filter(::isValidAvailabilityRange)
    }

    override suspend fun saveAvailabilities(slots: List<AvailabilityRange>): List<AvailabilityRange> {
        val valid = slots.filter(::isValidAvailabilityRange)
        val payload = buildJsonObject {
            putJsonArray("p_slots") {
                valid.forEach { slot ->
                    addJsonObject {
                        put("jour", slot.jour.wire)
                        put("debut", slot.debut)
                        put("fin", slot.fin)
                    }
                }
            }
        }
        val rows = client.postgrest.rpc("replace_my_availabilities", payload)
            .decodeList<DbAvailabilityRow>()
        return rows.map { it.toRange() }.filter(::isValidAvailabilityRange)
    }

    override suspend fun parseAvailability(
        phrase: String,
        timeZone: String,
        uiLanguage: String,
    ): ParsedAvailabilityResult {
        val response = invokeFunction(
            "parse-availability",
            buildJsonObject {
                put("phrase", phrase.trim().take(MAX_PHRASE))
                put("fuseau", timeZone)
                put("langue_interface", uiLanguage)
            },
        )
        val decoded = json.decodeFromString(ParsedAvailabilityResult.serializer(), response)
        return decoded.copy(plages = decoded.plages.filter(::isValidAvailabilityRange))
    }

    override suspend fun suggestGoldenSlots(
        partnerId: String,
        uiLanguage: String,
        ramadan: Boolean,
    ): GoldenSlotResult {
        val response = invokeFunction(
            "golden-slot",
            buildJsonObject {
                put("partner_id", partnerId)
                put("langue_interface", uiLanguage)
                put("ramadan", ramadan)
            },
        )
        val decoded = json.decodeFromString(GoldenSlotResult.serializer(), response)
        return sanitizeGoldenResult(decoded)
    }

    private suspend fun invokeFunction(
        name: String,
        body: kotlinx.serialization.json.JsonObject,
    ): String {
        val response =
            try {
                client.functions.invoke(name, body)
            } catch (e: CancellationException) {
                throw e
            } catch (e: RestException) {
                throw GoldenSlotException(
                    when (e.statusCode) {
                        STATUS_QUOTA -> Res.string.golden_err_quota
                        STATUS_UNAVAILABLE -> Res.string.golden_err_unavailable
                        else -> Res.string.golden_err_failed
                    },
                    e,
                )
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                throw GoldenSlotException(Res.string.golden_err_failed, e)
            }
        return response.bodyAsText()
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        const val MAX_PHRASE = 500
        const val STATUS_QUOTA = 429
        const val STATUS_UNAVAILABLE = 503
    }
}

/** Service de démonstration hors ligne pour tester la grille et les créneaux dorés. */
class DemoGoldenSlotService : GoldenSlotService {
    private val stored = mutableListOf(
        AvailabilityRange(AvailabilityDay.Lun, "18:00", "22:00"),
        AvailabilityRange(AvailabilityDay.Mar, "18:00", "22:00"),
        AvailabilityRange(AvailabilityDay.Jeu, "18:00", "22:00"),
        AvailabilityRange(AvailabilityDay.Ven, "18:00", "22:00"),
        AvailabilityRange(AvailabilityDay.Sam, "08:00", "12:00"),
    )

    override suspend fun myAvailabilities(): List<AvailabilityRange> = stored.toList()

    override suspend fun saveAvailabilities(slots: List<AvailabilityRange>): List<AvailabilityRange> {
        stored.clear()
        stored.addAll(slots.filter(::isValidAvailabilityRange))
        return stored.toList()
    }

    override suspend fun parseAvailability(
        phrase: String,
        timeZone: String,
        uiLanguage: String,
    ): ParsedAvailabilityResult {
        val lower = phrase.lowercase()
        val vague = "quand j'ai le temps" in lower || "terserah" in lower || "n'importe" in lower
        val weekdays = listOf(
            AvailabilityDay.Lun,
            AvailabilityDay.Mar,
            AvailabilityDay.Mer,
            AvailabilityDay.Jeu,
            AvailabilityDay.Ven,
        )
        val excluded = buildSet {
            if ("sauf le mercredi" in lower || "pas le mercredi" in lower || "kecuali rabu" in lower) {
                add(AvailabilityDay.Mer)
            }
            if ("sauf le lundi" in lower || "pas le lundi" in lower) add(AvailabilityDay.Lun)
            if ("sauf le mardi" in lower || "pas le mardi" in lower) add(AvailabilityDay.Mar)
            if ("sauf le jeudi" in lower || "pas le jeudi" in lower) add(AvailabilityDay.Jeu)
            if ("sauf le vendredi" in lower || "pas le vendredi" in lower) add(AvailabilityDay.Ven)
        }
        val result = mutableListOf<AvailabilityRange>()
        val after19 = "pas avant 19" in lower || "après 19" in lower || "setelah 19" in lower
        val eveningStart = if (after19) "19:00" else "18:00"

        if ("soir" in lower || "malam" in lower || "en semaine" in lower) {
            weekdays.filterNot { it in excluded }.forEach { day ->
                result += AvailabilityRange(day, eveningStart, "22:00")
            }
        }
        if ("samedi" in lower || "sabtu" in lower || "week-end" in lower) {
            val start = if ("matin" in lower || "pagi" in lower) "08:00" else "10:00"
            val end = if ("matin" in lower || "pagi" in lower) "12:00" else "18:00"
            result += AvailabilityRange(AvailabilityDay.Sam, start, end)
        }
        if ("dimanche" in lower || "minggu" in lower || "week-end" in lower) {
            val start = if ("matin" in lower || "pagi" in lower) "08:00" else "10:00"
            val end = if ("matin" in lower || "pagi" in lower) "12:00" else "18:00"
            result += AvailabilityRange(AvailabilityDay.Dim, start, end)
        }
        if (result.isEmpty() && !vague) {
            result += AvailabilityRange(AvailabilityDay.Mar, eveningStart, "21:30")
            result += AvailabilityRange(AvailabilityDay.Sam, "09:00", "12:00")
        }
        val question = if (vague) {
            if (uiLanguage == "id") {
                "Hari dan jam berapa kira-kira kamu paling sering senggang?"
            } else {
                "Quels jours et à quelles heures es-tu le plus souvent libre ?"
            }
        } else {
            null
        }
        return ParsedAvailabilityResult(plages = result, aPreciser = question)
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun suggestGoldenSlots(
        partnerId: String,
        uiLanguage: String,
        ramadan: Boolean,
    ): GoldenSlotResult {
        val now = Clock.System.now()
        val myTz = TimeZone.of("Europe/Paris")
        val partnerTz = TimeZone.of("Asia/Jakarta")
        val today = now.toLocalDateTime(myTz).date
        val d1 = today.plus(DatePeriod(days = 1))
        val d2 = today.plus(DatePeriod(days = 3))
        val d3 = today.plus(DatePeriod(days = 5))

        fun buildSlot(id: String, date: kotlinx.datetime.LocalDate, hour: Int, mins: Int): CommonCallSlot {
            val start = LocalDateTime(date, LocalTime(hour, 0)).toInstant(myTz)
            val end = start + kotlin.time.Duration.parse("${mins}m")
            val myS = start.toLocalDateTime(myTz)
            val myE = end.toLocalDateTime(myTz)
            val pS = start.toLocalDateTime(partnerTz)
            val pE = end.toLocalDateTime(partnerTz)
            return CommonCallSlot(
                slotId = id,
                startsAt = start.toString(),
                endsAt = end.toString(),
                durationMinutes = mins,
                myLocalDate = myS.date.toString(),
                myStart = "${myS.hour.toString().padStart(2, '0')}:00",
                myEnd = "${myE.hour.toString().padStart(2, '0')}:${myE.minute.toString().padStart(2, '0')}",
                partnerLocalDate = pS.date.toString(),
                partnerStart = "${pS.hour.toString().padStart(2, '0')}:00",
                partnerEnd = "${pE.hour.toString().padStart(2, '0')}:${pE.minute.toString().padStart(2, '0')}",
            )
        }

        val slots = listOf(
            buildSlot("c1", d1, 13, 90),
            buildSlot("c2", d2, 12, 45),
            buildSlot("c3", d3, 10, 90),
        )
        val isId = uiLanguage == "id"
        val choix = listOf(
            GoldenSlotChoice(
                id = "c1",
                dureeMin = 30,
                raison = if (isId) {
                    "Jam biasanya, pukul 19:00 di tempatnya."
                } else {
                    "Votre horaire habituel, 19 h chez elle."
                },
            ),
            GoldenSlotChoice(
                id = "c3",
                dureeMin = 45,
                raison = if (isId) {
                    "Akhir pekan, cocok untuk panggilan 45 menit."
                } else {
                    "Samedi, idéal pour un appel de 45 min."
                },
            ),
            GoldenSlotChoice(
                id = "c2",
                dureeMin = 30,
                raison = if (isId) {
                    "Singkat tapi nyaman untuk kalian berdua."
                } else {
                    "Court mais confortable pour vous deux."
                },
            ),
        )
        return GoldenSlotResult(slots = slots, choix = choix)
    }
}
