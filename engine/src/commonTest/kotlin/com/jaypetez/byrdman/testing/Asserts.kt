package com.jaypetez.byrdman.testing

import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.test.assertTrue as ktAssertTrue
import kotlin.test.fail as ktFail

/*
 * JUnit 4's `org.junit.Assert`, in common Kotlin (#29). The app's tests were written against JUnit,
 * whose asserts take the message first; kotlin.test takes it last. These keep JUnit's overloads and
 * meaning, so the tests moved to commonTest unchanged and run on the iOS simulator too: only their
 * imports changed. Each fails through kotlin.test, which the JVM reports as JUnit does.
 */

private fun msg(message: String?, detail: String) = if (message.isNullOrEmpty()) detail else "$message: $detail"

fun fail(message: String?): Nothing = ktFail(message)

fun assertTrue(condition: Boolean) = ktAssertTrue(condition)

fun assertTrue(message: String?, condition: Boolean) = ktAssertTrue(condition, message)

fun assertFalse(condition: Boolean) = ktAssertTrue(!condition)

fun assertFalse(message: String?, condition: Boolean) = ktAssertTrue(!condition, message)

/** Equal by `equals`, as JUnit's `assertEquals(Object, Object)`. */
fun assertEquals(expected: Any?, actual: Any?) = assertEquals(null, expected, actual)

fun assertEquals(message: String?, expected: Any?, actual: Any?) {
    if (expected != actual) ktFail(msg(message, "expected:<$expected> but was:<$actual>"))
}

/** JUnit's `assertEquals(Object[], Object[])`: equal element by element (it calls assertArrayEquals). */
fun assertEquals(expected: Array<*>, actual: Array<*>) = assertArrayEquals(null, expected, actual)

fun assertEquals(message: String?, expected: Array<*>, actual: Array<*>) = assertArrayEquals(message, expected, actual)

/** Within [delta], or exactly equal (both NaN, both the same infinity), as JUnit compares doubles. */
fun assertEquals(expected: Double, actual: Double, delta: Double) = assertEquals(null, expected, actual, delta)

fun assertEquals(message: String?, expected: Double, actual: Double, delta: Double) {
    if (doubleDiffers(expected, actual, delta)) ktFail(msg(message, "expected:<$expected> but was:<$actual>"))
}

fun assertEquals(expected: Float, actual: Float, delta: Float) = assertEquals(null, expected, actual, delta)

fun assertEquals(message: String?, expected: Float, actual: Float, delta: Float) {
    if (floatDiffers(expected, actual, delta)) ktFail(msg(message, "expected:<$expected> but was:<$actual>"))
}

fun assertNotEquals(unexpected: Any?, actual: Any?) = assertNotEquals(null, unexpected, actual)

fun assertNotEquals(message: String?, unexpected: Any?, actual: Any?) {
    if (unexpected == actual) ktFail(msg(message, "Values should be different. Actual: $actual"))
}

fun assertNull(actual: Any?) = assertNull(null, actual)

fun assertNull(message: String?, actual: Any?) {
    if (actual != null) ktFail(msg(message, "expected null, but was:<$actual>"))
}

fun assertNotNull(actual: Any?) = assertNotNull(null, actual)

fun assertNotNull(message: String?, actual: Any?) {
    if (actual == null) ktFail(message ?: "expected not null")
}

fun assertSame(expected: Any?, actual: Any?) = assertSame(null, expected, actual)

fun assertSame(message: String?, expected: Any?, actual: Any?) {
    if (expected !== actual) ktFail(msg(message, "expected same:<$expected> was not:<$actual>"))
}

fun assertNotSame(unexpected: Any?, actual: Any?) = assertNotSame(null, unexpected, actual)

fun assertNotSame(message: String?, unexpected: Any?, actual: Any?) {
    if (unexpected === actual) ktFail(msg(message, "expected not same"))
}

fun assertArrayEquals(expected: Array<*>, actual: Array<*>) = assertArrayEquals(null, expected, actual)

fun assertArrayEquals(message: String?, expected: Array<*>, actual: Array<*>) =
    sameElements(message, expected.size, actual.size) { expected[it] == actual[it] }

fun assertArrayEquals(expected: IntArray, actual: IntArray) = assertArrayEquals(null, expected, actual)

fun assertArrayEquals(message: String?, expected: IntArray, actual: IntArray) =
    sameElements(message, expected.size, actual.size) { expected[it] == actual[it] }

