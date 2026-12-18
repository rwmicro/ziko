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
        demo("Rizky", 28, "Denpasar", "B2", emptyList(), tz = "Asia/Makassar", native = "ban", online = true),
        demo("Dewi", 23, null, "A2", listOf("Voyage"), tz = "Asia/Makassar", verified = true),
        demo("Putri", 27, "Medan", "B1", listOf("Musique"), online = true),
        demo("Andi", 34, "Makassar", "A2", emptyList(), tz = "Asia/Makassar", native = "bug"),
        demo("Wulan", 22, "Surakarta", "A1", listOf("Musique"), native = "jv", online = true),
        // Hors d'Indonésie : d'autres pays pour le filtre, d'autres fuseaux pour le ciel des fiches.
        demo(
            "Nadia", 29, "Amsterdam", "B2", listOf("Voyage", "Cuisine"), "Europe/Amsterdam", "NL",
            verified = true, online = true,
        ),
        demo("Kevin", 25, "Singapour", "A2", listOf("Cinéma"), "Asia/Singapore", "SG"),
        demo("Maya", 32, "Montréal", "C1", listOf("Musique"), "America/Toronto", "CA", verified = true),
        demo("Yosef", 30, "Jayapura", "B1", emptyList(), "Asia/Jayapura"),
        demo("Lestari", 27, "Los Angeles", "A1", listOf("Cinéma", "Photo"), "America/Los_Angeles", "US", online = true),
        // D'autres langues natales et d'autres pays : drapeaux, dialectes et filtre « Pays ».
        demo(
            "Fatima", 27, "Casablanca", "B1", listOf("Cuisine"), "Africa/Casablanca", "MA",
            native = "ary", learning = "id", verified = true, online = true,
        ),
        demo("Aminata", 24, "Dakar", "A2", listOf("Musique"), "Africa/Dakar", "SN", native = "wo", learning = "id"),
        demo("Hiro", 33, "Osaka", "A1", listOf("Photo"), "Asia/Tokyo", "JP", native = "ja", learning = "id"),
        demo(
            "Lucía", 26, "Mexico", "B1", listOf("Cinéma"), "America/Mexico_City", "MX",
            native = "es", learning = "fr",
        ),
        demo("Lukas", 31, "Berlin", "B2", listOf("Voyage"), "Europe/Berlin", "DE", native = "de", learning = "id"),
        demo(
            "Chloé", 28, "Bruxelles", "A2", listOf("Cinéma", "Cuisine"), "Europe/Brussels", "BE",
            native = "fr", learning = "id", online = true,
        ),
        demo("Mei", 25, "Hong Kong", "A2", listOf("Art"), "Asia/Hong_Kong", "HK", native = "yue", learning = "id"),
        demo(
            "Tama", 30, "Auckland", "B1", listOf("Randonnée"), "Pacific/Auckland", "NZ",
            native = "mi", learning = "id",
        ),
    )

    @Suppress("LongParameterList") // un partenaire de démo, champ par champ
    private fun demo(
        name: String, age: Int, city: String?, level: String, common: List<String>,
        tz: String = "Asia/Jakarta", country: String = "ID", native: String = "id", learning: String = "fr",
        verified: Boolean = false, online: Boolean = false,
    ) = Partner(
        id = name.lowercase(), firstName = name, age = age, city = city, countryCode = country, timeZone = tz,
        verified = verified, lastSeen = if (online) now else now - 90.minutes,
        nativeLanguage = native, learningLanguage = learning, learningLevel = level,
        correction = if (name.length % 2 == 0) "all" else "major_only",
        interests = common + listOf("Photo", "Randonnée").filterNot { it in common },
        commonInterests = common,
    )

    /** Tout le monde, même ceux déjà salués : la recherche par identifiant les retrouve. */
    private val everyone = partners.toList()

    override suspend fun suggestions(): List<Partner> {
        delay(300)
        return partners.toList()
    }

    /** Martin, la personne de la démo, vu par les autres (synchronisé avec « Modifier le profil »). */
    override suspend fun myCard(): Partner {
        delay(200)
        val p = DemoProfileStore.profile
        val natives = p.nativeLanguages.toList().ifEmpty { listOf("fr") }
        val learnings = p.allLearningLanguages.ifEmpty { listOf(LearningLanguage("id", "A2")) }
        return Partner(
            id = "me",
            firstName = p.firstName.ifBlank { "Martin" },
            age = 29,
            city = p.city.takeIf { it.isNotBlank() && p.showCity },
            countryCode = "FR",
            timeZone = "Europe/Paris",
            verified = true,
            lastSeen = Clock.System.now(),
            nativeLanguage = natives.first(),
            learningLanguage = learnings.first().code,
            learningLevel = learnings.first().level,
            correction = "major_only",
            interests = p.interests,
            commonInterests = emptyList(),
            avatarPath = DemoPhotos.avatarPath,
            coverPath = DemoPhotos.coverPath,
            nativeLanguages = natives,
            learningLanguages = learnings,
        )
    }

    private var greeted = 0

    override suspend fun greetingQuota() = GreetingQuota((FREE_GREETINGS - greeted).coerceAtLeast(0), FREE_GREETINGS)

    /** Comme le serveur : au-delà de la limite gratuite du jour, le salut est refusé (maquette 11). */
    override suspend fun greet(partnerId: String, message: String) {
        delay(400)
        if (greeted >= FREE_GREETINGS) throw AccountException(GREETING_LIMIT_MESSAGE)
        greeted++
        partners.firstOrNull { it.id == partnerId }?.let { DemoGreetings.sent += it to message }
        partners.removeAll { it.id == partnerId }
    }

    override suspend fun markActive() = Unit

    /** Martin#0420 : l'identifiant de la personne de la démo. */
    override suspend fun myTag(): Int = DEMO_MY_TAG

    /** Les personnes de la démo ont un numéro fixe tiré de leur prénom (Putri#…, à lire sur leur fiche). */
    override suspend fun findByTag(name: String, tag: Int): Partner? {
        delay(250)
        return everyone
            .firstOrNull { it.firstName.equals(name.trim(), ignoreCase = true) && demoTag(it.firstName) == tag }
            ?.copy(tag = tag)
    }

    override suspend fun recordVisit(partnerId: String) = Unit
}

/** Les saluts envoyés dans la démo : la discussion des démos les montre comme des demandes. */
internal object DemoGreetings {
    val sent = mutableListOf<Pair<Partner, String>>()
}

/** La démo atteint vite la limite, pour montrer la feuille Plus. */
private const val FREE_GREETINGS = 3

private const val DEMO_MY_TAG = 420

/** Un numéro stable par prénom, pour que la recherche de la démo marche d'une fois sur l'autre. */
internal fun demoTag(firstName: String): Int = (firstName.lowercase().hashCode().mod(9999)) + 1
