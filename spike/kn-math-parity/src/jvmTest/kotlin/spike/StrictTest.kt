package spike

import kotlin.test.Test

/**
 * JVM only: does java.lang.Math (HotSpot intrinsics, what kotlin.math calls) agree with
 * StrictMath (fdlibm, specified bit-for-bit) on this machine? If not, the JVM alone is not a
 * fixed reference and a KMP sim must not lean on platform libm at all.
 */
class StrictTest {
    @Test
    fun mathVsStrict() {
        val fns: List<Triple<String, (Double) -> Double, (Double) -> Double>> = listOf(
            Triple("sin", Math::sin, StrictMath::sin),
            Triple("cos", Math::cos, StrictMath::cos),
            Triple("tan", Math::tan, StrictMath::tan),
            Triple("exp", Math::exp, StrictMath::exp),
            Triple("log", Math::log, StrictMath::log),
            Triple("sqrt", Math::sqrt, StrictMath::sqrt),
        )
        for ((name, m, s) in fns) {
            val r = Rng(1)
            var bad = 0
            val first = ArrayList<String>()
            for (i in 0 until 2_000_000) {
                val x = if (name == "log" || name == "sqrt") r.uniform(1e-6, 1e6) else r.uniform(-8.0, 8.0)
                val a = m(x)
                val b = s(x)
                if (a.toRawBits() != b.toRawBits()) {
                    bad++
                    if (first.size < 5) first += "$x:${doubleHex(a)}/${doubleHex(b)}"
                }
            }
            println("PARITY|jvmstrict|$name|mismatch=$bad/2000000|${first.joinToString(";")}")
        }
        val r = Rng(2)
        var bad = 0
        for (i in 0 until 2_000_000) {
            val x = r.uniform(0.0, 100.0); val y = r.uniform(-4.0, 4.0)
            if (Math.pow(x, y).toRawBits() != StrictMath.pow(x, y).toRawBits()) bad++
        }
        println("PARITY|jvmstrict|pow|mismatch=$bad/2000000|")
        val q = Rng(3)
        bad = 0
        for (i in 0 until 2_000_000) {
            val y = q.uniform(-1e3, 1e3); val x = q.uniform(-1e3, 1e3)
            if (Math.atan2(y, x).toRawBits() != StrictMath.atan2(y, x).toRawBits()) bad++
        }
        println("PARITY|jvmstrict|atan2|mismatch=$bad/2000000|")
    }
}
