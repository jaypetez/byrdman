package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotNull
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** The Full Flight entitlement's state machine, against the fake store (and a scripted one). */
class FullFlightTest {
    private val playKv = MemoryKeyValue()
    private val unlockKv = MemoryKeyValue()

    /** A fake "Play" that unlocks nothing by itself (like a release build). */
    private val play = FakeStore(playKv).also { it.unlockAll = false }
    private var changes = 0

    /** The test's wall clock (ms): it stands still unless a test moves it ([nextDay]). */
    private var clock = 1_800_000_000_000L

    /** Half a day or more later: the next empty answer may count (#22). */
    private fun nextDay() {
        clock += OneTimeProduct.MISS_GAP_MS
    }

    private fun fullFlight(store: Store = play, kv: KeyValue = unlockKv) = FullFlight(store, kv, { clock }) { changes++ }.also { it.start() }

    /** A new launch, a day after the last one. */
    private fun nextLaunch(): FullFlight {
        nextDay()
        return fullFlight()
    }

    @Test
    fun `none to pending to owned to refunded to none stored only while owned`() {
        val ff = fullFlight()
        ff.refresh()
        assertEquals(Entitlement.NONE, ff.state)
        assertFalse(ff.unlocked)

        play.buyMode = FakeStore.BuyMode.PENDING
        assertTrue(ff.buy())
        assertEquals("a pending payment unlocks nothing", Entitlement.PENDING, ff.state)
        assertFalse(ff.unlocked)
        assertFalse(unlockKv.getBoolean(FullFlight.KEY_OWNED, false))
        assertFalse("no second purchase while one is pending", ff.buy())

        play.settlePending()
        assertEquals(Entitlement.OWNED, ff.state)
        assertTrue(ff.unlocked)
        assertTrue("stored in its own file", unlockKv.getBoolean(FullFlight.KEY_OWNED, false))
        assertTrue("acknowledged, or Play would refund it", play.acknowledged)

        play.refund()
        assertEquals("Play doesn't tell the app; the next check does", Entitlement.OWNED, ff.state)
        ff.refresh()
        assertEquals("one empty answer proves little", Entitlement.OWNED, ff.state)
        // Two more app launches, each a day later with an empty answer: cleared.
        repeat(FullFlight.MISSES_TO_CLEAR - 1) { nextLaunch().refresh() }
        val last = fullFlight()
        assertEquals(Entitlement.NONE, last.state)
        assertFalse(last.unlocked)
        assertFalse(unlockKv.getBoolean(FullFlight.KEY_OWNED, false))
    }

    @Test
    fun `the per-install id older builds stored is deleted on the next launch and nothing else is`() {
        unlockKv.putString(FullFlight.KEY_STALE_INSTALL_ID, "7d2c0b9e-old-install-id")
        unlockKv.putBoolean(FullFlight.KEY_OWNED, true)
        fullFlight()
        assertNull("the stale id is gone", unlockKv.getString(FullFlight.KEY_STALE_INSTALL_ID))
        assertFalse(unlockKv.map.containsKey(FullFlight.KEY_STALE_INSTALL_ID))
        assertTrue("the unlock itself is kept", unlockKv.getBoolean(FullFlight.KEY_OWNED, false))
        // A fresh install never writes one.
        val fresh = MemoryKeyValue()
        fullFlight(kv = fresh)
        assertFalse(fresh.map.containsKey(FullFlight.KEY_STALE_INSTALL_ID))
    }

    @Test
    fun `a purchase that completes at once unlocks and is acknowledged`() {
        val ff = fullFlight()
        assertTrue(ff.buy())
        assertEquals(Entitlement.OWNED, ff.state)
        assertTrue(play.acknowledged)
        assertFalse("nothing to buy once owned", ff.buy())
    }

    @Test
    fun `a cancelled purchase changes nothing and says nothing was charged`() {
        val ff = fullFlight()
        play.buyMode = FakeStore.BuyMode.CANCEL
        ff.buy()
        assertEquals(Entitlement.NONE, ff.state)
        assertTrue(ff.note!!.contains("Nothing was charged"))
    }

