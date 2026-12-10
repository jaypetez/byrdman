package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.testing.assertEquals
import java.util.TreeMap
import java.util.TreeSet
import kotlin.random.Random
import kotlin.test.Test

/**
 * [SortedSet] and [SortedMap] (#29) behave and print exactly as the `TreeSet` and `TreeMap` the save
 * encoders used before the move: the same order, the same `toString`, the same answers to every call
 * the records make, over random runs of adds, removes and iterator removes.
 */
class SortedJvmTest {
    @Test
    fun `a sorted set matches a TreeSet`() {
        val rnd = Random(29)
        repeat(300) {
            val ours = SortedSet<String>()
            val tree = TreeSet<String>()
            repeat(rnd.nextInt(60)) {
                val v = "s" + rnd.nextInt(40)
                when (rnd.nextInt(6)) {
                    0 -> assertEquals(tree.remove(v), ours.remove(v))
                    1 -> assertEquals(tree.pollFirst(), ours.pollFirst())
                    2 -> {
                        tree.retainAll { it.hashCode() % 3 != 0 }
                        ours.retainAll { it.hashCode() % 3 != 0 }
                    }
                    else -> assertEquals(tree.add(v), ours.add(v))
                }
                assertEquals(tree.toString(), ours.toString())
                assertEquals(tree.size, ours.size)
                assertEquals(tree.contains(v), ours.contains(v))
                assertEquals(tree.joinToString(","), ours.joinToString(","))
            }
            assertEquals(tree.toList(), ours.toList())
            assertEquals(tree.hashCode(), ours.hashCode())
            assertEquals(true, ours == tree.toSet())
        }
        assertEquals("[]", SortedSet<Int>().toString())
        assertEquals("[1, 2, 10]", SortedSet(listOf(10, 2, 1, 2)).toString())
    }

    @Test
    fun `a sorted map matches a TreeMap`() {
        val rnd = Random(7)
        repeat(300) {
            val ours = SortedMap<Int, Long>()
            val tree = TreeMap<Int, Long>()
            repeat(rnd.nextInt(60)) {
                val k = rnd.nextInt(-20, 20)
                val v = rnd.nextLong(1000)
                when (rnd.nextInt(7)) {
                    0 -> assertEquals(tree.remove(k), ours.remove(k))
                    1 -> {
                        tree.keys.retainAll { it % 3 != 0 }
                        ours.keys.retainAll { it % 3 != 0 }
                    }
                    2 -> {
                        val ti = tree.entries.iterator()
                        val oi = ours.entries.iterator()
                        while (ti.hasNext()) {
                            val te = ti.next()
                            val oe = oi.next()
                            assertEquals(te.key, oe.key)
                            if (te.value % 2 == 0L) {
                                ti.remove()
                                oi.remove()
                            } else {
                                te.setValue(te.value + 1)
                                oe.setValue(oe.value + 1)
                            }
                        }
                        assertEquals(false, oi.hasNext())
                    }
                    3 -> assertEquals(tree.getOrPut(k) { v }, ours.getOrPut(k) { v })
                    else -> assertEquals(tree.put(k, v), ours.put(k, v))
                }
                assertEquals(tree.toString(), ours.toString())
                assertEquals(tree.size, ours.size)
                assertEquals(tree[k], ours[k])
                assertEquals(tree.containsKey(k), ours.containsKey(k))
                if (tree.isNotEmpty()) {
                    assertEquals(tree.firstKey(), ours.firstKey())
                    assertEquals(tree.lastKey(), ours.lastKey())
                }
                assertEquals(tree.map { (a, b) -> "$a=$b" }, ours.map { (a, b) -> "$a=$b" })
                assertEquals(tree.filterValues { it > 500 }.toString(), ours.filterValues { it > 500 }.toString())
            }
            assertEquals(tree, ours)
            assertEquals(tree.hashCode(), ours.hashCode())
        }
        val unsorted = hashMapOf("b" to 2, "a" to 1, "c" to 3)
        assertEquals(unsorted.toSortedMap().toString(), unsorted.toSorted().toString())
    }
}
