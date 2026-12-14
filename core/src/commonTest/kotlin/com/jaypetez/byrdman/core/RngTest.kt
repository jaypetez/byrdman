package com.jaypetez.byrdman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** [Rng]: the one random source of the sim. Every seeded level, replay and ghost depends on its exact numbers. */
class RngTest {
    @Test
    fun `it is SplitMix64 and gives the reference numbers`() {
        // Seed 0's first three outputs in Vigna's splitmix64.c: a change to the generator breaks every seed.
        val r = Rng(0)
        assertEquals(-0x1ddf57c684e23251L, r.nextLong()) // 0xE220A8397B1DCDAF
        assertEquals(0x6E789E6AA1B965F4L, r.nextLong())
        assertEquals(0x06C45D188009454FL, r.nextLong())
        assertEquals(3 * -0x61c8864680b583ebL, r.state, "the state is the seed plus one golden-ratio step a draw")
    }

    @Test
    fun `a copy of the state plays out the same numbers`() {
        // The autopilot clones the game by copying this one Long: the clone must see the same future.
        val a = Rng(42)
        repeat(17) { a.nextLong() }
        val b = Rng(a.state)
        repeat(100) { assertEquals(a.nextLong(), b.nextLong()) }
        assertEquals(a.state, b.state)
    }

    @Test
    fun `floats, ints, ranges and chances stay in bounds`() {
        val r = Rng(7)
        var sawLow = false
        var sawHigh = false
        repeat(20_000) {
            val f = r.nextFloat()
            assertTrue(f >= 0f && f < 1f, "nextFloat $f")
            val n = r.nextInt(5)
            assertTrue(n in 0 until 5, "nextInt $n")
            val x = r.range(-3f, 2f)
            assertTrue(x >= -3f && x < 2f, "range $x")
            if (x < -2.5f) sawLow = true
            if (x > 1.5f) sawHigh = true
            assertFalse(r.chance(0f), "chance 0 never happens")
            assertTrue(r.chance(1f), "chance 1 always happens")
        }
        assertTrue(sawLow && sawHigh, "range covers its whole span")
        // A chance takes exactly one draw, as nextFloat does, so it moves the sequence the same way.
        val p = Rng(9)
        val q = Rng(9)
        assertEquals(p.nextFloat() < 0.3f, q.chance(0.3f))
        assertEquals(p.state, q.state)
        assertEquals(Rng(9).let { it.range(10f, 20f) }, Rng(9).let { 10f + 10f * it.nextFloat() })
    }
}
