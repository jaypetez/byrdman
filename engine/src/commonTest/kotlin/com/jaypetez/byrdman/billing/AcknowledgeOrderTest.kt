package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * Issue #48: a paid purchase is granted (saved) before it is acknowledged. An acknowledge is
 * irreversible: if it went first and the app died before the save, the player would have paid
 * and be locked out until a restore. Granted first, an app that dies before the acknowledge is
 * safe: Play reports the purchase unacknowledged again on the next check (or refunds it after
 * three days).
 *
 * The store here reads the product's KeyValue at the moment `acknowledge` is called, so
 * checking only the end state (as the older tests do) can't hide a swapped order. This pins the
 * call order, not that the write has reached disk: `:androidApp`'s `PrefsKeyValue` uses `apply()` (#52).
 */
class AcknowledgeOrderTest {
    private val saved = MemoryKeyValue()

    /** A store that notes, at each acknowledge, whether the unlock was already saved. */
    private class Ordered(private val saved: KeyValue) : Store {
        var purchases: List<StorePurchase>? = emptyList()
        var listener: Store.Listener? = null

        /** For each acknowledge, in order: the token and whether [saved] held the unlock then. */
        val acks = ArrayList<Pair<String, Boolean>>()

        override fun connect(listener: Store.Listener) {
            this.listener = listener
        }
        override fun queryPrice(productId: String, done: (String?) -> Unit) = done(null)
        override fun launchPurchase(productId: String) = false
        override fun queryPurchases(done: (List<StorePurchase>?) -> Unit) = done(purchases)
        override fun acknowledge(token: String, done: (Boolean) -> Unit) {
            acks += token to saved.getBoolean(OneTimeProduct.KEY_OWNED, false)
            done(true)
        }
        override fun end() {}
    }

    private val store = Ordered(saved)

    private fun unacked(id: String, token: String) = StorePurchase(id, token, PurchaseState.PURCHASED, acknowledged = false)

    private fun assertGrantedBeforeAck(token: String) {
        assertEquals("acknowledged exactly once", 1, store.acks.size)
        assertEquals(token, store.acks[0].first)
        assertTrue("the unlock must be saved before acknowledge is called", store.acks[0].second)
        assertTrue(saved.getBoolean(OneTimeProduct.KEY_OWNED, false))
    }

    @Test
    fun `a purchase from the sheet is saved before it is acknowledged`() {
        val ff = FullFlight(store, saved).also { it.start() }
        store.listener!!.onPurchasesUpdated(StoreAnswer.OK, listOf(unacked(FullFlight.PRODUCT_ID, "buy")))
        assertEquals(Entitlement.OWNED, ff.state)
        assertGrantedBeforeAck("buy")
    }

    @Test
    fun `a pending payment that goes through is saved before it is acknowledged`() {
        val ff = FullFlight(store, saved).also { it.start() }
        store.listener!!.onPurchasesUpdated(
            StoreAnswer.OK,
            listOf(StorePurchase(FullFlight.PRODUCT_ID, "p", PurchaseState.PENDING, acknowledged = false)),
        )
        assertEquals(Entitlement.PENDING, ff.state)
        assertTrue("a pending payment is never acknowledged", store.acks.isEmpty())
        store.listener!!.onPurchasesUpdated(StoreAnswer.OK, listOf(unacked(FullFlight.PRODUCT_ID, "p")))
        assertEquals(Entitlement.OWNED, ff.state)
        assertGrantedBeforeAck("p")
    }

    @Test
    fun `a purchase found by the resume check is saved before it is acknowledged`() {
        store.purchases = listOf(unacked(FullFlight.PRODUCT_ID, "check"))
        val ff = FullFlight(store, saved).also { it.start() }
        ff.refresh()
        assertEquals(Entitlement.OWNED, ff.state)
        assertGrantedBeforeAck("check")
    }

    @Test
    fun `a purchase found by restore is saved before it is acknowledged`() {
        store.purchases = listOf(unacked(FullFlight.PRODUCT_ID, "restore"))
        val ff = FullFlight(store, saved).also { it.start() }
        ff.restore()
        assertEquals(Entitlement.OWNED, ff.state)
        assertEquals("Full Flight restored.", ff.note)
        assertGrantedBeforeAck("restore")
    }

    @Test
    fun `an already-owned answer from the sheet saves before it acknowledges`() {
        store.purchases = listOf(unacked(FullFlight.PRODUCT_ID, "owned"))
        val ff = FullFlight(store, saved).also { it.start() }
        store.listener!!.onPurchasesUpdated(StoreAnswer.ALREADY_OWNED, emptyList())
        assertEquals(Entitlement.OWNED, ff.state)
        assertGrantedBeforeAck("owned")
    }

    @Test
    fun `a lapsed unlock found again is saved before it is acknowledged`() {
        saved.putBoolean(OneTimeProduct.KEY_LAPSED, true)
        val ff = FullFlight(store, saved).also { it.start() }
        store.purchases = listOf(unacked(FullFlight.PRODUCT_ID, "back"))
        ff.restore()
        assertEquals(Entitlement.OWNED, ff.state)
        assertGrantedBeforeAck("back")
    }

    @Test
    fun `the Supporter Pack is saved before it is acknowledged too`() {
        store.purchases = listOf(unacked(SupporterPack.PRODUCT_ID, "sp"))
        val sp = SupporterPack(store, saved).also { it.start() }
        sp.refresh()
        assertTrue(sp.owned)
        assertGrantedBeforeAck("sp")
    }
}