fun assertArrayEquals(expected: ByteArray, actual: ByteArray) = assertArrayEquals(null, expected, actual)

fun assertArrayEquals(message: String?, expected: ByteArray, actual: ByteArray) =
    sameElements(message, expected.size, actual.size) { expected[it] == actual[it] }

fun assertArrayEquals(expected: BooleanArray, actual: BooleanArray) = assertArrayEquals(null, expected, actual)

fun assertArrayEquals(message: String?, expected: BooleanArray, actual: BooleanArray) =
    sameElements(message, expected.size, actual.size) { expected[it] == actual[it] }

fun assertArrayEquals(expected: LongArray, actual: LongArray) = assertArrayEquals(null, expected, actual)

fun assertArrayEquals(message: String?, expected: LongArray, actual: LongArray) =
    sameElements(message, expected.size, actual.size) { expected[it] == actual[it] }

fun assertArrayEquals(expected: FloatArray, actual: FloatArray, delta: Float) = assertArrayEquals(null, expected, actual, delta)

fun assertArrayEquals(message: String?, expected: FloatArray, actual: FloatArray, delta: Float) =
    sameElements(message, expected.size, actual.size) { !floatDiffers(expected[it], actual[it], delta) }

fun assertArrayEquals(expected: DoubleArray, actual: DoubleArray, delta: Double) = assertArrayEquals(null, expected, actual, delta)

fun assertArrayEquals(message: String?, expected: DoubleArray, actual: DoubleArray, delta: Double) =
    sameElements(message, expected.size, actual.size) { !doubleDiffers(expected[it], actual[it], delta) }

private inline fun sameElements(message: String?, expectedSize: Int, actualSize: Int, same: (Int) -> Boolean) {
    if (expectedSize != actualSize) ktFail(msg(message, "array lengths differed, expected.length=$expectedSize actual.length=$actualSize"))
    for (i in 0 until expectedSize) if (!same(i)) ktFail(msg(message, "arrays first differed at element [$i]"))
}

private fun doubleDiffers(a: Double, b: Double, delta: Double) = !(a == b || (a.isNaN() && b.isNaN()) || abs(a - b) <= delta)

private fun floatDiffers(a: Float, b: Float, delta: Float) = !(a == b || (a.isNaN() && b.isNaN()) || abs(a - b) <= delta)

/**
 * `String.format` for the few patterns the tests' messages use (it is JVM-only): `%d`, `%s`, `%x` and
 * `%X` with an optional `0` flag and width (`%08x`, `%06X`), `%.Nf` (half up, as Java rounds) and `%%`.
 * Hex prints an Int or Long as unsigned two's complement, as Java does.
 */
fun String.format(vararg args: Any?): String {
    val out = StringBuilder()
    var next = 0
    var i = 0
    while (i < length) {
        val c = this[i]
        if (c != '%') {
            out.append(c)
            i++
            continue
        }
        val m = SPEC.matchAt(this, i) ?: error("unsupported format at $i in \"$this\"")
        i += m.value.length
        val (zero, width, precision, conv) = m.destructured
        if (conv == "%") {
            out.append('%')
            continue
        }
        val arg = args[next++]
        val text = when (conv) {
            "d" -> arg.toString()
            "s" -> arg.toString()
            "x", "X" -> when (arg) {
                is Int -> arg.toUInt().toString(16)
                is Long -> arg.toULong().toString(16)
                else -> error("%x of $arg")
            }.let { if (conv == "X") it.uppercase() else it }
            "f" -> fixed((arg as Number).toDouble(), precision.ifEmpty { "6" }.toInt())
            else -> error("unsupported %$conv")
        }
        val w = width.toIntOrNull() ?: 0
        out.append(if (zero.isNotEmpty()) text.padStart(w, '0') else text.padStart(w))
    }
    return out.toString()
}

private val SPEC = Regex("""%(0?)(\d*)(?:\.(\d+))?([dsxXf%])""")

private fun fixed(v: Double, digits: Int): String {
    if (v.isNaN() || v.isInfinite()) return v.toString()
    var scale = 1L
    repeat(digits) { scale *= 10 }
    val n = (abs(v) * scale).roundToLong()
    val whole = (n / scale).toString()
    val frac = (n % scale).toString().padStart(digits, '0')
    val sign = if (v < 0 && n != 0L) "-" else ""
    return if (digits == 0) sign + whole else "$sign$whole.$frac"
}