    @Test
    fun `offline - the stored unlock is trusted until Play answers then re-checked`() {
        // Bought on an earlier launch.
        unlockKv.putBoolean(FullFlight.KEY_OWNED, true)
        play.buyMode = FakeStore.BuyMode.COMPLETE
        FakeStore(playKv).launchPurchase(FullFlight.PRODUCT_ID)
        play.online = false
        val ff = fullFlight()
        assertEquals("trusted before any check", Entitlement.OWNED, ff.state)
        ff.refresh()
        assertEquals("no answer keeps it", Entitlement.OWNED, ff.state)
        assertFalse(ff.verified)
        assertNull("no price offline", ff.price)

        play.online = true
        ff.refresh()
        assertTrue(ff.verified)
        assertEquals(Entitlement.OWNED, ff.state)
        assertEquals(FakeStore.PRICE, ff.price)
    }

    @Test
    fun `an owned unlock survives empty answers until three checks half a day apart find nothing with neutral words`() {
        unlockKv.putBoolean(FullFlight.KEY_OWNED, true)
        val first = fullFlight()
        repeat(5) { first.refresh() }
        assertEquals("many checks in one session count once", 1, first.misses)
        assertEquals(Entitlement.OWNED, first.state)
        val second = nextLaunch()
        second.refresh()
        assertEquals(Entitlement.OWNED, second.state)
        val third = nextLaunch()
        third.refresh()
        assertEquals(Entitlement.NONE, third.state)
        assertFalse(unlockKv.getBoolean(FullFlight.KEY_OWNED, false))
        assertEquals("The extra worlds weren't found on this Google account.", third.note)
        assertFalse("never says refunded to a child", third.note!!.contains("refund"))
    }

    @Test
    fun `screens re-made minutes apart while Play answers empty never clear an owned unlock - 22`() {
        unlockKv.putBoolean(FullFlight.KEY_OWNED, true)
        // Android 8-11: Back finishes the activity and reopening makes a new FullFlight, in the
        // same launch or a quick relaunch. Play answers empty each time (updating, flaky network).
        repeat(FullFlight.MISSES_TO_CLEAR + 2) { fullFlight().refresh() }
        val again = fullFlight()
        again.refresh()
        assertEquals("a paid unlock is never cleared by quick reopenings", Entitlement.OWNED, again.state)
        assertTrue(again.unlocked)
        assertTrue(unlockKv.getBoolean(FullFlight.KEY_OWNED, false))
        assertEquals("counted once, not once per screen", 1, again.misses)
        assertFalse(again.lapsed)
    }

    @Test
    fun `empty answers count at most one per twelve hours so a clear spans a day - 22`() {
        unlockKv.putBoolean(FullFlight.KEY_OWNED, true)
        fullFlight().refresh()
        assertEquals(1, fullFlight().misses)
        assertEquals(clock.toString(), unlockKv.getString(OneTimeProduct.KEY_MISS_AT))
        // Just under twelve hours later, in a new launch: nothing more counted.
        clock += OneTimeProduct.MISS_GAP_MS - 1
        fullFlight().refresh()
        assertEquals(1, fullFlight().misses)
        // Twelve hours after the first: the second counts.
        clock += 1
        fullFlight().refresh()
        assertEquals(2, fullFlight().misses)
        // A long-running session that resumes the next morning counts too (it is a new day).
        val open = fullFlight()
        nextDay()
        open.refresh()
        assertEquals(Entitlement.NONE, open.state)
        assertEquals(FullFlight.NOT_FOUND, open.note)
        assertNull("cleared: the count and its time are forgotten", unlockKv.getString(OneTimeProduct.KEY_MISS_AT))
    }

    @Test
    fun `a clock set back counts nothing and keeps the unlock - 22`() {
        unlockKv.putBoolean(FullFlight.KEY_OWNED, true)
        fullFlight().refresh()
        val counted = clock
        // The phone's clock goes back two days: no miss counts, and the saved time is kept.
        clock -= 4 * OneTimeProduct.MISS_GAP_MS
        repeat(FullFlight.MISSES_TO_CLEAR + 1) { fullFlight().refresh() }
        assertEquals(1, fullFlight().misses)
        assertEquals(Entitlement.OWNED, fullFlight().state)
        assertEquals(counted.toString(), unlockKv.getString(OneTimeProduct.KEY_MISS_AT))
        // Counting goes on only twelve hours after the saved time.
        clock = counted + OneTimeProduct.MISS_GAP_MS - 1
        fullFlight().refresh()
        assertEquals(1, fullFlight().misses)
        clock += 1
        fullFlight().refresh()
        assertEquals(2, fullFlight().misses)
    }

