package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.text.Text
import kotlin.time.Clock

/** Whether the player owns a one-time product (Full Flight, the Supporter Pack). */
enum class Entitlement {
    /** Not bought (or refunded, or revoked). */
    NONE,

    /** Bought, but the payment hasn't gone through yet (cash at a shop, a slow card): nothing unlocks yet. */
    PENDING,

    /** Bought and paid for, or granted by Play Pass. */
    OWNED,
}

/**
 * What tells one product apart: its Play Console id, the preferences file its entitlement lives
 * in, and the lines the player sees about it, as keys in the string table (#17). The lines that
 * name the store are templates: `%1$s` is the store, or its account.
 */
class ProductInfo(
    /** The in-app product's id in Play Console (a one-time, non-consumable product). */
    val id: String,
    /** Its own preferences file: never `byrdman.xml`, and left out of backup (`res/xml`). */
    val prefs: String,
    /** "Full Flight", "Supporter Pack". */
    private val nameKey: String,
    /** Shown when it is bought (or a pending payment goes through). */
    private val thanksKey: String,
    /** Shown while its payment is pending. */
    private val pendingKey: String,
    /** Shown when a restore can't reach the store, for the store the app sells through ([StoreBrand]). */
    private val offlineKey: String,
    /**
     * Shown when the store's answer doesn't have it (a lapse, or a restore that found nothing), for
     * the store's account ([StoreBrand]). Neutral: an empty answer may only mean another account, or
     * the store signed out. It names what it unlocks, never the product: Settings shows it to a
     * lapsed player before any grown-up check (#32).
     */
    private val notFoundKey: String,
    /** Opens a restore's answer while an owned unlock is kept despite an empty answer. Names no product (#32). */
    private val keptKey: String,
) {
    val name get() = Text[nameKey]
    val thanks get() = Text[thanksKey]
    val pending get() = Text[pendingKey]
    val kept get() = Text[keptKey]
    val restored get() = Text.format("store_restored", name)

    /** [offlineKey]'s line for the store this app sells through ([StoreBrand.current]). */
    val offline get() = Text.format(offlineKey, StoreBrand.current.store)

    /** [notFoundKey]'s line for the store's account ([StoreBrand.current]). */
    val notFound get() = Text.format(notFoundKey, StoreBrand.current.account)
}

/**
 * One non-consumable product the player may own, kept in sync with the [store]. Full Flight
 * ([FullFlight]) and the Supporter Pack ([SupporterPack]) are each one of these, with their own
 * [ProductInfo] and their own preferences file.
 *
 * - **Stored:** in [saved], the product's own preferences file, which is left out of Android backup
 *   and device transfer (`res/xml`), so a restored backup can't carry it to another account or phone.
 * - **Offline:** the stored flag is trusted until the store answers, so it works with no network.
 *   A store that doesn't answer changes nothing.
 * - **Re-checked:** [refresh] on every resume asks the store for the purchases it holds. Play's
 *   answer comes from its cache for the signed-in account, so one empty answer proves little (Play
 *   signed out, its data cleared, another account on a family phone). An owned product is cleared
 *   (refunded or revoked) only after [MISSES_TO_CLEAR] empty answers in a row, counted at most once
 *   per [MISS_GAP_MS] by the saved time of the last one counted ([KEY_MISS_AT]), so the misses span
 *   a day at least (#22: not once per object, which the activity re-makes on every Back-and-reopen);
 *   any answer with it resets the count. A check sent before the latest purchase update is ignored
 *   (Play's cache may not hold the new purchase yet).
 * - **Acknowledged:** every paid purchase the store reports unacknowledged is acknowledged (Play
 *   refunds it after three days otherwise). It is granted first, as Play advises, and the grant is
 *   flushed to storage ([KeyValue.flush]) before the acknowledge goes out (#52), so an app killed in
 *   between never leaves Play acknowledged and the unlock unsaved. A flush that fails still lets the
 *   acknowledge go (never acknowledging would let Play refund it); an acknowledge that fails is
 *   retried on the next check.
 * - **Pending:** a pending purchase grants nothing until the store reports it paid. It is
 *   remembered (offline, BUY stays "payment pending"), but never grants anything.
 * - **Only its own:** every purchase for another product id is ignored, so buying one product
 *   never grants another.
 * - **Play Pass:** a Play Pass subscriber gets the product as a purchase, so nothing else is needed.
 * - **Lapsed:** an owned product cleared by the checks is remembered ([lapsed], saved), so later
 *   sessions still say it wasn't found and point to RESTORE (issue #218), until it is owned again.
 * - **Off sale:** with [onSale] false (the Supporter Pack for 1.0, #132) the price is never asked
 *   for and the purchase sheet never opens; an owner's entitlement is still checked and kept.
 */
