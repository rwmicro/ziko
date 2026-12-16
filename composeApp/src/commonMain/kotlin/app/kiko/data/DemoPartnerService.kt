@file:OptIn(ExperimentalTime::class)

package app.kiko.data

import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime

/** Partenaires d'exemple, pour la démo sans compte et les captures d'écran. */
class DemoPartnerService : PartnerService {
    private val now = Clock.System.now()
    private val partners = mutableListOf(
        demo("Ayu", 26, "Bandung", "B1", listOf("Cinéma", "Cuisine"), verified = true, online = true),
        demo("Budi", 24, "Jakarta", "B1", listOf("Foot"), online = true),
        demo("Sari", 31, "Yogyakarta", "A1", listOf("Art"), verified = true),
        demo("Rizky", 28, "Denpasar", "B2", emptyList(), online = true),
        demo("Dewi", 23, null, "A2", listOf("Voyage"), tz = "Asia/Makassar", verified = true),
        demo("Putri", 27, "Medan", "B1", listOf("Musique"), online = true),
        demo("Andi", 34, "Makassar", "A2", emptyList(), tz = "Asia/Makassar"),
        // Hors d'Indonésie : d'autres pays pour le filtre, d'autres fuseaux pour le ciel des fiches.
        demo(
            "Nadia", 29, "Amsterdam", "B2", listOf("Voyage", "Cuisine"), "Europe/Amsterdam", "NL",
            verified = true, online = true,
        ),
        demo("Kevin", 25, "Singapour", "A2", listOf("Cinéma"), "Asia/Singapore", "SG"),
        demo("Maya", 32, "Montréal", "C1", listOf("Musique"), "America/Toronto", "CA", verified = true),
        demo("Yosef", 30, "Jayapura", "B1", emptyList(), "Asia/Jayapura"),
        demo("Lestari", 27, "Los Angeles", "A1", listOf("Cinéma", "Photo"), "America/Los_Angeles", "US", online = true),
    )

    @Suppress("LongParameterList") // un partenaire de démo, champ par champ
    private fun demo(
        name: String, age: Int, city: String?, level: String, common: List<String>,
        tz: String = "Asia/Jakarta", country: String = "ID", verified: Boolean = false, online: Boolean = false,
    ) = Partner(
        id = name.lowercase(), firstName = name, age = age, city = city, countryCode = country, timeZone = tz,
        verified = verified, lastSeen = if (online) now else now - 90.minutes,
        nativeLanguage = "id", learningLanguage = "fr", learningLevel = level, correction = if (name.length % 2 == 0) "all" else "major_only",
        interests = common + listOf("Photo", "Randonnée").filterNot { it in common },
        commonInterests = common,
    )

    override suspend fun suggestions(): List<Partner> {
        delay(300)
        return partners.toList()
    }

    /** Martin, la personne de la démo, vu par les autres. */
    override suspend fun myCard(): Partner {
        delay(200)
        return Partner(
            id = "me", firstName = "Martin", age = 29, city = "Lyon", countryCode = "FR", timeZone = "Europe/Paris",
            verified = true, lastSeen = Clock.System.now(), nativeLanguage = "fr", learningLanguage = "id",
            learningLevel = "A2", correction = "major_only", interests = listOf("Cinéma", "Cuisine", "Voyage"),
            commonInterests = emptyList(),
            avatarPath = DemoPhotos.avatarPath,
            coverPath = DemoPhotos.coverPath,
        )
    }

    private var greeted = 0

    override suspend fun greetingQuota() = GreetingQuota((FREE_GREETINGS - greeted).coerceAtLeast(0), FREE_GREETINGS)

    /** Comme le serveur : au-delà de la limite gratuite du jour, le salut est refusé (maquette 11). */
    override suspend fun greet(partnerId: String, message: String) {
        delay(400)
        if (greeted >= FREE_GREETINGS) throw AccountException(GREETING_LIMIT_MESSAGE)
        greeted++
        partners.removeAll { it.id == partnerId }
    }

    override suspend fun markActive() = Unit

    override suspend fun recordVisit(partnerId: String) = Unit
}

/** La démo atteint vite la limite, pour montrer la feuille Plus. */
private const val FREE_GREETINGS = 3