    @Test
    fun `moving the clock back then forward again never fakes the twelve hours - 22 review`() {
        unlockKv.putBoolean(FullFlight.KEY_OWNED, true)
        val start = clock
        fullFlight().refresh()
        // Back a day, then forward to a few minutes after the first miss, over and over.
        repeat(FullFlight.MISSES_TO_CLEAR + 1) { i ->
            clock = start - 2 * OneTimeProduct.MISS_GAP_MS
            fullFlight().refresh()
            clock = start + (i + 1) * 60_000L
            fullFlight().refresh()
        }
        assertEquals("only the first counted", 1, fullFlight().misses)
        assertEquals(Entitlement.OWNED, fullFlight().state)
        assertTrue(unlockKv.getBoolean(FullFlight.KEY_OWNED, false))
    }

    @Test
    fun `a miss time saved by a clock far ahead is brought back so a refund still clears - 22 review`() {
        unlockKv.putBoolean(FullFlight.KEY_OWNED, true)
        // Counted while the clock was a year ahead, then the clock is put right.
        val right = clock
        clock += 365L * 24 * 60 * 60 * 1000
        fullFlight().refresh()
        clock = right
        fullFlight().refresh()
        assertEquals("brought back to now, nothing counted", right.toString(), unlockKv.getString(OneTimeProduct.KEY_MISS_AT))
        assertEquals(1, fullFlight().misses)
        // A week ahead or less is kept as it is (a set-back clock may come forward again).
        clock += OneTimeProduct.MAX_CLOCK_SKEW_MS
        fullFlight().refresh()
        assertEquals(2, fullFlight().misses)
        val saved = clock
        clock -= OneTimeProduct.MAX_CLOCK_SKEW_MS
        fullFlight().refresh()
        assertEquals(saved.toString(), unlockKv.getString(OneTimeProduct.KEY_MISS_AT))
        // The refund clears twelve hours after the saved time, as usual.
        clock = saved + OneTimeProduct.MISS_GAP_MS
        fullFlight().refresh()
        assertEquals(Entitlement.NONE, fullFlight().state)
    }

    @Test
    fun `an answer that finds it again resets the count`() {
        unlockKv.putBoolean(FullFlight.KEY_OWNED, true)
        fullFlight().refresh()
        nextLaunch().refresh()
        assertEquals(2, fullFlight().misses)
        FakeStore(playKv).launchPurchase(FullFlight.PRODUCT_ID)
        fullFlight().refresh()
        assertEquals(0, fullFlight().misses)
        assertNull("the time of the last miss is forgotten too", unlockKv.getString(OneTimeProduct.KEY_MISS_AT))
        play.refund()
        // Found an hour ago, missing now: the first miss of a new count counts at once.
        fullFlight().refresh()
        assertEquals(1, fullFlight().misses)
        nextLaunch().refresh()
        assertEquals(Entitlement.OWNED, fullFlight().state)
    }

    @Test
    fun `a check sent before the purchase update is ignored - the new purchase isn't undone`() {
        // A store that holds the check's answer until the test releases it (Play's cache is slow).
        val s = Scripted()
        s.hold = true
        val ff = fullFlight(s)
        ff.refresh() // sent before the purchase lands: its answer will be empty
        ff.onPurchasesUpdated(StoreAnswer.OK, listOf(StorePurchase(FullFlight.PRODUCT_ID, "t", PurchaseState.PURCHASED, false)))
        assertEquals(Entitlement.OWNED, ff.state)
        s.release()
        assertEquals("the stale empty answer is ignored", Entitlement.OWNED, ff.state)
        assertEquals(0, ff.misses)
    }

