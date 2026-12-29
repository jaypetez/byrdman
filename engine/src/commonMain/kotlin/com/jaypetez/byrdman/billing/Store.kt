package com.jaypetez.byrdman.billing

/**
 * Where one-time products (Full Flight, the Supporter Pack) are bought: Google Play Billing in
 * Android's release builds ([PlayStore]), StoreKit 2 on iOS (the Swift `StoreKitStore`, #35), a fake in
 * tests and debug builds ([FakeStore]). Pure Kotlin, so the
 * entitlement rules ([OneTimeProduct]) are tested on the JVM. Several products share one store
 * through a [StoreRouter].
 *
 * Callbacks arrive on the main thread (the fake may answer at once, inside the call).
 */
interface Store {
    /** Starts talking to the store; purchase updates (from [launchPurchase] or later) go to [listener]. */
    fun connect(listener: Listener)

    /**
     * Product [productId]'s local price, formatted by the store (e.g. "$4.99", "4,99 €"); null when the store did not
     * answer (offline): the caller keeps what it knew; or "" when it answered that it doesn't sell the product (#203:
     * withdrawn, or not in this country).
     */
    fun queryPrice(productId: String, done: (String?) -> Unit)

    /** Opens the store's purchase sheet for [productId]. False when it could not be opened (no price loaded, no activity). */
    fun launchPurchase(productId: String): Boolean

    /**
     * The purchases the store holds for this account (Play Pass grants arrive here too, as a
     * purchase). Null when the store did not answer (offline, Play unavailable): the caller keeps
     * what it knew.
     */
    fun queryPurchases(done: (List<StorePurchase>?) -> Unit)

    /**
     * Brings the store's record of this account's purchases up to date, where the store has a way to:
     * StoreKit's `AppStore.sync()` (#35), which may ask the player to sign in, so only a restore the
     * player asked for calls it; [queryPurchases] follows. [done] says whether it worked. Play keeps
     * its record up to date itself: true at once.
     */
    fun syncPurchases(done: (Boolean) -> Unit) = done(true)

    /**
     * Acknowledges a purchase, or Play refunds it after three days (StoreKit: finishes the
     * transaction). [done] says whether it worked.
     */
    fun acknowledge(token: String, done: (Boolean) -> Unit)

    /** Stops talking to the store (the activity is gone). */
    fun end()

    /** A debug build's "everything unlocked" switch. Always false in release ([PlayStore]). */
    val unlocksEverything: Boolean get() = false

    fun interface Listener {
        /** The purchase flow answered: [answer], with the purchases it reported (empty unless [StoreAnswer.OK]). */
        fun onPurchasesUpdated(answer: StoreAnswer, purchases: List<StorePurchase>)
    }
}

/** How a purchase flow ended. */
enum class StoreAnswer { OK, CANCELLED, ALREADY_OWNED, FAILED }

/** Where a purchase stands at the store. */
enum class PurchaseState {
    PURCHASED,
    PENDING,
    OTHER,

    /**
     * The store says it was taken back: refunded or revoked (#35). StoreKit says so outright (a
     * transaction with a revocation date), so it clears the unlock at once, unlike an answer that
     * just lacks the purchase (which may only mean another account). Play never reports it.
     */
    REVOKED,
}

/** One purchase the store reported. */
data class StorePurchase(
    val productId: String,
    val token: String,
    val state: PurchaseState,
    val acknowledged: Boolean,
)

/**
 * A small key-value file: SharedPreferences on the phone ([PrefsKeyValue]), a map in tests.
 *
 * A put is seen by the next get at once, but may reach storage later (on Android it is `apply()`).
 * [flush] is the durable path, for a write that an irreversible call must not overtake (#52).
 */
interface KeyValue {
    fun getBoolean(key: String, default: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
    fun getString(key: String): String?
    fun putString(key: String, value: String?)

    /**
     * Blocks until every put so far is on storage (it survives the app being killed). Returns false
     * if that failed (callers may go on: it narrows a window, it isn't a lock). No default: each
     * platform's store must say how its writes become durable.
     */
    fun flush(): Boolean
}

/**
 * A debug build's switches for its fake store (the Settings "debug" tab). Only debug builds'
 * `Stores.debug` returns one; release builds have no fake store to switch.
 */
interface StoreDebug {
    /** The debug tab's rows. */
    val rows: List<com.jaypetez.byrdman.ui.SettingRow>

    /** A debug row's label, or null for any other row. */
    fun label(id: String): String?

    /** A tap on debug row "set:<id>"; [products] then look again, as they would on resume. */
    fun press(id: String, products: List<OneTimeProduct>)
}
