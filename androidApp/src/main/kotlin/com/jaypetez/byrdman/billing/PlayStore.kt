package com.jaypetez.byrdman.billing

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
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
import com.android.billingclient.api.UnfetchedProduct

/**
 * Google Play Billing (Play Billing Library 8) for the app's one-time products (Full Flight, the
 * Supporter Pack: each asked for by its id).
 *
 * Connects lazily: each call waits for a connection, and fails (null, false) if Play can't be
 * reached, which [OneTimeProduct] treats as "no answer" and keeps what it stored. Every answer is
 * handed over on the main thread.
 */
class PlayStore(
    context: Context,
    /** The activity to show Play's purchase sheet over (null once it is gone). */
    private val activity: () -> Activity?,
    /** The app's Play licence key (base64), or blank: purchases are then not signature-checked. */
    private val licenceKey: String = com.jaypetez.byrdman.BuildConfig.PLAY_LICENSE_KEY,
) : Store {
    private val main = Handler(Looper.getMainLooper())
    private var listener: Store.Listener? = null
    /** Each product's details, by id, once Play has given them (needed to open its purchase sheet). */
    private val details = HashMap<String, ProductDetails>()
    private var connecting = false
    private val waiting = ArrayList<(Boolean) -> Unit>()

    private val updates = PurchasesUpdatedListener { result, purchases ->
        val answer = when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> StoreAnswer.OK
            BillingClient.BillingResponseCode.USER_CANCELED -> StoreAnswer.CANCELLED
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> StoreAnswer.ALREADY_OWNED
            else -> StoreAnswer.FAILED
        }
        val list = if (answer == StoreAnswer.OK) purchases.orEmpty().flatMap(::toStore) else emptyList()
        main.post { listener?.onPurchasesUpdated(answer, list) }
    }

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(updates)
        // One-time products may be paid later (cash at a shop): Play reports them PENDING first.
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    override fun connect(listener: Store.Listener) {
        this.listener = listener
        whenConnected { }
    }

    /** Runs [then] with true once connected, or false if Play can't be reached. */
    private fun whenConnected(then: (Boolean) -> Unit) {
        if (client.isReady) {
            then(true)
            return
        }
        waiting += then
        if (connecting) return
        connecting = true
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                val ok = result.responseCode == BillingClient.BillingResponseCode.OK
                main.post { finishConnecting(ok) }
            }

            // Lost later: calls already waiting fail; the next call connects again.
            override fun onBillingServiceDisconnected() {
                main.post { finishConnecting(false) }
            }
        })
    }

    private fun finishConnecting(ok: Boolean) {
        connecting = false
        val calls = waiting.toList()
        waiting.clear()
        for (c in calls) c(ok)
    }

    override fun queryPrice(productId: String, done: (String?) -> Unit) = whenConnected { ok ->
        if (!ok) {
            done(null)
            return@whenConnected
        }
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(productId)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build(),
                ),
            )
            .build()
        client.queryProductDetailsAsync(params) { result, found ->
            val pd = if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                found.productDetailsList.firstOrNull { it.productId == productId }
            } else {
                null
            }
            val gone = pd == null && result.responseCode == BillingClient.BillingResponseCode.OK &&
                notSold(found.unfetchedProductList.firstOrNull { it.productId == productId }?.statusCode)
            main.post {
                if (pd != null) {
                    details[productId] = pd
                } else if (gone) {
                    details.remove(productId)
                    done("")
                    return@post
                }
                // Drawable in the pixel font (#31): a currency sign it lacks becomes the ISO code.
                val offer = pd?.oneTimePurchaseOfferDetails
                done(com.jaypetez.byrdman.billing.PriceText.forFont(offer?.formattedPrice, offer?.priceCurrencyCode, offer?.priceAmountMicros))
            }
        }
    }

    override fun launchPurchase(productId: String): Boolean {
        val pd = details[productId] ?: return false
        val a = activity() ?: return false
        // No isReady check: with auto-reconnection on, this call reconnects a dropped client itself.
        val products = listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(pd).build())
        val params = purchaseFlow(BillingFlowParams.newBuilder(), products).build()
        return client.launchBillingFlow(a, params).responseCode == BillingClient.BillingResponseCode.OK
    }

    override fun queryPurchases(done: (List<StorePurchase>?) -> Unit) = whenConnected { ok ->
        if (!ok) {
            done(null)
            return@whenConnected
        }
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        client.queryPurchasesAsync(params) { result, purchases ->
            val answer = if (result.responseCode == BillingClient.BillingResponseCode.OK) purchases.flatMap(::toStore) else null
            main.post { done(answer) }
        }
    }

    override fun acknowledge(token: String, done: (Boolean) -> Unit) = whenConnected { ok ->
        if (!ok) {
            done(false)
            return@whenConnected
        }
        client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build()) { result ->
            main.post { done(result.responseCode == BillingClient.BillingResponseCode.OK) }
        }
    }

    override fun end() {
        listener = null
        waiting.clear()
        client.endConnection()
    }

    private fun toStore(p: Purchase): List<StorePurchase> {
        // Signed by Play with the app's licence key, or it is not believed (a forged purchase).
        val signed = if (PurchaseSignature.enabled(licenceKey)) {
            PurchaseSignature.verify(licenceKey, p.originalJson, p.signature).also { ok ->
                if (!ok) Log.w(TAG, "Purchase signature check failed: ignored")
            }
        } else {
            if (!warned) Log.w(TAG, "No Play licence key in this build: purchases are not signature-checked")
            warned = true
            true
        }
        val state = when {
            !signed -> PurchaseState.OTHER
            p.purchaseState == Purchase.PurchaseState.PURCHASED -> PurchaseState.PURCHASED
            p.purchaseState == Purchase.PurchaseState.PENDING -> PurchaseState.PENDING
            else -> PurchaseState.OTHER
        }
        return p.products.map { StorePurchase(it, p.purchaseToken, state, p.isAcknowledged) }
    }

    private var warned = false

    internal companion object {
        private const val TAG = "ByrdmanBilling"

        /**
         * Whether Play's reason for leaving a product out of an answer ([UnfetchedProduct.StatusCode]) says it isn't
         * sold (#203). Any other reason, or none, is no answer: the price already known stays.
         */
        internal fun notSold(status: Int?): Boolean =
            status == UnfetchedProduct.StatusCode.PRODUCT_NOT_FOUND || status == UnfetchedProduct.StatusCode.NO_ELIGIBLE_OFFER

        /**
         * The purchase sheet's parameters: the product, and nothing about the player. No obfuscated
         * account or profile id (issue #123): it is optional, the signature check doesn't use it, and
         * it would send a persistent identifier off a child's device with every purchase.
         */
        internal fun purchaseFlow(
            builder: BillingFlowParams.Builder,
            products: List<BillingFlowParams.ProductDetailsParams>,
        ): BillingFlowParams.Builder = builder.setProductDetailsParamsList(products)
    }
}
