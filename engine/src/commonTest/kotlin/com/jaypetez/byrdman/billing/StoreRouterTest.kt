package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** The router that shares one store between products: who hears which purchase update. */
class StoreRouterTest {
    private val ff = FullFlight.PRODUCT_ID
    private val sp = SupporterPack.PRODUCT_ID

    /** A store that records what it is asked, and lets the test send its listener anything. */
    private class Recording : Store {
        var listener: Store.Listener? = null
        var connects = 0
        var opens = true
        val launched = ArrayList<String>()
        override fun connect(listener: Store.Listener) {
            connects++
            this.listener = listener
        }
        override fun queryPrice(productId: String, done: (String?) -> Unit) = done(null)
        override fun launchPurchase(productId: String): Boolean {
            launched += productId
            return opens
        }
        override fun queryPurchases(done: (List<StorePurchase>?) -> Unit) = done(emptyList())
        override fun acknowledge(token: String, done: (Boolean) -> Unit) = done(true)
        override fun end() {}
        fun send(answer: StoreAnswer, vararg ids: String) =
            listener!!.onPurchasesUpdated(answer, ids.map { StorePurchase(it, "t-$it", PurchaseState.PURCHASED, true) })
    }

    /** A product's listener that writes down what it heard. */
    private class Heard : Store.Listener {
        val answers = ArrayList<String>()
        override fun onPurchasesUpdated(answer: StoreAnswer, purchases: List<StorePurchase>) {
            answers += "$answer${purchases.map { it.productId }}"
        }
    }

    private val store = Recording()
    private val router = StoreRouter(store)
    private val heardFf = Heard()
    private val heardSp = Heard()

    private fun connectBoth() {
        router.forProduct(ff).connect(heardFf)
        router.forProduct(sp).connect(heardSp)
    }

    @Test
    fun `two products connect the one store once through the router`() {
        connectBoth()
        assertEquals(1, store.connects)
        assertTrue(store.listener === router)
    }

    @Test
    fun `an update with purchases goes only to the products in it - never to a stale buyer`() {
        connectBoth()
        // Full Flight was bought earlier: its sheet answered, so nothing is open now.
        router.forProduct(ff).launchPurchase(ff)
        store.send(StoreAnswer.OK, ff)
        assertNull(router.buying)
        // A pending Supporter Pack payment clears later.
        store.send(StoreAnswer.OK, sp)
        assertEquals(listOf("OK[$ff]"), heardFf.answers)
        assertEquals(listOf("OK[$sp]"), heardSp.answers)
    }

    @Test
    fun `an update about another product doesn't reach the product whose sheet is open`() {
        connectBoth()
        router.forProduct(ff).launchPurchase(ff)
        store.send(StoreAnswer.OK, sp)
        assertEquals(emptyList<String>(), heardFf.answers)
        assertEquals("still open for its own answer", ff, router.buying)
    }

    @Test
    fun `answers without purchases go to the open sheet only then nowhere`() {
        connectBoth()
        router.forProduct(sp).launchPurchase(sp)
        store.send(StoreAnswer.CANCELLED)
        assertEquals(listOf("CANCELLED[]"), heardSp.answers)
        assertEquals(emptyList<String>(), heardFf.answers)
        assertNull(router.buying)
        store.send(StoreAnswer.FAILED)
        assertEquals("no sheet open: nobody", 1, heardSp.answers.size + heardFf.answers.size)
    }

    @Test
    fun `a sheet that didn't open leaves nothing to answer to`() {
        connectBoth()
        router.forProduct(ff).launchPurchase(ff)
        store.send(StoreAnswer.OK, ff)
        store.opens = false
        router.forProduct(sp).launchPurchase(sp)
        assertNull(router.buying)
        store.send(StoreAnswer.ALREADY_OWNED)
        store.send(StoreAnswer.FAILED)
        assertEquals(listOf("OK[$ff]"), heardFf.answers)
        assertEquals(emptyList<String>(), heardSp.answers)
    }

    @Test
    fun `an empty OK is about the open sheet`() {
        connectBoth()
        router.forProduct(sp).launchPurchase(sp)
        store.send(StoreAnswer.OK)
        assertEquals(listOf("OK[]"), heardSp.answers)
        assertEquals(emptyList<String>(), heardFf.answers)
    }

    @Test
    fun `one product ending leaves the other listening`() {
        connectBoth()
        router.forProduct(ff).end()
        store.send(StoreAnswer.OK, ff, sp)
        assertEquals(emptyList<String>(), heardFf.answers)
        assertEquals(listOf("OK[$ff, $sp]"), heardSp.answers)
    }
}
