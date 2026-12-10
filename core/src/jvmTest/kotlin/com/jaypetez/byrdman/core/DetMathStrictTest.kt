package com.jaypetez.byrdman.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** JVM only: [DetMath] equals java.lang.StrictMath (fdlibm) bit for bit (#28; docs/research/KN-MATH.md). */
class DetMathStrictTest {
    private fun mismatches(n: Int, args: (Int) -> Pair<Double, Double>, det: (Double, Double) -> Double, strict: (Double, Double) -> Double): List<String> {
        val bad = ArrayList<String>()
        for (i in 0 until n) {
            val (x, y) = args(i)
            val d = det(x, y)
            val s = strict(x, y)
            if (d.toRawBits() != s.toRawBits() && !(d.isNaN() && s.isNaN()) && bad.size < 5) bad += "($x, $y): $d vs $s"
        }
        return bad
    }

    @Test
    fun `DetMath equals StrictMath`() {
        val r = java.util.Random(3)
        val bad = ArrayList<String>()
        for (k in 0 until 2) {
            val det: (Double) -> Double = if (k == 0) DetMath::sin else DetMath::cos
            val strict: (Double) -> Double = if (k == 0) StrictMath::sin else StrictMath::cos
            bad += mismatches(1_000_000, { r.nextDouble() * 16 - 8 to 0.0 }, { x, _ -> det(x) }, { x, _ -> strict(x) })
            bad += mismatches(500_000, { r.nextDouble() * 2e6 - 1e6 to 0.0 }, { x, _ -> det(x) }, { x, _ -> strict(x) })
            bad += mismatches(500_000, { Double.fromBits(r.nextLong()) to 0.0 }, { x, _ -> det(x) }, { x, _ -> strict(x) })
        }
        bad += mismatches(1_000_000, { r.nextDouble() * 2000 - 1000 to r.nextDouble() * 2000 - 1000 }, DetMath::atan2, StrictMath::atan2)
        bad += mismatches(500_000, { Double.fromBits(r.nextLong()) to Double.fromBits(r.nextLong()) }, DetMath::atan2, StrictMath::atan2)
        bad += mismatches(500_000, { Double.fromBits(r.nextLong()) to 0.0 }, { x, _ -> DetMath.atan(x) }, { x, _ -> StrictMath.atan(x) })
        assertEquals(emptyList(), bad)
    }
}
