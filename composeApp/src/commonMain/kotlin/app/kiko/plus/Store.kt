package app.kiko.plus

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Les produits Ziko Plus, identiques dans l'App Store et dans Google Play.
 * Ils se créent à la main dans App Store Connect et la Play Console (docs/ziko-plus-stores.md).
 */
object PlusProducts {
    const val YEARLY = "app.kiko.plus.yearly"
    const val MONTHLY = "app.kiko.plus.monthly"
    const val DUO = "app.kiko.plus.duo"
    const val GIFT_ONE_MONTH = "app.kiko.plus.gift.1m"
    const val GIFT_THREE_MONTHS = "app.kiko.plus.gift.3m"

    val subscriptions = listOf(YEARLY, MONTHLY, DUO)
    val all = subscriptions + listOf(GIFT_ONE_MONTH, GIFT_THREE_MONTHS)

    fun of(plan: PlusPlan): String =
        when (plan) {
            PlusPlan.Yearly -> YEARLY
            PlusPlan.Monthly -> MONTHLY
            PlusPlan.Duo -> DUO
        }

    fun of(length: GiftLength): String =
        when (length) {
            GiftLength.OneMonth -> GIFT_ONE_MONTH
            GiftLength.ThreeMonths -> GIFT_THREE_MONTHS
        }

    fun isGift(productId: String): Boolean = productId == GIFT_ONE_MONTH || productId == GIFT_THREE_MONTHS
}

/** Un produit tel que le magasin le vend à la personne : prix local, taxes comprises. */
data class StoreProduct(
    val productId: String,
    /** Le prix affiché par le magasin : « 35,88 € ». */
    val price: String,
    /** Le même prix en millionièmes de la devise, pour les calculs (prix au mois, remise). */
    val priceMicros: Long,
    val currency: String,
    /** Jours d'essai gratuit proposés à cette personne (0 si elle a déjà eu un essai). */
    val trialDays: Int,
)

/**
 * Un achat rendu par le magasin. Sur iPhone, [transactionId] (StoreKit 2) ; sur Android,
 * [purchaseToken] (Play Billing). Le serveur le relit chez le magasin avant d'ouvrir Plus.
 */
data class StorePurchase(
    val productId: String,
    val transactionId: String?,
    val purchaseToken: String?,
)

/** Les réponses du magasin. Une seule des méthodes est appelée, une fois, par demande. */
interface StoreListener {
    fun onProducts(products: List<StoreProduct>)

    fun onPurchases(purchases: List<StorePurchase>)

    /** La personne a fermé la fenêtre du magasin sans acheter. */
    fun onCancelled()

    fun onError(message: String)
}

/**
 * Le magasin de la plateforme : StoreKit 2 en Swift (iosApp/iosApp/KikoStore.swift),
 * Play Billing en Kotlin (androidApp/.../store/PlayStore.kt). Posé au démarrage dans [Store.bridge].
 * Des écouteurs plutôt que des fonctions suspendues : Swift ne sait pas en implémenter.
 */
interface StoreBridge {
    /** « ios » ou « android », comme la fonction serveur « plus » l'attend. */
    val platform: String

    fun loadProducts(
        ids: List<String>,
        listener: StoreListener,
    )

    /**
     * Ouvre la fenêtre d'achat. [accountId] est l'identifiant du compte Ziko : le magasin le garde
     * avec l'achat (appAccountToken, obfuscatedAccountId) pour que le serveur sache à qui il est.
     * Un changement de formule remplace l'abonnement en cours.
     */
    fun purchase(
        productId: String,
        accountId: String,
        listener: StoreListener,
    )

    /** Les abonnements en cours sur ce compte du magasin (« Restaurer »). */
    fun restore(listener: StoreListener)

    /** L'achat est enregistré par le serveur : le magasin peut le clore. */
    fun finish(purchase: StorePurchase)

    /** Les achats qui arrivent seuls : renouvellement, accord parental, achat interrompu. */
    fun observe(listener: StoreListener)

    /** Ouvre la gestion des abonnements du magasin (pause, résiliation). */
    fun openManagement()

    /** Formate un montant dans la devise, comme le magasin : « 2,99 € ». */
    fun formatPrice(
        micros: Long,
        currency: String,
    ): String
}

object Store {
    var bridge: StoreBridge? = null
}

/** La personne a fermé la fenêtre d'achat : rien à afficher. */
class PurchaseCancelledException : Exception("cancelled")

private class OneShot<T>(
    private val done: (Result<T>) -> Unit,
    private val pick: (List<StoreProduct>?, List<StorePurchase>?) -> T,
) : StoreListener {
    private var answered = false

    private fun answer(result: Result<T>) {
        if (answered) return
        answered = true
        done(result)
    }

    override fun onProducts(products: List<StoreProduct>) = answer(Result.success(pick(products, null)))

    override fun onPurchases(purchases: List<StorePurchase>) = answer(Result.success(pick(null, purchases)))

    override fun onCancelled() = answer(Result.failure(PurchaseCancelledException()))

    override fun onError(message: String) = answer(Result.failure(PlusException(message)))
}

private suspend fun <T> ask(
    pick: (List<StoreProduct>?, List<StorePurchase>?) -> T,
    start: (StoreListener) -> Unit,
): T =
    suspendCancellableCoroutine { cont ->
        start(
            OneShot({ r -> r.fold({ cont.resume(it) }, { cont.resumeWithException(it) }) }, pick),
        )
    }

suspend fun StoreBridge.products(ids: List<String>): List<StoreProduct> =
    ask({ p, _ -> p.orEmpty() }) { loadProducts(ids, it) }

suspend fun StoreBridge.buy(
    productId: String,
    accountId: String,
): List<StorePurchase> = ask({ _, p -> p.orEmpty() }) { purchase(productId, accountId, it) }

suspend fun StoreBridge.restored(): List<StorePurchase> = ask({ _, p -> p.orEmpty() }) { restore(it) }
