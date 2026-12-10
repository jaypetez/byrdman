package com.jaypetez.byrdman.billing

/**
 * A pretend Google Play for tests and debug builds (never release: see `src/release`). What it
 * "holds" is kept in [kv] (its own preferences file on the phone), so it survives an app restart
 * like Play does. It sells the app's one-time products ([PRICES]), each held on its own.
 *
 * Debug builds start with [unlockAll] on (everything Full Flight opens is open). The debug tab in
 * Settings turns it off and drives the rest: how the next purchase goes ([buyMode]), a pending
 * payment going through ([settlePending]), a refund ([refund]) and being offline ([online]).
 */
class FakeStore(
    private val kv: KeyValue,
    /** How answers are delivered: at once (tests), or posted to the main thread (the app). */
    private val post: (() -> Unit) -> Unit = { it() },
) : Store {
    enum class BuyMode(val label: String) { COMPLETE("COMPLETES"), PENDING("STAYS PENDING"), CANCEL("IS CANCELLED") }

    private var listener: Store.Listener? = null

    /** Debug builds: everything Full Flight opens is open, bought or not (never the Supporter Pack). */
    var unlockAll: Boolean
        get() = kv.getBoolean(KEY_UNLOCK_ALL, true)
        set(v) = kv.putBoolean(KEY_UNLOCK_ALL, v)

    /** Play answers (false: every query fails, as offline). */
    var online: Boolean
        get() = kv.getBoolean(KEY_ONLINE, true)
        set(v) = kv.putBoolean(KEY_ONLINE, v)

    var buyMode: BuyMode
        get() = BuyMode.entries.firstOrNull { it.name == kv.getString(KEY_BUY_MODE) } ?: BuyMode.COMPLETE
        set(v) = kv.putString(KEY_BUY_MODE, v.name)

    /** The purchase "Play" holds for [productId]: null (none), PURCHASED or PENDING. */
    fun held(productId: String): PurchaseState? = PurchaseState.entries.firstOrNull { it.name == kv.getString(key(KEY_HELD, productId)) }

    private fun hold(productId: String, v: PurchaseState?) = kv.putString(key(KEY_HELD, productId), v?.name)

    fun acknowledged(productId: String): Boolean = kv.getBoolean(key(KEY_ACK, productId), false)

    private fun setAcknowledged(productId: String, v: Boolean) = kv.putBoolean(key(KEY_ACK, productId), v)

    /** The purchase "Play" holds for Full Flight: null (none), PURCHASED or PENDING. */
    val held: PurchaseState? get() = held(FullFlight.PRODUCT_ID)

    /** Full Flight's purchase was acknowledged. */
    val acknowledged: Boolean get() = acknowledged(FullFlight.PRODUCT_ID)

    /** How many purchase checks were asked for (tests: one per resume). */
    var queries = 0
        private set

    override val unlocksEverything get() = unlockAll

    override fun connect(listener: Store.Listener) {
        this.listener = listener
    }

    override fun queryPrice(productId: String, done: (String?) -> Unit) {
        val p = if (online) PRICES[productId] else null
        post { done(p) }
    }

    /** Whether "Play" is connected (see [dropConnection]). */
    var connected = true
        private set

    /** Times a call made a dropped connection again. */
    var reconnects = 0
        private set

    /** The connection to "Play" drops; like Play Billing with auto-reconnection, the next call makes it again. */
    fun dropConnection() {
        connected = false
    }

    override fun launchPurchase(productId: String): Boolean {
        if (!online || productId !in PRICES) return false
        if (!connected) {
            connected = true
            reconnects++
        }
        if (held(productId) == PurchaseState.PURCHASED) {
            post { listener?.onPurchasesUpdated(StoreAnswer.ALREADY_OWNED, emptyList()) }
            return true
        }
        when (buyMode) {
            BuyMode.COMPLETE -> {
                hold(productId, PurchaseState.PURCHASED)
                setAcknowledged(productId, false)
            }
            BuyMode.PENDING -> hold(productId, PurchaseState.PENDING)
            BuyMode.CANCEL -> {
                post { listener?.onPurchasesUpdated(StoreAnswer.CANCELLED, emptyList()) }
                return true
            }
        }
        // Like Play: the update carries the purchase just made.
        val now = current().filter { it.productId == productId }
        post { listener?.onPurchasesUpdated(StoreAnswer.OK, now) }
        return true
    }

    override fun queryPurchases(done: (List<StorePurchase>?) -> Unit) {
        queries++
        val answer = if (online) current() else null
        post { done(answer) }
    }

    override fun acknowledge(token: String, done: (Boolean) -> Unit) {
        val id = PRICES.keys.firstOrNull { token == token(it) }
        val ok = online && id != null && held(id) == PurchaseState.PURCHASED
        if (ok) setAcknowledged(id!!, true)
        post { done(ok) }
    }

    override fun end() {
        listener = null
    }

    /** Every pending payment goes through: "Play" tells the app, as it would. */
    fun settlePending() {
        val pending = PRICES.keys.filter { held(it) == PurchaseState.PENDING }
        if (pending.isEmpty()) return
        for (id in pending) {
            hold(id, PurchaseState.PURCHASED)
            setAcknowledged(id, false)
        }
        val now = current().filter { it.productId in pending }
        post { listener?.onPurchasesUpdated(StoreAnswer.OK, now) }
    }

    /** [productId]'s purchase is refunded (or revoked). Play doesn't tell the app: the next check finds it gone. */
    fun refund(productId: String = FullFlight.PRODUCT_ID) {
        hold(productId, null)
        setAcknowledged(productId, false)
    }

    private fun current(): List<StorePurchase> =
        PRICES.keys.mapNotNull { id -> held(id)?.let { StorePurchase(id, token(id), it, acknowledged(id)) } }

    companion object {
        /** The fake's Full Flight price: the US base price set in Play Console. */
        const val PRICE = "$4.99"

        /** The fake's Supporter Pack price: the US base price set in Play Console. */
        const val SUPPORTER_PRICE = "$2.99"

        /** What the fake sells, by product id, at its US base price. */
        val PRICES = mapOf(FullFlight.PRODUCT_ID to PRICE, SupporterPack.PRODUCT_ID to SUPPORTER_PRICE)

        /** The fake's preferences file (debug builds only). */
        const val PREFS = "fake_play"

        /** Full Flight keeps the keys it had before there were two products ("held", "ack"). */
        private fun key(base: String, productId: String) = if (productId == FullFlight.PRODUCT_ID) base else "$base:$productId"

        private fun token(productId: String) = if (productId == FullFlight.PRODUCT_ID) "fake-token" else "fake-token:$productId"

        private const val KEY_UNLOCK_ALL = "unlockAll"
        private const val KEY_ONLINE = "online"
        private const val KEY_BUY_MODE = "buyMode"
        private const val KEY_HELD = "held"
        private const val KEY_ACK = "ack"
    }
}
