package com.jaypetez.byrdman.billing

/**
 * One [Store], several products. A store has a single listener, so the router is that listener
 * and gives each product its own view of the store ([forProduct]). Purchase updates are handed on:
 *
 * - An update that reports purchases ([StoreAnswer.OK]) goes only to the products that appear in
 *   it. A product that isn't in it hears nothing, so an update about one product never voids a
 *   check another has out, and buying one never touches another.
 * - An answer with no purchases (an OK with an empty list, cancelled, already owned, failed) can
 *   only be about the purchase sheet that is open, so it goes to that product ([buying]) alone, and
 *   nowhere when no sheet is open.
 *
 * [buying] is set while a product's sheet is open: from a [Store.launchPurchase] that opened, until
 * an answer about that product arrives. A launch that didn't open leaves it unset.
 *
 * Everything else (prices, checks, acknowledges) goes straight to the store.
 */
class StoreRouter(private val store: Store) : Store.Listener {
    private val listeners = LinkedHashMap<String, Store.Listener>()
    private var connected = false

    /** The product whose purchase sheet is open (waiting for its answer), or null. */
    var buying: String? = null
        private set

    /** The store as product [productId] sees it: its listener is registered under that id. */
    fun forProduct(productId: String): Store = object : Store by store {
        override fun connect(listener: Store.Listener) {
            listeners[productId] = listener
            if (!connected) {
                connected = true
                store.connect(this@StoreRouter)
            }
        }

        override fun launchPurchase(productId: String): Boolean {
            // Set first: a store may answer inside the call (the fake does).
            buying = productId
            val opened = store.launchPurchase(productId)
            if (!opened && buying == productId) buying = null
            return opened
        }

        /** Only this product stops listening; the store itself is ended by its owner (the activity). */
        override fun end() {
            listeners.remove(productId)
        }
    }

    override fun onPurchasesUpdated(answer: StoreAnswer, purchases: List<StorePurchase>) {
        val to = if (answer == StoreAnswer.OK && purchases.isNotEmpty()) {
            purchases.map { it.productId }.distinct()
        } else {
            listOfNotNull(buying)
        }
        // The open sheet has had its answer.
        if (buying in to) buying = null
        for (id in to) listeners[id]?.onPurchasesUpdated(answer, purchases)
    }
}
