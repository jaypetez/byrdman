package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * The Supporter Pack's entitlement, and the generalised billing layer it shares with Full Flight:
 * two products on one store (through a [StoreRouter]), each with its own file, neither granting
 * the other, both restored by one restore.
 */
class SupporterPackTest {
    private val playKv = MemoryKeyValue()
    private val ffKv = MemoryKeyValue()
    private val spKv = MemoryKeyValue()

    /** A fake "Play" that unlocks nothing by itself (like a release build). */
    private val play = FakeStore(playKv).also { it.unlockAll = false }

    /** The test's wall clock (ms): it stands still unless a test moves it. */
    private var clock = 1_800_000_000_000L

    /** Both products on one store, as the activity builds them. */
    private inner class App(store: Store = play) {
        val router = StoreRouter(store)
        val ff = FullFlight(router.forProduct(FullFlight.PRODUCT_ID), ffKv, { clock }).also { it.start() }
        val sp = SupporterPack(router.forProduct(SupporterPack.PRODUCT_ID), spKv, onSale = true, now = { clock }).also { it.start() }

        fun resume() {
            ff.refresh()
            sp.refresh()
        }
    }

    @Test
    fun `buying the pack owns it stores it in its own file and acknowledges it`() {
        val app = App()
        app.resume()
        assertEquals(Entitlement.NONE, app.sp.state)
        assertEquals("the price comes from the store", FakeStore.SUPPORTER_PRICE, app.sp.price)
        assertTrue(app.sp.buy())
        assertTrue(app.sp.owned)
        assertTrue("in supporter_pack's own file", spKv.getBoolean(OneTimeProduct.KEY_OWNED, false))
        assertTrue("acknowledged, or Play would refund it", play.acknowledged(SupporterPack.PRODUCT_ID))
        assertEquals(SupporterPack.INFO.thanks, app.sp.note)
        assertFalse("nothing to buy once owned", app.sp.buy())
    }

    @Test
    fun `a Full Flight purchase doesn't grant the Supporter Pack`() {
        val app = App()
        app.resume()
        assertTrue(app.ff.buy())
        assertTrue(app.ff.unlocked)
        assertEquals(Entitlement.NONE, app.sp.state)
        assertFalse(app.sp.owned)
        assertFalse(spKv.getBoolean(OneTimeProduct.KEY_OWNED, false))
        assertNull("the pack heard nothing of it", app.sp.note)
        app.resume()
        assertFalse("nor does a later check", app.sp.owned)
    }

    @Test
    fun `a Supporter Pack purchase doesn't grant Full Flight`() {
        val app = App()
        app.resume()
        assertTrue(app.sp.buy())
        assertTrue(app.sp.owned)
        assertEquals(Entitlement.NONE, app.ff.state)
        assertFalse(app.ff.unlocked)
        assertFalse(ffKv.getBoolean(FullFlight.KEY_OWNED, false))
        assertNull("Full Flight heard nothing of it", app.ff.note)
        app.resume()
        assertFalse("nor does a later check", app.ff.unlocked)
    }

    @Test
    fun `a debug build's unlock-everything switch opens Full Flight but never grants the pack`() {
        val debug = FakeStore(MemoryKeyValue())
        val app = App(debug)
        app.resume()
        assertTrue(debug.unlockAll)
        assertTrue(app.ff.unlocked)
        assertFalse(app.sp.owned)
    }

    @Test
    fun `restore finds both products bought elsewhere each saying so`() {
        // Bought on another phone: nothing stored here.
        FakeStore(playKv).launchPurchase(FullFlight.PRODUCT_ID)
        FakeStore(playKv).launchPurchase(SupporterPack.PRODUCT_ID)
        val app = App()
        assertEquals(Entitlement.NONE, app.ff.state)
        assertEquals(Entitlement.NONE, app.sp.state)
        app.ff.restore()
        app.sp.restore()
        assertTrue(app.ff.unlocked)
        assertTrue(app.sp.owned)
        assertEquals("Full Flight restored.", app.ff.note)
        assertEquals("Supporter Pack restored.", app.sp.note)
    }

    @Test
    fun `restore with only one product finds that one and not the other`() {
        FakeStore(playKv).launchPurchase(SupporterPack.PRODUCT_ID)
        val app = App()
        app.ff.restore()
        app.sp.restore()
        assertTrue(app.sp.owned)
        assertFalse(app.ff.unlocked)
        assertEquals(FullFlight.NOT_FOUND, app.ff.note)
        assertEquals("Supporter Pack restored.", app.sp.note)
    }

