package spike

import kotlin.math.PI
import kotlin.test.Test
import kotlin.time.TimeSource

/**
 * The same PARITY| hashes as ParityTest, for DetMath (pure-Kotlin fdlibm) over the same inputs.
 * Set names start with "det." so diff.py reports them next to the kotlin.math sets.
 */
class DetParityTest {
    private val big = 2_000_000
    private val wide = 1_000_000

    @Test
    fun detParity() {
        println("PARITY|begin")
        val unary: List<Pair<String, (Double) -> Double>> = listOf(
            "sin" to { x -> DetMath.sin(x) },
            "cos" to { x -> DetMath.cos(x) },
        )
        for ((name, f) in unary) {
            d1("det.d.$name.edge", EDGE_D.size, { EDGE_D[it] }, f)
            val r = Rng(1)
            d1("det.d.$name.range", big, { r.uniform(-8.0, 8.0) }, f)
            val w = Rng(2)
            d1("det.d.$name.wide", wide, { Double.fromBits(w.next()) }, f)
            val far = Rng(3)
            d1("det.d.$name.far", wide, { far.uniform(-1.0e6, 1.0e6) }, f)
        }
        val atan2: (Double, Double) -> Double = { y, x -> DetMath.atan2(y, x) }
        d2("det.d.atan2.edge", EDGE_D.size * EDGE_D.size, { EDGE_D[it / EDGE_D.size] }, { EDGE_D[it % EDGE_D.size] }, atan2)
        val r4 = Rng(4)
        d2("det.d.atan2.range", big, { r4.uniform(-1000.0, 1000.0) }, { r4.uniform(-1000.0, 1000.0) }, atan2)
        val r6 = Rng(6)
        d2("det.d.atan2.wide", wide, { Double.fromBits(r6.next()) }, { Double.fromBits(r6.next()) }, atan2)

        val unaryF: List<Pair<String, (Float) -> Float>> = listOf(
            "sin" to { x -> DetMath.sin(x) },
            "cos" to { x -> DetMath.cos(x) },
        )
        for ((name, f) in unaryF) {
            f1("det.f.$name.edge", EDGE_F.size, { EDGE_F[it] }, f)
            val r = Rng(11)
            f1("det.f.$name.range", big, { r.uniform(-8.0, 8.0).toFloat() }, f)
            val w = Rng(12)
            f1("det.f.$name.wide", wide, { Float.fromBits((w.next() ushr 32).toInt()) }, f)
        }
        val r13 = Rng(13)
        val acc = Acc("det.f.atan2.range", big)
        for (i in 0 until big) {
            val y = r13.uniform(-1000.0, 1000.0).toFloat(); val x = r13.uniform(-1000.0, 1000.0).toFloat()
            acc.addF(i, floatHex(y) + "," + floatHex(x), DetMath.atan2(y, x))
        }
        acc.print()

        // the sim's wave()/half-wave shapes, through DetMath
        val full = ArrayList<Double>()
        val half = ArrayList<Double>()
        for (p in 1..1000) for (t in 0 until p) { full += 2.0 * PI * t / p; half += PI * t / p }
        d1("det.sim.wave.sin", full.size, { full[it] }) { DetMath.sin(it) }
        d1("det.sim.wave.cos", full.size, { full[it] }) { DetMath.cos(it) }
        d1("det.sim.half.sin", half.size, { half[it] }) { DetMath.sin(it) }
        println("PARITY|end")
    }

    /** Rough speed, DetMath vs kotlin.math, on whatever platform this runs on. */
    @Test
    fun timing() {
        val n = 2_000_000
        val xs = DoubleArray(n).also { val r = Rng(1); for (i in 0 until n) it[i] = r.uniform(-8.0, 8.0) }
        val ys = DoubleArray(n).also { val r = Rng(4); for (i in 0 until n) it[i] = r.uniform(-1000.0, 1000.0) }
        fun time(name: String, f: (Int) -> Double): String {
            var sink = 0.0
            repeat(3) { for (i in 0 until n) sink += f(i) } // warm-up
            val best = (0 until 5).minOf {
                val m = TimeSource.Monotonic.markNow()
                for (i in 0 until n) sink += f(i)
                m.elapsedNow().inWholeNanoseconds
            }
            return "$name=${best / n}.${(best * 10 / n) % 10}ns(sink=${sink.toRawBits() and 0xff})"
        }
        val parts = listOf(
            time("sin.kotlin") { kotlin.math.sin(xs[it]) },
            time("sin.det") { DetMath.sin(xs[it]) },
            time("cos.kotlin") { kotlin.math.cos(xs[it]) },
            time("cos.det") { DetMath.cos(xs[it]) },
            time("atan2.kotlin") { kotlin.math.atan2(ys[it], xs[it]) },
            time("atan2.det") { DetMath.atan2(ys[it], xs[it]) },
        )
        println("PARITY|timing|" + parts.joinToString(" "))
    }

    private inline fun d1(name: String, n: Int, input: (Int) -> Double, f: (Double) -> Double) {
        val acc = Acc(name, n)
        for (i in 0 until n) { val x = input(i); acc.addD(i, x, f(x)) }
        acc.print()
    }

    private inline fun d2(name: String, n: Int, a: (Int) -> Double, b: (Int) -> Double, f: (Double, Double) -> Double) {
        val acc = Acc(name, n)
        for (i in 0 until n) { val x = a(i); val y = b(i); acc.addD(i, doubleHex(x) + "," + doubleHex(y), f(x, y)) }
        acc.print()
    }

    private inline fun f1(name: String, n: Int, input: (Int) -> Float, f: (Float) -> Float) {
        val acc = Acc(name, n)
        for (i in 0 until n) { val x = input(i); acc.addF(i, x, f(x)) }
        acc.print()
    }
}
