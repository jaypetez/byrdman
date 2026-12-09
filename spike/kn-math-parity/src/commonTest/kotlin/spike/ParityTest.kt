package spike

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.nextDown
import kotlin.math.nextUp
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.test.Test

/**
 * Prints, for every function and input set, a hash of the raw bits of every result, plus
 * strided samples (input bits, output bits) and per-chunk hashes so a diff can say where results
 * part. The same inputs in the same order on every platform (a fixed-seed LCG, no platform RNG).
 *
 * Line formats (all prefixed PARITY|):
 *   h|set|n=..|canon=..|raw=..|nan=..     canon hashes NaN as one value, raw keeps NaN payloads
 *   c|set|c0,c1,...                        per-chunk canon hashes
 *   s|set|i|inputs|output                  a sample; numbers as hex raw bits, strings as-is
 */
class ParityTest {
    @Test
    fun parity() {
        println("PARITY|begin")
        doubleFunctions()
        floatFunctions()
        simExact()
        arithmetic()
        strings()
        println("PARITY|end")
    }

    // ---- sizes -------------------------------------------------------------------------------
    private val big = 2_000_000
    private val wide = 1_000_000
    private val strN = 300_000

    // ---- double functions --------------------------------------------------------------------
    private fun doubleFunctions() {
        val unary: List<Pair<String, (Double) -> Double>> = listOf(
            "sin" to { x -> sin(x) },
            "cos" to { x -> cos(x) },
            "tan" to { x -> tan(x) },
            "sqrt" to { x -> sqrt(x) },
            "exp" to { x -> exp(x) },
            "ln" to { x -> ln(x) },
            "floor" to { x -> floor(x) },
            "ceil" to { x -> ceil(x) },
            "round" to { x -> round(x) },
            "abs" to { x -> abs(x) },
        )
        val ranges = mapOf(
            "sin" to (-8.0 to 8.0), "cos" to (-8.0 to 8.0), "tan" to (-1.5 to 1.5),
            "sqrt" to (0.0 to 1.0e6), "exp" to (-50.0 to 50.0), "ln" to (1.0e-6 to 1.0e6),
            "floor" to (-1.0e6 to 1.0e6), "ceil" to (-1.0e6 to 1.0e6), "round" to (-1.0e6 to 1.0e6),
            "abs" to (-1.0e6 to 1.0e6),
        )
        for ((name, f) in unary) {
            val (lo, hi) = ranges.getValue(name)
            runD1("d.$name.edge", EDGE_D.size, { EDGE_D[it] }, f)
            val r = Rng(1)
            runD1("d.$name.range", big, { r.uniform(lo, hi) }, f)
            val w = Rng(2)
            runD1("d.$name.wide", wide, { Double.fromBits(w.next()) }, f)
        }
        // trig far from 0 (argument reduction)
        for ((name, f) in unary.take(3)) {
            val r = Rng(3)
            runD1("d.$name.far", wide, { r.uniform(-1.0e6, 1.0e6) }, f)
        }

        val binary: List<Pair<String, (Double, Double) -> Double>> = listOf(
            "atan2" to { y, x -> atan2(y, x) },
            "pow" to { x, y -> x.pow(y) },
            "hypot" to { x, y -> hypot(x, y) },
        )
        for ((name, f) in binary) {
            runD2("d.$name.edge", EDGE_D.size * EDGE_D.size, { EDGE_D[it / EDGE_D.size] }, { EDGE_D[it % EDGE_D.size] }, f)
            val r = Rng(4)
            if (name == "pow") {
                runD2("d.pow.range", big, { r.uniform(0.0, 100.0) }, { r.uniform(-4.0, 4.0) }, f)
                val q = Rng(5)
                runD2("d.pow.int", big, { q.uniform(-100.0, 100.0) }, { (q.next() ushr 60).toDouble() }, f)
            } else {
                runD2("d.$name.range", big, { r.uniform(-1000.0, 1000.0) }, { r.uniform(-1000.0, 1000.0) }, f)
            }
            val w = Rng(6)
            runD2("d.$name.wide", wide, { Double.fromBits(w.next()) }, { Double.fromBits(w.next()) }, f)
        }

        // conversions to integers
        val r = Rng(7)
        runL("d.roundToInt.range", big, { r.uniform(-1.0e6, 1.0e6) }) { it.roundToInt().toLong() }
        val e = Rng(8)
        runL("d.roundToLong.wide", wide, { Double.fromBits(e.next()) }) { if (it.isNaN()) 0L else it.roundToLong() }
        val t = Rng(9)
        runL("d.toInt.wide", wide, { Double.fromBits(t.next()) }) { it.toInt().toLong() }
        runL("d.roundToInt.edge", EDGE_D.size, { EDGE_D[it] }) { if (it.isNaN()) 0L else it.roundToInt().toLong() }
    }

