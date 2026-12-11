package com.jaypetez.byrdman.draw.gpu

/**
 * Compares a backend's frame with a golden frame (#33), allowing for anti-aliasing. Two renderers
 * that both draw every command right still differ along edges (where each covers a pixel partly, by
 * its own rule) in lines one or two pixels wide; a command drawn wrong, missing or extra differs in a
 * solid patch. So a pixel counts as wrong when any channel (premultiplied) is off by more than
 * [threshold], and the frame fails when a wrong pixel has all eight neighbours wrong too ([solid])
 * more than [MAX_SOLID] times: edges are thinner than that, a 10 × 10 mistake leaves 64.
 */
object GoldenDiff {
    class Result(
        val width: Int,
        val height: Int,
        /** Pixels off by more than the threshold. */
        val differing: Int,
        /** Wrong pixels whose neighbours are all wrong: patches, not edges. */
        val solid: Int,
        /** The largest channel difference seen. */
        val maxDiff: Int,
    ) {
        val passes: Boolean get() = solid <= MAX_SOLID
        override fun toString() = "${width}x$height: $differing pixels differ, $solid in solid patches, max $maxDiff"
    }

    const val THRESHOLD = 48
    const val MAX_SOLID = 24

    /** [want] and [got]: [w] × [h] ARGB pixels (straight alpha), row by row. */
    fun compare(want: IntArray, got: IntArray, w: Int, h: Int, threshold: Int = THRESHOLD): Result {
        val bad = BooleanArray(w * h)
        var differing = 0
        var maxDiff = 0
        for (i in 0 until w * h) {
            val d = diff(want[i], got[i])
            if (d > maxDiff) maxDiff = d
            if (d > threshold) {
                bad[i] = true
                differing++
            }
        }
        var solid = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            if (!bad[i]) continue
            var all = true
            for (dy in -1..1) {
                for (dx in -1..1) if (!bad[i + dy * w + dx]) { all = false; break }
                if (!all) break
            }
            if (all) solid++
        }
        return Result(w, h, differing, solid, maxDiff)
    }

    /** The largest difference between [a] and [b] in any premultiplied channel (0-255). */
    fun diff(a: Int, b: Int): Int {
        val aa = a ushr 24
        val ba = b ushr 24
        var d = kotlin.math.abs(aa - ba)
        for (shift in 0..16 step 8) {
            val ca = ((a shr shift) and 0xFF) * aa / 255
            val cb = ((b shr shift) and 0xFF) * ba / 255
            d = maxOf(d, kotlin.math.abs(ca - cb))
        }
        return d
    }
}
