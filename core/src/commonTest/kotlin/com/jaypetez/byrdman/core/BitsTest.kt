package com.jaypetez.byrdman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** [Bits] and [SortedFloats] print as java.util.BitSet and TreeSet did (#28): the fingerprint prints them. */
class BitsTest {
    @Test
    fun `bits print like a BitSet`() {
        val b = Bits()
        assertEquals("{}", b.toString())
        b.set(9); b.set(1); b.set(5); b.set(200)
        assertEquals("{1, 5, 9, 200}", b.toString())
        assertTrue(b[200]); assertFalse(b[201]); assertFalse(b[100_000])
        b.clear(5); b.clear(100_000)
        assertEquals(listOf(1, 9, 200), b.toList())
        val c = Bits().apply { set(3); set(64) }
        c.or(b)
        assertEquals("{1, 3, 9, 64, 200}", c.toString())
        c.clear()
        assertEquals("{}", c.toString())
    }

    @Test
    fun `sorted floats print like a TreeSet`() {
        val s = SortedFloats()
        assertEquals("[]", s.toString())
        s += 300.5f; s += 12f; s += 300.5f; s += -0f; s += 0f
        assertEquals("[-0.0, 0.0, 12.0, 300.5]", s.toString())
        assertTrue(12f in s); assertFalse(13f in s)
        val t = SortedFloats().apply { this += 1f }
        t += s
        assertEquals("[-0.0, 0.0, 1.0, 12.0, 300.5]", t.toString())
        t.clear()
        assertFalse(t.isNotEmpty())
    }

    @Test
    fun `maps print sorted like toSortedMap`() {
        assertEquals("{}", emptyMap<Int, Int>().sortedText())
        assertEquals("{-1=x, 2=y, 10=z}", hashMapOf(10 to "z", -1 to "x", 2 to "y").sortedText())
    }
}
