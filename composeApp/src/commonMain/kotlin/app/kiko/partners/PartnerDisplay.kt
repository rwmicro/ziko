@file:OptIn(ExperimentalTime::class)

package app.kiko.partners

import androidx.compose.ui.graphics.Color
import app.kiko.Languages
import app.kiko.data.Partner
import app.kiko.i18n.uiLanguage
import app.kiko.resources.Res
import app.kiko.resources.common_online
import app.kiko.resources.correction_pref_all_line
import app.kiko.resources.correction_pref_major_line
import app.kiko.resources.correction_pref_none_line
import app.kiko.resources.filter_all_people
import app.kiko.resources.filter_common
import app.kiko.resources.filter_verified
import app.kiko.resources.moment_dawn
import app.kiko.resources.moment_day
import app.kiko.resources.moment_dusk
import app.kiko.resources.moment_night
import app.kiko.ui.components.KikoTimeOfDay
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource

/** L'heure qu'il est chez quelqu'un, et le moment de la journée qui colore sa pastille. */
data class LocalClock(val time: String, val moment: KikoTimeOfDay) {
    /** « c'est le soir », pour la fiche du partenaire. */
    val momentLabel: StringResource
        get() = when (moment) {
            KikoTimeOfDay.Dawn -> Res.string.moment_dawn
            KikoTimeOfDay.Day -> Res.string.moment_day
            KikoTimeOfDay.Dusk -> Res.string.moment_dusk
            KikoTimeOfDay.Night -> Res.string.moment_night
        }
}

/** Null si le fuseau est inconnu de l'appareil. */
fun localClock(timeZone: String, now: Instant): LocalClock? {
    val zone = runCatching { TimeZone.of(timeZone) }.getOrNull() ?: return null
    val local = now.toLocalDateTime(zone)
    return clockAt(local.hour, local.minute)
}

fun clockAt(hour: Int, minute: Int): LocalClock {
    val moment = when (hour) {
        in 5..7 -> KikoTimeOfDay.Dawn
        in 8..17 -> KikoTimeOfDay.Day
        in 18..21 -> KikoTimeOfDay.Dusk
        else -> KikoTimeOfDay.Night
    }
    return LocalClock("${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}", moment)
}

/** En ligne : actif dans les cinq dernières minutes. */
fun Partner.isOnline(now: Instant): Boolean = lastSeen?.let { now - it < 5.minutes } ?: false

/** « Bandung · français B1 » sous le prénom ; le pays quand la ville est cachée. */
fun Partner.metaLine(): String {
    val learning = Languages.byCode(learningLanguage)?.inSentence() ?: learningLanguage
    val place = city ?: countryCode?.let(::countryName)
    return listOfNotNull(place, listOfNotNull(learning, learningLevel).joinToString(" ")).joinToString(" · ")
}

/** « Préfère qu'on corrige toutes ses erreurs », sur la fiche. */
fun Partner.correctionLine(): StringResource? = when (correction) {
    "all" -> Res.string.correction_pref_all_line
    "major_only" -> Res.string.correction_pref_major_line
    "none" -> Res.string.correction_pref_none_line
    else -> null
}

/** Filtres en haut de la liste. Le premier montre tout le monde : il porte le nom de la langue. */
enum class PartnerFilter(val label: StringResource) {
    All(Res.string.filter_all_people),
    Common(Res.string.filter_common),
    Online(Res.string.common_online),
    Verified(Res.string.filter_verified),
}

/** Les disponibilités du panneau Filtrer, vues depuis mon heure (maquette 11). */
enum class Availability {
    /** Réveillé à 20 h chez moi. */
    Evenings,

    /** Réveillé la plupart de mon samedi, de 10 h à 20 h. */
    Weekend,

    /** Au plus trois heures d'écart avec moi. */
    NearZone,
}

/** Le panneau Filtrer (maquette 11) : langues, disponibilités à mon heure, pays. Vide : aucun tri. */
data class PartnerSheetFilter(
    val languages: Set<String> = emptySet(),
    val availability: Set<Availability> = emptySet(),
    val countries: Set<String> = emptySet(),
) {
    val count: Int get() = languages.size + countries.size + availability.size

    fun matches(p: Partner, now: Instant, myZone: TimeZone = TimeZone.currentSystemDefault()): Boolean =
        (languages.isEmpty() || p.nativeLanguage in languages) &&
            (countries.isEmpty() || p.countryCode?.uppercase() in countries) &&
            availability.all { p.isAvailable(it, now, myZone) }
}

