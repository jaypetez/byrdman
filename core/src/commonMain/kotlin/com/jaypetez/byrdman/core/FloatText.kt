/*
 * The shortest-digits search below is a Kotlin port of Ryu's f2s (https://github.com/ulfjack/ryu,
 * f2s.c), Copyright 2018 Ulf Adams, used under the Apache License 2.0 (Ryu is dual-licensed Apache
 * 2.0 or Boost 1.0). Apache 2.0 is compatible with this project's GPL-3.0-or-later.
 */
package com.jaypetez.byrdman.core

/**
 * A Float as text, exactly as the JVM's `Float.toString` prints it (#28), on every platform.
 *
 * The fingerprint ([Game.fingerprint]), hashed into ghost stamps, prints the player's position,
 * shots, rocks and more. `Float.toString` is not the same everywhere: Kotlin/Native prints a tie
 * between two shortest decimals the other way (`-6263.40625f` is `-6263.4062` on the JVM and
 * `-6263.4063` on iOS: docs/research/KN-MATH.md). So the sim prints through [Float.text]:
 * the platform's own `Float.toString` on the JVM and Android, this on iOS. A JVM test
 * checks this against `Float.toString` over millions of values (FloatTextJvmTest), and a device test
 * against Android's over sampled values the sim prints, every power of two, and 13 known
 * differences (FloatTextDeviceTest).
 *
 * The rules (the JVM's): the fewest significant digits that read back as the same Float; of
 * those, the decimal closest to its exact value (a tie goes to the even digit); with only one
 * digit, the closest of one or two digits. Plain notation from 10^-3 up to (not including) 10^7,
 * with at least one digit after the point (`100.0`); otherwise `1.0E10`, `1.4E-45`.
 */
object FloatText {

    fun of(f: Float): String {
        if (f.isNaN()) return "NaN"
        if (f == Float.POSITIVE_INFINITY) return "Infinity"
        if (f == Float.NEGATIVE_INFINITY) return "-Infinity"
        val bits = f.toRawBits()
        val negative = bits < 0
        if (bits and 0x7fffffff == 0) return if (negative) "-0.0" else "0.0"
        val ieeeMantissa = bits and 0x7fffff
        val ieeeExponent = (bits ushr 23) and 0xff
        var (digits, exponent) = shortest(ieeeMantissa, ieeeExponent)
        while (digits % 10 == 0L) { digits /= 10; exponent++ }
        return format(negative, digits.toString(), exponent)
    }

    /** [digits] × 10^[exponent], laid out as `Float.toString` does. */
    private fun format(negative: Boolean, digits: String, exponent: Int): String {
        val n = digits.length
        val sci = n - 1 + exponent // the power of ten of the first digit
        val sb = StringBuilder(n + 8)
        if (negative) sb.append('-')
        if (sci in -3..6) {
            when {
                exponent >= 0 -> { sb.append(digits); repeat(exponent) { sb.append('0') }; sb.append(".0") }
                sci >= 0 -> sb.append(digits, 0, n + exponent).append('.').append(digits, n + exponent, n)
                else -> { sb.append("0."); repeat(-sci - 1) { sb.append('0') }; sb.append(digits) }
            }
        } else {
            sb.append(digits[0]).append('.')
            if (n > 1) sb.append(digits, 1, n) else sb.append('0')
            sb.append('E').append(sci)
        }
        return sb.toString()
    }

    private const val MANTISSA_BITS = 23
    private const val BIAS = 127
    private const val POW5_INV_BITCOUNT = 59
    private const val POW5_BITCOUNT = 61

    /** ceil(log2(5^e)) for e > 0 (1 for e = 0): the bit length of 5^e. */
    private fun pow5bits(e: Int): Int = ((e * 1217359) ushr 19) + 1
    private fun log10Pow2(e: Int): Int = (e * 78913) ushr 18
    private fun log10Pow5(e: Int): Int = (e * 732923) ushr 20

    private fun pow5Factor(v: Long): Int {
        var value = v
        var count = 0
        while (value % 5 == 0L) { value /= 5; count++ }
        return count
    }

    private fun multipleOfPowerOf5(value: Long, p: Int) = pow5Factor(value) >= p
    private fun multipleOfPowerOf2(value: Long, p: Int) = value and ((1L shl p) - 1) == 0L

    /** (m × factor) >> shift, for m < 2^32, factor < 2^62, shift > 32. */
    private fun mulShift32(m: Long, factor: Long, shift: Int): Long {
        val factorLo = factor and 0xffffffffL
        val factorHi = factor ushr 32
        val bits0 = m * factorLo
        val bits1 = m * factorHi
        val sum = (bits0 ushr 32) + bits1
        return sum ushr (shift - 32)
    }

    private fun mulPow5InvDivPow2(m: Long, q: Int, j: Int) = mulShift32(m, POW5_INV_SPLIT[q], j)
    private fun mulPow5divPow2(m: Long, i: Int, j: Int) = mulShift32(m, POW5_SPLIT[i], j)

