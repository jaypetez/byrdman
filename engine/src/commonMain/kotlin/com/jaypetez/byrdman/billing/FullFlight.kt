package com.jaypetez.byrdman.billing

/**
 * The Full Flight unlock (batch 35): World 3 and up (Worlds 1 and 2 are free, #130, and so is
 * World 3's first stage, #277), the ending
 * and remix (seasonal events are free, #155). A
 * [OneTimeProduct] (how it is stored, re-checked, acknowledged and cleared is there), in its own
 * preferences file `full_flight.xml`, plus a debug build's unlock-everything switch ([unlocked]).
 */
class FullFlight(
    private val store: Store,
    saved: KeyValue,
    /** The wall clock in milliseconds (see [OneTimeProduct]): spaces out counted misses (#22). */
    now: () -> Long = OneTimeProduct.DEFAULT_NOW,
    /** Called (main thread) whenever [state], [price], [note] or [unlocked] may have changed. */
    private val onChange: (FullFlight) -> Unit = {},
) : OneTimeProduct(INFO, store, saved, now = now) {
    /** Everything Full Flight opens is open: owned, or a debug build's unlock-everything switch. */
    val unlocked get() = state == Entitlement.OWNED || store.unlocksEverything

    override fun changed() = onChange(this)

    init {
        // Builds before issue #123 kept a random per-install id here and sent it, hashed, with each
        // purchase. Nothing sends or reads it now: delete it so no stored identifier is left behind.
        if (saved.getString(KEY_STALE_INSTALL_ID) != null) saved.putString(KEY_STALE_INSTALL_ID, null)
    }

    companion object {
        /** The in-app product's id in Play Console (a one-time, non-consumable product). */
        const val PRODUCT_ID = "full_flight"

        /** The preferences file the unlock lives in: not `byrdman.xml`, and excluded from backup. */
        const val PREFS = "full_flight"

        const val KEY_OWNED = OneTimeProduct.KEY_OWNED
        const val KEY_PENDING = OneTimeProduct.KEY_PENDING
        const val KEY_MISSES = OneTimeProduct.KEY_MISSES
        const val KEY_LAPSED = OneTimeProduct.KEY_LAPSED

        /** In full_flight.xml before issue #123: the per-install id. Deleted on the next launch. */
        const val KEY_STALE_INSTALL_ID = "installId"

        /** Empty answers in a row, in separate sessions, before an owned unlock is cleared. */
        const val MISSES_TO_CLEAR = OneTimeProduct.MISSES_TO_CLEAR

        /**
         * Neutral: an empty answer may only mean another account, or the store signed out. It names the
         * worlds, not the product: Settings shows it to a lapsed player before the grown-up check (#32).
         * The account is the store's ([StoreBrand]): Google on Android, Apple on iOS (#35).
         */
        val NOT_FOUND get() = notFound(StoreBrand.current)

        private fun notFound(b: StoreBrand) = "The extra worlds weren't found on this ${b.account}."

        val INFO = ProductInfo(
            id = PRODUCT_ID,
            prefs = PREFS,
            name = "Full Flight",
            thanks = "Thank you! Full Flight is unlocked.",
            pending = "Payment pending. Full Flight unlocks when it goes through.",
            offlineLine = { b -> "Couldn't reach ${b.store}. Your unlock is kept; try again online." },
            notFoundLine = ::notFound,
            kept = "The extra worlds are kept for now.",
        )
    }
}