    @Test
    fun `the purchase-sheet answers go to the product being bought - a cancel never touches the other`() {
        val app = App()
        app.resume()
        play.buyMode = FakeStore.BuyMode.CANCEL
        app.sp.buy()
        assertTrue(app.sp.note!!.contains("Nothing was charged"))
        assertNull(app.ff.note)
        app.ff.buy()
        assertTrue(app.ff.note!!.contains("Nothing was charged"))
        assertEquals(Entitlement.NONE, app.sp.state)
        assertEquals(Entitlement.NONE, app.ff.state)
    }

    @Test
    fun `already owned from the sheet restores the product that was being bought`() {
        FakeStore(playKv).launchPurchase(SupporterPack.PRODUCT_ID)
        val app = App()
        // "Play" says already owned: the pack is checked again, and found.
        assertTrue(app.sp.buy())
        assertTrue(app.sp.owned)
        assertFalse(app.ff.unlocked)
    }

    @Test
    fun `a pending payment grants nothing until it goes through and settling it grants only the pack`() {
        val app = App()
        app.resume()
        play.buyMode = FakeStore.BuyMode.PENDING
        app.sp.buy()
        assertEquals(Entitlement.PENDING, app.sp.state)
        assertFalse(app.sp.owned)
        play.settlePending()
        assertTrue(app.sp.owned)
        assertEquals(Entitlement.NONE, app.ff.state)
    }

    @Test
    fun `a refunded pack is cleared after three checks half a day apart find nothing and Full Flight is kept`() {
        val first = App()
        first.resume()
        first.ff.buy()
        first.sp.buy()
        play.refund(SupporterPack.PRODUCT_ID)
        repeat(OneTimeProduct.MISSES_TO_CLEAR - 1) {
            clock += OneTimeProduct.MISS_GAP_MS
            val app = App()
            app.resume()
            assertTrue("kept for now", app.sp.owned)
        }
        clock += OneTimeProduct.MISS_GAP_MS
        val last = App()
        last.resume()
        assertFalse(last.sp.owned)
        assertFalse(spKv.getBoolean(OneTimeProduct.KEY_OWNED, false))
        assertTrue("Full Flight untouched", last.ff.unlocked)
        assertEquals(0, last.ff.misses)
    }

    @Test
    fun `an owned pack survives the activity being re-made minutes apart while Play answers empty - 22`() {
        spKv.putBoolean(OneTimeProduct.KEY_OWNED, true)
        // Back then reopen (Android 8-11), again and again, while Play's answer is empty.
        repeat(OneTimeProduct.MISSES_TO_CLEAR + 2) { App().resume() }
        val app = App()
        app.resume()
        assertTrue("a paid pack is never cleared by quick reopenings", app.sp.owned)
        assertTrue(spKv.getBoolean(OneTimeProduct.KEY_OWNED, false))
        assertEquals("counted once, not once per screen", 1, app.sp.misses)
    }

    @Test
    fun `offline the stored pack is trusted until Play answers`() {
        spKv.putBoolean(OneTimeProduct.KEY_OWNED, true)
        play.online = false
        val app = App()
        app.resume()
        assertTrue(app.sp.owned)
        app.sp.restore()
        assertTrue(app.sp.owned)
        assertEquals(SupporterPack.INFO.offline, app.sp.note)
    }

    @Test
    fun `buying the pack while Full Flight's check is out doesn't void that check`() {
        // A store that holds the purchase checks until the test lets them answer.
        val held = ArrayList<() -> Unit>()
        val slow = object : Store by play {
            override fun queryPurchases(done: (List<StorePurchase>?) -> Unit) = play.queryPurchases { a -> held += { done(a) } }
        }
        val app = App(slow)
        app.ff.refresh()
        assertTrue(app.sp.buy())
        held.toList().forEach { it() }
        assertTrue("Full Flight's own check still counts: the pack's update wasn't about it", app.ff.verified)
    }

    @Test
    fun `a pack payment settling while Full Flight's check is out after Full Flight was bought doesn't void that check`() {
        val held = ArrayList<() -> Unit>()
        var hold = false
        val slow = object : Store by play {
            override fun queryPurchases(done: (List<StorePurchase>?) -> Unit) =
                play.queryPurchases { a -> if (hold) held += { done(a) } else done(a) }
        }
        val app = App(slow)
        app.resume()
        // Full Flight bought this session: its sheet was the last one opened.
        assertTrue(app.ff.buy())
        // A pack payment made elsewhere is pending, and goes through while Full Flight checks.
        FakeStore(playKv).also { it.buyMode = FakeStore.BuyMode.PENDING }.launchPurchase(SupporterPack.PRODUCT_ID)
        hold = true
        app.ff.restore()
        play.settlePending()
        held.toList().forEach { it() }
        assertTrue("Full Flight's restore still counts", app.ff.verified)
        assertEquals("Full Flight restored.", app.ff.note)
    }

