package app.kiko.android.store

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import app.kiko.plus.PlusProducts
import app.kiko.plus.StoreBridge
import app.kiko.plus.StoreListener
import app.kiko.plus.StoreProduct
import app.kiko.plus.StorePurchase
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import java.lang.ref.WeakReference
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency

/**
 * Ziko Plus côté Android : Google Play Billing.
 *
 * L'achat se fait ici ; le code Kotlin partagé (composeApp/.../plus/StoreSubscriptionService.kt)
 * envoie ensuite le jeton d'achat au serveur, qui le relit chez Google, le confirme
 * (acknowledge) ou le consomme (cadeau). Rien n'est confirmé depuis le téléphone : sans le
 * serveur, Google rembourse l'achat au bout de trois jours.
 *
 * Aucune clé ici : les produits se créent dans la Play Console (docs/ziko-plus-stores.md).
 */
@Suppress("TooManyFunctions") // les huit fonctions de StoreBridge, plus les appels à Play
class PlayStore(
    private val app: Application,
) : StoreBridge {
    override val platform: String = "android"

    private var activity = WeakReference<Activity>(null)
    private var observer: StoreListener? = null

    /** La demande d'achat en cours : Play répond par l'écouteur global de l'application. */
    private var pending: StoreListener? = null
    private val details = mutableMapOf<String, ProductDetails>()

    private val client: BillingClient =
        BillingClient
            .newBuilder(app)
            .setListener(::onPurchasesUpdated)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()

    init {
        // Play ouvre sa fenêtre d'achat par-dessus une activité : on garde la dernière au premier plan.
        app.registerActivityLifecycleCallbacks(
            object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(a: Activity) {
                    activity = WeakReference(a)
                }

                override fun onActivityCreated(
                    a: Activity,
                    state: Bundle?,
                ) = Unit

                override fun onActivityStarted(a: Activity) = Unit

                override fun onActivityPaused(a: Activity) = Unit

                override fun onActivityStopped(a: Activity) = Unit

                override fun onActivitySaveInstanceState(
                    a: Activity,
                    state: Bundle,
                ) = Unit

                override fun onActivityDestroyed(a: Activity) = Unit
            },
        )
    }

    /** Lance [block] une fois connecté à Play ; sinon [listener] reçoit l'erreur. */
    private fun connected(
        listener: StoreListener,
        block: () -> Unit,
    ) {
        if (client.isReady) return block()
        client.startConnection(
            object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingResponseCode.OK) block() else listener.onError(message(result))
                }

                override fun onBillingServiceDisconnected() = Unit
            },
        )
    }

    override fun loadProducts(
        ids: List<String>,
        listener: StoreListener,
    ) = connected(listener) {
        val subs = ids.filterNot(PlusProducts::isGift)
        val gifts = ids.filter(PlusProducts::isGift)
        query(subs, ProductType.SUBS, listener) { first ->
            query(gifts, ProductType.INAPP, listener) { second ->
                listener.onProducts((first + second).mapNotNull { productOf(it) })
            }
        }
    }

    private fun query(
        ids: List<String>,
        type: String,
        listener: StoreListener,
        then: (List<ProductDetails>) -> Unit,
    ) {
        if (ids.isEmpty()) return then(emptyList())
        val params =
            QueryProductDetailsParams
                .newBuilder()
                .setProductList(
                    ids.map {
                        QueryProductDetailsParams.Product
                            .newBuilder()
                            .setProductId(it)
                            .setProductType(type)
                            .build()
                    },
                ).build()
        client.queryProductDetailsAsync(params) { result, found ->
            if (result.responseCode == BillingResponseCode.OK) {
                val list = found.productDetailsList
                synchronized(details) { list.forEach { details[it.productId] = it } }
                then(list)
            } else {
                listener.onError(message(result))
            }
        }
    }

    override fun purchase(
        productId: String,
        accountId: String,
        listener: StoreListener,
    ) = connected(listener) {
        val product = synchronized(details) { details[productId] }
        val host = activity.get()
        when {
            product == null -> listener.onError("Cette formule n'est pas encore en vente.")
            host == null -> listener.onError("Ouvre l'app pour acheter.")
            product.productType == ProductType.SUBS ->
                activeSubscriptions(listener) { owned ->
                    launch(host, product, accountId, owned.firstOrNull()?.purchaseToken, listener)
                }
            else -> launch(host, product, accountId, null, listener)
        }
    }

    /**
     * Les abonnements payés de ce compte Google. Le premier sert au changement de formule :
     * il est remplacé, sans double paiement.
     */
    private fun activeSubscriptions(
        listener: StoreListener,
        then: (List<Purchase>) -> Unit,
    ) {
        val params = QueryPurchasesParams.newBuilder().setProductType(ProductType.SUBS).build()
        client.queryPurchasesAsync(params) { result, list ->
            if (result.responseCode == BillingResponseCode.OK) {
                then(list.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED })
            } else {
                listener.onError(message(result))
            }
        }
    }

    private fun launch(
        host: Activity,
        product: ProductDetails,
        accountId: String,
        replacing: String?,
        listener: StoreListener,
    ) {
        val offer = bestOffer(product)
        val item =
            BillingFlowParams.ProductDetailsParams
                .newBuilder()
                .setProductDetails(product)
                .apply { offer?.let { setOfferToken(it.offerToken) } }
                .build()
        val params =
            BillingFlowParams
                .newBuilder()
                .setProductDetailsParamsList(listOf(item))
                // Le compte Ziko voyage avec l'achat : le serveur vérifie qu'il est bien à cette personne.
                .setObfuscatedAccountId(accountId)
                .apply {
                    if (replacing != null) {
                        setSubscriptionUpdateParams(
                            BillingFlowParams.SubscriptionUpdateParams
                                .newBuilder()
                                .setOldPurchaseToken(replacing)
                                .setSubscriptionReplacementMode(
                                    BillingFlowParams.SubscriptionUpdateParams.ReplacementMode.WITH_TIME_PRORATION,
                                ).build(),
                        )
                    }
                }.build()
        pending = listener
        host.runOnUiThread {
            val result = client.launchBillingFlow(host, params)
            if (result.responseCode != BillingResponseCode.OK) {
                pending = null
                listener.onError(message(result))
            }
        }
    }

    private fun onPurchasesUpdated(
        result: BillingResult,
        purchases: List<Purchase>?,
    ) {
        val listener = pending
        pending = null
        val done =
            purchases
                .orEmpty()
                .filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                .flatMap { purchasesOf(it) }
        when {
            result.responseCode == BillingResponseCode.USER_CANCELED -> listener?.onCancelled()
            result.responseCode != BillingResponseCode.OK -> listener?.onError(message(result))
            done.isNotEmpty() && listener != null -> listener.onPurchases(done)
            done.isNotEmpty() -> observer?.onPurchases(done)
            else -> listener?.onError("Achat en attente de paiement. Plus s'ouvrira dès qu'il sera validé.")
        }
    }

    override fun restore(listener: StoreListener) =
        connected(listener) {
            activeSubscriptions(listener) { owned -> listener.onPurchases(owned.flatMap { purchasesOf(it) }) }
        }

    /** Le serveur confirme ou consomme l'achat lui-même : rien à faire ici. */
    override fun finish(purchase: StorePurchase) = Unit

    override fun observe(listener: StoreListener) {
        observer = listener
    }

    override fun openManagement() {
        val url = "https://play.google.com/store/account/subscriptions?package=${app.packageName}"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { (activity.get() ?: app).startActivity(intent) }
    }

    override fun formatPrice(
        micros: Long,
        currency: String,
    ): String {
        val format = NumberFormat.getCurrencyInstance()
        runCatching { format.currency = Currency.getInstance(currency) }
        return format.format(BigDecimal.valueOf(micros, MICROS_SCALE))
    }

    private fun message(result: BillingResult): String =
        when (result.responseCode) {
            BillingResponseCode.BILLING_UNAVAILABLE, BillingResponseCode.SERVICE_UNAVAILABLE ->
                "Google Play n'est pas disponible sur ce téléphone pour l'instant."
            BillingResponseCode.ITEM_ALREADY_OWNED -> "Tu as déjà cet abonnement. Touche « Restaurer »."
            BillingResponseCode.ITEM_UNAVAILABLE -> "Cette formule n'est pas encore en vente."
            else -> "Le magasin n'a pas répondu. Réessaie."
        }

    private companion object {
        const val MICROS_SCALE = 6

        fun purchasesOf(p: Purchase): List<StorePurchase> = p.products.map { StorePurchase(it, null, p.purchaseToken) }

        /** L'offre d'essai gratuit si Play la propose à cette personne, sinon la formule de base. */
        fun bestOffer(product: ProductDetails): ProductDetails.SubscriptionOfferDetails? {
            val offers = product.subscriptionOfferDetails.orEmpty()
            return offers.firstOrNull { o -> o.pricingPhases.pricingPhaseList.any { it.priceAmountMicros == 0L } }
                ?: offers.firstOrNull { it.offerId == null }
                ?: offers.firstOrNull()
        }

        fun productOf(d: ProductDetails): StoreProduct? {
            val once = d.oneTimePurchaseOfferDetails
            if (once != null) {
                return StoreProduct(d.productId, once.formattedPrice, once.priceAmountMicros, once.priceCurrencyCode, 0)
            }
            val phases = bestOffer(d)?.pricingPhases?.pricingPhaseList.orEmpty()
            val paid = phases.lastOrNull { it.priceAmountMicros > 0 }
            val trial = phases.firstOrNull { it.priceAmountMicros == 0L }?.let { days(it.billingPeriod) } ?: 0
            return paid?.let {
                StoreProduct(d.productId, it.formattedPrice, it.priceAmountMicros, it.priceCurrencyCode, trial)
            }
        }

        /** « P7D », « P1W », « P1M » en jours. */
        fun days(period: String): Int {
            val match = Regex("""P(\d+)([DWMY])""").find(period) ?: return 0
            val n = match.groupValues[1].toInt()
            return when (match.groupValues[2]) {
                "D" -> n
                "W" -> n * DAYS_PER_WEEK
                "M" -> n * DAYS_PER_MONTH
                else -> n * DAYS_PER_YEAR
            }
        }

        const val DAYS_PER_WEEK = 7
        const val DAYS_PER_MONTH = 30
        const val DAYS_PER_YEAR = 365
    }
}
