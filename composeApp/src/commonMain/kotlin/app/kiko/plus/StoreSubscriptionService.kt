@file:OptIn(ExperimentalTime::class)

package app.kiko.plus

import app.kiko.i18n.UiText
import app.kiko.i18n.ui
import app.kiko.resources.Res
import app.kiko.resources.common_session_expired
import app.kiko.resources.err_duo_required
import app.kiko.resources.err_gift_partner_only
import app.kiko.resources.err_plus_already
import app.kiko.resources.err_plus_invalid_partner
import app.kiko.resources.err_plus_migration
import app.kiko.resources.err_plus_other_account
import app.kiko.resources.err_store_closed
import app.kiko.resources.err_store_no_answer
import app.kiko.resources.err_store_no_plans
import app.kiko.resources.err_store_nothing_to_restore
import app.kiko.resources.offer_no_commitment
import app.kiko.resources.offer_per_year
import app.kiko.resources.offer_per_year_both
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.postgrest
import kotlin.math.roundToInt
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Ziko Plus branché sur le vrai magasin : le magasin encaisse, la fonction serveur « plus »
 * relit l'achat chez Apple ou Google, et la base dit qui est membre (my_plus).
 * Pause et résiliation se font dans la gestion des abonnements du magasin, comme Apple
 * et Google l'exigent ; le serveur l'apprend par leurs notifications.
 */
@Suppress("TooManyFunctions") // les dix fonctions de SubscriptionService, plus leurs aides
class StoreSubscriptionService(
    private val store: StoreBridge,
    private val client: SupabaseClient,
    scope: CoroutineScope,
) : SubscriptionService {
    init {
        // Renouvellements, accord parental, achat interrompu : enregistrés dès qu'ils arrivent.
        store.observe(
            object : StoreListener {
                override fun onProducts(products: List<StoreProduct>) = Unit

                override fun onPurchases(purchases: List<StorePurchase>) {
                    scope.launch {
                        purchases.filterNot { PlusProducts.isGift(it.productId) }.forEach {
                            runCatching { verify(it) }
                        }
                    }
                }

                override fun onCancelled() = Unit

                override fun onError(message: String) = Unit
            },
        )
    }

    override suspend fun offers(): PlusOffers =
        guard {
            offersFrom(store.products(PlusProducts.all), store::formatPrice)
                ?: throw PlusException(Res.string.err_store_no_plans.ui())
        }

    override suspend fun status(): PlusStatus =
        guard {
            val raw = client.postgrest.rpc("my_plus").data
            statusFrom(plusJson.decodeFromString(PlusRow.serializer(), raw), TimeZone.currentSystemDefault())
        }

    override suspend fun subscribe(plan: PlusPlan): PlusStatus = purchase(PlusProducts.of(plan))

    override suspend fun restore(): PlusStatus =
        guard {
            val found = store.restored().filterNot { PlusProducts.isGift(it.productId) }
            if (found.isEmpty()) throw PlusException(Res.string.err_store_nothing_to_restore.ui())
            found.forEach { verify(it) }
            status()
        }

    override suspend fun changePlan(plan: PlusPlan): PlusStatus = purchase(PlusProducts.of(plan))

    override suspend fun pause(months: Int): PlusStatus = management()

    override suspend fun cancel(): PlusStatus = management()

    override suspend fun gift(
        partnerId: String,
        length: GiftLength,
    ): Unit =
        guard {
            val answer = client.postgrest.rpc("can_gift_plus", buildJsonObject { put("partner", partnerId) })
            val allowed = answer.data.trim() == "true"
            if (!allowed) throw PlusException(Res.string.err_gift_partner_only.ui())
            store.buy(PlusProducts.of(length), accountId()).forEach { verify(it, partnerId) }
        }

    override suspend fun inviteDuo(partnerId: String): Unit =
        guard {
            client.postgrest.rpc("invite_duo", buildJsonObject { put("partner", partnerId) })
        }

    override suspend fun perks(): PlusPerks = PlusPerks()

    private suspend fun purchase(productId: String): PlusStatus =
        guard {
            store.buy(productId, accountId()).forEach { verify(it) }
            status()
        }

    private suspend fun management(): PlusStatus {
        store.openManagement()
        return status()
    }

    private fun accountId(): String =
        client.auth.currentUserOrNull()?.id ?: throw PlusException(Res.string.common_session_expired.ui())

    /** Le serveur relit l'achat chez le magasin, l'enregistre, puis le magasin le clôt. */
    private suspend fun verify(
        purchase: StorePurchase,
        partnerId: String? = null,
    ) {
        client.functions.invoke(
            "plus",
            buildJsonObject {
                put("platform", store.platform)
                put("productId", purchase.productId)
                purchase.transactionId?.let { put("transactionId", it) }
                purchase.purchaseToken?.let { put("purchaseToken", it) }
                partnerId?.let { put("partnerId", it) }
            },
        )
        store.finish(purchase)
    }

    // Toute erreur du réseau, du serveur ou du magasin devient une phrase claire sous les boutons.
    @Suppress("TooGenericExceptionCaught")
    private inline fun <T> guard(block: () -> T): T =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: PurchaseCancelledException) {
            throw e
        } catch (e: PlusException) {
            throw e
        } catch (e: Exception) {
            throw PlusException(plusMessage(e))
        }
}

