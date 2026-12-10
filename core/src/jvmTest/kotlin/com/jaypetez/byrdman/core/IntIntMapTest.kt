package com.jaypetez.byrdman.core

import java.util.TreeMap
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/** The crumbling tiles' map: it behaves, and prints, exactly like the sorted boxed map it replaced. */
class IntIntMapTest {
    @Test
    fun `it reads, writes and prints like a sorted map`() {
        val m = IntIntMap()
        val ref = TreeMap<Int, Int>()
        val r = Random(24)
        assertEquals(ref.toString(), m.toString())
        repeat(5000) {
            val k = r.nextInt(-50, 3000)
            when (r.nextInt(10)) {
                0 -> { m.clear(); ref.clear() }
                in 1..5 -> { val v = r.nextInt(0, 100_000); m[k] = v; ref[k] = v }
                else -> assertEquals(ref[k] ?: -1, m.get(k, -1), "get $k")
            }
            assertEquals(ref.size, m.size)
            assertEquals(ref.toString(), m.toString())
        }
        // A copy is its own: changing it leaves the original as it was.
        val c = IntIntMap()
        c.copyFrom(m)
        val before = m.toString()
        c[999_999] = 1
        assertEquals(before, m.toString())
        assertEquals(1, c.get(999_999, -1))
    }

    @Test
    fun `a crumbling bridge's fingerprint reads as before`() {
        // A game that crumbles tiles prints them as `crumble={key=tick, ...}`, sorted by key.
        val g = Game.fromRows("................", "####~~~~~~~~####", "####........####").also { it.step(Input.JUMP); it.step(Input.NONE) }
        repeat(90) { g.step(Input.NONE) }
        val crumble = Regex("crumble=\\{([^}]*)\\}").find(g.fingerprint())!!.groupValues[1]
        val keys = crumble.split(", ").map { it.substringBefore('=').toInt() }
        assertEquals(8, keys.size, crumble)
        assertEquals(keys.sorted(), keys)
        assertEquals((4..11).map { it * Config.VIEW_ROWS + 1 }, keys)
    }
}
