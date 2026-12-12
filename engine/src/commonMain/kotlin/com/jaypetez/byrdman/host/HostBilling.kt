package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.billing.FullFlight
import com.jaypetez.byrdman.billing.KeyValue
import com.jaypetez.byrdman.billing.OneTimeProduct
import com.jaypetez.byrdman.billing.Store

/**
 * Full Flight for a shell that has a store (#35: StoreKit on iOS), wired as Android's MainActivity
 * wires it to Play: the stored unlock is trusted until the store answers; [start] at launch connects
 * (StoreKit's update listener starts there) and checks; [resumed] checks again every time the app
 * comes back; the menus' requests ("buy", "set:restore", "paywall") go to [fullFlight]. Every change
 * reaches the menus at once. The Supporter Pack is off sale (#132) and has no store of its own here.
 *
 * The buy request only ever comes from the paywall, which only opens past the grown-up check (#32):
 * the menus decide that, as on Android, and this only carries the request on.
 */
class HostBilling(
    store: Store,
    /** Full Flight's stored unlock, never backed up (iOS: a file marked isExcludedFromBackup). */
    saved: KeyValue,
    private val host: GameHost,
    /** The wall clock in milliseconds: spaces out the empty answers that clear an unlock (#22). */
    now: () -> Long = OneTimeProduct.DEFAULT_NOW,
) {
    val fullFlight = FullFlight(store, saved, now) { show(it) }

    init {
        // Until the store answers, the stored unlock is trusted (offline play keeps it), and a lapsed
        // unlock's note shows from the start of the session (#218).
        show(fullFlight)
        host.onBilling = ::request
    }

    private fun show(ff: FullFlight) {
        host.menu.setFullFlight(ff.unlocked, ff.state, ff.price, ff.note, checked = ff.verified, lapsed = ff.lapsed)
    }

    /** A request from the menus ([GameHost.onBilling]). Anything else (debug rows) has no store here. */
    fun request(id: String) {
        when (id) {
            "buy" -> fullFlight.buy()
            "set:restore" -> fullFlight.restore()
            "paywall" -> fullFlight.loadPrice()
        }
    }

    /** At launch: connect to the store (purchase updates are heard from now on), then check. */
    fun start() {
        fullFlight.start()
        fullFlight.refresh()
    }

    /** Back in the foreground: ask the store again (a refund or revoke clears the unlock; no answer keeps it). */
    fun resumed() = fullFlight.refresh()
}
