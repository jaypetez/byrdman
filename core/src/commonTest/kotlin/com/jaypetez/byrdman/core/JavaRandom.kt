package com.jaypetez.byrdman.core

/**
 * `java.util.Random`'s generator (a 48-bit LCG) in common Kotlin, for the tests whose random inputs
 * were drawn from it before :core was multiplatform (#28): the same seed gives the same inputs on
 * the JVM and on iOS. JavaRandomTest (jvmTest) checks it against java.util.Random.
 */
class JavaRandom(seed: Long) {
    private var state = (seed xor MULTIPLIER) and MASK

    private fun next(bits: Int): Int {
        state = (state * MULTIPLIER + 0xBL) and MASK
        return (state ushr (48 - bits)).toInt()
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        var r = next(31)
        val m = bound - 1
        if (bound and m == 0) return ((bound.toLong() * r.toLong()) shr 31).toInt()
        var u = r
        r = u % bound
        while (u - r + m < 0) {
            u = next(31)
            r = u % bound
        }
        return r
    }

    private companion object {
        const val MULTIPLIER = 0x5DEECE66DL
        const val MASK = (1L shl 48) - 1
    }
}
