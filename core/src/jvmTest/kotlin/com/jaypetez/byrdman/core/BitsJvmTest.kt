package com.jaypetez.byrdman.core

import java.util.BitSet
import java.util.TreeMap
import java.util.TreeSet
import kotlin.test.Test
import kotlin.test.assertEquals

/** [Bits], [SortedFloats] and [sortedText] against the JVM classes they replace (#28), over random operations. */
class BitsJvmTest {
    @Test
    fun `random operations print the same as BitSet TreeSet and TreeMap`() {
        val r = java.util.Random(7)
        repeat(200) {
            val bits = Bits(); val set = BitSet()
            val other = Bits(); val otherSet = BitSet()
            val floats = SortedFloats(); val tree = TreeSet<Float>()
            val map = HashMap<Int, Int>(); val treeMap = TreeMap<Int, Int>()
            repeat(300) {
                val i = r.nextInt(700)
                when (r.nextInt(5)) {
                    0, 1 -> { bits.set(i); set.set(i) }
                    2 -> { bits.clear(i); set.clear(i) }
                    3 -> { other.set(i); otherSet.set(i) }
                    else -> { bits.or(other); set.or(otherSet) }
                }
                val f = (r.nextInt(2000) - 1000) * 0.37f
                floats += f; tree += f
                val k = r.nextInt(100) - 50
                map[k] = i; treeMap[k] = i
                assertEquals(set[i], bits[i])
                assertEquals(tree.contains(f), f in floats)
            }
            assertEquals(set.toString(), bits.toString())
            assertEquals(set.stream().toArray().toList(), bits.toList())
            assertEquals(tree.toString(), floats.toString())
            assertEquals(treeMap.toString(), map.sortedText())
        }
    }
}