    // ---- float functions ---------------------------------------------------------------------
    private fun floatFunctions() {
        val unary: List<Pair<String, (Float) -> Float>> = listOf(
            "sin" to { x -> sin(x) },
            "cos" to { x -> cos(x) },
            "tan" to { x -> tan(x) },
            "sqrt" to { x -> sqrt(x) },
            "exp" to { x -> exp(x) },
            "floor" to { x -> floor(x) },
            "ceil" to { x -> ceil(x) },
            "round" to { x -> round(x) },
        )
        for ((name, f) in unary) {
            runF1("f.$name.edge", EDGE_F.size, { EDGE_F[it] }, f)
            val r = Rng(11)
            val (lo, hi) = when (name) {
                "sin", "cos" -> -8.0 to 8.0
                "tan" -> -1.5 to 1.5
                "sqrt" -> 0.0 to 1.0e6
                "exp" -> -50.0 to 50.0
                else -> -1.0e5 to 1.0e5
            }
            runF1("f.$name.range", big, { r.uniform(lo, hi).toFloat() }, f)
            val w = Rng(12)
            runF1("f.$name.wide", wide, { Float.fromBits((w.next() ushr 32).toInt()) }, f)
        }
        val r = Rng(13)
        runF2("f.atan2.range", big, { r.uniform(-1000.0, 1000.0).toFloat() }, { r.uniform(-1000.0, 1000.0).toFloat() }) { y, x -> atan2(y, x) }
        val p = Rng(14)
        runF2("f.pow.range", big, { p.uniform(0.0, 100.0).toFloat() }, { p.uniform(-4.0, 4.0).toFloat() }) { x, y -> x.pow(y) }
        val s = Rng(15)
        runL("f.roundToInt.range", big, { s.uniform(-1.0e6, 1.0e6) }) { it.toFloat().roundToInt().toLong() }
    }

    // ---- the sim's exact call shapes (Motion.kt, Level.kt) -----------------------------------
    private fun simExact() {
        // wave(): sin(2.0 * PI * t / period) for every beat of every period up to 1000, and the
        // half-wave sin(PI * t / b) (tumbleweed hop, gear-saw bounce), and cos (beetle).
        val periods = 1000
        val total = periods * (periods + 1) / 2
        fun arg(i: Int, full: Boolean): Double {
            // i -> (period, t) in triangular order
            var p = 1
            var k = i
            while (k >= p) { k -= p; p++ }
            return (if (full) 2.0 * PI else PI) * k / p
        }
        // precompute the args once (the triangular walk is O(n sqrt n) otherwise)
        val full = DoubleArray(total)
        val half = DoubleArray(total)
        var idx = 0
        for (p in 1..periods) for (t in 0 until p) {
            full[idx] = 2.0 * PI * t / p
            half[idx] = PI * t / p
            idx++
        }
        check(arg(total - 1, true) == full[total - 1])
        runD1("sim.wave.sin", total, { full[it] }) { sin(it) }
        runD1("sim.wave.cos", total, { full[it] }) { cos(it) }
        runD1("sim.half.sin", total, { half[it] }) { sin(it) }

        // pendulum and mace: Float angle = SWING * wave(...).toFloat(), then Float sin/cos of it.
        for ((name, swing, period) in listOf(Triple("pendulum", 0.7f, 240), Triple("mace", 1.2f, 170))) {
            val angles = FloatArray(period) { t -> swing * sin(2.0 * PI * t / period).toFloat() }
            runF1("sim.$name.sinF", period, { angles[it] }) { sin(it) }
            runF1("sim.$name.cosF", period, { angles[it] }) { cos(it) }
            // the whole bob expression, e.x + T / 2 + LENGTH * sin(angle), over a range of e.x
            val length = if (name == "pendulum") 5f * 18f else 3 * 18f + 7f
            val n = period * 200
            val acc = Acc("sim.$name.bob", n)
            for (i in 0 until n) {
                val ex = (i / period) * 18f
                val a = angles[i % period]
                val x = ex + 18f / 2 + length * sin(a)
                val y = ex + 18f / 2 - length * cos(a)
                acc.add(i, floatHex(ex) + "," + floatHex(a), x.toRawBits().toLong() shl 32 or (y.toRawBits().toLong() and 0xffffffffL), false)
            }
            acc.print()
        }
        // gear teeth: Double angle, cos/sin, then Float arithmetic.
        val gearN = 360 * 6
        val gear = Acc("sim.gear.tooth", gearN)
        for (i in 0 until gearN) {
            val t = i / 6
            val k = i % 6
            val ang = PI / 2 - 2.0 * PI * t / 360 + 2.0 * PI * k / 6
            val x = 100f + 18f / 2 + 2.5f * 18f * cos(ang).toFloat() - 10f
            val y = 36f + 18f / 2 + 2.5f * 18f * sin(ang).toFloat()
            gear.add(i, doubleHex(ang), x.toRawBits().toLong() shl 32 or (y.toRawBits().toLong() and 0xffffffffL), false)
        }
        gear.print()
        // Level.col/row: floor(x / TILE).toInt()
        val r = Rng(21)
        runL("sim.col", big, { r.uniform(-100.0, 200000.0) }) { floor(it.toFloat() / 18f).toInt().toLong() }
    }

