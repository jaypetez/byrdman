package com.jaypetez.byrdman.core

import java.lang.management.ManagementFactory
import java.util.TreeMap
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

/**
 * The rocks' map (#23): it behaves, and prints, exactly like the sorted boxed map it replaced, and
 * the per-frame readers of rocks, dives, rolls and bells box nothing for entity ids over 127.
 */
class IntObjMapTest {
    private data class Thing(var n: Int)

    @Test
    fun `it reads, writes and prints like a sorted map`() {
        val m = IntObjMap<Thing>()
        val ref = TreeMap<Int, Thing>()
        val r = Random(23)
        repeat(5000) {
            val k = r.nextInt(-50, 3000)
            when (r.nextInt(10)) {
                0 -> { m.clear(); ref.clear() }
                in 1..5 -> { val v = Thing(r.nextInt(100_000)); m[k] = v; ref[k] = v }
                else -> assertEquals(ref[k], m[k], "get $k")
            }
            assertEquals(ref.size, m.size)
            assertEquals(ref.toString(), m.toString())
            // The fingerprint printed the boxed map with sortedText: the same text.
            assertEquals(ref.sortedText(), m.toString())
        }
        // A copy holds copies: changing one leaves the original as it was.
        m[7] = Thing(1)
        val c = IntObjMap<Thing>()
        c.copyFrom(m) { it.copy() }
        assertEquals(m.toString(), c.toString())
        assertNotSame(m[7], c[7])
        c[7]!!.n = 2
        assertEquals(1, m[7]!!.n)
    }

    @Test
    fun `reading a rock, a dive, a roll or a bell for an entity id over 127 allocates nothing - 23`() {
        // 130 coins come first, so the rock, the tumbleweed, the diver and the bell have ids over 127.
        val coins = "o".repeat(130)
        val g = Game.fromRows(".".repeat(130) + "..d.", coins + "RO.\"", "#".repeat(134))
        val things = g.level.entities.filter { it.kind == EntityKind.ROCK || it.kind == EntityKind.TUMBLEWEED || it.kind == EntityKind.DIVER || it.kind == EntityKind.BELL }
        assertEquals(4, things.size)
        assertTrue(things.all { it.id > 127 }, things.map { it.id }.toString())
        val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val me = Thread.currentThread().id
        var sink = 0f
        fun read() {
            for (i in things.indices) { val e = things[i]; when (e.kind) {
                EntityKind.ROCK -> if (g.rock(e) != null) sink += 1f
                EntityKind.BELL -> if (g.bellResting(e.id)) sink += 1f
                EntityKind.TUMBLEWEED -> { sink += g.rollStartTick(e); if (g.tumbleGone(e)) sink += 1f }
                else -> sink += g.enemyCenterY(e)
            } }
        }
        repeat(20_000) { read() } // warm up, so class loading and the JIT are done
        val before = bean.getThreadAllocatedBytes(me)
        repeat(10_000) { read() }
        val used = bean.getThreadAllocatedBytes(me) - before
        assertEquals(0L, used, "bytes allocated over 10000 reads (sink $sink)")
    }
}
