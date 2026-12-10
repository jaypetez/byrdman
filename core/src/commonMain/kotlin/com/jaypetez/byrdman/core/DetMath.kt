/*
 * ====================================================
 * Copyright (C) 1993 by Sun Microsystems, Inc. All rights reserved.
 *
 * Developed at SunSoft, a Sun Microsystems, Inc. business.
 * Permission to use, copy, modify, and distribute this
 * software is freely granted, provided that this notice
 * is preserved.
 * ====================================================
 *
 * Kotlin port of fdlibm 5.3 (k_sin.c, k_cos.c, s_sin.c, s_cos.c, e_rem_pio2.c, k_rem_pio2.c,
 * s_atan.c, e_atan2.c): the algorithms behind java.lang.StrictMath. From the spike for #28 (R2):
 * docs/research/KN-MATH.md.
 */
package com.jaypetez.byrdman.core

import kotlin.math.floor

/**
 * Deterministic sin, cos and atan2: the same bits on every platform. Built only from operations
 * the spike proved bit-identical across JVM (x86_64, arm64) and Kotlin/Native (macOS, iOS
 * simulator): `+ - * /`, `floor`, Int/Double conversions and raw-bit manipulation.
 *
 * Every product is rounded before it is added (Kotlin never fuses `a * b + c` on the JVM, and
 * Kotlin/Native emits plain `fmul`/`fadd` without the LLVM `contract` flag; the spike's
 * `arith.*.muladd` sets and DetMathTest's golden hashes check that).
 *
 * The sim uses it for every sin, cos and atan2 that can reach its state, the fingerprint or a stamp
 * (#28): `kotlin.math` gives different bits on the JVM, on Android and on iOS. A test
 * (NoPlatformMathTest) fails on any direct transcendental call in core's common code.
 */
object DetMath {
    // ---- bit helpers -------------------------------------------------------------------------
    private fun hi(x: Double): Int = (x.toRawBits() ushr 32).toInt()
    private fun lo(x: Double): Int = x.toRawBits().toInt()
    private fun fromHiLo(h: Int, l: Int): Double = Double.fromBits((h.toLong() shl 32) or (l.toLong() and 0xffffffffL))
    private fun fabs(x: Double): Double = Double.fromBits(x.toRawBits() and 0x7fffffffffffffffL)

    /** x * 2^n, exact (the callers stay in the normal range; split steps guard the extremes). */
    private fun scalbn(x: Double, n: Int): Double {
        var r = x
        var k = n
        while (k > 1000) { r *= TWO_1000; k -= 1000 }
        while (k < -1000) { r *= TWO_M1000; k += 1000 }
        return r * Double.fromBits((k + 1023).toLong() shl 52)
    }

    private val TWO_1000 = Double.fromBits((1000L + 1023) shl 52)
    private val TWO_M1000 = Double.fromBits((-1000L + 1023) shl 52)

    // ---- k_sin.c -----------------------------------------------------------------------------
    private const val S1 = -1.66666666666666324348e-01
    private const val S2 = 8.33333333332248946124e-03
    private const val S3 = -1.98412698298579493134e-04
    private const val S4 = 2.75573137070700676789e-06
    private const val S5 = -2.50507602534068634195e-08
    private const val S6 = 1.58969099521155010221e-10

    private fun kernelSin(x: Double, y: Double, iy: Int): Double {
        val ix = hi(x) and 0x7fffffff
        if (ix < 0x3e400000) { // |x| < 2**-27
            if (x.toInt() == 0) return x
        }
        val z = x * x
        val v = z * x
        val r = S2 + z * (S3 + z * (S4 + z * (S5 + z * S6)))
        return if (iy == 0) x + v * (S1 + z * r)
        else x - ((z * (0.5 * y - v * r) - y) - v * S1)
    }

    // ---- k_cos.c -----------------------------------------------------------------------------
    private const val C1 = 4.16666666666666019037e-02
    private const val C2 = -1.38888888888741095749e-03
    private const val C3 = 2.48015872894767294178e-05
    private const val C4 = -2.75573143513906633035e-07
    private const val C5 = 2.08757232129817482790e-09
    private const val C6 = -1.13596475577881948265e-11