private val plusJson = Json { ignoreUnknownKeys = true }

/** Les erreurs du serveur et du magasin, en phrases claires. */
internal fun plusMessage(e: Throwable): UiText {
    val raw = (e.message ?: "").lowercase()
    return when {
        "another account" in raw -> Res.string.err_plus_other_account.ui()
        "store not configured" in raw -> Res.string.err_store_closed.ui()
        "invalid partner" in raw -> Res.string.err_plus_invalid_partner.ui()
        "already plus" in raw -> Res.string.err_plus_already.ui()
        "duo required" in raw -> Res.string.err_duo_required.ui()
        "could not find the function" in raw || "pgrst202" in raw -> Res.string.err_plus_migration.ui()
        else -> Res.string.err_store_no_answer.ui()
    }
}

/** Ce que my_plus renvoie. */
@Serializable
internal data class PlusRow(
    val active: Boolean = false,
    val plan: String? = null,
    val status: String? = null,
    @SerialName("trial_ends_at") val trialEndsAt: String? = null,
    @SerialName("renews_at") val renewsAt: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("renewal_price") val renewalPrice: String? = null,
    @SerialName("paused_until") val pausedUntil: String? = null,
    val cancelled: Boolean = false,
    @SerialName("member_since") val memberSince: String? = null,
    @SerialName("member_number") val memberNumber: Long? = null,
    @SerialName("freezes_left") val freezesLeft: Int = 0,
)

private fun day(
    iso: String?,
    zone: TimeZone,
): LocalDate? =
    iso?.let { s ->
        runCatching { Instant.parse(s).toLocalDateTime(zone).date }.getOrNull()
            ?: runCatching { LocalDate.parse(s.take(10)) }.getOrNull()
    }

internal fun statusFrom(
    row: PlusRow,
    zone: TimeZone,
): PlusStatus =
    PlusStatus(
        active = row.active,
        plan =
            when (row.plan) {
                "yearly" -> PlusPlan.Yearly
                "monthly" -> PlusPlan.Monthly
                "duo" -> PlusPlan.Duo
                else -> null
            },
        trialEndsAt = if (row.status == "trial") day(row.trialEndsAt, zone) else null,
        renewsAt = day(row.renewsAt ?: row.expiresAt, zone),
        renewalPrice = row.renewalPrice,
        pausedUntil = if (row.status == "paused") day(row.pausedUntil, zone) else null,
        cancelled = row.cancelled,
        memberSince = day(row.memberSince, zone),
        memberNumber = row.memberNumber?.toInt(),
    )

private const val PERCENT = 100.0
private const val MIN_BADGE_PERCENT = 5

/** Les formules aux prix du magasin ; null si le magasin ne vend encore aucune formule. */
internal fun offersFrom(
    products: List<StoreProduct>,
    format: (Long, String) -> String,
): PlusOffers? {
    val byId = products.associateBy { it.productId }
    val yearly = byId[PlusProducts.YEARLY]
    val monthly = byId[PlusProducts.MONTHLY]
    val duo = byId[PlusProducts.DUO]
    val plans =
        listOfNotNull(
            yearly?.let { y ->
                val badge =
                    monthly?.takeIf { it.priceMicros > 0 }?.let { m ->
                        val pct = (PERCENT - y.priceMicros / 12.0 * PERCENT / m.priceMicros).roundToInt()
                        if (pct >= MIN_BADGE_PERCENT) "−$pct %" else null
                    }
                PlusOffer(
                    PlusPlan.Yearly,
                    y.price,
                    format(y.priceMicros / 12, y.currency),
                    Res.string.offer_per_year.ui(y.price),
                    badge,
                )
            },
            monthly?.let { PlusOffer(PlusPlan.Monthly, it.price, it.price, Res.string.offer_no_commitment.ui()) },
            duo?.let {
                val perPerson = format(it.priceMicros / 24, it.currency)
                PlusOffer(PlusPlan.Duo, it.price, perPerson, Res.string.offer_per_year_both.ui(it.price))
            },
        )
    if (plans.isEmpty()) return null
    val gifts =
        GiftLength.entries.mapNotNull { length -> byId[PlusProducts.of(length)]?.let { GiftOffer(length, it.price) } }
    return PlusOffers(plans, gifts, trialDays = (yearly ?: monthly ?: duo)?.trialDays ?: 0)
}