/** Un fuseau inconnu n'écarte personne. */
fun Partner.isAvailable(slot: Availability, now: Instant, myZone: TimeZone): Boolean {
    val zone = runCatching { TimeZone.of(timeZone) }.getOrNull() ?: return true
    val today = now.toLocalDateTime(myZone).date
    fun awakeAt(date: LocalDate, hour: Int) =
        LocalDateTime(date, LocalTime(hour, 0)).toInstant(myZone).toLocalDateTime(zone).hour in AWAKE_HOURS
    return when (slot) {
        Availability.Evenings -> awakeAt(today, EVENING_HOUR)
        Availability.Weekend -> {
            val daysToSaturday =
                (DayOfWeek.SATURDAY.isoDayNumber - today.dayOfWeek.isoDayNumber + DAYS_PER_WEEK) % DAYS_PER_WEEK
            val saturday = today.plus(daysToSaturday, DateTimeUnit.DAY)
            WEEKEND_HOURS.count { awakeAt(saturday, it) } >= WEEKEND_MIN_HOURS
        }
        Availability.NearZone -> {
            val theirs = now.toLocalDateTime(zone).toInstant(TimeZone.UTC)
            val gap = theirs - now.toLocalDateTime(myZone).toInstant(TimeZone.UTC)
            gap.absoluteValue <= MAX_GAP_HOURS.hours
        }
    }
}

internal val AWAKE_HOURS = 8..22
private val WEEKEND_HOURS = 10..20
private const val WEEKEND_MIN_HOURS = 6
private const val EVENING_HOUR = 20
private const val MAX_GAP_HOURS = 3
private const val DAYS_PER_WEEK = 7

/** « 🇫🇷 » à partir de « FR » : deux lettres régionales. */
fun countryFlag(code: String): String =
    code.uppercase().filter { it in 'A'..'Z' }.take(2).map { ch ->
        "\uD83C" + (REGIONAL_LOW_A + (ch - 'A')).toChar()
    }.joinToString("")

private const val REGIONAL_LOW_A = 0xDDE6

/** Le nom des pays francophones et de l'Indonésie ; les autres gardent leur code. */
fun countryName(code: String): String {
    val names = CountryNames[code.uppercase()] ?: return code.uppercase()
    return if (uiLanguage() == "id") names.second else names.first
}

private val CountryNames =
    mapOf(
        "FR" to ("France" to "Prancis"),
        "BE" to ("Belgique" to "Belgia"),
        "CH" to ("Suisse" to "Swiss"),
        "LU" to ("Luxembourg" to "Luksemburg"),
        "MC" to ("Monaco" to "Monako"),
        "CA" to ("Canada" to "Kanada"),
        "SN" to ("Sénégal" to "Senegal"),
        "CI" to ("Côte d'Ivoire" to "Pantai Gading"),
        "CM" to ("Cameroun" to "Kamerun"),
        "MA" to ("Maroc" to "Maroko"),
        "DZ" to ("Algérie" to "Aljazair"),
        "TN" to ("Tunisie" to "Tunisia"),
        "MG" to ("Madagascar" to "Madagaskar"),
        "HT" to ("Haïti" to "Haiti"),
        "ID" to ("Indonésie" to "Indonesia"),
    )

fun List<Partner>.filtered(
    filter: PartnerFilter,
    query: String,
    now: Instant,
    sheet: PartnerSheetFilter = PartnerSheetFilter(),
): List<Partner> {
    val q = query.trim()
    return filter { p ->
        val matchesFilter = when (filter) {
            PartnerFilter.All -> true
            PartnerFilter.Common -> p.commonInterests.isNotEmpty()
            PartnerFilter.Online -> p.isOnline(now)
            PartnerFilter.Verified -> p.verified
        }
        val language = Languages.byCode(p.nativeLanguage)
        val languageNames = listOfNotNull(language?.nameFr, language?.nameId, language?.nativeName)
        val matchesQuery = q.isEmpty() ||
            p.firstName.contains(q, ignoreCase = true) ||
            languageNames.any { it.contains(q, ignoreCase = true) } ||
            (p.city?.contains(q, ignoreCase = true) ?: false) ||
            p.interests.any { it.contains(q, ignoreCase = true) }
        matchesFilter && matchesQuery && sheet.matches(p, now)
    }
}

/** Couleur du ciel chez la personne, selon son moment de la journée. */
internal fun skyColor(moment: KikoTimeOfDay?): Color =
    when (moment) {
        KikoTimeOfDay.Dawn -> Color(0xFFF6A27A)
        KikoTimeOfDay.Day -> Color(0xFF8CC8EE)
        KikoTimeOfDay.Dusk -> Color(0xFFE9825F)
        KikoTimeOfDay.Night, null -> Color(0xFF2E3170)
    }
