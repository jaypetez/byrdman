package com.jaypetez.byrdman.billing

/**
 * The Supporter Pack (batch 36): two skins, two hats and a thank-you line in the credits. Looks
 * only: nothing in it reaches `:core`, so owning it never changes how a run plays. A
 * [OneTimeProduct] in its own preferences file `supporter_pack.xml` (left out of backup like
 * Full Flight's). A debug build's unlock-everything switch does not grant it: only a purchase does.
 */
class SupporterPack(
    store: Store,
    saved: KeyValue,
    /** Sold now ([ON_SALE]; tests of the dormant screen pass true). */
    onSale: Boolean = ON_SALE,
    /** The wall clock in milliseconds (see [OneTimeProduct]): spaces out counted misses (#22). */
    now: () -> Long = OneTimeProduct.DEFAULT_NOW,
    /** Called (main thread) whenever [state], [price], [note] or [owned] may have changed. */
    private val onChange: (SupporterPack) -> Unit = {},
) : OneTimeProduct(INFO, store, saved, onSale, now) {
    /** Its skins, hats and credits line are the player's. */
    val owned get() = state == Entitlement.OWNED

    override fun changed() = onChange(this)

    companion object {
        /**
         * Off sale for 1.0 (owner decision 2026-12-01, #132): the Support screen and its Settings row
         * are hidden, the price is never asked for and the purchase sheet never opens. A past owner's
         * entitlement is still checked and kept (its looks and credits line). The code stays dormant.
         */
        const val ON_SALE = false

        /** The in-app product's id in Play Console (a one-time, non-consumable product, $2.99 US; permanent, never reused). */
        const val PRODUCT_ID = "supporter_pack"

        /** Its own preferences file: not `byrdman.xml`, not `full_flight.xml`, and excluded from backup. */
        const val PREFS = "supporter_pack"

        val INFO = ProductInfo(
            id = PRODUCT_ID,
            prefs = PREFS,
            name = "Supporter Pack",
            thanks = "Thank you for supporting Byrdman! Your new looks are in the shop.",
            pending = "Payment pending. The Supporter Pack arrives when it goes through.",
            offlineLine = { b -> "Couldn't reach ${b.store}. Your Supporter Pack is kept; try again online." },
            notFoundLine = { b -> "The supporter looks weren't found on this ${b.account}." },
            kept = "Your supporter looks are kept for now.",
        )
    }
}