    /** Ryu's f2d: the shortest decimal (digits, power of ten) that reads back as the float. */
    private fun shortest(ieeeMantissa: Int, ieeeExponent: Int): Pair<Long, Int> {
        val e2: Int
        val m2: Long
        if (ieeeExponent == 0) {
            e2 = 1 - BIAS - MANTISSA_BITS - 2
            m2 = ieeeMantissa.toLong()
        } else {
            e2 = ieeeExponent - BIAS - MANTISSA_BITS - 2
            m2 = (1L shl MANTISSA_BITS) or ieeeMantissa.toLong()
        }
        val acceptBounds = (m2 and 1L) == 0L

        // The interval of decimals that read back as this float, scaled by 4.
        val mv = 4 * m2
        val mp = 4 * m2 + 2
        val mmShift = if (ieeeMantissa != 0 || ieeeExponent <= 1) 1 else 0
        val mm = 4 * m2 - 1 - mmShift

        var vr: Long
        var vp: Long
        var vm: Long
        val e10: Int
        var vmIsTrailingZeros = false
        var vrIsTrailingZeros = false
        var lastRemovedDigit = 0
        // The digit under vr, as the 2-digit rounding below needs it even when the loop removes none.
        val digitBelow: Int
        if (e2 >= 0) {
            val q = log10Pow2(e2)
            e10 = q
            val k = POW5_INV_BITCOUNT + pow5bits(q) - 1
            val i = -e2 + q + k
            vr = mulPow5InvDivPow2(mv, q, i)
            vp = mulPow5InvDivPow2(mp, q, i)
            vm = mulPow5InvDivPow2(mm, q, i)
            digitBelow = if (q != 0) {
                val l = POW5_INV_BITCOUNT + pow5bits(q - 1) - 1
                (mulPow5InvDivPow2(mv, q - 1, -e2 + q - 1 + l) % 10).toInt()
            } else 0
            if (q != 0 && (vp - 1) / 10 <= vm / 10) lastRemovedDigit = digitBelow
            if (q <= 9) {
                // Only one of mp, mv and mm can be a multiple of 5, if any.
                if (mv % 5 == 0L) {
                    vrIsTrailingZeros = multipleOfPowerOf5(mv, q)
                } else if (acceptBounds) {
                    vmIsTrailingZeros = multipleOfPowerOf5(mm, q)
                } else if (multipleOfPowerOf5(mp, q)) {
                    vp--
                }
            }
        } else {
            val q = log10Pow5(-e2)
            e10 = q + e2
            val i = -e2 - q
            val k = pow5bits(i) - POW5_BITCOUNT
            var j = q - k
            vr = mulPow5divPow2(mv, i, j)
            vp = mulPow5divPow2(mp, i, j)
            vm = mulPow5divPow2(mm, i, j)
            digitBelow = if (q != 0) {
                j = q - 1 - (pow5bits(i + 1) - POW5_BITCOUNT)
                (mulPow5divPow2(mv, i + 1, j) % 10).toInt()
            } else 0
            if (q != 0 && (vp - 1) / 10 <= vm / 10) lastRemovedDigit = digitBelow
            if (q <= 1) {
                // mv = 4 * m2 has at least two trailing 0 bits.
                vrIsTrailingZeros = true
                if (acceptBounds) {
                    // mm = mv - 1 - mmShift has 1 trailing 0 bit iff mmShift == 1.
                    vmIsTrailingZeros = mmShift == 1
                } else {
                    // mp = mv + 2 always has at least one trailing 0 bit.
                    vp--
                }
            } else if (q < 31) {
                vrIsTrailingZeros = multipleOfPowerOf2(mv, q - 1)
            }
        }
        // For the one-digit case below: vr before any digit is removed, and whether the exact
        // value has nothing under the digit below it.
        val vr0 = vr
        val exact0 = vrIsTrailingZeros

        // The shortest decimal in the interval.
        var removed = 0
        var output: Long
        if (vmIsTrailingZeros || vrIsTrailingZeros) {
            while (vp / 10 > vm / 10) {
                vmIsTrailingZeros = vmIsTrailingZeros && vm % 10 == 0L
                vrIsTrailingZeros = vrIsTrailingZeros && lastRemovedDigit == 0
                lastRemovedDigit = (vr % 10).toInt()
                vr /= 10; vp /= 10; vm /= 10
                removed++
            }
            if (vmIsTrailingZeros) {
                while (vm % 10 == 0L) {
                    vrIsTrailingZeros = vrIsTrailingZeros && lastRemovedDigit == 0
                    lastRemovedDigit = (vr % 10).toInt()
                    vr /= 10; vp /= 10; vm /= 10
                    removed++
                }
            }
            if (vrIsTrailingZeros && lastRemovedDigit == 5 && vr % 2 == 0L) {
                lastRemovedDigit = 4 // exactly half way: round to even
            }
            output = vr + if ((vr == vm && (!acceptBounds || !vmIsTrailingZeros)) || lastRemovedDigit >= 5) 1 else 0
        } else {
            while (vp / 10 > vm / 10) {
                lastRemovedDigit = (vr % 10).toInt()
                vr /= 10; vp /= 10; vm /= 10
                removed++
            }
            output = vr + if (vr == vm || lastRemovedDigit >= 5) 1 else 0
        }
        var exponent = e10 + removed
        while (output % 10 == 0L) { output /= 10; exponent++ }
        if (output >= 10) return output to exponent

        // One significant digit: the JVM takes the closest decimal of one or two digits instead
        // (Float.MIN_VALUE is 1.4E-45, not 1E-45). That is the value rounded to two digits, which
        // only differs from the one digit for the few-bit subnormals.
        var r = vr0
        var below = digitBelow
        var exact = exact0
        var drop = 0
        while (r >= 100) {
            exact = exact && below == 0
            below = (r % 10).toInt()
            r /= 10
            drop++
        }
        if (r < 10) return output to exponent // already short: nothing to round
        val up = below > 5 || (below == 5 && (!exact || r % 2 == 1L))
        return (r + if (up) 1 else 0) to e10 + drop
    }

