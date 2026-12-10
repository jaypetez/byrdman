package com.jaypetez.byrdman

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jaypetez.byrdman.core.DetMath
import com.jaypetez.byrdman.core.FloatText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On Android's runtime (ART, not the JVM the unit tests use), against core's FloatText (#28). The
 * sim prints Floats with ART's own `Float.toString` on Android and with FloatText on iOS, so the two
 * should agree on the values the sim prints (positions, speeds and timers, well under 10^7) for a run
 * to stamp the same on both. ART still uses the JDK's old algorithm, which at 10^7 and up, for
 * subnormals, and for 13 exact powers of two below 10^-3 ([KNOWN_DIFFERENT]) prints more digits than
 * the shortest (`1.27434149E15` for `1.2743415E15`, `7.4505806E-9` for `7.450581E-9`); those read back
 * as the same Float, and Android keeps printing them its way. Below 10^7 this checks 1.2M sampled
 * values and every power of two with its neighbours: a guarantee for those, not for every Float. And DetMath gives the sim's sin and cos.
 */
@RunWith(AndroidJUnit4::class)
class FloatTextDeviceTest {
    @Test
    fun floatTextMatchesArtFloatToStringBelowTenToTheSevenExceptTheKnownPowersOfTwo() {
        val r = java.util.Random(1)
        val bad = ArrayList<String>()
        var checked = 0
        fun check(x: Float) {
            val art = x.toString()
            val ours = FloatText.of(x)
            if (art == ours) { checked++; return }
            val known = (x.toRawBits() and 0x7fffffff) in KNOWN_DIFFERENT
            val plain = Math.abs(x) < 1e7f && Math.abs(x) >= java.lang.Float.MIN_NORMAL && !known
            // At 10^7 and up, for subnormals, and for the known powers of two below 10^-3, ART may print
            // extra digits, but never another value.
            if ((plain || art.toFloat() != x) && bad.size < 10) bad += "${Integer.toHexString(x.toRawBits())}: $art vs $ours"
            checked++
        }
        repeat(300_000) { check((r.nextDouble() * 2e4 - 1e4).toFloat()) }
        repeat(200_000) { check((it - 100_000) * 0.25f) }
        repeat(100_000) { check((r.nextDouble() * 2e6 - 1e6).toFloat()) }
        repeat(100_000) { check((r.nextDouble() * 2e-3 - 1e-3).toFloat()) }
        repeat(100_000) { check((r.nextDouble() * 2e-6 - 1e-6).toFloat()) }
        repeat(100_000) { check(java.lang.Float.intBitsToFloat(it)) }
        repeat(300_000) { check(java.lang.Float.intBitsToFloat(r.nextInt())) }
        check(Float.fromBits(0xc5c3bb40.toInt()))
        // Every normal power of two and its near neighbours, both signs: where the known differences are.
        for (e in 1..254) for (d in -2..2) for (sign in intArrayOf(0, Int.MIN_VALUE)) check(java.lang.Float.intBitsToFloat(((e shl 23) + d) or sign))
        for (bits in KNOWN_DIFFERENT) {
            val x = java.lang.Float.intBitsToFloat(bits)
            assertTrue("${Integer.toHexString(bits)} is a known difference", x.toString() != FloatText.of(x))
        }
        assertEquals(emptyList<String>(), bad)
        assertEquals(1_200_001 + 254 * 5 * 2, checked)
    }

    private companion object {
        /**
         * Normal Floats below 10^7 that ART prints with more digits than FloatText (the shortest),
         * all exact powers of two below 10^-3 (2^-126, 2^-96, 2^-95 ... 2^-27); e.g. 2^-27 is
         * `7.4505806E-9` on ART and `7.450581E-9` here. They read back as the same Float. Found by
         * #44's review; the sweep over every power of two above checks there are no others.
         */
        val KNOWN_DIFFERENT = setOf(
            0x00800000, 0x0f800000, 0x10000000, 0x10800000, 0x11000000, 0x11800000, 0x12000000,
            0x12800000, 0x15800000, 0x16000000, 0x2c800000, 0x2d000000, 0x32000000,
        )
    }

    @Test
    fun detMathIsFdlibm() {
        val r = java.util.Random(2)
        var bad = 0
        repeat(200_000) {
            val x = r.nextDouble() * 16 - 8
            if (DetMath.sin(x).toRawBits() != StrictMath.sin(x).toRawBits()) bad++
            if (DetMath.cos(x).toRawBits() != StrictMath.cos(x).toRawBits()) bad++
        }
        assertEquals(0, bad)
    }
}