    private fun kernelCos(x: Double, y: Double): Double {
        val ix = hi(x) and 0x7fffffff
        if (ix < 0x3e400000) { // |x| < 2**-27
            if (x.toInt() == 0) return 1.0
        }
        val z = x * x
        val r = z * (C1 + z * (C2 + z * (C3 + z * (C4 + z * (C5 + z * C6)))))
        if (ix < 0x3FD33333) { // |x| < 0.3
            return 1.0 - (0.5 * z - (z * r - x * y))
        }
        val qx = if (ix > 0x3fe90000) 0.28125 else fromHiLo(ix - 0x00200000, 0) // x/4
        val hz = 0.5 * z - qx
        val a = 1.0 - qx
        return a - (hz - (z * r - x * y))
    }

    // ---- s_sin.c / s_cos.c -------------------------------------------------------------------
    fun sin(x: Double): Double {
        val ix = hi(x) and 0x7fffffff
        if (ix <= 0x3fe921fb) return kernelSin(x, 0.0, 0)
        if (ix >= 0x7ff00000) return x - x // NaN
        return remPio2(x) { n, y0, y1 ->
            when (n and 3) {
                0 -> kernelSin(y0, y1, 1)
                1 -> kernelCos(y0, y1)
                2 -> -kernelSin(y0, y1, 1)
                else -> -kernelCos(y0, y1)
            }
        }
    }

    fun cos(x: Double): Double {
        val ix = hi(x) and 0x7fffffff
        if (ix <= 0x3fe921fb) return kernelCos(x, 0.0)
        if (ix >= 0x7ff00000) return x - x
        return remPio2(x) { n, y0, y1 ->
            when (n and 3) {
                0 -> kernelCos(y0, y1)
                1 -> -kernelSin(y0, y1, 1)
                2 -> -kernelCos(y0, y1)
                else -> kernelSin(y0, y1, 1)
            }
        }
    }

    fun sin(x: Float): Float = sin(x.toDouble()).toFloat()
    fun cos(x: Float): Float = cos(x.toDouble()).toFloat()
    fun atan2(y: Float, x: Float): Float = atan2(y.toDouble(), x.toDouble()).toFloat()

    // ---- e_rem_pio2.c ------------------------------------------------------------------------
    private val TWO_OVER_PI = intArrayOf(
        0xA2F983, 0x6E4E44, 0x1529FC, 0x2757D1, 0xF534DD, 0xC0DB62,
        0x95993C, 0x439041, 0xFE5163, 0xABDEBB, 0xC561B7, 0x246E3A,
        0x424DD2, 0xE00649, 0x2EEA09, 0xD1921C, 0xFE1DEB, 0x1CB129,
        0xA73EE8, 0x8235F5, 0x2EBB44, 0x84E99C, 0x7026B4, 0x5F7E41,
        0x3991D6, 0x398353, 0x39F49C, 0x845F8B, 0xBDF928, 0x3B1FF8,
        0x97FFDE, 0x05980F, 0xEF2F11, 0x8B5A0A, 0x6D1F6D, 0x367ECF,
        0x27CB09, 0xB74F46, 0x3F669E, 0x5FEA2D, 0x7527BA, 0xC7EBE5,
        0xF17B3D, 0x0739F7, 0x8A5292, 0xEA6BFB, 0x5FB11F, 0x8D5D08,
        0x560330, 0x46FC7B, 0x6BABF0, 0xCFBC20, 0x9AF436, 0x1DA9E3,
        0x91615E, 0xE61B08, 0x659985, 0x5F14A0, 0x68408D, 0xFFD880,
        0x4D7327, 0x310606, 0x1556CA, 0x73A8C9, 0x60E27B, 0xC08C6B,
    )

