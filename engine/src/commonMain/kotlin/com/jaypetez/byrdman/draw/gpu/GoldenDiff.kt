package com.jaypetez.byrdman.draw.gpu

/**
 * Compares a backend's frame with a golden frame (#33), allowing for anti-aliasing. Two renderers
 * that both draw every command right still differ along edges (where each covers a pixel partly, by
 * its own rule), in lines one or two pixels wide and in short runs. Three rules catch what is drawn
 * wrong, missing or extra; the frame fails if any is broken:
 * - **Solid patches:** a pixel is wrong when any channel (premultiplied) is off by more than
 *   [THRESHOLD]; more than [MAX_SOLID] wrong pixels with all eight neighbours wrong too fail (a 4 x 4
 *   patch of them: a 6 x 6 sprite leaves 16, a 10 x 10 square 64; edges leave none).
 * - **Faint patches:** the same with [FAINT_THRESHOLD], up to [MAX_FAINT_SOLID]: a see-through overlay
 *   missing, whose pixels are each off by less than [THRESHOLD].
 * - **Long groups:** at most [MAX_COMPONENT] wrong pixels touching one another: a thin stroke missing
 *   is a line of them, longer than an edge's scattered runs.
 * The goldens' own differences (JVM software and Metal) sit well inside all three; the negative tests
 * (GpuGoldenTest) show each rule catching its kind of mistake.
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
        /** Pixels off by more than [FAINT_THRESHOLD] with all eight neighbours off too: faint patches. */
        val faintSolid: Int,
        /** The most wrong pixels (by [THRESHOLD]) touching one another: a line, a small sprite. */
        val largestComponent: Int,
        /** One pixel of that group. */
        val groupX: Int,
        val groupY: Int,
        /** The box round the solid patches (empty when there are none): right and bottom exclusive. */
        val solidLeft: Int,
        val solidTop: Int,
        val solidRight: Int,
        val solidBottom: Int,
    ) {
        val passes: Boolean get() = solid <= MAX_SOLID && faintSolid <= MAX_FAINT_SOLID && largestComponent <= MAX_COMPONENT
        override fun toString() =
            "${width}x$height: $differing pixels differ, $solid in solid patches" +
                (if (solid > 0) " within ($solidLeft,$solidTop)-($solidRight,$solidBottom)" else "") +
                ", max $maxDiff, $faintSolid in faint patches, largest group $largestComponent at ($groupX,$groupY)"
    }

    const val THRESHOLD = 48
    const val MAX_SOLID = 4
    const val FAINT_THRESHOLD = 16
    const val MAX_FAINT_SOLID = 300
    const val MAX_COMPONENT = 250

    /** [want] and [got]: [w] × [h] ARGB pixels (straight alpha), row by row. */
    fun compare(want: IntArray, got: IntArray, w: Int, h: Int, threshold: Int = THRESHOLD): Result {
        val d = IntArray(w * h)
        var differing = 0
        var maxDiff = 0
        for (i in 0 until w * h) {
            val v = diff(want[i], got[i])
            d[i] = v
            if (v > maxDiff) maxDiff = v
            if (v > threshold) differing++
        }
        var solid = 0
        var sl = w
        var st = h
        var sr = 0
        var sb = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            if (d[i] <= threshold) continue
            var all = true
            for (dy in -1..1) {
                for (dx in -1..1) if (d[i + dy * w + dx] <= threshold) { all = false; break }
                if (!all) break
            }
            if (all) {
                solid++
                if (x < sl) sl = x
                if (y < st) st = y
                if (x + 1 > sr) sr = x + 1
                if (y + 1 > sb) sb = y + 1
            }
        }
        val faint = solidCount(d, w, h, FAINT_THRESHOLD)
        val component = largestComponent(d, w, h, threshold)
        val groupAt = groupStart
        if (solid == 0) { sl = 0; st = 0; sr = 0; sb = 0 }
        return Result(w, h, differing, solid, maxDiff, faint, component, groupAt % w, groupAt / w, sl, st, sr, sb)
    }

    /** Pixels over [t] whose eight neighbours are over it too. */
    private fun solidCount(d: IntArray, w: Int, h: Int, t: Int): Int {
        var n = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            if (d[i] <= t) continue
            var all = true
            for (dy in -1..1) {
                for (dx in -1..1) if (d[i + dy * w + dx] <= t) { all = false; break }
                if (!all) break
            }
            if (all) n++
        }
        return n
    }

    private var groupStart = 0

    /** The size of the largest 8-connected group of pixels over [t]. */
    private fun largestComponent(d: IntArray, w: Int, h: Int, t: Int): Int {
        val seen = BooleanArray(w * h)
        val stack = IntArray(w * h)
        var best = 0
        groupStart = 0
        for (start in 0 until w * h) {
            if (seen[start] || d[start] <= t) continue
            var top = 0
            stack[top++] = start
            seen[start] = true
            var size = 0
            while (top > 0) {
                val i = stack[--top]
                size++
                val x = i % w
                val y = i / w
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = x + dx
                    val ny = y + dy
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue
                    val j = ny * w + nx
                    if (!seen[j] && d[j] > t) {
                        seen[j] = true
                        stack[top++] = j
                    }
                }
            }
            if (size > best) {
                best = size
                groupStart = start
            }
        }
        return best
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
