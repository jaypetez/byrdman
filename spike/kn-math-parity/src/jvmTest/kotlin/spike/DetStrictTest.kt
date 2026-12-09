package spike

import kotlin.test.Test
import kotlin.test.assertEquals

/** JVM only: DetMath must equal java.lang.StrictMath (fdlibm) bit for bit. */
class DetStrictTest {
    private fun check(name: String, n: Int, a: (Int) -> Pair<Double, Double>, det: (Double, Double) -> Double, strict: (Double, Double) -> Double): Int {
        var bad = 0
        val first = ArrayList<String>()
        for (i in 0 until n) {
            val (x, y) = a(i)
            val d = det(x, y)
            val s = strict(x, y)
            if (d.toRawBits() != s.toRawBits() && !(d.isNaN() && s.isNaN())) {
                bad++
                if (first.size < 5) first += "${doubleHex(x)},${doubleHex(y)}:${doubleHex(d)}/${doubleHex(s)}"
            }
        }
        println("PARITY|jvmstrict|$name|mismatch=$bad/$n|${first.joinToString(";")}")
        return bad
    }

    @Test
    fun detVsStrict() {
        var total = 0
        val sin: (Double, Double) -> Double = { x, _ -> DetMath.sin(x) }
        val cos: (Double, Double) -> Double = { x, _ -> DetMath.cos(x) }
        val ssin: (Double, Double) -> Double = { x, _ -> StrictMath.sin(x) }
        val scos: (Double, Double) -> Double = { x, _ -> StrictMath.cos(x) }
        for ((name, f, s) in listOf(Triple("sin", sin, ssin), Triple("cos", cos, scos))) {
            val r = Rng(1)
            total += check("det.$name.range", 2_000_000, { r.uniform(-8.0, 8.0) to 0.0 }, f, s)
            val far = Rng(3)
            total += check("det.$name.far", 2_000_000, { far.uniform(-1.0e6, 1.0e6) to 0.0 }, f, s)
            val w = Rng(2)
            total += check("det.$name.wide", 2_000_000, { Double.fromBits(w.next()) to 0.0 }, f, s)
            total += check("det.$name.edge", EDGE_D.size, { EDGE_D[it] to 0.0 }, f, s)
        }
        val at: (Double, Double) -> Double = { y, x -> DetMath.atan2(y, x) }
        val sat: (Double, Double) -> Double = { y, x -> StrictMath.atan2(y, x) }
        val q = Rng(4)
        total += check("det.atan2.range", 2_000_000, { q.uniform(-1000.0, 1000.0) to q.uniform(-1000.0, 1000.0) }, at, sat)
        val w = Rng(6)
        total += check("det.atan2.wide", 2_000_000, { Double.fromBits(w.next()) to Double.fromBits(w.next()) }, at, sat)
        total += check("det.atan2.edge", EDGE_D.size * EDGE_D.size, { EDGE_D[it / EDGE_D.size] to EDGE_D[it % EDGE_D.size] }, at, sat)
        val u = Rng(7)
        total += check("det.atan.wide", 2_000_000, { Double.fromBits(u.next()) to 0.0 }, { x, _ -> DetMath.atan(x) }, { x, _ -> StrictMath.atan(x) })
        assertEquals(0, total, "DetMath differs from StrictMath")
    }
}