    private val NPIO2_HW = intArrayOf(
        0x3FF921FB, 0x400921FB, 0x4012D97C, 0x401921FB, 0x401F6A7A, 0x4022D97C,
        0x4025FDBB, 0x402921FB, 0x402C463A, 0x402F6A7A, 0x4031475C, 0x4032D97C,
        0x40346B9C, 0x4035FDBB, 0x40378FDB, 0x403921FB, 0x403AB41B, 0x403C463A,
        0x403DD85A, 0x403F6A7A, 0x40407E4C, 0x4041475C, 0x4042106C, 0x4042D97C,
        0x4043A28C, 0x40446B9C, 0x404534AC, 0x4045FDBB, 0x4046C6CB, 0x40478FDB,
        0x404858EB, 0x404921FB,
    )

    private const val TWO24 = 1.67772160000000000000e+07
    private const val TWON24 = 5.96046447753906250000e-08
    private const val INVPIO2 = 6.36619772367581382433e-01
    private const val PIO2_1 = 1.57079632673412561417e+00
    private const val PIO2_1T = 6.07710050650619224932e-11
    private const val PIO2_2 = 6.07710050630396597660e-11
    private const val PIO2_2T = 2.02226624879595063154e-21
    private const val PIO2_3 = 2.02226624871116645580e-21
    private const val PIO2_3T = 8.47842766036889956997e-32

    /**
     * Calls [k] with n and y0 + y1 = x - n*pi/2. Inline, with y0 and y1 in locals, so the sim's
     * arguments (|x| up to 2^19 pi/2) allocate nothing: the renderer calls sin and cos every frame.
     * Only huge arguments use arrays.
     */
    private inline fun <R> remPio2(x: Double, k: (n: Int, y0: Double, y1: Double) -> R): R {
        var y0: Double
        var y1: Double
        val hx = hi(x)
        val ix = hx and 0x7fffffff
        if (ix <= 0x3fe921fb) { y0 = x; y1 = 0.0; return k(0, y0, y1) }
        if (ix < 0x4002d97c) { // |x| < 3pi/4, special case with n=+-1
            if (hx > 0) {
                var z = x - PIO2_1
                if (ix != 0x3ff921fb) {
                    y0 = z - PIO2_1T
                    y1 = (z - y0) - PIO2_1T
                } else { // near pi/2, use 33+33+53 bit pi
                    z -= PIO2_2
                    y0 = z - PIO2_2T
                    y1 = (z - y0) - PIO2_2T
                }
                return k(1, y0, y1)
            } else {
                var z = x + PIO2_1
                if (ix != 0x3ff921fb) {
                    y0 = z + PIO2_1T
                    y1 = (z - y0) + PIO2_1T
                } else {
                    z += PIO2_2
                    y0 = z + PIO2_2T
                    y1 = (z - y0) + PIO2_2T
                }
                return k(-1, y0, y1)
            }
        }
        if (ix <= 0x413921fb) { // |x| ~<= 2^19*(pi/2), medium size
            var t = fabs(x)
            val tq = t * INVPIO2
            val n = (tq + 0.5).toInt()
            val fn = n.toDouble()
            val fp1 = fn * PIO2_1
            var r = t - fp1
            var w = fn * PIO2_1T // 1st round good to 85 bit
            if (n < 32 && ix != NPIO2_HW[n - 1]) {
                y0 = r - w
            } else {
                val j = ix shr 20
                y0 = r - w
                var i = j - ((hi(y0) shr 20) and 0x7ff)
                if (i > 16) { // 2nd iteration needed, good to 118
                    t = r
                    w = fn * PIO2_2
                    r = t - w
                    val p2t = fn * PIO2_2T
                    w = p2t - ((t - r) - w)
                    y0 = r - w
                    i = j - ((hi(y0) shr 20) and 0x7ff)
                    if (i > 49) { // 3rd iteration, 151 bits acc
                        t = r
                        w = fn * PIO2_3
                        r = t - w
                        val p3t = fn * PIO2_3T
                        w = p3t - ((t - r) - w)
                        y0 = r - w
                    }
                }
            }
            y1 = (r - y0) - w
            if (hx < 0) { y0 = -y0; y1 = -y1; return k(-n, y0, y1) }
            return k(n, y0, y1)
        }
        if (ix >= 0x7ff00000) { y0 = x - x; y1 = y0; return k(0, y0, y1) } // inf or NaN
        // all other (large) arguments: z = scalbn(|x|, ilogb(x) - 23)
        val lx = lo(x)
        val e0 = (ix shr 20) - 1046 // e0 = ilogb(z) - 23
        var z = fromHiLo(ix - (e0 shl 20), lx)
        val tx = DoubleArray(3)
        for (i in 0 until 2) {
            tx[i] = z.toInt().toDouble()
            z = (z - tx[i]) * TWO24
        }
        tx[2] = z
        var nx = 3
        while (tx[nx - 1] == 0.0) nx-- // skip zero terms
        val y = DoubleArray(2)
        val n = kernelRemPio2(tx, y, e0, nx)
        if (hx < 0) { y[0] = -y[0]; y[1] = -y[1]; return k(-n, y[0], y[1]) }
        return k(n, y[0], y[1])
    }

