package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.TimeOfDay

/**
 * The backdrop's prepared layers, kept per (set, screen height, time of day): the colours depend
 * on the time and the bitmaps' size on the height. Building is slow (it bakes and scales every
 * layer), so it happens only when one of the three changes, never every frame; the last
 * [capacity] are kept so going back and forth between two doesn't rebuild. Asking for the same key
 * again allocates nothing.
 */
class BackdropCache<V>(private val capacity: Int = 2, private val build: (Key) -> V, private val release: (V) -> Unit = {}) {
    data class Key(val set: String, val height: Int, val time: TimeOfDay)

    private val keys = ArrayList<Key>(capacity + 1)
    private val values = ArrayList<V>(capacity + 1)

    /** How many times something was built (tests). */
    var builds = 0
        private set

    fun get(set: String, height: Int, time: TimeOfDay): V {
        for (i in keys.indices) {
            val k = keys[i]
            if (k.set == set && k.height == height && k.time == time) {
                if (i != 0) {
                    // Most recent first.
                    keys.add(0, keys.removeAt(i))
                    values.add(0, values.removeAt(i))
                }
                return values[0]
            }
        }
        val key = Key(set, height, time)
        val v = build(key)
        builds++
        keys.add(0, key)
        values.add(0, v)
        while (keys.size > capacity) {
            keys.removeAt(keys.size - 1)
            release(values.removeAt(values.size - 1))
        }
        return v
    }

    /** The keys held, most recent first (tests). */
    val held: List<Key> get() = keys.toList()
}
