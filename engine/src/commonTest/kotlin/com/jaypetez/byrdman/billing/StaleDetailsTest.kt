package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * #196: the store's cached product details go out of date after the price was loaded. A buy that
 * fails for it must ask the store for the product again, so the next try can open the sheet.
 */
class StaleDetailsTest {
    /** Like PlayStore: [launchPurchase] uses what the last [queryPrice] cached, and only that refreshes it. */
    private class Caching(private val failLate: Boolean) : Store {
        private var listener: Store.Listener? = null
        private var fresh = false
        var queries = 0
        var offline = false
        var launches = 0

        fun goStale() {
            fresh = false
        }

        override fun connect(listener: Store.Listener) {
            this.listener = listener
        }
        override fun queryPrice(productId: String, done: (String?) -> Unit) {
            queries++
            if (offline) return done(null)
            fresh = true
            done("$4.99")
        }
        override fun launchPurchase(productId: String): Boolean {
            launches++
            if (fresh) return true
            if (!failLate) return false
            // The sheet's launch was accepted; the error comes through the purchase listener.
            listener!!.onPurchasesUpdated(StoreAnswer.FAILED, emptyList())
            return true
        }
        override fun queryPurchases(done: (List<StorePurchase>?) -> Unit) = done(emptyList())
        override fun acknowledge(token: String, done: (Boolean) -> Unit) = done(true)
        override fun end() {}
    }

    private fun loaded(store: Caching) = FullFlight(store, MemoryKeyValue()) {}.also {
        it.start()
        it.refresh()
        assertEquals("the price is loaded", "$4.99", it.price)
        assertEquals("by one query", 1, store.queries)
    }

    @Test
    fun `a buy that could not open the sheet asks for the product again so the next one opens`() {
        val store = Caching(failLate = false)
        val ff = loaded(store)
        assertTrue("control: fresh details open the sheet", ff.buy())

        store.goStale()
        assertFalse("out-of-date details: the sheet can't open", ff.buy())
        assertEquals(OneTimeProduct.UNAVAILABLE, ff.note)
        // Back to the game and in again: a resume, then the paywall opening.
        ff.refresh()
        ff.loadPrice()
        val second = ff.buy()
        assertEquals("the second buy reached the store", 3, store.launches)
        assertTrue("the second buy still fails; queryPrice calls=${store.queries}", second)
    }

    @Test
    fun `a buy that failed through the purchase listener asks for the product again`() {
        val store = Caching(failLate = true)
        val ff = loaded(store)
        store.goStale()
        ff.buy()
        assertEquals("the failure was heard and checked", OneTimeProduct.NOT_THROUGH, ff.note)
        ff.loadPrice()
        ff.buy()
        assertEquals("the second buy reached the store", 2, store.launches)
        assertEquals("the second buy failed too; queryPrice calls=${store.queries}", null, ff.note)
    }

    @Test
    fun `no answer after a failed buy keeps the price and asks again next time`() {
        val store = Caching(failLate = false)
        val ff = loaded(store)
        store.goStale()
        store.offline = true
        assertFalse(ff.buy())
        assertEquals("asked once more", 2, store.queries)
        assertEquals("BUY stays on", "$4.99", ff.price)
        store.offline = false
        ff.loadPrice()
        assertEquals(3, store.queries)
        assertTrue(ff.buy())
        ff.refresh()
        assertEquals("answered: a resume doesn't ask again", 3, store.queries)
    }
}
