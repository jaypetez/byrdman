package com.jaypetez.byrdman.billing

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * The unlocks' saved form (issue #29, R3: the pure billing moves to `:engine` and must keep reading
 * and writing the same files). Each product keeps a few keys in its own SharedPreferences file;
 * these pin the file names, the key names and the values written, and check that files as the Play
 * builds (1.0.0 and 1.0.1, the same here) wrote them load unchanged. No `java.*`.
 */
class BillingPrefsGoldenTest {

    @Test
    fun `product ids files and keys are as before`() {
        assertEquals("full_flight", FullFlight.PRODUCT_ID)
        assertEquals("full_flight", FullFlight.PREFS)
        assertEquals("full_flight", FullFlight.INFO.prefs)
        assertEquals("supporter_pack", SupporterPack.PRODUCT_ID)
        assertEquals("supporter_pack", SupporterPack.PREFS)
        assertEquals("supporter_pack", SupporterPack.INFO.prefs)
        assertEquals("owned", OneTimeProduct.KEY_OWNED)
        assertEquals("pending", OneTimeProduct.KEY_PENDING)
        assertEquals("misses", OneTimeProduct.KEY_MISSES)
        assertEquals("lapsed", OneTimeProduct.KEY_LAPSED)
        assertEquals("added by #22", "missAt", OneTimeProduct.KEY_MISS_AT)
        assertEquals("installId", FullFlight.KEY_STALE_INSTALL_ID)
    }

    private val play = FakeStore(MemoryKeyValue()).also { it.unlockAll = false }

    @Test
    fun `a purchase writes exactly the keys it wrote before`() {
        val kv = MemoryKeyValue()
        val ff = FullFlight(play, kv).also { it.start() }
        ff.refresh()
        assertTrue(ff.buy())
        assertEquals(Entitlement.OWNED, ff.state)
        assertEquals(mapOf<String, Any>("owned" to true, "pending" to false), kv.map)
    }

    @Test
    fun `a pending purchase writes exactly the keys it wrote before`() {
        val kv = MemoryKeyValue()
        play.buyMode = FakeStore.BuyMode.PENDING
        val ff = FullFlight(play, kv).also { it.start() }
        ff.refresh()
        assertTrue(ff.buy())
        assertEquals(Entitlement.PENDING, ff.state)
        assertEquals(mapOf<String, Any>("owned" to false, "pending" to true), kv.map)
    }

    @Test
    fun `unlock files written by the Play builds load unchanged`() {
        // Owned, before the store has answered (offline at launch): the unlock holds.
        val owned = MemoryKeyValue().apply { map += mapOf("owned" to true, "pending" to false, "misses" to "2") }
        val ff = FullFlight(play, owned)
        assertEquals(Entitlement.OWNED, ff.state)
        assertTrue(ff.unlocked)
        assertEquals(2, ff.misses)
        assertFalse(ff.lapsed)

        val pending = MemoryKeyValue().apply { map += mapOf("owned" to false, "pending" to true) }
        assertEquals(Entitlement.PENDING, FullFlight(play, pending).state)

        val lapsed = MemoryKeyValue().apply { map += mapOf("owned" to false, "pending" to false, "lapsed" to true) }
        val l = FullFlight(play, lapsed)
        assertEquals(Entitlement.NONE, l.state)
        assertTrue(l.lapsed)

        val supporter = MemoryKeyValue().apply { map += mapOf("owned" to true, "pending" to false) }
        assertEquals(Entitlement.OWNED, SupporterPack(play, supporter).state)

        // A file from before #123 still holding the per-install id: it is deleted, the rest kept.
        val stale = MemoryKeyValue().apply { map += mapOf("owned" to true, "installId" to "0f1e2d3c") }
        assertEquals(Entitlement.OWNED, FullFlight(play, stale).state)
        assertEquals(mapOf<String, Any>("owned" to true), stale.map)
    }

    @Test
    fun `a Play build's file with misses and no miss time saves the time first and counts nothing then - 22`() {
        var now = 1_800_000_000_000L
        // Written by 1.0.x: one miss counted, no "missAt" (it did not exist).
        val kv = MemoryKeyValue().apply { map += mapOf("owned" to true, "pending" to false, "misses" to "1") }
        FullFlight(play, kv, { now }).also { it.start() }.refresh()
        assertEquals("the first empty answer after the update only saves the time", 1, FullFlight(play, kv).misses)
        assertEquals(mapOf<String, Any>("owned" to true, "pending" to false, "misses" to "1", "missAt" to now.toString()), kv.map)
        // A re-made activity a minute later: not counted.
        now += 60_000
        FullFlight(play, kv, { now }).also { it.start() }.refresh()
        assertEquals(1, FullFlight(play, kv).misses)
        // Twelve hours after the update's first check: counted.
        now += OneTimeProduct.MISS_GAP_MS - 60_000
        val later = FullFlight(play, kv, { now }).also { it.start() }
        later.refresh()
        assertEquals(Entitlement.OWNED, later.state)
        assertEquals(mapOf<String, Any>("owned" to true, "pending" to false, "misses" to "2", "missAt" to now.toString()), kv.map)
    }

    @Test
    fun `an owner the per-screen bug left two misses from keeps the unlock right after the update - 22 review`() {
        var now = 1_800_000_000_000L
        // Back-and-reopen on 1.0.x (Android 8-11) left two misses; Play still answers empty.
        val kv = MemoryKeyValue().apply { map += mapOf("owned" to true, "pending" to false, "misses" to "2") }
        repeat(OneTimeProduct.MISSES_TO_CLEAR) {
            FullFlight(play, kv, { now }).also { it.start() }.refresh()
            now += 60_000
        }
        val ff = FullFlight(play, kv, { now })
        assertEquals("never cleared on the first launches after updating", Entitlement.OWNED, ff.state)
        assertTrue(ff.unlocked)
        assertEquals(2, ff.misses)
        assertFalse(ff.lapsed)
    }
}