    @Test
    fun `a pending payment is remembered across a cold start offline and never unlocks`() {
        play.buyMode = FakeStore.BuyMode.PENDING
        fullFlight().buy()
        play.online = false
        val cold = fullFlight()
        cold.refresh()
        assertEquals(Entitlement.PENDING, cold.state)
        assertFalse(cold.unlocked)
        assertFalse("BUY stays off", cold.buy())
        play.online = true
        play.settlePending()
        cold.refresh()
        assertEquals(Entitlement.OWNED, cold.state)
        assertFalse(unlockKv.getBoolean(FullFlight.KEY_PENDING, false))
    }

    @Test
    fun `a failed purchase answer checks again finds a payment that went through and doesn't promise no charge`() {
        val s = Scripted()
        val ff = fullFlight(s)
        // Paid, but the sheet's answer was an error (connection dropped).
        s.purchases = listOf(StorePurchase(FullFlight.PRODUCT_ID, "t", PurchaseState.PURCHASED, false))
        ff.onPurchasesUpdated(StoreAnswer.FAILED, emptyList())
        assertEquals(Entitlement.OWNED, ff.state)
        val failed = FullFlight(Scripted(), MemoryKeyValue()).also { it.start() }
        failed.onPurchasesUpdated(StoreAnswer.FAILED, emptyList())
        assertFalse(failed.note!!.contains("Nothing was charged"))
    }

    @Test
    fun `a failed purchase answer whose re-check finds nothing stops saying it is checking`() {
        // Not owned; the sheet's answer was an error, and Play's check (completed) holds nothing.
        val s = Scripted()
        s.purchases = emptyList()
        val ff = fullFlight(s)
        ff.onPurchasesUpdated(StoreAnswer.FAILED, emptyList())
        assertTrue("the re-check completed", ff.verified)
        assertEquals(Entitlement.NONE, ff.state)
        assertFalse("the check is done, so the note no longer says it is checking", ff.note == OneTimeProduct.CONFIRMING)
        // #261: a short line, back to the buy button; it never promises no charge.
        assertEquals(OneTimeProduct.NOT_THROUGH, ff.note)
        assertFalse(ff.note!!.contains("charged"))
        assertTrue("a note about one try: hidden once the paywall is left", OneTimeProduct.isTransient(ff.note))
    }

    @Test
    fun `a failed purchase answer whose re-check can't reach Play stops saying it is checking`() {
        val s = Scripted()
        s.purchases = null
        val ff = fullFlight(s)
        ff.onPurchasesUpdated(StoreAnswer.FAILED, emptyList())
        assertFalse(ff.verified)
        assertEquals(OneTimeProduct.UNAVAILABLE, ff.note)
    }

    @Test
    fun `a failed purchase's re-check overtaken by another update asks again rather than stick`() {
        val s = Scripted()
        s.hold = true
        val ff = fullFlight(s)
        ff.onPurchasesUpdated(StoreAnswer.FAILED, emptyList())
        assertEquals(OneTimeProduct.CONFIRMING, ff.note)
        // An update with nothing of ours lands before the check answers: the check is stale.
        ff.onPurchasesUpdated(StoreAnswer.OK, emptyList())
        s.hold = false
        s.release()
        assertEquals(Entitlement.NONE, ff.state)
        assertEquals(OneTimeProduct.NOT_THROUGH, ff.note)
    }

    @Test
    fun `a restore overtaken by another update asks again rather than stay on Checking Google Play`() {
        val s = Scripted()
        s.hold = true
        val ff = fullFlight(s)
        ff.restore()
        assertEquals(OneTimeProduct.CHECKING, ff.note)
        // An update with nothing of ours lands before the check answers: the check is stale.
        ff.onPurchasesUpdated(StoreAnswer.OK, emptyList())
        s.hold = false
        s.release()
        assertEquals(FullFlight.INFO.notFound, ff.note)
    }

    @Test
    fun `every resume asks Play again`() {
        val ff = fullFlight()
        val before = play.queries
        repeat(3) { ff.refresh() }
        assertEquals(before + 3, play.queries)
    }