open class OneTimeProduct(
    val info: ProductInfo,
    private val store: Store,
    private val saved: KeyValue,
    /** Sold now: false keeps the product dormant (no price query, no purchase sheet). */
    val onSale: Boolean = true,
    /**
     * The wall clock, in milliseconds since 1970: only spaces out counted misses ([MISS_GAP_MS]).
     * Tests pass their own.
     */
    private val now: () -> Long = DEFAULT_NOW,
) : Store.Listener {
    var state: Entitlement = when {
        saved.getBoolean(KEY_OWNED, false) -> Entitlement.OWNED
        saved.getBoolean(KEY_PENDING, false) -> Entitlement.PENDING
        else -> Entitlement.NONE
    }
        private set

    /** Empty answers in a row while owned, at most one per [MISS_GAP_MS] (saved: they count across launches). */
    val misses get() = saved.getString(KEY_MISSES)?.toIntOrNull() ?: 0

    /** Bumped by every purchase update: a check sent before the latest one is ignored. */
    private var updates = 0

    /** The local price from the store, or null until it answers (or when it can't: offline). */
    var price: String? = null
        private set

    /**
     * It was owned here and the checks cleared it (refunded, or not on this Google account): kept
     * across sessions until it is owned again (issue #218).
     */
    val lapsed get() = saved.getBoolean(KEY_LAPSED, false)

    /**
     * A short line about the last thing that happened (e.g. "Purchase cancelled"), or null. A lapsed
     * product starts each session saying it wasn't found, so the way back (RESTORE) is pointed to.
     */
    var note: String? = if (lapsed && state == Entitlement.NONE) info.notFound else null
        private set

    /** The store answered a check since the last [refresh] (until then the stored flag is trusted). */
    var verified = false
        private set

    /** A purchase failed since the store last gave the product: what the store kept of it may be out of date (#196). */
    private var stale = false

    private var started = false

    /** Called (main thread) whenever [state], [price] or [note] may have changed. */
    protected open fun changed() {}

    /** Connects to the store. Call once, when the activity is created; the check itself is [refresh], on every resume. */
    fun start() {
        if (started) return
        started = true
        store.connect(this)
    }

    /**
     * Asks the store again: what the player owns, and the price if it isn't known yet or a purchase failed. Call on
     * every resume, and from Settings' "restore purchase".
     */
    fun refresh() {
        verified = false
        val sentAt = updates
        store.queryPurchases { purchases ->
            if (sentAt != updates) {
                // Sent before the latest purchase update: Play's cache may not have it yet.
                // A failed purchase still waiting on its check asks again (#261).
                if (note == CONFIRMING) refresh() else changed()
            } else if (purchases == null) {
                // Offline or Play unavailable: keep trusting the stored flag.
                // A failed purchase's "checking again" ends here: the check couldn't run (#261).
                if (note == CONFIRMING) note = UNAVAILABLE
                changed()
            } else {
                verified = true
                // A failed purchase's check found nothing (#261): it is over, so it stops saying it
                // is checking. A purchase it found says thank you or pending instead ([settle]).
                if (note == CONFIRMING) note = NOT_THROUGH
                settle(purchases, fromCheck = true)
            }
        }
        needPrice()
    }

    /** Settings' "restore purchase": the same check, with a note on how it went. */
    fun restore() {
        note = CHECKING
        changed()
        // The store's record brought up to date first where it can be (StoreKit's sync, #35): only here,
        // as the player asked for it, and once a restore.
        store.syncPurchases { synced -> restoreCheck(synced) }
        needPrice()
    }

    /** The check a restore makes, after the store's sync ([synced]: whether it worked). */
    private fun restoreCheck(synced: Boolean) {
        val sentAt = updates
        store.queryPurchases { found ->
            // After a sync that failed (offline, the sign-in cancelled), an answer without the product
            // proves nothing: it is taken as no answer ("couldn't reach"), and what was known is kept.
            // One that carries the product, paid or still pending, is the store's answer all the same.
            val purchases = found?.takeIf {
                synced || it.any { p ->
                    p.productId == info.id && (p.state == PurchaseState.PURCHASED || p.state == PurchaseState.PENDING)
                }
            }
            if (sentAt != updates) {
                // Overtaken by a purchase update: still "Checking Google Play...", so ask again
                // rather than leave the note stuck there (#261's sibling).
                if (note == CHECKING) restoreCheck(synced) else changed()
            } else if (purchases == null) {
                // "Kept" only for what the player has; a non-owner is just told to try again.
                note = if (state == Entitlement.OWNED) info.offline else OFFLINE
                changed()
            } else {
                verified = true
                settle(purchases, fromCheck = true)
                note = when (state) {
                    Entitlement.OWNED -> if (misses > 0) Text.format("store_kept_not_found", info.kept, info.notFound) else info.restored
                    Entitlement.PENDING -> Text["store_still_pending"]
                    Entitlement.NONE -> info.notFound
                }
                changed()
            }
        }
    }

    /**
     * Asks the store for the price: each time the purchase screen opens, so it shows the one the store's own sheet
     * will (#203). Never off sale. Asking is also what renews the details the store opens its sheet with, and Google
     * Play refuses old ones (#196). No answer keeps the price already known, so BUY stays on; an answer that the store
     * doesn't sell it clears it, and BUY goes off.
     * Whatever the store answers is made drawable in the pixel font here ([PriceText.forFont], #90), so no
     * platform's store can put a '?' on the paywall: Play's price arrives already made so (with its code
     * and amount) and is kept as it is; StoreKit's `displayPrice` arrives as the App Store wrote it.
     */
    fun loadPrice() {
        if (!onSale) return
        store.queryPrice(info.id) { p ->
            if (p != null) {
                price = if (p.isEmpty()) null else PriceText.forFont(p, null)
                stale = false
            }
            changed()
        }
    }

    /** [loadPrice] only if it isn't known, or a purchase failed since: on a resume there is no purchase screen to keep right. */
    private fun needPrice() {
        if (price == null || stale) loadPrice()
    }

    /** Opens the purchase sheet. Does nothing once owned, while a payment is pending, or off sale. */
    fun buy(): Boolean {
        if (state != Entitlement.NONE || !onSale) return false
        note = null
        val opened = store.launchPurchase(info.id)
        if (!opened) {
            note = UNAVAILABLE
            stale = true
            needPrice()
        }
        changed()
        return opened
    }

    override fun onPurchasesUpdated(answer: StoreAnswer, purchases: List<StorePurchase>) {
        when (answer) {
            StoreAnswer.OK -> {
                updates++
                settle(purchases, fromCheck = false)
            }
            StoreAnswer.CANCELLED -> note = CANCELLED
            // Already bought (on another phone, or before a reinstall): check, which restores it.
            StoreAnswer.ALREADY_OWNED -> {
                refresh()
                return
            }
            // An error can still come after a payment (a dropped connection): ask Play again.
            StoreAnswer.FAILED -> {
                note = CONFIRMING
                stale = true // [refresh] asks for the product again too
                changed()
                refresh()
                return
            }
        }
        changed()
    }

    /**
     * Applies what the store reported. A full check ([fromCheck]) without this product counts a
     * miss ([countMiss]); [MISSES_TO_CLEAR] in a row clear an owned one (refunded, revoked, or
     * not on this account), and a pending payment that is gone is dropped at once (it granted
     * nothing). An update from the purchase flow without it changes nothing.
     */
    private fun settle(purchases: List<StorePurchase>, fromCheck: Boolean) {
        val mine = purchases.filter { it.productId == info.id }
        val paid = mine.firstOrNull { it.state == PurchaseState.PURCHASED }
        val next = when {
            paid != null -> Entitlement.OWNED
            mine.any { it.state == PurchaseState.PENDING } -> Entitlement.PENDING
            // The store says it was taken back (refunded or revoked, #35): cleared at once, from a check
            // or an update alike, with no misses to wait for.
            mine.any { it.state == PurchaseState.REVOKED } -> Entitlement.NONE
            fromCheck && state == Entitlement.OWNED -> {
                countMiss()
                if (misses >= MISSES_TO_CLEAR) Entitlement.NONE else Entitlement.OWNED
            }
            fromCheck -> Entitlement.NONE
            else -> state
        }
        // Found (paid or pending): the count starts again.
        if (mine.any { it.state == PurchaseState.PURCHASED || it.state == PurchaseState.PENDING }) forgetMisses()
        if (next == Entitlement.PENDING && state != Entitlement.PENDING) note = info.pending
        if (next == Entitlement.OWNED && state != Entitlement.OWNED) note = info.thanks
        // A pending payment that is gone (declined, cancelled in Play): say so, never "pending" (#213).
        if (next == Entitlement.NONE && state == Entitlement.PENDING) note = DROPPED
        if (next == Entitlement.NONE && state == Entitlement.OWNED) {
            note = info.notFound
            forgetMisses()
            // Remembered: later sessions still point to RESTORE (#218).
            saved.putBoolean(KEY_LAPSED, true)
        }
        if (next == Entitlement.OWNED && lapsed) saved.putBoolean(KEY_LAPSED, false)
        set(next)
        // Granted first, flushed to disk (#52: a put alone may not be on disk yet), then acknowledged.
        // Acknowledged even if the flush fails: never acknowledging lets Play refund it after three
        // days. An acknowledge that fails is retried on the next check.
        if (paid != null && !paid.acknowledged) {
            saved.flush()
            store.acknowledge(paid.token) {}
        }
        changed()
    }

    /**
     * Counts an empty answer for an owned product, unless one was counted less than [MISS_GAP_MS]
     * ago (#22). The time is saved, so a re-made activity, a relaunch or a killed process can't
     * count again early.
     *
     * - **Older files** (misses but no saved time, written before #22, perhaps by the very bug it
     *   fixes): the time is saved and nothing counts, so the old misses need a fresh one at least
     *   [MISS_GAP_MS] later before they can clear anything.
     * - **A clock set back** counts nothing and keeps the saved time, so moving the clock back and
     *   then forward again can't fake the gap. Only a saved time more than [MAX_CLOCK_SKEW_MS]
     *   ahead (written by a clock that was badly wrong) is brought back to now, so a real refund
     *   still clears in the end.
     */
    private fun countMiss() {
        val at = now()
        val last = saved.getString(KEY_MISS_AT)?.toLongOrNull()
        when {
            last == null && misses > 0 -> saved.putString(KEY_MISS_AT, at.toString())
            last != null && at < last -> if (last - at > MAX_CLOCK_SKEW_MS) saved.putString(KEY_MISS_AT, at.toString())
            last != null && at - last < MISS_GAP_MS -> {}
            else -> {
                saved.putString(KEY_MISSES, (misses + 1).toString())
                saved.putString(KEY_MISS_AT, at.toString())
            }
        }
    }

    private fun forgetMisses() {
        saved.putString(KEY_MISSES, null)
        saved.putString(KEY_MISS_AT, null)
    }

    private fun set(next: Entitlement) {
        state = next
        // Owned grants; pending is remembered too (so BUY stays off offline) but never grants.
        saved.putBoolean(KEY_OWNED, next == Entitlement.OWNED)
        saved.putBoolean(KEY_PENDING, next == Entitlement.PENDING)
    }

    companion object {
        const val KEY_OWNED = "owned"
        const val KEY_PENDING = "pending"
        const val KEY_MISSES = "misses"

        /** It was owned here and the checks cleared it ([lapsed]). */
        const val KEY_LAPSED = "lapsed"

        /**
         * When the last miss was counted ([now], milliseconds as a string, like [KEY_MISSES]). Added
         * by #22: a file with misses but without it (older builds) saves it on its next miss and
         * counts nothing then ([countMiss]).
         */
        const val KEY_MISS_AT = "missAt"

        /** Empty answers in a row, at least [MISS_GAP_MS] apart, before an owned product is cleared. */
        const val MISSES_TO_CLEAR = 3

        /**
         * The least time between two counted misses: 12 hours, so the [MISSES_TO_CLEAR] misses that
         * clear an owned product span a day at least (#22). Emptier answers in between count nothing.
         */
        const val MISS_GAP_MS = 12L * 60 * 60 * 1000

        /**
         * How far ahead of the clock a saved miss time may be and still be kept (7 days): a clock set
         * back by less counts nothing until it passes the saved time again. A saved time further
         * ahead came from a clock that was badly wrong; it is brought back to now (#22 review).
         */
        const val MAX_CLOCK_SKEW_MS = 7L * 24 * 60 * 60 * 1000

        /** The phone's wall clock, in milliseconds since 1970. */
        val DEFAULT_NOW: () -> Long = { Clock.System.now().toEpochMilliseconds() }

        /** The purchase sheet was closed without buying. */
        val CANCELLED get() = Text["store_cancelled"]

        // The lines below name the store the app sells through ([StoreBrand.current]): Google Play on
        // Android, the App Store on iOS (#35).

        /** The purchase sheet couldn't open. */
        val UNAVAILABLE get() = Text.format("store_unavailable", StoreBrand.current.storeStart)

        /** An error from the purchase flow: the purchases are checked again. */
        val CONFIRMING get() = Text.format("store_confirming", StoreBrand.current.store)

        /**
         * A failed purchase whose check found nothing (#261): back to the buy button. It claims
         * only what the app knows: never "nothing was charged" (the check sees one account).
         */
        val NOT_THROUGH get() = Text["store_not_through"]

        /**
         * A pending payment that is gone (declined, or cancelled in Play): it granted nothing. It says
         * only what the app knows: the check sees only the signed-in account, never "nothing was charged".
         */
        val DROPPED get() = Text.format("store_dropped", StoreBrand.current.storeStart)

        /**
         * Notes about one try at buying, that mean nothing once the purchase screen is left: the
         * menus show them only on the screen they happened on, never in Settings (issue #213).
         */
        val TRANSIENT get() = setOf(CANCELLED, UNAVAILABLE, CONFIRMING, NOT_THROUGH)

        fun isTransient(note: String?) = note in TRANSIENT

        /** An offline restore for a product the player doesn't own: nothing claimed. */
        val OFFLINE get() = Text.format("store_offline", StoreBrand.current.store)

        /** What a restore says while it waits for the store. */
        val CHECKING get() = Text.format("store_checking", StoreBrand.current.store)
    }
}
