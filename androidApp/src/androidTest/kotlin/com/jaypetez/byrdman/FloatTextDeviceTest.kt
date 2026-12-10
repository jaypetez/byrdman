package com.jaypetez.byrdman

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jaypetez.byrdman.core.DetMath
import com.jaypetez.byrdman.core.FloatText
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On Android's runtime (ART, not the JVM the unit tests use), core's FloatText prints every Float
 * as `Float.toString` does (#28). Ghosts saved before :core went multiplatform were stamped with
 * ART's `Float.toString`; the sim now prints Floats through FloatText on every platform, so the two
 * must agree for those ghosts to keep matching. And DetMath gives the sim's sin and cos.
 */
@RunWith(AndroidJUnit4::class)
class FloatTextDeviceTest {
    @Test
    fun floatTextMatchesArtFloatToString() {
        val r = java.util.Random(1)
        val bad = ArrayList<String>()
        fun check(x: Float) {
            if (FloatText.of(x) != x.toString() && bad.size < 10) bad += "${Integer.toHexString(x.toRawBits())}: ${x} vs ${FloatText.of(x)}"
        }
        repeat(300_000) { check((r.nextDouble() * 2e4 - 1e4).toFloat()) }
        repeat(100_000) { check((it - 50_000) * 0.25f) }
        repeat(300_000) { check(java.lang.Float.intBitsToFloat(r.nextInt())) }
        repeat(100_000) { check((r.nextDouble() * 2e-3 - 1e-3).toFloat()) }
        repeat(100_000) { check(java.lang.Float.intBitsToFloat(it)) }
        check(Float.fromBits(0xc5c3bb40.toInt()))
        assertEquals(emptyList<String>(), bad)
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
