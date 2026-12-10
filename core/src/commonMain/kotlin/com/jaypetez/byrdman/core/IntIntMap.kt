package com.jaypetez.byrdman.core

/**
 * Int keys to Int values, kept sorted by key in two arrays, so reading it never boxes (the
 * renderer asks about every crumbling tile on screen every frame). It prints exactly like a sorted
 * `Map<Int, Int>` (`{1=2, 3=4}`), so fingerprints that held a boxed map read the same.
 */
class IntIntMap {
    private var keys = IntArray(8)
    private var vals = IntArray(8)
    var size = 0
        private set

    private fun find(key: Int): Int {
        var lo = 0
        var hi = size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val k = keys[mid]
            when {
                k < key -> lo = mid + 1
                k > key -> hi = mid - 1
                else -> return mid
            }
        }
        return -(lo + 1)
    }

    /** The value for [key], or [missing] when there is none. */
    fun get(key: Int, missing: Int): Int {
        val i = find(key)
        return if (i >= 0) vals[i] else missing
    }

    operator fun set(key: Int, value: Int) {
        val i = find(key)
        if (i >= 0) {
            vals[i] = value
            return
        }
        val at = -(i + 1)
        if (size == keys.size) {
            keys = keys.copyOf(size * 2)
            vals = vals.copyOf(size * 2)
        }
        keys.copyInto(keys, at + 1, at, size)
        vals.copyInto(vals, at + 1, at, size)
        keys[at] = key
        vals[at] = value
        size++
    }

    operator fun contains(key: Int): Boolean = find(key) >= 0

    fun clear() {
        size = 0
    }

    /** Becomes a copy of [other]. */
    fun copyFrom(other: IntIntMap) {
        keys = other.keys.copyOf()
        vals = other.vals.copyOf()
        size = other.size
    }

    override fun toString(): String = (0 until size).joinToString(", ", "{", "}") { "${keys[it]}=${vals[it]}" }
}