    @Test
    fun `restore finds a purchase made elsewhere and says so`() {
        // Bought on another phone: this one has no stored flag.
        FakeStore(playKv).launchPurchase(FullFlight.PRODUCT_ID)
        val ff = fullFlight()
        assertEquals(Entitlement.NONE, ff.state)
        ff.restore()
        assertEquals(Entitlement.OWNED, ff.state)
        assertEquals("Full Flight restored.", ff.note)
    }

    @Test
    fun `restore offline keeps what it had and says so`() {
        play.online = false
        val ff = fullFlight()
        ff.restore()
        assertEquals(Entitlement.NONE, ff.state)
        assertTrue(ff.note!!.contains("Couldn't reach"))
    }

    @Test
    fun `already owned from the purchase sheet restores it`() {
        FakeStore(playKv).launchPurchase(FullFlight.PRODUCT_ID)
        val ff = fullFlight()
        // The sheet says "already owned" (bought before a reinstall).
        ff.onPurchasesUpdated(StoreAnswer.ALREADY_OWNED, emptyList())
        assertEquals(Entitlement.OWNED, ff.state)
    }

    /** A store whose answers the test writes. */
    private class Scripted : Store {
        var purchases: List<StorePurchase>? = emptyList()
        var ackWorks = false
        var hold = false
        private val held = ArrayList<() -> Unit>()
        fun release() {
            val h = held.toList()
            held.clear()
            h.forEach { it() }
        }
        val acks = ArrayList<String>()
        override fun connect(listener: Store.Listener) {}
        override fun queryPrice(productId: String, done: (String?) -> Unit) = done(null)
        override fun launchPurchase(productId: String) = false
        override fun queryPurchases(done: (List<StorePurchase>?) -> Unit) {
            val answer = purchases
            if (hold) held += { done(answer) } else done(answer)
        }
        override fun acknowledge(token: String, done: (Boolean) -> Unit) {
            acks += token
            done(ackWorks)
        }
        override fun end() {}
    }

    @Test
    fun `Play Pass - the product arrives as a purchase from the check and unlocks`() {
        val s = Scripted()
        s.purchases = listOf(StorePurchase(FullFlight.PRODUCT_ID, "pass", PurchaseState.PURCHASED, acknowledged = true))
        val ff = fullFlight(s)
        ff.refresh()
        assertEquals(Entitlement.OWNED, ff.state)
        assertTrue("already acknowledged: not again", s.acks.isEmpty())
    }

    @Test
    fun `an acknowledge that fails is retried on the next check keeping the unlock`() {
        val s = Scripted()
        s.purchases = listOf(StorePurchase(FullFlight.PRODUCT_ID, "t1", PurchaseState.PURCHASED, acknowledged = false))
        val ff = fullFlight(s)
        ff.refresh()
        assertEquals(Entitlement.OWNED, ff.state)
        assertEquals(listOf("t1"), s.acks)
        ff.refresh()
        assertEquals(listOf("t1", "t1"), s.acks)
        assertEquals(Entitlement.OWNED, ff.state)
    }

    @Test
    fun `other products and unknown states unlock nothing`() {
        val s = Scripted()
        s.purchases = listOf(
            StorePurchase("supporter_pack", "x", PurchaseState.PURCHASED, true),
            StorePurchase(FullFlight.PRODUCT_ID, "y", PurchaseState.OTHER, false),
        )
        val ff = fullFlight(s)
        ff.refresh()
        assertEquals(Entitlement.NONE, ff.state)
        assertTrue("nothing unpaid is acknowledged", s.acks.isEmpty())
    }

    @Test
    fun `a purchase-flow update without Full Flight changes nothing a full check without it counts a miss`() {
        val s = Scripted()
        unlockKv.putBoolean(FullFlight.KEY_OWNED, true)
        val ff = fullFlight(s)
        ff.onPurchasesUpdated(StoreAnswer.OK, emptyList())
        assertEquals(Entitlement.OWNED, ff.state)
        ff.refresh()
        assertEquals("a check without it counts a miss", 1, ff.misses)
    }