    // ---- plain arithmetic (would catch FMA contraction or x87-style excess precision) ---------
    private fun arithmetic() {
        val r = Rng(31)
        val acc = Acc("arith.d.muladd", big)
        for (i in 0 until big) {
            val a = r.uniform(-1e3, 1e3); val b = r.uniform(-1e3, 1e3); val c = r.uniform(-1e6, 1e6)
            acc.addD(i, doubleHex(a) + "," + doubleHex(b) + "," + doubleHex(c), a * b + c)
        }
        acc.print()
        val q = Rng(32)
        val accF = Acc("arith.f.muladd", big)
        for (i in 0 until big) {
            val a = q.uniform(-1e3, 1e3).toFloat(); val b = q.uniform(-1e3, 1e3).toFloat(); val c = q.uniform(-1e6, 1e6).toFloat()
            accF.addF(i, floatHex(a) + "," + floatHex(b) + "," + floatHex(c), a * b + c)
        }
        accF.print()
        val s = Rng(33)
        val accM = Acc("arith.f.mixed", big)
        for (i in 0 until big) {
            val a = s.uniform(-1e3, 1e3).toFloat(); val b = s.uniform(-10.0, 10.0)
            // Float * Double-derived Float, then Double division: the shapes in Motion.kt
            accM.addF(i, floatHex(a) + "," + doubleHex(b), a + 0.7f * (b / 3.0).toFloat() - a / 7f)
        }
        accM.print()
    }

    // ---- toString -----------------------------------------------------------------------------
    private fun strings() {
        runS("str.d.edge", EDGE_D.size, { EDGE_D[it] }) { it.toString() }
        runSF("str.f.edge", EDGE_F.size, { EDGE_F[it] })
        val a = Rng(41)
        runSD("str.d.range", strN, { a.uniform(-1.0e4, 1.0e4) })
        val b = Rng(42)
        runSD("str.d.wide", strN, { Double.fromBits(b.next()) })
        val c = Rng(43)
        runSD("str.d.decimal", strN, { (c.next() ushr 44).toDouble() / 100.0 }) // 2-decimal values
        val d = Rng(44)
        runSF("str.f.range", strN, { d.uniform(-1.0e4, 1.0e4).toFloat() })
        val e = Rng(45)
        runSF("str.f.wide", strN, { Float.fromBits((e.next() ushr 32).toInt()) })
        val f = Rng(46)
        runSF("str.f.tile", strN, { ((f.next() ushr 40).toInt() % 100000) * 0.25f }) // positions like the sim's
        val g = Rng(47)
        runSF("str.f.small", strN, { g.uniform(-1e-3, 1e-3).toFloat() })
        val h = Rng(48)
        runSF("str.f.big", strN, { h.uniform(1e6, 1e9).toFloat() })
        // the sim's Player.toString shapes: velocities and positions as Floats
        val k = Rng(49)
        runSF("str.f.vel", strN, { var v = 0f; repeat(20) { v -= 0.45f * k.uniform(0.0, 1.0).toFloat() }; v })
    }

