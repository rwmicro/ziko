package app.kiko.plus

import app.kiko.data.AccountException
import app.kiko.i18n.DateWords
import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.err_store_closed_version
import app.kiko.resources.gift_one_month
import app.kiko.resources.gift_three_months
import app.kiko.resources.offer_no_commitment
import app.kiko.resources.offer_per_year
import app.kiko.resources.offer_per_year_both
import app.kiko.resources.plan_duo
import app.kiko.resources.plan_monthly
import app.kiko.resources.plan_yearly
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.StringResource

/** Les formules de Ziko Plus (maquettes Ziko Plus, écrans 1, 5 et 8). */
enum class PlusPlan(
    val title: StringResource,
) {
    Yearly(Res.string.plan_yearly),
    Monthly(Res.string.plan_monthly),

    /** Deux comptes, un paiement : « Apprenez à deux, payez moitié ». */
    Duo(Res.string.plan_duo),
}

/** Les cartes cadeau (écran 6) : un paiement unique, sans abonnement. */
enum class GiftLength(
    val title: StringResource,
    val months: Int,
) {
    OneMonth(Res.string.gift_one_month, 1),
    ThreeMonths(Res.string.gift_three_months, 3),
}

/**
 * Le prix d'une formule, tel que le magasin d'applications l'affiche.
 * Les montants sont des textes : seul le magasin (App Store, Google Play) connaît le prix
 * dans la devise et avec les taxes de la personne.
 */
data class PlusOffer(
    val plan: PlusPlan,
    /** Ce que la personne paie à chaque échéance : « 35,88 € ». */
    val price: String,
    /** Le même prix ramené au mois : « 2,99 € ». Pour Duo, par personne. */
    val perMonth: String,
    /** Le détail sous le nom : « 35,88 € par an », « sans engagement ». */
    val detail: UiText,
    /** Pastille de remise : « −50 % ». */
    val badge: String? = null,
)

data class GiftOffer(
    val length: GiftLength,
    val price: String,
)

data class PlusOffers(
    val plans: List<PlusOffer>,
    val gifts: List<GiftOffer>,
    /** Jours d'essai gratuit offerts avant le premier paiement. */
    val trialDays: Int,
) {
    fun offer(plan: PlusPlan): PlusOffer? = plans.firstOrNull { it.plan == plan }
}

/** Où en est l'abonnement de la personne. */
data class PlusStatus(
    val active: Boolean = false,
    val plan: PlusPlan? = null,
    /** Fin de l'essai gratuit, si l'abonnement est encore en essai. */
    val trialEndsAt: LocalDate? = null,
    /** Prochain paiement et son montant. */
    val renewsAt: LocalDate? = null,
    val renewalPrice: String? = null,
    /** Abonnement en pause jusqu'à cette date : rien n'est facturé. */
    val pausedUntil: LocalDate? = null,
    /** Résilié : Plus reste actif jusqu'à [renewsAt], puis s'arrête. */
    val cancelled: Boolean = false,
    val memberSince: LocalDate? = null,
    /** Numéro de la carte de membre (écran 7). */
    val memberNumber: Int? = null,
) {
    val isMember: Boolean get() = active || pausedUntil != null
}

/** « Ce que Plus t'a apporté » (écran 8). */
data class PlusImpact(
    val partnersFromTravel: Int = 0,
    val streaksSaved: Int = 0,
    val greetingsSent: Int = 0,
)

/** Les avantages qui se comptent : l'impact (écran 8) et les visites du profil (écran 14). */
data class PlusPerks(
    val impact: PlusImpact = PlusImpact(),
    val visits: List<ProfileVisit> = emptyList(),
)

/** Une visite de profil (écran 14). */
data class ProfileVisit(
    val name: String,
    val age: Int?,
    val city: String?,
    val whenLabel: String,
    val partnerId: String? = null,
    /**
     * Visite comptée mais floutée : sans Plus, le serveur ne renvoie que la plus récente en clair,
     * les autres arrivent sans nom ni identifiant.
     */
    val hidden: Boolean = false,
)

/**
 * Les limites de la version gratuite (écran 2). L'essentiel (parler, s'appeler, corriger,
 * se protéger, le parcours) n'a pas de limite et n'en aura jamais.
 */
object PlusLimits {
    const val FreeTranslationsPerDay = 10
    const val FreeGreetingsPerDay = 10
    const val FreeStreakFreezesPerMonth = 1
    const val PlusStreakFreezesPerMonth = 3

    /** Heure locale où les saluts gratuits reviennent. */
    const val GreetingsResetHour = 8

    /** Durée maximale d'une pause. */
    const val MaxPauseMonths = 3
}

/**
 * L'abonnement Ziko Plus.
 *
 * Les achats passent par le magasin de la plateforme (StoreKit 2 sur iPhone, Google Play Billing
 * sur Android), puis le serveur vérifie le reçu et ouvre les avantages. Cette interface est le
 * seul point de contact de l'interface : brancher le magasin revient à en écrire une implémentation.
 * Aucune clé n'est livrée dans l'app.
 */
interface SubscriptionService {
    suspend fun offers(): PlusOffers

    suspend fun status(): PlusStatus

    /** Commence l'essai gratuit de [plan] : le magasin demande la confirmation à la personne. */
    suspend fun subscribe(plan: PlusPlan): PlusStatus

    /** « Restaurer » : retrouve un achat fait sur un autre appareil ou avant une réinstallation. */
    suspend fun restore(): PlusStatus

    suspend fun changePlan(plan: PlusPlan): PlusStatus