    // ---- k_rem_pio2.c (prec = 2, i.e. 53-bit doubles: jk = 4) --------------------------------
    private val PIO2 = doubleArrayOf(
        1.57079625129699707031e+00,
        7.54978941586159635335e-08,
        5.39030252995776476554e-15,
        3.28200341580791294123e-22,
        1.27065575308067607349e-29,
        1.22933308981111328932e-36,
        2.73370053816464559624e-44,
        2.16741683877804819444e-51,
    )

    private fun kernelRemPio2(x: DoubleArray, y: DoubleArray, e0: Int, nx: Int): Int {
        val ipio2 = TWO_OVER_PI
        val jk = 4
        val jp = jk
        val iq = IntArray(20)
        val f = DoubleArray(20)
        val fq = DoubleArray(20)
        val q = DoubleArray(20)

        val jx = nx - 1
        var jv = (e0 - 3) / 24
        if (jv < 0) jv = 0
        var q0 = e0 - 24 * (jv + 1)

        // set up f[0] to f[jx+jk] where f[jx+jk] = ipio2[jv+jk]
        var j = jv - jx
        val m = jx + jk
        for (i in 0..m) { f[i] = if (j < 0) 0.0 else ipio2[j].toDouble(); j++ }

        // compute q[0],q[1],...q[jk]
        for (i in 0..jk) {
            var fw = 0.0
            for (jj in 0..jx) { val p = x[jj] * f[jx + i - jj]; fw += p }
            q[i] = fw
        }

        var jz = jk
        var z: Double
        var n: Int
        var ih: Int
        while (true) { // recompute:
            // distill q[] into iq[] reversingly
            var i = 0
            j = jz
            z = q[jz]
            while (j > 0) {
                val fw = (TWON24 * z).toInt().toDouble()
                val p = TWO24 * fw
                iq[i] = (z - p).toInt()
                z = q[j - 1] + fw
                i++; j--
            }

            // compute n
            z = scalbn(z, q0) // actual value of z
            val fl = 8.0 * floor(z * 0.125)
            z -= fl // trim off integer >= 8
            n = z.toInt()
            z -= n.toDouble()
            ih = 0
            if (q0 > 0) { // need iq[jz-1] to determine n
                i = iq[jz - 1] shr (24 - q0)
                n += i
                iq[jz - 1] -= i shl (24 - q0)
                ih = iq[jz - 1] shr (23 - q0)
            } else if (q0 == 0) {
                ih = iq[jz - 1] shr 23
            } else if (z >= 0.5) {
                ih = 2
            }

            if (ih > 0) { // q > 0.5
                n += 1
                var carry = 0
                for (k in 0 until jz) { // compute 1-q
                    val jj = iq[k]
                    if (carry == 0) {
                        if (jj != 0) { carry = 1; iq[k] = 0x1000000 - jj }
                    } else {
                        iq[k] = 0xffffff - jj
                    }
                }
                if (q0 > 0) { // rare case: chance is 1 in 12
                    when (q0) {
                        1 -> iq[jz - 1] = iq[jz - 1] and 0x7fffff
                        2 -> iq[jz - 1] = iq[jz - 1] and 0x3fffff
                    }
                }
                if (ih == 2) {
                    z = 1.0 - z
                    if (carry != 0) z -= scalbn(1.0, q0)
                }
            }

            // check if recomputation is needed
            if (z == 0.0) {
                j = 0
                for (k in jz - 1 downTo jk) j = j or iq[k]
                if (j == 0) { // need recomputation
                    var k = 1
                    while (iq[jk - k] == 0) k++ // k = no. of terms needed
                    for (ii in jz + 1..jz + k) { // add q[jz+1] to q[jz+k]
                        f[jx + ii] = ipio2[jv + ii].toDouble()
                        var fw = 0.0
                        for (jj in 0..jx) { val p = x[jj] * f[jx + ii - jj]; fw += p }
                        q[ii] = fw
                    }
                    jz += k
                    continue
                }
            }
            break
        }

        // chop off zero terms
        if (z == 0.0) {
            jz -= 1; q0 -= 24
            while (iq[jz] == 0) { jz--; q0 -= 24 }
        } else { // break z into 24-bit if necessary
            z = scalbn(z, -q0)
            if (z >= TWO24) {
                val fw = (TWON24 * z).toInt().toDouble()
                val p = TWO24 * fw
                iq[jz] = (z - p).toInt()
                jz += 1; q0 += 24
                iq[jz] = fw.toInt()
            } else {
                iq[jz] = z.toInt()
            }
        }

        // convert integer "bit" chunk to floating-point value
        var fw = scalbn(1.0, q0)
        for (i in jz downTo 0) {
            q[i] = fw * iq[i].toDouble()
            fw *= TWON24
        }

        // compute PIo2[0,...,jp]*q[jz,...,0]
        for (i in jz downTo 0) {
            fw = 0.0
            var k = 0
            while (k <= jp && k <= jz - i) { val p = PIO2[k] * q[i + k]; fw += p; k++ }
            fq[jz - i] = fw
        }

        // compress fq[] into y[] (prec 2)
        fw = 0.0
        for (i in jz downTo 0) fw += fq[i]
        y[0] = if (ih == 0) fw else -fw
        fw = fq[0] - fw
        for (i in 1..jz) fw += fq[i]
        y[1] = if (ih == 0) fw else -fw
        return n and 7
    }

