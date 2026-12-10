package com.jaypetez.byrdman.core

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [FloatText] prints a Float as the JVM's `Float.toString` does, on every platform (#28). The
 * expected texts are the JVM's; on iOS `toString` itself prints some of them differently.
 */
class FloatTextTest {
    @Test
    fun `it prints as the JVM does`() {
        val cases = listOf(
            0f to "0.0", -0f to "-0.0", 1f to "1.0", -1f to "-1.0", 0.5f to "0.5", 100f to "100.0",
            2.4f to "2.4", 36f to "36.0", 9742.896f to "9742.896", 6429f to "6429.0", 0.1f to "0.1",
            // A tie between two shortest decimals goes to the even digit: Kotlin/Native prints -6263.4063.
            Float.fromBits(0xc5c3bb40.toInt()) to "-6263.4062",
            0.001f to "0.001", 9.999E-4f to "9.999E-4", 1.0E7f to "1.0E7", 9999999f to "9999999.0",
            1.0E10f to "1.0E10", 1.0E-5f to "1.0E-5", 3.4028235E38f to "3.4028235E38",
            Float.MIN_VALUE to "1.4E-45", Float.fromBits(0x800000) to "1.1754944E-38", Float.fromBits(0x7fffff) to "1.1754942E-38",
            Float.NaN to "NaN", Float.POSITIVE_INFINITY to "Infinity", Float.NEGATIVE_INFINITY to "-Infinity",
            -0.45f to "-0.45", 12345.678f to "12345.678", 1.25E-4f to "1.25E-4",
        )
        for ((f, text) in cases) {
            assertEquals(text, FloatText.of(f), "bits ${f.toRawBits().toUInt().toString(16)}")
            assertEquals(text, f.text, "bits ${f.toRawBits().toUInt().toString(16)}")
        }
    }

    @Test
    fun `a whole list prints like List toString`() {
        assertEquals("[]", emptyList<Float>().text())
        assertEquals("[1.5, 2.0, -6263.4062]", listOf(1.5f, 2f, Float.fromBits(0xc5c3bb40.toInt())).text())
    }

    /**
     * Pinned digests of the texts over the ranges the sim uses and random bit patterns, taken on the
     * JVM (where FloatTextJvmTest checks every one against `Float.toString`): iOS must match.
     */
    @Test
    fun `the same texts on every platform`() {
        fun digest(n: Int, f: (Int) -> Float): String {
            val md = Sha256()
            for (i in 0 until n) md.update(FloatText.of(f(i)) + "\n")
            return md.hex()
        }
        val r = Rng(41)
        assertEquals(RANGE, digest(200_000) { ((r.nextFloat() * 2f - 1f) * 1.0e4f) })
        val w = Rng(42)
        assertEquals(WIDE, digest(200_000) { Float.fromBits((w.nextLong() ushr 32).toInt()) })
    }

    companion object {
        const val RANGE = "5d0e010e2b681400"
        const val WIDE = "68391da78f542536"
    }
}
