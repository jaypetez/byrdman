package com.jaypetez.byrdman.core

/**
 * SplitMix64. Our own generator rather than java.util.Random so that its whole state is one
 * Long: it copies for free (the autopilot clones the game constantly) and behaves the same
 * on the JVM and on Android.
 */
class Rng(var state: Long) {
    fun nextLong(): Long {
        state += -0x61c8864680b583ebL // 0x9E3779B97F4A7C15
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L // 0xBF58476D1CE4E5B9
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L // 0x94D049BB133111EB
        return z xor (z ushr 31)
    }

    /** Uniform in [0, 1). */
    fun nextFloat(): Float = (nextLong() ushr 40).toFloat() / (1 shl 24).toFloat()

    fun range(from: Float, until: Float) = from + (until - from) * nextFloat()

    fun nextInt(bound: Int): Int = ((nextLong() ushr 33) % bound).toInt()

    fun chance(p: Float) = nextFloat() < p
}
