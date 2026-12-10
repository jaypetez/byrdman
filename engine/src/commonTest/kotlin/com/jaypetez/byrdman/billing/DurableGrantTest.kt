package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * Issue #52: a paid purchase's unlock is *durable* (on disk) before it is acknowledged, not only
 * written. [AcknowledgeOrderTest] pins the call order; on the phone a write is `apply()`, which
 * updates memory at once and reaches disk later. An app that died in that window would leave Play
 * with the acknowledge and the phone without the unlock (until a resume check re-granted it).
 *
 * [Disk] keeps what was written apart from what is durable: a write lands in [Disk.written], and
 * only [KeyValue.flush] copies it to [Disk.durable]. The store reads [Disk.durable] at each acknowledge.
 */
class DurableGrantTest {
    /** A KeyValue whose writes are only in memory until [flush]: "written" is not "durable". */
    private class Disk : KeyValue {
        val written = HashMap<String, Any>()
        val durable = HashMap<String, Any>()
        var flushes = 0

        /** The next flushes fail (a full disk): nothing becomes durable. */
        var failFlush = false

        override fun getBoolean(key: String, default: Boolean) = written[key] as? Boolean ?: default
        override fun putBoolean(key: String, value: Boolean) {
            written[key] = value
        }
        override fun getString(key: String) = written[key] as? String
        override fun putString(key: String, value: String?) {
            if (value == null) written.remove(key) else written[key] = value
        }
        override fun flush(): Boolean {
            flushes++
            if (failFlush) return false
            durable.clear()
            durable.putAll(written)
            return true
        }

        fun durablyOwned() = durable[OneTimeProduct.KEY_OWNED] == true
    }

    /** A store that notes, at each acknowledge, whether the unlock was durable then. */
    private class Play(private val disk: Disk) : Store {
        var purchases: List<StorePurchase>? = emptyList()
        var listener: Store.Listener? = null

        /** For each acknowledge, in order: the token and whether the unlock was durable then. */
        val acks = ArrayList<Pair<String, Boolean>>()

        /** For each acknowledge, in order: how many flushes had been tried by then. */
        val flushesAtAck = ArrayList<Int>()

        override fun connect(listener: Store.Listener) {
            this.listener = listener
        }
        override fun queryPrice(productId: String, done: (String?) -> Unit) = done(null)
        override fun launchPurchase(productId: String) = false
        override fun queryPurchases(done: (List<StorePurchase>?) -> Unit) = done(purchases)
        override fun acknowledge(token: String, done: (Boolean) -> Unit) {
            acks += token to disk.durablyOwned()
            flushesAtAck += disk.flushes
            done(true)
        }
        override fun end() {}
    }

    private val disk = Disk()
    private val play = Play(disk)

    private fun unacked(id: String, token: String) = StorePurchase(id, token, PurchaseState.PURCHASED, acknowledged = false)

    private fun assertDurableBeforeAck(token: String) {
        assertEquals("acknowledged exactly once", 1, play.acks.size)
        assertEquals(token, play.acks[0].first)
        assertTrue("the unlock must be durable (flushed), not only written, when acknowledge is called", play.acks[0].second)
    }

    @Test
    fun `a purchase from the sheet is durable before it is acknowledged`() {
        val ff = FullFlight(play, disk).also { it.start() }
        play.listener!!.onPurchasesUpdated(StoreAnswer.OK, listOf(unacked(FullFlight.PRODUCT_ID, "buy")))
        assertEquals(Entitlement.OWNED, ff.state)
        assertDurableBeforeAck("buy")
    }

    @Test
    fun `a pending payment that goes through is durable before it is acknowledged`() {
        val ff = FullFlight(play, disk).also { it.start() }
        play.listener!!.onPurchasesUpdated(
            StoreAnswer.OK,
            listOf(StorePurchase(FullFlight.PRODUCT_ID, "p", PurchaseState.PENDING, acknowledged = false)),
        )
        assertEquals(Entitlement.PENDING, ff.state)
        play.listener!!.onPurchasesUpdated(StoreAnswer.OK, listOf(unacked(FullFlight.PRODUCT_ID, "p")))
        assertEquals(Entitlement.OWNED, ff.state)
        assertDurableBeforeAck("p")
    }

    @Test
    fun `a purchase found by the resume check is durable before it is acknowledged`() {
        play.purchases = listOf(unacked(FullFlight.PRODUCT_ID, "check"))
        val ff = FullFlight(play, disk).also { it.start() }
        ff.refresh()
        assertEquals(Entitlement.OWNED, ff.state)
        assertDurableBeforeAck("check")
    }

    @Test
    fun `a purchase found by restore is durable before it is acknowledged`() {
        play.purchases = listOf(unacked(FullFlight.PRODUCT_ID, "restore"))
        val ff = FullFlight(play, disk).also { it.start() }
        ff.restore()
        assertEquals(Entitlement.OWNED, ff.state)
        assertDurableBeforeAck("restore")
    }

    @Test
    fun `a lapsed unlock found again is durable and no longer lapsed before it is acknowledged`() {
        disk.putBoolean(OneTimeProduct.KEY_LAPSED, true)
        val ff = FullFlight(play, disk).also { it.start() }
        play.purchases = listOf(unacked(FullFlight.PRODUCT_ID, "back"))
        ff.restore()
        assertDurableBeforeAck("back")
        assertEquals("lapsed is cleared on disk too", false, disk.durable[OneTimeProduct.KEY_LAPSED])
    }

    @Test
    fun `the Supporter Pack is durable before it is acknowledged too`() {
        play.purchases = listOf(unacked(SupporterPack.PRODUCT_ID, "sp"))
        val sp = SupporterPack(play, disk).also { it.start() }
        sp.refresh()
        assertTrue(sp.owned)
        assertDurableBeforeAck("sp")
    }

    @Test
    fun `a grant whose flush fails is still acknowledged after the flush was tried`() {
        // Never acknowledging would be worse: Play refunds an unacknowledged purchase after three
        // days, so a disk that keeps failing would cost the player the purchase. The flush only
        // narrows the window; the unlock is still granted this session and re-checked on resume.
        play.purchases = listOf(unacked(FullFlight.PRODUCT_ID, "full"))
        disk.failFlush = true
        val ff = FullFlight(play, disk).also { it.start() }
        ff.refresh()
        assertEquals(Entitlement.OWNED, ff.state)
        assertEquals("acknowledged even though the flush failed", 1, play.acks.size)
        assertEquals("full", play.acks[0].first)
        assertEquals("the flush was tried before the acknowledge", 1, play.flushesAtAck[0])
    }

    @Test
    fun `an acknowledged purchase needs no flush`() {
        play.purchases = listOf(StorePurchase(FullFlight.PRODUCT_ID, "done", PurchaseState.PURCHASED, acknowledged = true))
        FullFlight(play, disk).also { it.start() }.refresh()
        assertTrue(play.acks.isEmpty())
        assertEquals("no irreversible call follows, so no synchronous write", 0, disk.flushes)
    }

    @Test
    fun `the fake can tell written from durable`() {
        // Without this, a fake that made every write durable would pass every test above.
        disk.putBoolean(OneTimeProduct.KEY_OWNED, true)
        assertTrue(disk.getBoolean(OneTimeProduct.KEY_OWNED, false))
        assertFalse(disk.durablyOwned())
        assertTrue(disk.flush())
        assertTrue(disk.durablyOwned())
    }
}
