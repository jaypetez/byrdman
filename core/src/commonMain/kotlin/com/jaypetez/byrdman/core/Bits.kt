package com.jaypetez.byrdman.core

/**
 * A growable set of non-negative ints, in place of `java.util.BitSet` (JVM-only; #28). It prints
 * exactly as BitSet did, `{1, 5, 9}` (`{}` when empty): [Game.fingerprint] prints it, and the
 * fingerprint is hashed into every saved ghost's stamp.
 */
internal class Bits {
    private var words = LongArray(1)

    operator fun get(i: Int): Boolean {
        val w = i ushr 6
        return w < words.size && (words[w] ushr (i and 63)) and 1L != 0L
    }

    fun set(i: Int) {
        require(i >= 0) { "bit index < 0: $i" }
        val w = i ushr 6
        if (w >= words.size) words = words.copyOf(maxOf(w + 1, words.size * 2))
        words[w] = words[w] or (1L shl (i and 63))
    }

    fun clear(i: Int) {
        val w = i ushr 6
        if (w < words.size) words[w] = words[w] and (1L shl (i and 63)).inv()
    }

    fun clear() = words.fill(0L)

    /** Sets every bit set in [other]. */
    fun or(other: Bits) {
        if (other.words.size > words.size) words = words.copyOf(other.words.size)
        for (w in other.words.indices) words[w] = words[w] or other.words[w]
    }

    /** The set bits, ascending. */
    fun toList(): List<Int> {
        val out = ArrayList<Int>()
        for (w in words.indices) {
            var word = words[w]
            while (word != 0L) {
                out += w * 64 + word.countTrailingZeroBits()
                word = word and (word - 1)
            }
        }
        return out
    }

    override fun toString(): String = toList().joinToString(", ", "{", "}")
}

/**
 * A set of Floats kept in ascending order, in place of `sortedSetOf<Float>()` (a JVM `TreeSet`;
 * #28). It orders and compares like the TreeSet did (`Float.compareTo`: -0.0 before 0.0) and prints
 * like it, `[a, b]`, with each Float as the JVM prints it ([FloatText]): [Game.fingerprint] prints it.
 */
internal class SortedFloats {
    private val items = ArrayList<Float>()

    private fun indexOf(x: Float): Int = items.binarySearch { it.compareTo(x) }

    operator fun contains(x: Float): Boolean = indexOf(x) >= 0

    operator fun plusAssign(x: Float) {
        val i = indexOf(x)
        if (i < 0) items.add(-(i + 1), x)
    }

    operator fun plusAssign(other: SortedFloats) {
        for (x in other.items) this += x
    }

    fun clear() = items.clear()

    fun isNotEmpty(): Boolean = items.isNotEmpty()

    override fun toString(): String = items.text()
}
