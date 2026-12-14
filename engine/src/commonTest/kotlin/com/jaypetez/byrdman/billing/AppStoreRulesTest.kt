package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * What the App Store (#35) asks of the shared Full Flight rules, against a scripted store: a purchase
 * the store says was taken back (refunded or revoked) clears the unlock at once, with no misses to wait
 * for; a restore asks the store to sync first, a launch or resume check never does.
 */
class AppStoreRulesTest {
    private val kv = MemoryKeyValue()
    private var clock = 1_800_000_000_000L

    /** A store whose answers the test writes; it counts plain checks and syncs apart. */
    private class Scripted : Store {
        var purchases: List<StorePurchase>? = emptyList()
        var listener: Store.Listener? = null
        var checks = 0
        var syncs = 0
        var syncWorks = true
        val acks = ArrayList<String>()
        override fun connect(listener: Store.Listener) {
            this.listener = listener
        }
        override fun queryPrice(productId: String, done: (String?) -> Unit) = done("$4.99")
        override fun launchPurchase(productId: String) = true
        override fun queryPurchases(done: (List<StorePurchase>?) -> Unit) {
            checks++
            done(purchases)
        }
        override fun syncPurchases(done: (Boolean) -> Unit) {
            syncs++
            done(syncWorks)
        }
        override fun acknowledge(token: String, done: (Boolean) -> Unit) {
            acks += token
            done(true)
        }
        override fun end() {}
    }

    private fun bought(state: PurchaseState = PurchaseState.PURCHASED, token: String = "t1") =
        StorePurchase(FullFlight.PRODUCT_ID, token, state, acknowledged = true)

    private fun owned(s: Scripted): FullFlight {
        s.purchases = listOf(bought())
        return FullFlight(s, kv, { clock }).also {
            it.start()
            it.refresh()
            assertEquals(Entitlement.OWNED, it.state)
        }
    }

    @Test
    fun `a revoked purchase in a check clears the unlock at once and points to restore`() {
        val s = Scripted()
        owned(s)
        // The next launch: StoreKit reports the transaction with a revocation date.
        s.purchases = listOf(bought(PurchaseState.REVOKED))
        val next = FullFlight(s, kv, { clock }).also { it.start() }
        assertEquals("trusted until the store answers", Entitlement.OWNED, next.state)
        next.refresh()
        assertEquals("cleared on the first answer, no misses to wait for", Entitlement.NONE, next.state)
        assertFalse(next.unlocked)
        assertFalse("the stored flag is cleared", kv.getBoolean(FullFlight.KEY_OWNED, false))
        assertTrue("remembered as lapsed, so RESTORE is pointed to", next.lapsed)
        assertEquals(FullFlight.NOT_FOUND, next.note)
        assertEquals("no misses left behind", 0, next.misses)
    }

    @Test
    fun `a revocation that arrives as an update clears the unlock while the app is open`() {
        val s = Scripted()
        val ff = owned(s)
        s.listener!!.onPurchasesUpdated(StoreAnswer.OK, listOf(bought(PurchaseState.REVOKED)))
        assertEquals(Entitlement.NONE, ff.state)
        assertFalse(kv.getBoolean(FullFlight.KEY_OWNED, false))
    }

    @Test
    fun `a revoked purchase next to a paid one keeps the unlock`() {
        val s = Scripted()
        owned(s)
        s.purchases = listOf(bought(PurchaseState.REVOKED, "old"), bought(PurchaseState.PURCHASED, "new"))
        val next = FullFlight(s, kv, { clock }).also { it.start() }
        next.refresh()
        assertEquals("bought again after a refund: owned", Entitlement.OWNED, next.state)
    }

    @Test
    fun `a revoked purchase never unlocks and is never acknowledged`() {
        val s = Scripted()
        s.purchases = listOf(StorePurchase(FullFlight.PRODUCT_ID, "gone", PurchaseState.REVOKED, acknowledged = false))
        val ff = FullFlight(s, kv, { clock }).also { it.start() }
        ff.refresh()
        assertEquals(Entitlement.NONE, ff.state)
        assertTrue("nothing acknowledged", s.acks.isEmpty())
        assertFalse("a player who never owned it isn't lapsed", ff.lapsed)
    }

    @Test
    fun `restore syncs with the store first and launch and resume checks never do`() {
        val s = Scripted()
        val ff = FullFlight(s, kv, { clock }).also { it.start() }
        ff.refresh()
        ff.refresh()
        assertEquals("checks on launch and resume: no sync (it may ask the player to sign in)", 0, s.syncs)
        assertEquals(2, s.checks)
        s.purchases = listOf(bought())
        ff.restore()
        assertEquals("RESTORE syncs once", 1, s.syncs)
        assertEquals("then checks once", 3, s.checks)
        assertEquals(Entitlement.OWNED, ff.state)
        assertEquals(FullFlight.INFO.restored, ff.note)
    }

    @Test
    fun `a restore whose sync failed and that finds nothing says it could not reach the store and keeps the unlock`() {
        val s = Scripted()
        owned(s)
        s.purchases = emptyList()
        s.syncWorks = false
        val next = FullFlight(s, kv, { clock }).also { it.start() }
        next.restore()
        assertEquals("kept", Entitlement.OWNED, next.state)
        assertEquals("no miss counted from an answer that proves nothing", 0, next.misses)
        assertEquals(FullFlight.INFO.offline, next.note)
        // A non-owner is just told to try again online.
        val fresh = FullFlight(s, MemoryKeyValue(), { clock }).also { it.start() }
        fresh.restore()
        assertEquals(OneTimeProduct.OFFLINE, fresh.note)
    }

    @Test
    fun `a restore whose sync failed still unlocks what the check finds`() {
        val s = Scripted()
        s.syncWorks = false
        s.purchases = listOf(bought())
        val ff = FullFlight(s, kv, { clock }).also { it.start() }
        ff.restore()
        assertEquals(Entitlement.OWNED, ff.state)
        assertEquals(FullFlight.INFO.restored, ff.note)
    }

    @Test
    fun `a restore whose sync failed but whose check finds a pending payment says it is pending`() {
        val s = Scripted()
        s.syncWorks = false
        s.purchases = listOf(StorePurchase(FullFlight.PRODUCT_ID, "", PurchaseState.PENDING, acknowledged = false))
        val ff = FullFlight(s, kv, { clock }).also { it.start() }
        ff.restore()
        assertEquals("the store's answer, not \"couldn't reach\"", Entitlement.PENDING, ff.state)
        assertEquals("Your payment is still pending.", ff.note)
        assertFalse(ff.unlocked)
    }

    @Test
    fun `a store without its own sync answers a restore from its plain check`() {
        // Play (and the fake) keep the default: a restore is the same check as before.
        val store = FakeStore(MemoryKeyValue()).also { it.unlockAll = false }
        val ff = FullFlight(store, kv, { clock }).also { it.start() }
        val before = store.queries
        ff.restore()
        assertEquals(before + 1, store.queries)
        assertEquals(FullFlight.NOT_FOUND, ff.note)
    }

    private fun waiting() = StorePurchase(FullFlight.PRODUCT_ID, "", PurchaseState.PENDING, acknowledged = false)

    /**
     * #94 (BH-2026-12-14-4). Refunded, then bought again with Ask to Buy. StoreKit makes no transaction for
     * a request still waiting, so `Transaction.latest(for:)` is still the refunded one. `StoreKitStore.check()`
     * reports that revocation and, from its pending mark, the waiting request with it (it used to clear the
     * mark and answer REVOKED alone).
     *
     * A contract test for the [REVOKED, PENDING] answer: it passes with or without the #94 fix, since the
     * engine already ranked PENDING above REVOKED. The regression test is the XCTest
     * `testAskToBuyAfterARefundStaysPendingOnTheNextCheck`.
     */
    @Test
    fun `an Ask to Buy after a refund stays pending through the next check`() {
        val s = Scripted()
        val ff = owned(s)
        // Refunded: the next check reports the transaction revoked.
        s.purchases = listOf(bought(PurchaseState.REVOKED, "t1"))
        ff.refresh()
        assertEquals(Entitlement.NONE, ff.state)
        // BUY again; Ask to Buy: the sheet answers pending (StoreKitStore.purchased).
        assertTrue(ff.buy())
        s.listener!!.onPurchasesUpdated(StoreAnswer.OK, listOf(waiting()))
        assertEquals(Entitlement.PENDING, ff.state)
        assertEquals(FullFlight.INFO.pending, ff.note)
        // A resume, the request still waiting: latest(for:) is still the refunded transaction, and the
        // pending mark is reported with it.
        s.purchases = listOf(bought(PurchaseState.REVOKED, "t1"), waiting())
        ff.refresh()
        assertEquals("the request is still with the grown-up: it isn't a payment that failed", FullFlight.INFO.pending, ff.note)
        assertEquals(Entitlement.PENDING, ff.state)
        assertFalse("BUY stays off: no second request", ff.buy())
    }

    /**
     * #94's sibling: the refund's revocation reaches the app through `Transaction.updates` only after the new
     * request was made. `StoreKitStore.storePurchases(from:)` keeps the pending mark and reports the waiting
     * request with the revocation, so the update doesn't read as a payment that failed.
     *
     * A contract test for the [REVOKED, PENDING] answer: it passes with or without the #94 fix. The
     * regression test is the XCTest `testALateRevocationUpdateKeepsANewerAskToBuyPending`.
     */
    @Test
    fun `a late revocation update reported with the waiting request keeps it pending`() {
        val s = Scripted()
        val ff = owned(s)
        s.purchases = listOf(bought(PurchaseState.REVOKED, "t1"))
        ff.refresh()
        assertTrue(ff.buy())
        s.listener!!.onPurchasesUpdated(StoreAnswer.OK, listOf(waiting()))
        s.listener!!.onPurchasesUpdated(StoreAnswer.OK, listOf(bought(PurchaseState.REVOKED, "t1"), waiting()))
        assertEquals(Entitlement.PENDING, ff.state)
        assertEquals(FullFlight.INFO.pending, ff.note)
        assertFalse("BUY stays off: no second request", ff.buy())
    }
}
