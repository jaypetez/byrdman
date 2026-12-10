package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.TimeOfDay
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNotSame
import com.jaypetez.byrdman.testing.assertSame
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

class BackdropCacheTest {
    private class Thing(val key: BackdropCache.Key)

    @Test
    fun keyedBySetHeightAndTime() {
        val released = ArrayList<Thing>()
        val cache = BackdropCache(capacity = 2, build = ::Thing, release = { released += it })
        val a = cache.get("lakeside", 1080, TimeOfDay.NOON)
        assertEquals(BackdropCache.Key("lakeside", 1080, TimeOfDay.NOON), a.key)
        // The same key: the same thing, nothing built.
        repeat(50) { assertSame(a, cache.get("lakeside", 1080, TimeOfDay.NOON)) }
        assertEquals(1, cache.builds)
        // Any part of the key changing builds anew.
        val night = cache.get("lakeside", 1080, TimeOfDay.NIGHT)
        assertNotSame(a, night)
        assertEquals(2, cache.builds)
        assertSame(a, cache.get("lakeside", 1080, TimeOfDay.NOON))
        val tall = cache.get("lakeside", 1440, TimeOfDay.NOON)
        assertEquals(3, cache.builds)
        assertEquals(1440, tall.key.height)
        // Only two are kept: the least recent (night) went.
        assertEquals(listOf(night), released)
        assertEquals(listOf(BackdropCache.Key("lakeside", 1440, TimeOfDay.NOON), BackdropCache.Key("lakeside", 1080, TimeOfDay.NOON)), cache.held)
        val ruins = cache.get("ruins", 1440, TimeOfDay.NOON)
        assertEquals("ruins", ruins.key.set)
        assertEquals(4, cache.builds)
        assertSame(tall, cache.get("lakeside", 1440, TimeOfDay.NOON))
        assertEquals(4, cache.builds)
    }

    @Test
    fun releasesEachEvictedValueOnceAndNeverAHeldOne() {
        val released = ArrayList<Thing>()
        val cache = BackdropCache(capacity = 2, build = ::Thing, release = { released += it })
        val times = TimeOfDay.entries
        val built = ArrayList<Thing>()
        for (round in 0 until 3) for (t in times) {
            val v = cache.get("ruins", 720, t)
            if (v !in built) built += v
            // Hits on the held ones release nothing.
            val held = cache.held.size
            repeat(3) { cache.get("ruins", 720, t) }
            assertEquals(held, cache.held.size)
        }
        // Every value built except the two still held was released, exactly once.
        assertEquals(built.size - 2, released.size)
        assertEquals(released.size, released.toSet().size)
        val heldNow = cache.held.map { k -> built.last { it.key == k } }
        for (h in heldNow) assertTrue(h !in released)
    }
}