    @Test
    fun `an offline restore never says a pack the player doesn't own is kept`() {
        play.online = false
        val app = App()
        app.ff.restore()
        app.sp.restore()
        for (note in listOf(app.ff.note!!, app.sp.note!!)) {
            assertTrue(note, note.contains("Couldn't reach Google Play"))
            assertFalse("claims ownership: $note", note.contains("kept"))
        }
        // An owner offline is told it is kept.
        spKv.putBoolean(OneTimeProduct.KEY_OWNED, true)
        val owner = App()
        owner.sp.restore()
        assertEquals(SupporterPack.INFO.offline, owner.sp.note)
    }

    @Test
    fun `the two products keep separate files`() {
        assertTrue(SupporterPack.PREFS != FullFlight.PREFS)
        assertTrue(SupporterPack.PREFS != "byrdman")
        assertEquals("supporter_pack", SupporterPack.PRODUCT_ID)
    }

    @Test
    fun `the debug refund row refunds both products and both see it`() {
        val app = App()
        app.resume()
        app.ff.buy()
        app.sp.buy()
        FakeStoreRows.press(play, "set:debugRefund", app.ff, app.sp)
        assertNull(play.held)
        assertNull(play.held(SupporterPack.PRODUCT_ID))
        assertEquals(1, app.ff.misses)
        assertEquals(1, app.sp.misses)
    }

    /** A store that counts what is asked of it per product (and passes it on to [play]). */
    private inner class Counting : Store by play {
        val priceAsks = ArrayList<String>()
        val sheets = ArrayList<String>()
        override fun queryPrice(productId: String, done: (String?) -> Unit) {
            priceAsks += productId
            play.queryPrice(productId, done)
        }
        override fun launchPurchase(productId: String): Boolean {
            sheets += productId
            return play.launchPurchase(productId)
        }
    }

    @Test
    fun `off sale - 1_0 issue 132 - the pack's price is never asked for and its sheet never opens`() {
        assertFalse("off sale for 1.0", SupporterPack.ON_SALE)
        val store = Counting()
        val router = StoreRouter(store)
        val ff = FullFlight(router.forProduct(FullFlight.PRODUCT_ID), ffKv).also { it.start() }
        val sp = SupporterPack(router.forProduct(SupporterPack.PRODUCT_ID), spKv).also { it.start() }
        assertFalse(sp.onSale)
        sp.refresh()
        sp.restore()
        sp.loadPrice()
        assertFalse("no purchase sheet", sp.buy())
        ff.refresh()
        assertTrue("Full Flight's price is still asked for", FullFlight.PRODUCT_ID in store.priceAsks)
        assertFalse("never the pack's price: ${store.priceAsks}", SupporterPack.PRODUCT_ID in store.priceAsks)
        assertTrue("never the pack's sheet: ${store.sheets}", store.sheets.isEmpty())
        assertEquals(Entitlement.NONE, sp.state)
        assertNull(sp.price)
    }

    @Test
    fun `off sale - a past owner still has the pack checked and kept`() {
        // Bought before it went off sale: Play holds it, and so does its file.
        playKv.putString("held:${SupporterPack.PRODUCT_ID}", PurchaseState.PURCHASED.name)
        playKv.putBoolean("ack:${SupporterPack.PRODUCT_ID}", true)
        spKv.putBoolean(OneTimeProduct.KEY_OWNED, true)
        val sp = SupporterPack(StoreRouter(play).forProduct(SupporterPack.PRODUCT_ID), spKv).also { it.start() }
        assertTrue(sp.owned)
        sp.refresh()
        assertTrue("still owned after the check", sp.owned)
        assertEquals(0, sp.misses)
        // A new phone: nothing stored, restore finds it.
        val fresh = MemoryKeyValue()
        val sp2 = SupporterPack(StoreRouter(play).forProduct(SupporterPack.PRODUCT_ID), fresh).also { it.start() }
        sp2.restore()
        assertTrue(sp2.owned)
        assertEquals("Supporter Pack restored.", sp2.note)
    }

    @Test
    fun `a dropped pending pack payment leaves no pending note - issue 213 the pack too`() {
        val app = App()
        app.resume()
        play.buyMode = FakeStore.BuyMode.PENDING
        assertTrue(app.sp.buy())
        assertEquals(SupporterPack.INFO.pending, app.sp.note)
        play.refund(SupporterPack.PRODUCT_ID)
        app.sp.refresh()
        assertEquals(Entitlement.NONE, app.sp.state)
        assertEquals(OneTimeProduct.DROPPED, app.sp.note)
    }
}