    // POW5_SPLIT[i] = the top 61 bits of 5^i (one more than Ryu's 47: the digit under a subnormal's value reads 5^47); POW5_INV_SPLIT[i] = floor(2^(bitlength(5^i) - 1 + 59) / 5^i) + 1.
    // FloatTextTest (jvmTest) recomputes both with BigInteger.
    internal val POW5_SPLIT = longArrayOf(
        0x1000000000000000L, 0x1400000000000000L, 0x1900000000000000L, 0x1f40000000000000L, 0x1388000000000000L,
        0x186a000000000000L, 0x1e84800000000000L, 0x1312d00000000000L, 0x17d7840000000000L, 0x1dcd650000000000L,
        0x12a05f2000000000L, 0x174876e800000000L, 0x1d1a94a200000000L, 0x12309ce540000000L, 0x16bcc41e90000000L,
        0x1c6bf52634000000L, 0x11c37937e0800000L, 0x16345785d8a00000L, 0x1bc16d674ec80000L, 0x1158e460913d0000L,
        0x15af1d78b58c4000L, 0x1b1ae4d6e2ef5000L, 0x10f0cf064dd59200L, 0x152d02c7e14af680L, 0x1a784379d99db420L,
        0x108b2a2c28029094L, 0x14adf4b7320334b9L, 0x19d971e4fe8401e7L, 0x1027e72f1f128130L, 0x1431e0fae6d7217cL,
        0x193e5939a08ce9dbL, 0x1f8def8808b02452L, 0x13b8b5b5056e16b3L, 0x18a6e32246c99c60L, 0x1ed09bead87c0378L,
        0x13426172c74d822bL, 0x1812f9cf7920e2b6L, 0x1e17b84357691b64L, 0x12ced32a16a1b11eL, 0x178287f49c4a1d66L,
        0x1d6329f1c35ca4bfL, 0x125dfa371a19e6f7L, 0x16f578c4e0a060b5L, 0x1cb2d6f618c878e3L, 0x11efc659cf7d4b8dL,
        0x166bb7f0435c9e71L, 0x1c06a5ec5433c60dL, 0x118427b3b4a05bc8L,
    )
    internal val POW5_INV_SPLIT = longArrayOf(
        0x800000000000001L, 0x666666666666667L, 0x51eb851eb851eb9L, 0x4189374bc6a7efaL, 0x68db8bac710cb2aL,
        0x53e2d6238da3c22L, 0x431bde82d7b634eL, 0x6b5fca6af2bd216L, 0x55e63b88c230e78L, 0x44b82fa09b5a52dL,
        0x6df37f675ef6eaeL, 0x57f5ff85e592558L, 0x465e6604b7a8447L, 0x709709a125da071L, 0x5a126e1a84ae6c1L,
        0x480ebe7b9d58567L, 0x734aca5f6226f0bL, 0x5c3bd5191b525a3L, 0x49c97747490eae9L, 0x760f253edb4ab0eL,
        0x5e72843249088d8L, 0x4b8ed0283a6d3e0L, 0x78e480405d7b966L, 0x60b6cd004ac9452L, 0x4d5f0a66a23a9dbL,
        0x7bcb43d769f762bL, 0x63090312bb2c4efL, 0x4f3a68dbc8f03f3L, 0x7ec3daf94180651L, 0x65697bfa9acd1daL,
        0x51212ffbaf0a7e2L,
    )
}

/**
 * This Float as the JVM's `Float.toString` prints it, on every platform (#28). On the JVM (Android
 * included) it *is* `Float.toString`, so Android's text, and every ghost stamp saved there, cannot
 * change. Android's runtime prints some values the old way (more digits than the shortest: at 10^7
 * and up, subnormals, and 13 known powers of two below 10^-3; FloatTextDeviceTest), which no port
 * could match without changing the JVM's. So iOS and Android agree on the values the sim prints as
 * far as that test reaches, not on every Float. On iOS it is
 * [FloatText], which equals the JVM's `Float.toString` (FloatTextJvmTest).
 */
internal val Float.text: String get() = floatText(this)

internal expect fun floatText(f: Float): String

/** A Float list as `List.toString` prints it (`[1.5, 2.0]`), with [FloatText]. */
internal fun Iterable<Float>.text(): String = joinToString(", ", "[", "]") { it.text }