    // ---- s_atan.c ----------------------------------------------------------------------------
    private val ATANHI = doubleArrayOf(
        4.63647609000806093515e-01, // atan(0.5)hi
        7.85398163397448278999e-01, // atan(1.0)hi
        9.82793723247329054082e-01, // atan(1.5)hi
        1.57079632679489655800e+00, // atan(inf)hi
    )
    private val ATANLO = doubleArrayOf(
        2.26987774529616870924e-17,
        3.06161699786838301793e-17,
        1.39033110312309984516e-17,
        6.12323399573676603587e-17,
    )
    private val AT = doubleArrayOf(
        3.33333333333329318027e-01,
        -1.99999999998764832476e-01,
        1.42857142725034663711e-01,
        -1.11111104054623557880e-01,
        9.09088713343650656196e-02,
        -7.69187620504482999495e-02,
        6.66107313738753120669e-02,
        -5.83357013379057348645e-02,
        4.97687799461593236017e-02,
        -3.65315727442169155270e-02,
        1.62858201153657823623e-02,
    )
    private const val HUGE = 1.0e300

    fun atan(xIn: Double): Double {
        var x = xIn
        val hx = hi(x)
        val ix = hx and 0x7fffffff
        if (ix >= 0x44100000) { // |x| >= 2^66
            if (ix > 0x7ff00000 || (ix == 0x7ff00000 && lo(x) != 0)) return x + x // NaN
            return if (hx > 0) ATANHI[3] + ATANLO[3] else -ATANHI[3] - ATANLO[3]
        }
        val id: Int
        if (ix < 0x3fdc0000) { // |x| < 0.4375
            if (ix < 0x3e200000) { // |x| < 2^-29
                if (HUGE + x > 1.0) return x // raise inexact
            }
            id = -1
        } else {
            x = fabs(x)
            if (ix < 0x3ff30000) { // |x| < 1.1875
                if (ix < 0x3fe60000) { // 7/16 <= |x| < 11/16
                    id = 0; x = (2.0 * x - 1.0) / (2.0 + x)
                } else { // 11/16 <= |x| < 19/16
                    id = 1; x = (x - 1.0) / (x + 1.0)
                }
            } else {
                if (ix < 0x40038000) { // |x| < 2.4375
                    id = 2; x = (x - 1.5) / (1.0 + 1.5 * x)
                } else { // 2.4375 <= |x| < 2^66
                    id = 3; x = -1.0 / x
                }
            }
        }
        // end of argument reduction
        val z = x * x
        val w = z * z
        // break sum from i=0 to 10 aT[i]z**(i+1) into odd and even poly
        val s1 = z * (AT[0] + w * (AT[2] + w * (AT[4] + w * (AT[6] + w * (AT[8] + w * AT[10])))))
        val s2 = w * (AT[1] + w * (AT[3] + w * (AT[5] + w * (AT[7] + w * AT[9]))))
        if (id < 0) return x - x * (s1 + s2)
        val r = ATANHI[id] - ((x * (s1 + s2) - ATANLO[id]) - x)
        return if (hx < 0) -r else r
    }

