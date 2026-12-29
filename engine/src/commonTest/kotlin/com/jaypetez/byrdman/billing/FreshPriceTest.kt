package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** #203: the purchase screen shows the store's price of now, and no BUY for a product the store stopped selling. */
class FreshPriceTest {
    /** Answers [answer] to every price query: a price, null (no answer), or "" (not sold). */
    private class Priced(var answer: String?) : Store {
        var asked = 0
        override fun connect(listener: Store.Listener) {}
        override fun queryPrice(productId: String, done: (String?) -> Unit) {
            asked++
            done(answer)
        }
        override fun launchPurchase(productId: String) = !answer.isNullOrEmpty()
        override fun queryPurchases(done: (List<StorePurchase>?) -> Unit) = done(emptyList())
        override fun acknowledge(token: String, done: (Boolean) -> Unit) = done(true)
        override fun end() {}
    }

    private fun loaded(store: Priced) = FullFlight(store, MemoryKeyValue()) {}.also {
        it.start()
        it.refresh()
        assertEquals("$4.99", it.price)
    }

    @Test
    fun `opening the purchase screen shows a price changed since`() {
        val store = Priced("$4.99")
        val ff = loaded(store)
        store.answer = "$5.99"
        ff.loadPrice()
        assertEquals("$5.99", ff.price)
    }

    @Test
    fun `a resume asks for the price only while it is unknown`() {
        val store = Priced("$4.99")
        val ff = loaded(store)
        ff.refresh()
        ff.refresh()
        assertEquals(1, store.asked)
    }

    @Test
    fun `no answer keeps the known price`() {
        val store = Priced("$4.99")
        val ff = loaded(store)
        store.answer = null
        ff.loadPrice()
        assertEquals("$4.99", ff.price)
    }

    @Test
    fun `a product the store stopped selling loses its price until it is sold again`() {
        val store = Priced("$4.99")
        val ff = loaded(store)
        store.answer = ""
        ff.loadPrice()
        assertNull("no price, so BUY is off", ff.price)
        assertFalse(ff.unlocked)
        store.answer = "$4.99"
        ff.refresh()
        assertEquals("$4.99", ff.price)
        assertTrue(ff.buy())
    }

    @Test
    fun `an owner keeps Full Flight when the store stops selling it`() {
        val saved = MemoryKeyValue().apply { putBoolean(OneTimeProduct.KEY_OWNED, true) }
        val ff = FullFlight(Priced(""), saved) {}
        ff.start()
        ff.loadPrice()
        assertTrue(ff.unlocked)
    }
}
