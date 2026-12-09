package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.SettingRow

/**
 * The Settings "debug" tab of a debug build: switches for the [FakeStore], to try the locked game,
 * a purchase, a pending payment, a refund and being offline without Google Play. Release builds
 * never make a [FakeStore], so they never show this tab.
 */
object FakeStoreRows {
    val ROWS = listOf("debugUnlockAll", "debugBuyMode", "debugSettle", "debugRefund", "debugOnline").map { id ->
        SettingRow(id, Menu.DEBUG_TAB, { id }) { it }
    }

    fun label(store: FakeStore, id: String): String? = when (id) {
        "debugUnlockAll" -> "DEBUG UNLOCK ALL: ${if (store.unlockAll) "ON" else "OFF (LIKE A RELEASE BUILD)"}"
        "debugBuyMode" -> "FAKE PURCHASE ${store.buyMode.label}"
        "debugSettle" -> if (FakeStore.PRICES.keys.any { store.held(it) == PurchaseState.PENDING }) "FAKE: THE PENDING PAYMENT GOES THROUGH" else "FAKE: NO PENDING PAYMENT"
        "debugRefund" -> if (FakeStore.PRICES.keys.any { store.held(it) != null }) "FAKE: REFUND EVERY PURCHASE" else "FAKE: NOTHING TO REFUND"
        "debugOnline" -> "FAKE GOOGLE PLAY: ${if (store.online) "ONLINE" else "OFFLINE"}"
        else -> null
    }

    /** A tap on debug row "set:<id>": changes the fake, then lets [products] see it as they would on resume. */
    fun press(store: FakeStore, id: String, vararg products: OneTimeProduct) {
        when (id.removePrefix("set:")) {
            "debugUnlockAll" -> store.unlockAll = !store.unlockAll
            "debugBuyMode" -> store.buyMode = FakeStore.BuyMode.entries[(store.buyMode.ordinal + 1) % FakeStore.BuyMode.entries.size]
            "debugSettle" -> {
                // Play tells the app itself when a pending payment completes.
                store.settlePending()
                return
            }
            // Full Flight and the Supporter Pack alike (the tab has no room for a row each).
            "debugRefund" -> FakeStore.PRICES.keys.forEach(store::refund)
            "debugOnline" -> store.online = !store.online
            else -> return
        }
        for (p in products) p.refresh()
    }
}