    // ---- runners ------------------------------------------------------------------------------
    private inline fun runD1(name: String, n: Int, input: (Int) -> Double, f: (Double) -> Double) {
        val acc = Acc(name, n)
        for (i in 0 until n) { val x = input(i); acc.addD(i, x, f(x)) }
        acc.print()
    }

    private inline fun runD2(name: String, n: Int, a: (Int) -> Double, b: (Int) -> Double, f: (Double, Double) -> Double) {
        val acc = Acc(name, n)
        for (i in 0 until n) { val x = a(i); val y = b(i); acc.addD(i, doubleHex(x) + "," + doubleHex(y), f(x, y), lazy = true) }
        acc.print()
    }

    private inline fun runF1(name: String, n: Int, input: (Int) -> Float, f: (Float) -> Float) {
        val acc = Acc(name, n)
        for (i in 0 until n) { val x = input(i); acc.addF(i, x, f(x)) }
        acc.print()
    }

    private inline fun runF2(name: String, n: Int, a: (Int) -> Float, b: (Int) -> Float, f: (Float, Float) -> Float) {
        val acc = Acc(name, n)
        for (i in 0 until n) { val x = a(i); val y = b(i); acc.addF(i, floatHex(x) + "," + floatHex(y), f(x, y)) }
        acc.print()
    }

    private inline fun runL(name: String, n: Int, input: (Int) -> Double, f: (Double) -> Long) {
        val acc = Acc(name, n)
        for (i in 0 until n) { val x = input(i); acc.add(i, if (acc.isSample(i)) doubleHex(x) else "", f(x), false) }
        acc.print()
    }

    private inline fun runS(name: String, n: Int, input: (Int) -> Double, f: (Double) -> String) {
        val acc = Acc(name, n)
        for (i in 0 until n) { val x = input(i); acc.addS(i, doubleHex(x), f(x)) }
        acc.print()
    }

    private inline fun runSD(name: String, n: Int, input: (Int) -> Double) {
        val acc = Acc(name, n)
        for (i in 0 until n) { val x = input(i); acc.addS(i, doubleHex(x), x.toString()) }
        acc.print()
    }

    private inline fun runSF(name: String, n: Int, input: (Int) -> Float) {
        val acc = Acc(name, n)
        for (i in 0 until n) { val x = input(i); acc.addS(i, floatHex(x), x.toString()) }
        acc.print()
    }
}

/** Knuth's MMIX LCG: the same sequence everywhere. */
class Rng(seed: Long) {
    private var s = seed * 0x9E3779B97F4A7C15uL.toLong() + 1
    fun next(): Long {
        s = s * 6364136223846793005L + 1442695040888963407L
        // xorshift the output so the low bits are usable too
        var z = s
        z = (z xor (z ushr 33)) * -0xae502812aa7333L
        return z xor (z ushr 29)
    }
    fun uniform(lo: Double, hi: Double): Double = lo + (next() ushr 11) * (1.0 / (1L shl 53)) * (hi - lo)
}

const val FNV_OFFSET = -0x340d631b7bdddcdbL
const val FNV_PRIME = 0x100000001b3L
const val CHUNKS = 64
const val SAMPLES = 400

fun fnv(h: Long, v: Long): Long {
    var x = h
    var w = v
    repeat(8) { x = (x xor (w and 0xff)) * FNV_PRIME; w = w ushr 8 }
    return x
}

fun doubleHex(d: Double): String = d.toRawBits().toULong().toString(16).padStart(16, '0')
fun floatHex(f: Float): String = f.toRawBits().toUInt().toString(16).padStart(8, '0')

class Acc(private val name: String, private val n: Int) {
    private var canon = FNV_OFFSET
    private var raw = FNV_OFFSET
    private var nan = 0
    private val chunks = LongArray(CHUNKS) { FNV_OFFSET }
    private val stride = maxOf(1, n / SAMPLES)
    private val samples = ArrayList<String>()

