@file:OptIn(ExperimentalTime::class)

package app.kiko.plus

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Ce que my_profile_visits renvoie : une ligne par visiteur, la plus récente d'abord. */
@Serializable
internal data class ProfileVisitRow(
    @SerialName("viewer_id") val viewerId: String? = null,
    @SerialName("first_name") val firstName: String? = null,
    val age: Int? = null,
    val city: String? = null,
    @SerialName("visited_at") val visitedAt: String,
    val hidden: Boolean = false,
)

/** Le nom posé sous le flou : le serveur ne dit pas qui c'est. */
internal const val HIDDEN_VISITOR_NAME = "Membre Ziko"

internal fun visitsFrom(
    rows: List<ProfileVisitRow>,
    now: Instant,
    zone: TimeZone,
): List<ProfileVisit> =
    rows.mapNotNull { row ->
        val at = runCatching { Instant.parse(row.visitedAt) }.getOrNull() ?: return@mapNotNull null
        val hidden = row.hidden || row.firstName == null
        ProfileVisit(
            name = if (hidden) HIDDEN_VISITOR_NAME else row.firstName,
            age = if (hidden) null else row.age,
            city = if (hidden) null else row.city?.takeIf { it.isNotBlank() },
            whenLabel = visitLabel(at, now, zone),
            partnerId = if (hidden) null else row.viewerId,
            hidden = hidden,
        )
    }

private val Weekdays =
    mapOf(
        DayOfWeek.MONDAY to "lundi",
        DayOfWeek.TUESDAY to "mardi",
        DayOfWeek.WEDNESDAY to "mercredi",
        DayOfWeek.THURSDAY to "jeudi",
        DayOfWeek.FRIDAY to "vendredi",
        DayOfWeek.SATURDAY to "samedi",
        DayOfWeek.SUNDAY to "dimanche",
    )

private const val DAYS_IN_WEEK = 7

/** « aujourd'hui », « hier », « lundi »… puis « il y a 7 jours » (le jour seul serait ambigu). */
internal fun visitLabel(
    at: Instant,
    now: Instant,
    zone: TimeZone,
): String {
    val day = at.toLocalDateTime(zone).date
    val days = day.daysUntil(now.toLocalDateTime(zone).date)
    return when {
        days <= 0 -> "aujourd'hui"
        days == 1 -> "hier"
        days < DAYS_IN_WEEK -> Weekdays.getValue(day.dayOfWeek)
        else -> "il y a $days jours"
    }
}

/** Les visites de la démo, sans compte ni serveur. */
internal val DemoVisits =
    listOf(
        ProfileVisit("Ayu", 24, "Jakarta", "hier"),
        ProfileVisit("Putri", 27, "Bandung", "lundi"),
        ProfileVisit("Dewi", 22, "Yogyakarta", "lundi"),
        ProfileVisit("Budi", 30, "Surabaya", "dimanche"),
    )
