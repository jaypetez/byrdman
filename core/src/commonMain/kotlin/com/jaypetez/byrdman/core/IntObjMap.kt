package com.jaypetez.byrdman.core

/**
 * Int keys to objects, kept sorted by key in two arrays, so a lookup never boxes its key (#23: the
 * renderer asks for every falling rock on screen every frame, and an entity id over 127 boxed a new
 * key each time). It prints exactly like a sorted `Map<Int, V>` (`{1=a, 3=b}`), as [IntIntMap] does,
 * so the fingerprint that held a boxed map reads the same.
 */
class IntObjMap<V : Any> {
    private var keys = IntArray(8)
    private var vals = arrayOfNulls<Any>(8)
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

    /** The value for [key], or null. */
    @Suppress("UNCHECKED_CAST")
    operator fun get(key: Int): V? {
        val i = find(key)
        return if (i >= 0) vals[i] as V else null
    }

    operator fun set(key: Int, value: V) {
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

    fun clear() {
        for (i in 0 until size) vals[i] = null
        size = 0
    }

    /** Becomes a copy of [other], each value through [copy]. */
    @Suppress("UNCHECKED_CAST")
    fun copyFrom(other: IntObjMap<V>, copy: (V) -> V) {
        keys = other.keys.copyOf()
        vals = arrayOfNulls(other.vals.size)
        for (i in 0 until other.size) vals[i] = copy(other.vals[i] as V)
        size = other.size
    }

    override fun toString(): String = (0 until size).joinToString(", ", "{", "}") { "${keys[it]}=${vals[it]}" }
}
