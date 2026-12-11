package com.jaypetez.byrdman

import kotlin.math.floor

/** Number formats the renderer drew with `String.format` on Android, written out for every platform (#30). */
object Formats {
    /** [x] with one decimal, rounding half up as Java's `%.1f` does ("5.0", "0.3"). */
    fun oneDecimal(x: Float): String {
        val d = x.toDouble()
        val neg = d < 0
        val tenths = floor(kotlin.math.abs(d) * 10 + 0.5).toLong()
        val s = "${tenths / 10}.${tenths % 10}"
        return if (neg && tenths != 0L) "-$s" else s
    }

    /** [n] as at least two digits, as `%02d` ("07", "42", "123"). */
    fun twoDigits(n: Long): String = if (n in 0..9) "0$n" else n.toString()
}

/** Strings by an int key, with no boxing: a short list searched in order (a few dozen keys at most). */
class IntStrings {
    private var keys = IntArray(16)
    private var values = arrayOfNulls<String>(16)
    private var count = 0

    fun get(key: Int): String? {
        for (i in 0 until count) if (keys[i] == key) return values[i]
        return null
    }

    fun put(key: Int, value: String) {
        for (i in 0 until count) if (keys[i] == key) {
            values[i] = value
            return
        }
        if (count == keys.size) {
            keys = keys.copyOf(count * 2)
            values = values.copyOf(count * 2)
        }
        keys[count] = key
        values[count] = value
        count++
    }
}

/** Java's `Math.floorMod`: the remainder with [b]'s sign. */
internal fun floorMod(a: Int, b: Int): Int = a.mod(b)

/** Java's `Math.toRadians` (JDK 9 and later, as Android's runtime has it): one multiplication. */
internal fun toRadians(degrees: Double): Double = degrees * 0.017453292519943295

/**
 * Decimal text for the numbers a HUD shows, made once (#30): 0 to 9999 are built when this is first
 * used, so drawing a coin count or a seed count every frame, as it changes, allocates nothing.
 * Bigger numbers (an Endless score) are written into a reused buffer instead ([NumberText.write]).
 */
object NumberText {
    private val small = Array(10_000) { it.toString() }

    /** [n] as text: shared for 0 to 9999, made anew otherwise. */
    fun of(n: Int): String = if (n in small.indices) small[n] else n.toString()

    /** Writes [n] in decimal into [out] from [at]; returns where it ends. Nothing allocated. */
    fun write(n: Long, out: CharArray, at: Int): Int {
        var v = n
        var i = at
        if (v < 0) {
            out[i++] = '-'
            v = -v
        }
        val start = i
        do {
            out[i++] = '0' + (v % 10).toInt()
            v /= 10
        } while (v > 0)
        // Reverse the digits written backwards.
        var l = start
        var r = i - 1
        while (l < r) {
            val t = out[l]
            out[l] = out[r]
            out[r] = t
            l++
            r--
        }
        return i
    }

    /** Writes [s] into [out] from [at]; returns where it ends. */
    fun write(s: String, out: CharArray, at: Int): Int {
        for (k in s.indices) out[at + k] = s[k]
        return at + s.length
    }
}

/** Each element of a list by index, inlined: no iterator, so a loop run every frame allocates nothing (#30). */
inline fun <T> List<T>.fastEach(action: (T) -> Unit) {
    for (i in indices) action(this[i])
}