    fun isSample(i: Int) = i % stride == 0 || i < 8

    fun add(i: Int, input: String, out: Long, isNan: Boolean, canonOut: Long = out, outText: String? = null) {
        if (isNan) nan++
        raw = fnv(raw, out)
        canon = fnv(canon, canonOut)
        val c = (i.toLong() * CHUNKS / n).toInt()
        chunks[c] = fnv(chunks[c], canonOut)
        if (isSample(i)) samples += "PARITY|s|$name|$i|$input|${outText ?: out.toULong().toString(16)}"
    }

    fun addD(i: Int, x: Double, out: Double) =
        add(i, if (isSample(i)) doubleHex(x) else "", out.toRawBits(), out.isNaN(), if (out.isNaN()) 0x7ff8000000000000L else out.toRawBits(), if (isSample(i)) doubleHex(out) else null)

    @Suppress("UNUSED_PARAMETER")
    fun addD(i: Int, input: String, out: Double, lazy: Boolean = false) =
        add(i, input, out.toRawBits(), out.isNaN(), if (out.isNaN()) 0x7ff8000000000000L else out.toRawBits(), if (isSample(i)) doubleHex(out) else null)

    fun addF(i: Int, x: Float, out: Float) = addF(i, if (isSample(i)) floatHex(x) else "", out)

    fun addF(i: Int, input: String, out: Float) =
        add(i, input, out.toRawBits().toLong(), out.isNaN(), if (out.isNaN()) 0x7fc00000L else out.toRawBits().toLong(), if (isSample(i)) floatHex(out) else null)

    fun addS(i: Int, input: String, s: String) {
        var h = FNV_OFFSET
        for (ch in s) h = (h xor ch.code.toLong()) * FNV_PRIME
        h = (h xor s.length.toLong()) * FNV_PRIME
        add(i, input, h, false, h, if (isSample(i)) s else null)
    }

    fun print() {
        println("PARITY|h|$name|n=$n|canon=${canon.toULong().toString(16)}|raw=${raw.toULong().toString(16)}|nan=$nan")
        println("PARITY|c|$name|" + chunks.joinToString(",") { it.toULong().toString(16) })
        for (s in samples) println(s)
    }
}

val EDGE_D: DoubleArray = run {
    val base = doubleArrayOf(
        0.0, -0.0, Double.MIN_VALUE, -Double.MIN_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE,
        Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN,
        1.0, -1.0, 0.5, -0.5, 1.5, -1.5, 2.5, -2.5, 0.49999999999999994, -0.49999999999999994,
        PI, -PI, PI / 2, -PI / 2, PI / 4, 2 * PI, 3 * PI / 2, 1e-300, 1e300, 1e22, -1e22, 1e-8,
        2.2250738585072014E-308, 4503599627370496.5, 4503599627370497.0, 9007199254740993.0,
        709.782712893384, 710.0, -745.1332191019411, -746.0, 2.0, 10.0, 0.1, 1e15, 1e16, 1e17,
        2147483647.5, -2147483648.5, 1e10, 123456.789, 0.001, 100.0,
    )
    val more = ArrayList<Double>()
    for (b in base) { more += b; if (b.isFinite()) { more += b.nextUp(); more += b.nextDown() } }
    more.toDoubleArray()
}

val EDGE_F: FloatArray = run {
    val base = floatArrayOf(
        0f, -0f, Float.MIN_VALUE, -Float.MIN_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE,
        Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NaN,
        1f, -1f, 0.5f, -0.5f, 1.5f, -1.5f, 2.5f, -2.5f, 0.49999997f, PI.toFloat(), (PI / 2).toFloat(),
        0.7f, 1.2f, 18f, 9f, 90f, 61f, 1e-8f, 1e10f, 1e-3f, 1e7f, 16777217f, 8388608.5f, 0.1f, 0.45f,
        2147483647f, 123456.79f, 3.4e38f, 1.17549435E-38f,
    )
    val more = ArrayList<Float>()
    for (b in base) { more += b; if (b.isFinite()) { more += b.nextUp(); more += b.nextDown() } }
    more.toFloatArray()
}