    /** Met en pause pour [months] mois (1 à [PlusLimits.MaxPauseMonths]). */
    suspend fun pause(months: Int): PlusStatus

    /** Résilie à la fin de la période payée. Rien n'est supprimé : séries, carnet, carte. */
    suspend fun cancel(): PlusStatus

    /** Offre Plus à un partenaire (paiement unique). */
    suspend fun gift(
        partnerId: String,
        length: GiftLength,
    )

    /** Invite un partenaire dans la formule Duo : il a Plus dès qu'il accepte. */
    suspend fun inviteDuo(partnerId: String)

    /** Ce que Plus a apporté, et les visites du profil de la semaine. */
    suspend fun perks(): PlusPerks
}

class PlusException(
    text: UiText,
) : AccountException(text) {
    constructor(message: String) : this(UiText.Plain(message))
}

/** Les prix proposés dans les maquettes, en euros. Le magasin les remplace par les siens. */
val ProposedOffers =
    PlusOffers(
        plans =
            listOf(
                PlusOffer(
                    PlusPlan.Yearly,
                    price = "35,88 €",
                    perMonth = "2,99 €",
                    detail = Res.string.offer_per_year.ui("35,88 €"),
                    badge = "−50 %",
                ),
                PlusOffer(
                    PlusPlan.Monthly,
                    price = "5,99 €",
                    perMonth = "5,99 €",
                    detail = Res.string.offer_no_commitment.ui(),
                ),
                PlusOffer(
                    PlusPlan.Duo,
                    price = "53,88 €",
                    perMonth = "2,25 €",
                    detail = Res.string.offer_per_year_both.ui("53,88 €"),
                ),
            ),
        gifts = listOf(GiftOffer(GiftLength.OneMonth, "4,99 €"), GiftOffer(GiftLength.ThreeMonths, "12,99 €")),
        trialDays = 7,
    )

/**
 * Tant que le magasin n'est pas branché : les écrans montrent les formules, et un achat
 * répond clairement qu'il n'est pas encore possible.
 */
private fun closed(): Nothing =
    throw PlusException(Res.string.err_store_closed_version.ui())

class StoreNotConnectedSubscriptionService : SubscriptionService {
    override suspend fun offers() = ProposedOffers

    override suspend fun status() = PlusStatus()

    override suspend fun subscribe(plan: PlusPlan): PlusStatus = closed()

    override suspend fun restore(): PlusStatus = closed()

    override suspend fun changePlan(plan: PlusPlan): PlusStatus = closed()

    override suspend fun pause(months: Int): PlusStatus = closed()

    override suspend fun cancel(): PlusStatus = closed()

    override suspend fun gift(
        partnerId: String,
        length: GiftLength,
    ): Unit = closed()

    override suspend fun inviteDuo(partnerId: String): Unit = closed()

    override suspend fun perks() = PlusPerks()
}

/** La démo sans compte : tout marche, en mémoire, pour parcourir les écrans. */
@OptIn(ExperimentalTime::class)
class DemoSubscriptionService(
    private val today: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault()),
) : SubscriptionService {
    private var state = PlusStatus()

    override suspend fun offers() = ProposedOffers

    override suspend fun status() = state

    override suspend fun subscribe(plan: PlusPlan): PlusStatus {
        val offer = ProposedOffers.offer(plan)
        val trialEnd = today.plus(DatePeriod(days = ProposedOffers.trialDays))
        state =
            PlusStatus(
                active = true,
                plan = plan,
                trialEndsAt = trialEnd,
                renewsAt = trialEnd,
                renewalPrice = offer?.price,
                memberSince = today,
                memberNumber = 4812,
            )
        return state
    }

    override suspend fun restore() = state

    override suspend fun changePlan(plan: PlusPlan): PlusStatus {
        state = state.copy(plan = plan, renewalPrice = ProposedOffers.offer(plan)?.price)
        return state
    }

    override suspend fun pause(months: Int): PlusStatus {
        val m = months.coerceIn(1, PlusLimits.MaxPauseMonths)
        state = state.copy(pausedUntil = (state.renewsAt ?: today).plus(DatePeriod(months = m)))
        return state
    }

    override suspend fun cancel(): PlusStatus {
        state = state.copy(cancelled = true)
        return state
    }

    override suspend fun gift(
        partnerId: String,
        length: GiftLength,
    ) = Unit

    override suspend fun inviteDuo(partnerId: String) {
        state = state.copy(plan = PlusPlan.Duo, renewalPrice = ProposedOffers.offer(PlusPlan.Duo)?.price)
    }

    override suspend fun perks() =
        PlusPerks(
            impact = PlusImpact(partnersFromTravel = 12, streaksSaved = 4, greetingsSent = 214),
            visits = DemoVisits,
        )
}

/** « 28 nov. » (« 28 Nov » en indonésien) */
fun LocalDate.shortFr(): String = "$day ${DateWords.current().shortMonth(month)}"

/** « 28 nov. 2027 » */
fun LocalDate.shortFrWithYear(): String = "${shortFr()} $year"

/** « 28 novembre » */
fun LocalDate.longFr(): String = "$day ${DateWords.current().month(month)}"

/** « nov. 2026 » */
fun LocalDate.monthYearFr(): String = "${DateWords.current().shortMonth(month)} $year"

/** « N° 004 812 » */
fun memberNumberLabel(n: Int): String {
    val s = n.toString().padStart(6, '0')
    return "N° ${s.take(3)} ${s.drop(3)}"
}
