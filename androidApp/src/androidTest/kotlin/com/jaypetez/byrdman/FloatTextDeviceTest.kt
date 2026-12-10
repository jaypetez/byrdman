package com.jaypetez.byrdman

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jaypetez.byrdman.core.DetMath
import com.jaypetez.byrdman.core.FloatText
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On Android's runtime (ART, not the JVM the unit tests use), against core's FloatText (#28). The
 * sim prints Floats with ART's own `Float.toString` on Android and with FloatText on iOS, so the two
 * must agree on every value the sim can print, for a run to stamp the same on both: positions,
 * speeds and timers, all well under 10^7. ART still uses the JDK's old algorithm, which at 10^7 and
 * up and for subnormals (below 1.18E-38) sometimes prints more digits than the shortest
 * (`1.27434149E15` for `1.2743415E15`, `2.24E-44` for `2.2E-44`); those still read back as the same
 * Float, and Android keeps printing them its way. And DetMath gives the sim's sin and cos.
 */
@RunWith(AndroidJUnit4::class)
class FloatTextDeviceTest {
    @Test
    fun floatTextMatchesArtFloatToStringForEveryNormalFloatBelowTenToTheSeven() {
        val r = java.util.Random(1)
        val bad = ArrayList<String>()
        var checked = 0
        fun check(x: Float) {
            val art = x.toString()
            val ours = FloatText.of(x)
            if (art == ours) { checked++; return }
            val plain = Math.abs(x) < 1e7f && Math.abs(x) >= java.lang.Float.MIN_NORMAL
            // At 10^7 and up, and for subnormals, ART may print extra digits, but never another value.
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
        assertEquals(emptyList<String>(), bad)
        assertEquals(1_200_001, checked)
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