    // ---- e_atan2.c ---------------------------------------------------------------------------
    private const val TINY = 1.0e-300
    private const val PI_O_4 = 7.8539816339744827900E-01
    private const val PI_O_2 = 1.5707963267948965580E+00
    private const val PI = 3.1415926535897931160E+00
    private const val PI_LO = 1.2246467991473531772E-16

    fun atan2(y: Double, x: Double): Double {
        val hx = hi(x)
        val ix = hx and 0x7fffffff
        val lx = lo(x)
        val hy = hi(y)
        val iy = hy and 0x7fffffff
        val ly = lo(y)
        if ((ix or ((lx or -lx) ushr 31)) > 0x7ff00000 || (iy or ((ly or -ly) ushr 31)) > 0x7ff00000) {
            return x + y // x or y is NaN
        }
        if (((hx - 0x3ff00000) or lx) == 0) return atan(y) // x = 1.0
        val m = ((hy shr 31) and 1) or ((hx shr 30) and 2) // 2*sign(x)+sign(y)

        // when y = 0
        if ((iy or ly) == 0) {
            return when (m) {
                0, 1 -> y // atan(+-0,+anything) = +-0
                2 -> PI + TINY // atan(+0,-anything) = pi
                else -> -PI - TINY // atan(-0,-anything) = -pi
            }
        }
        // when x = 0
        if ((ix or lx) == 0) return if (hy < 0) -PI_O_2 - TINY else PI_O_2 + TINY

        // when x is INF
        if (ix == 0x7ff00000) {
            if (iy == 0x7ff00000) {
                return when (m) {
                    0 -> PI_O_4 + TINY
                    1 -> -PI_O_4 - TINY
                    2 -> 3.0 * PI_O_4 + TINY
                    else -> -3.0 * PI_O_4 - TINY
                }
            } else {
                return when (m) {
                    0 -> 0.0
                    1 -> -0.0
                    2 -> PI + TINY
                    else -> -PI - TINY
                }
            }
        }
        // when y is INF
        if (iy == 0x7ff00000) return if (hy < 0) -PI_O_2 - TINY else PI_O_2 + TINY

        // compute y/x
        val k = (iy - ix) shr 20
        val z = if (k > 60) PI_O_2 + 0.5 * PI_LO // |y/x| > 2**60
        else if (hx < 0 && k < -60) 0.0 // |y|/x < -2**60
        else atan(fabs(y / x)) // safe to do y/x
        return when (m) {
            0 -> z // atan(+,+)
            1 -> -z // atan(-,+)
            2 -> PI - (z - PI_LO) // atan(+,-)
            else -> (z - PI_LO) - PI // atan(-,-)
        }
    }
}
