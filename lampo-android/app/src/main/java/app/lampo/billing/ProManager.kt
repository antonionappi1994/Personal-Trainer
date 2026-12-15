package app.lampo.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class PurchaseStatus { IDLE, PENDING, ERROR, UNAVAILABLE }

/**
 * Stato di "Lampo Pro": acquisto unico ([PRODUCT_ID]) su Google Play.
 * Lo stato viene memorizzato localmente così l'app funziona anche offline,
 * e riallineato con Google Play a ogni avvio (rimborsi compresi).
 */
class ProManager(context: Context, private val scope: CoroutineScope) : PurchasesUpdatedListener {
    private val prefs = context.getSharedPreferences("pro", Context.MODE_PRIVATE)

    /** Pro sbloccato con un coupon: non dipende da Google Play e non viene revocato. */
    private val couponUnlocked: Boolean get() = prefs.getBoolean("coupon", false)

    private val _isPro = MutableStateFlow(prefs.getBoolean("pro", false) || prefs.getBoolean("coupon", false))
    val isPro: StateFlow<Boolean> = _isPro.asStateFlow()

    private val _price = MutableStateFlow<String?>(null)
    val price: StateFlow<String?> = _price.asStateFlow()

    private val _status = MutableStateFlow(PurchaseStatus.IDLE)
    val status: StateFlow<PurchaseStatus> = _status.asStateFlow()

    /** Chiamato quando Pro viene revocato (es. rimborso). */
    var onRevoked: (() -> Unit)? = null

    private var details: ProductDetails? = null

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    fun start() {
        if (client.isReady) {
            scope.launch { refresh() }
            return
        }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    scope.launch { refresh() }
                } else {
                    _status.value = PurchaseStatus.UNAVAILABLE
                }
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    /** Ricarica prezzo e acquisti da Google Play ("Ripristina acquisti"). */
    suspend fun refresh() {
        if (!client.isReady) return
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                )
            ).build()
        val result = client.queryProductDetails(params)
        details = result.productDetailsList?.firstOrNull()
        _price.value = details?.oneTimePurchaseOfferDetails?.formattedPrice

        val purchases = client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        )
        if (purchases.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            handle(purchases.purchasesList, fromQuery = true)
        }
    }

    fun purchase(activity: Activity) {
        val d = details
        if (!client.isReady || d == null) {
            _status.value = PurchaseStatus.UNAVAILABLE
            start()
            return
        }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build())
            ).build()
        val result = client.launchBillingFlow(activity, params)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) _status.value = PurchaseStatus.ERROR
    }

    fun clearStatus() {
        _status.value = PurchaseStatus.IDLE
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> scope.launch { handle(purchases.orEmpty(), fromQuery = false) }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> scope.launch { refresh() }
            BillingClient.BillingResponseCode.USER_CANCELED -> _status.value = PurchaseStatus.IDLE
            else -> _status.value = PurchaseStatus.ERROR
        }
    }

    private suspend fun handle(purchases: List<Purchase>, fromQuery: Boolean) {
        val pro = purchases.filter { PRODUCT_ID in it.products }
        var owned = false
        for (p in pro) {
            when (p.purchaseState) {
                Purchase.PurchaseState.PURCHASED -> {
                    owned = true
                    if (!p.isAcknowledged) {
                        client.acknowledgePurchase(
                            AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()
                        )
                    }
                }
                Purchase.PurchaseState.PENDING -> _status.value = PurchaseStatus.PENDING
                else -> Unit
            }
        }
        if (owned) {
            setPro(true)
            _status.value = PurchaseStatus.IDLE
        } else if (fromQuery && _isPro.value && !debugOverride && !couponUnlocked) {
            // Google Play non riporta più l'acquisto: rimborsato o revocato.
            setPro(false)
            onRevoked?.invoke()
        }
    }

    /**
     * Riscatta un coupon. Restituisce true se il codice è valido e Pro è stato sbloccato.
     * Nell'app è salvato solo l'hash dei codici, non il testo.
     */
    fun redeemCoupon(code: String): Boolean {
        if (!isValidCoupon(code)) return false
        prefs.edit().putBoolean("coupon", true).apply()
        _isPro.value = true
        _status.value = PurchaseStatus.IDLE
        return true
    }

    private var debugOverride = false

    /** Solo per test e build di debug. */
    fun setProForTesting(value: Boolean) {
        debugOverride = value
        setPro(value)
    }

    private fun setPro(value: Boolean) {
        _isPro.value = value || couponUnlocked
        prefs.edit().putBoolean("pro", value).apply()
    }

    companion object {
        /** ID del prodotto a pagamento da creare in Play Console (prodotto in-app, non abbonamento). */
        const val PRODUCT_ID = "lampo_pro"

        /** SHA-256 di "lampo-coupon:" + codice (minuscolo, senza spazi). Per aggiungere un codice, aggiungi il suo hash. */
        private val COUPON_HASHES = setOf(
            "43fbb8ceca93ff51c7870a188fbfdeabb186502ddc6a71be33fb3b9fa6037d96",
        )

        fun normalizeCoupon(code: String): String = code.filterNot { it.isWhitespace() }.lowercase(java.util.Locale.ROOT)

        fun isValidCoupon(code: String): Boolean {
            val normalized = normalizeCoupon(code)
            if (normalized.isEmpty()) return false
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest("lampo-coupon:$normalized".toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            return digest in COUPON_HASHES
        }
    }
}