    @Test
    fun `debug builds - the fake unlocks everything by default with nothing bought`() {
        val debug = FakeStore(MemoryKeyValue())
        val ff = FullFlight(debug, MemoryKeyValue()).also { it.start() }
        ff.refresh()
        assertTrue(debug.unlockAll)
        assertTrue(ff.unlocked)
        assertEquals(Entitlement.NONE, ff.state)
        debug.unlockAll = false
        assertFalse(ff.unlocked)
    }

    @Test
    fun `the price comes from the store once known and a later paywall asks again when it wasn't`() {
        play.online = false
        val ff = fullFlight()
        ff.loadPrice()
        assertNull(ff.price)
        play.online = true
        ff.loadPrice()
        assertEquals("$4.99", ff.price)
    }

    @Test
    fun `a dropped connection doesn't leave BUY stuck - the purchase call reconnects`() {
        val ff = fullFlight()
        ff.refresh()
        play.dropConnection()
        assertTrue("the sheet opens after reconnecting", ff.buy())
        assertEquals(1, play.reconnects)
        assertEquals(Entitlement.OWNED, ff.state)
    }

    @Test
    fun `buying offline doesn't open and says so`() {
        play.online = false
        val ff = fullFlight()
        assertFalse(ff.buy())
        assertNotNull(ff.note)
        assertTrue(changes > 0)
    }

    @Test
    fun `the fake store sells Full Flight at the launch price 4_99 dollars - issue 131`() {
        assertEquals("$4.99", FakeStore.PRICE)
        assertEquals("$4.99", FakeStore.PRICES[FullFlight.PRODUCT_ID])
    }

    @Test
    fun `a pending payment that is dropped leaves no pending note - issue 213`() {
        val ff = fullFlight()
        ff.refresh()
        play.buyMode = FakeStore.BuyMode.PENDING
        assertTrue(ff.buy())
        assertEquals(FullFlight.INFO.pending, ff.note)
        // Declined, or cancelled in Play: Play holds nothing any more.
        play.refund()
        ff.refresh()
        assertEquals(Entitlement.NONE, ff.state)
        assertFalse("no 'pending' note once it is gone: ${ff.note}", ff.note.orEmpty().contains("pending", ignoreCase = true))
        assertEquals(OneTimeProduct.DROPPED, ff.note)
        assertFalse("never claims what Play charged (review, PR #233)", ff.note!!.contains("charged"))
        assertTrue("and BUY works again", ff.buy())
    }

    @Test
    fun `a lapsed unlock is remembered across restarts and says so until it is owned again - issue 218`() {
        unlockKv.putBoolean(FullFlight.KEY_OWNED, true)
        play.online = true
        // Three launches, a day apart, find nothing: cleared.
        repeat(FullFlight.MISSES_TO_CLEAR) { nextLaunch().refresh() }
        assertTrue("remembered", unlockKv.getBoolean(FullFlight.KEY_LAPSED, false))
        // The next launch (a new session): still says it wasn't found, before Play even answers.
        val later = fullFlight()
        assertEquals(Entitlement.NONE, later.state)
        assertTrue(later.lapsed)
        assertEquals(FullFlight.NOT_FOUND, later.note)
        later.refresh()
        assertEquals(FullFlight.NOT_FOUND, later.note)
        // Bought again (or restored): forgotten.
        assertTrue(later.buy())
        assertEquals(Entitlement.OWNED, later.state)
        assertFalse(later.lapsed)
        assertNull("a new session starts quiet", fullFlight().note)
    }

    @Test
    fun `a never-owned product starts with no note`() {
        assertNull(fullFlight().note)
        assertFalse(fullFlight().lapsed)
    }

    @Test
    fun `cancelled unavailable and confirming notes are transient - restore results and thanks are not`() {
        for (n in listOf(OneTimeProduct.CANCELLED, OneTimeProduct.UNAVAILABLE, OneTimeProduct.CONFIRMING)) assertTrue(n, OneTimeProduct.isTransient(n))
        for (n in listOf(FullFlight.INFO.thanks, FullFlight.INFO.pending, FullFlight.NOT_FOUND, OneTimeProduct.CHECKING, OneTimeProduct.DROPPED, null)) {
            assertFalse("$n", OneTimeProduct.isTransient(n))
        }
    }
}
