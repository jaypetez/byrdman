package com.jaypetez.byrdman.core

import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [FloatText] against the JVM's own `Float.toString` (#28): over the sim's ranges, random bit
 * patterns, every subnormal step near the bottom and the edges. Android's runtime is checked the
 * same way on a device (androidApp's FloatTextDeviceTest).
 */
class FloatTextJvmTest {
    private fun check(name: String, n: Int, f: (Int) -> Float) {
        val bad = ArrayList<String>()
        for (i in 0 until n) {
            val x = f(i)
            val want = x.toString()
            val got = x.text
            if (want != got && bad.size < 10) bad += "${x.toRawBits().toUInt().toString(16)}: $want vs $got"
        }
        assertEquals(emptyList(), bad, name)
    }

    @Test
    fun `it prints every float as Float toString does`() {
        val r = java.util.Random(1)
        check("sim range", 2_000_000) { (r.nextDouble() * 2e4 - 1e4).toFloat() }
        check("quarter tiles", 400_000) { (it - 200_000) * 0.25f }
        check("wide", 2_000_000) { Float.fromBits(r.nextInt()) }
        check("small", 500_000) { (r.nextDouble() * 2e-3 - 1e-3).toFloat() }
        check("big", 500_000) { (r.nextDouble() * 1e9).toFloat() }
        check("subnormal floor", 1_000_000) { Float.fromBits(it) }
        check("around 10^-3 and 10^7", 400_000) { i -> Float.fromBits((if (i % 2 == 0) 0.001f else 1.0E7f).toRawBits() + i / 2 - 100_000) }
        check("powers of ten", 90) { i -> "1e${i - 45}".toFloat() }
        val r2 = Rng(41)
        check("FloatTextTest RANGE", 200_000) { (r2.nextFloat() * 2f - 1f) * 1.0e4f }
        val w = Rng(42)
        check("FloatTextTest WIDE", 200_000) { Float.fromBits((w.nextLong() ushr 32).toInt()) }
    }

    @Test
    fun `its power-of-five tables are exact`() {
        for (i in FloatText.POW5_SPLIT.indices) {
            val p = BigInteger.valueOf(5).pow(i)
            val len = p.bitLength()
            val want = if (len >= 61) p.shiftRight(len - 61) else p.shiftLeft(61 - len)
            assertEquals(want.toLong(), FloatText.POW5_SPLIT[i], "POW5_SPLIT[$i]")
        }
        for (i in FloatText.POW5_INV_SPLIT.indices) {
            val p = BigInteger.valueOf(5).pow(i)
            val want = BigInteger.ONE.shiftLeft(p.bitLength() - 1 + 59).divide(p).add(BigInteger.ONE)
            assertEquals(want.toLong(), FloatText.POW5_INV_SPLIT[i], "POW5_INV_SPLIT[$i]")
        }
    }
}
