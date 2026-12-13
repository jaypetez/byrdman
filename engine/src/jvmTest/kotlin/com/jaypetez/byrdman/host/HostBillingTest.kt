package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.billing.FakeStore
import com.jaypetez.byrdman.billing.FullFlight
import com.jaypetez.byrdman.billing.KeyValue
import com.jaypetez.byrdman.billing.MemoryKeyValue
import com.jaypetez.byrdman.billing.PurchaseState
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.ui.ParentGate
import com.jaypetez.byrdman.ui.Screen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Full Flight in the iOS app's host (#35), wired as IosGame wires it, against the fake store: the
 * stored unlock is shown until the store answers, launch connects and checks, every resume checks
 * again, and BUY only reaches the store from the paywall, past the grown-up check.
 */
class HostBillingTest {
    private class Mem : KeyValue {
        val map = HashMap<String, Any>()
        override fun getBoolean(key: String, default: Boolean) = map[key] as? Boolean ?: default
        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
        override fun getString(key: String) = map[key] as? String
        override fun putString(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
        override fun flush() = true
    }

    private val unlock = MemoryKeyValue()
    private val store = FakeStore(MemoryKeyValue()).also { it.unlockAll = false }
    private val clock = 1_800_000_000_000L

    /** The app's launch: the host from its saves (World 2's boss beaten), then the store wired in. */
    private fun launch(): Pair<GameHost, HostBilling> {
        val main = Mem()
        val h = HostSetup.create(JvmImages, HostSaves(main, Mem(), unlock) { 0L }, nanoTime = { 0L })
        for (s in Content.default.stages) {
            h.menu.progress.record(StageResult(s.id, 1000, 40, 0, 3, 1, 0, 0))
            if (s.id == "2-5") break
        }
        h.layout(2556, 1179, 3f)
        return h to HostBilling(store, unlock, h) { clock }.also { it.start() }
    }

    @Test
    fun launchConnectsAndChecksAndEveryResumeChecksAgain() {
        val (_, billing) = launch()
        assertEquals(1, store.queries, "one check at launch")
        billing.resumed()
        billing.resumed()
        assertEquals(3, store.queries, "one more per resume")
    }

    @Test
    fun theStoredUnlockShowsBeforeTheStoreAnswersAndAnEmptyAnswerKeepsIt() {
        unlock.putBoolean(FullFlight.KEY_OWNED, true)
        store.online = false
        val (h, billing) = launch()
        assertTrue(h.menu.fullFlight, "offline: the stored unlock is trusted")
        store.online = true
        billing.resumed()
        assertTrue(h.menu.fullFlight, "one empty answer proves little (another account, signed out)")
    }

    @Test
    fun buyReachesTheStoreOnlyFromThePaywallPastTheGrownUpCheck() {
        val (h, billing) = launch()
        h.pressId("play")
        h.pressId("stage:3-2")
        val gate = h.menu.screen as? Screen.ParentGate
        assertTrue(gate != null, "a locked world asks a grown-up first: ${h.menu.screen}")
        assertNull(store.held, "nothing bought before the check")
        for (ch in gate!!.question.answer.toString()) h.pressId(ParentGate.id(ch.toString()))
        h.pressId(ParentGate.id(ParentGate.OK))
        assertTrue(h.menu.screen is Screen.Paywall, "past the check: the paywall, ${h.menu.screen}")
        assertEquals(FakeStore.PRICE, h.menu.price, "the price is the store's")
        h.pressId("buy")
        assertEquals(PurchaseState.PURCHASED, store.held)
        assertEquals(Entitlement.OWNED, billing.fullFlight.state)
        assertTrue(h.menu.fullFlight, "the menus unlock at once")
        assertTrue(unlock.getBoolean(FullFlight.KEY_OWNED, false), "stored in the unlock file")
        assertTrue(store.acknowledged, "acknowledged (StoreKit: finished)")
        assertFalse(h.menu.screen is Screen.Paywall, "the paywall closes once it is bought")
    }

    @Test
    fun aLapseStoredBeforeTheLastSaveRetiresThePaidWorldsMissionOnceTheStoreSaysNotOwned() {
        // Issue #19: last session the store confirmed the lapse (full_flight.xml: not owned, lapsed),
        // but the process died before progress was saved again, so the save still deals World 5's mission.
        val seq = 28
        assertEquals(5, com.jaypetez.byrdman.ui.Goals.POOL[seq].world, "index 28 is World 5's mission")
        unlock.putBoolean(com.jaypetez.byrdman.billing.OneTimeProduct.KEY_LAPSED, true)
        val main = Mem().apply {
            putString(HostSetup.KEY_PROGRESS, "v=14;pool=${com.jaypetez.byrdman.ui.Goals.POOL.size};m0=$seq;mp0=1;m1=0;m2=1;mseq=3")
        }
        store.online = false
        val h = HostSetup.create(JvmImages, HostSaves(main, Mem(), unlock) { 0L }, nanoTime = { 0L })
        val billing = HostBilling(store, unlock, h) { clock }.also { it.start() }
        assertEquals(seq, h.menu.progress.goals.missions[0].seq, "offline: nothing confirmed, the mission stays")
        // Online: the store checks and says not owned. This phone confirmed the lapse before, so the
        // mission can't be played and gives way now, not at the next daily swap.
        store.online = true
        billing.resumed()
        assertTrue(billing.fullFlight.verified, "the store answered")
        assertEquals(Entitlement.NONE, billing.fullFlight.state)
        assertTrue(h.menu.progress.goals.missions.none { it.def.needsFullFlight }, "retired: ${h.menu.progress.goals.missions}")
    }

    @Test
    fun restoreFromTheMenusRunsTheStoresRestore() {
        val (h, billing) = launch()
        val before = store.queries
        billing.request("set:restore")
        assertEquals(before + 1, store.queries)
        assertEquals(FullFlight.NOT_FOUND, billing.fullFlight.note)
        assertEquals(Entitlement.NONE, h.menu.purchase)
    }
}
