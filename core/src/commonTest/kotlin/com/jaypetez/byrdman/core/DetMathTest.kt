package com.jaypetez.byrdman.core

import kotlin.math.PI
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * [DetMath] gives the same bits on every platform (#28): digests of its raw output bits over the
 * sim's arguments, the full range, random bit patterns and edge cases, pinned on the JVM (where
 * DetMathStrictTest checks it equals StrictMath) and checked on the iOS simulator. NaN is hashed as
 * one canonical pattern: platforms may differ in a NaN's payload bits, which no sim value carries.
 */
class DetMathTest {
    private fun digest(n: Int, f: (Int) -> Double): String {
        val md = Sha256()
        val b = ByteArray(8)
        for (i in 0 until n) {
            val y = f(i)
            val bits = if (y.isNaN()) 0x7ff8000000000000L else y.toRawBits()
            for (k in 0 until 8) b[k] = (bits ushr (8 * k)).toByte()
            md.update(b)
        }
        return md.hex()
    }

    private val edges = doubleArrayOf(
        0.0, -0.0, 1.0, -1.0, PI, -PI, PI / 2, PI / 4, 2 * PI, 1e-300, -1e-300, Double.MIN_VALUE, 1e300, -1e300,
        Double.MAX_VALUE, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN, 1e6, 1e9, 1e15, 1e22,
    )

    @Test
    fun `sin cos and atan2 give the pinned bits`() {
        val r = Rng(1)
        val range = DoubleArray(200_000) { (r.nextLong() ushr 11) * (1.0 / (1L shl 53)) * 16.0 - 8.0 }
        val w = Rng(2)
        val wide = DoubleArray(200_000) { Double.fromBits(w.nextLong()) }
        val sim = ArrayList<Double>()
        for (p in 1..400) for (t in 0 until p) { sim += 2.0 * PI * t / p; sim += PI * t / p }
        val got = listOf(
            digest(range.size) { DetMath.sin(range[it]) }, digest(range.size) { DetMath.cos(range[it]) },
            digest(wide.size) { DetMath.sin(wide[it]) }, digest(wide.size) { DetMath.cos(wide[it]) },
            digest(sim.size) { DetMath.sin(sim[it]) }, digest(sim.size) { DetMath.cos(sim[it]) },
            digest(edges.size) { DetMath.sin(edges[it]) }, digest(edges.size) { DetMath.cos(edges[it]) },
            digest(range.size / 2) { DetMath.atan2(range[2 * it] * 100, range[2 * it + 1] * 100) },
            digest(wide.size / 2) { DetMath.atan2(wide[2 * it], wide[2 * it + 1]) },
            digest(edges.size * edges.size) { DetMath.atan2(edges[it / edges.size], edges[it % edges.size]) },
            digest(range.size) { DetMath.sin(range[it].toFloat()).toDouble() },
            digest(range.size) { DetMath.cos(range[it].toFloat()).toDouble() },
        )
        assertEquals(PINNED, got)
    }

    companion object {
        val PINNED = listOf(
            "644e2f7bdbad44e6", "e3c0f9c42cee8af9", "0edddca5582e1b27", "70892659db62440a", "9ffd781bc21b7fae",
            "3f26167af3cd387c", "e7b2077fda64c739", "e8e3919ae42105b3", "ebc9b1444f0e3be1", "9827eb6e25e4e068",
            "fca2158f85bb78ab", "a6bc0857c03b4dd8", "3a9155df82018cf2",
        )
    }
}
