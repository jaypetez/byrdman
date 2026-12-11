package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.draw.PixelFont
import kotlin.math.abs

/**
 * How wide [s] is at text size [size], in pixels. A fun interface rather than `(String, Float) -> Float`:
 * a function type boxes both Floats on every call, and the renderer measures every button every frame (#30).
 */
fun interface TextMeasure {
    operator fun invoke(s: String, size: Float): Float
}

/**
 * How a line of text is fitted into its room (#146), pure so tests can check it: at its size
 * (times the player's [TextSize]), shrunk to fit, but never below [MIN_UNITS]. A line that still
 * doesn't fit at the floor is wrapped onto two lines, and a half that still doesn't fit is cut
 * short with an ellipsis. Text never runs out of its room.
 *
 * In the pixel font (#31) text comes in whole-pixel steps ([PixelFont.scaleOf]): shrinking steps down
 * whole scales ([PixelFont.fit]), and the floor is [MIN_UNITS] rounded up to a whole scale
 * ([PixelFont.atLeast]), so text drawn at the floor is never under it.
 */
object TextFit {
    /**
     * The smallest text, in units (hundredths of the screen's height). On a 1080 x 2400 phone at
     * 420 dpi, 3 units is 32 px, 12 sp: Android's smallest comfortable body size. The old menus
     * drew some lines at 2.1 to 2.8 units, and shrank long lines with no floor at all.
     */
    const val MIN_UNITS = 3f

    /** From one wrapped line's baseline to the next, as a share of the text size. */
    const val LINE_GAP = 1.25f

    /**
     * From one line's baseline to the next at [size] as drawn (#31): [LINE_GAP] of the size, or the pixel
     * font's line (capitals, descenders and the rim each side) and a font pixel more, whichever is more
     * (a size rounded up to its whole scale draws taller than [LINE_GAP] allows).
     */
    fun pitch(size: Float): Float = maxOf(size * LINE_GAP, PixelFont.lineHeight(size) + PixelFont.scaleOf(size))

    /**
     * A line [wide] pixels across by measureText, at [size] pixels, as wide as it is inked. The pixel font's
     * advances (#31) hold the rim's pixel each side (a glyph's box is a pixel inside its advance), so it
     * is [wide]; #289's fake-bold allowance went with the system font.
     */
    @Suppress("UNUSED_PARAMETER")
    fun inked(wide: Float, size: Float): Float = wide

    /** What a cut-short line ends with. */
    const val ELLIPSIS = "…"

    /**
     * Body text: lines under this many units grow with the player's text size, up to it. Titles
     * and big labels are already this big or bigger, and keep their size.
     */
    const val BODY_MAX_UNITS = 6f

    /**
     * [size] pixels made bigger by [scale] (the player's text size) on a screen whose unit is [u]
     * pixels: body text grows (to at most [BODY_MAX_UNITS]), titles keep their size, and nothing
     * is under [MIN_UNITS].
     *
     * Text is drawn in whole pixel-font steps (#31), and a 15% gain rounds back to NORMAL's step for most
     * body sizes (2.8 to 3.6 units at 720 px all draw x2). So a bigger size is also at least whole steps
     * above NORMAL's: one at LARGE, two at LARGEST, never past the body cap's own step.
     */
    fun scaled(size: Float, scale: Float, u: Float): Float {
        val body = BODY_MAX_UNITS * u
        val floor = PixelFont.atLeast(MIN_UNITS * u)
        if (size >= body || scale <= 1f) return maxOf(size, floor)
        val grown = maxOf(minOf(size * scale, body), floor)
        val normal = PixelFont.scaleOf(maxOf(size, floor))
        val steps = if (scale >= TextSize.LARGEST.scale - 0.001f) 2 else 1
        val step = minOf(normal + steps, maxOf(normal, PixelFont.scaleOf(body)))
        return maxOf(grown, PixelFont.sizeOf(step))
    }

    /**
     * The menus' text scale over [screen] for the player's [textScale]: 1 during an unpaused run
     * (its toasts and SKIP TUTORIAL / RETRY keep the HUD's own size), [textScale] everywhere else.
     */
    fun menuScale(screen: Screen, textScale: Float): Float =
        if (screen is Screen.Playing && !screen.paused) 1f else textScale

    /**
     * A one-line text [wide] pixels across at [size], fitted to [room]: shrunk to fit in whole pixel-font
     * steps ([PixelFont.fit]), never below [min] (rounded up to a whole step, [PixelFont.atLeast]).
     */
    fun size(size: Float, wide: Float, room: Float, min: Float): Float = maxOf(PixelFont.fit(size, wide, room), PixelFont.atLeast(min))

    /**
     * A fitted line: one line ([second] null) or two, drawn at [size]. [shrunk]: smaller than asked
     * (or wrapped). [cut]: some text gave way to an ellipsis.
     */
    data class Fit(val first: String, val second: String?, val size: Float, val shrunk: Boolean, val cut: Boolean) {
        val lines get() = if (second == null) 1 else 2
    }

    /**
     * Fits [label] into [room] pixels across, asked at [size] pixels (already scaled), never below
     * [min]. [measure] gives a string's width at a size.
     */
    fun fit(label: String, size: Float, room: Float, min: Float, measure: TextMeasure): Fit {
        val wide = measure(label, size)
        if (room <= 0f || wide <= room) return Fit(label, null, size, false, false)
        val floor = PixelFont.atLeast(min)
        var one = size(size, wide, room, min)
        // A measure not in proportion to the pixel font's steps: a few more steps close the gap.
        repeat(3) { if (measure(label, one) > room && one > floor) one = size(one, measure(label, one), room, min) }
        // Above the floor a shrunk line stays one line; only at the floor does it wrap.
        if (one > floor || measure(label, one) <= room * 1.001f) return Fit(label, null, one, true, false)
        // Too long even at the floor: two lines, split at the space nearest the middle.
        val split = splitAt(label)
        if (split > 0) {
            val a = label.substring(0, split)
            val b = label.substring(split + 1)
            val widest = maxOf(measure(a, size), measure(b, size))
            val two = size(size, widest, room, min)
            return Fit(cut(a, two, room, measure), cut(b, two, room, measure), two, true, measure(a, two) > room * 1.001f || measure(b, two) > room * 1.001f)
        }
        return Fit(cut(label, floor, room, measure), null, floor, true, true)
    }

    /**
     * As [fit], but a line that [fit] would shrink to a smaller step (on one line, or two split near the middle) is split onto two lines
     * instead (at the space that makes the wider half narrowest) when the two fit [room] at a bigger step
     * (#31 review: the grown-up check's explanation, shrunk back to NORMAL's step at LARGEST on 20:9).
     */
    fun fitTwo(label: String, size: Float, room: Float, min: Float, measure: TextMeasure): Fit {
        val one = fit(label, size, room, min, measure)
        if (!one.shrunk || one.cut) return one
        var split = -1
        var best = Float.MAX_VALUE
        for (i in label.indices) {
            if (label[i] != ' ') continue
            val widest = maxOf(measure(label.substring(0, i), size), measure(label.substring(i + 1), size))
            if (widest < best) {
                best = widest
                split = i
            }
        }
        if (split <= 0) return one
        val a = label.substring(0, split)
        val b = label.substring(split + 1)
        val floor = PixelFont.atLeast(min)
        var two = size
        repeat(4) {
            val widest = maxOf(measure(a, two), measure(b, two))
            if (widest > room && two > floor) two = size(two, widest, room, min)
        }
        if (maxOf(measure(a, two), measure(b, two)) > room * 1.001f || PixelFont.scaleOf(two) <= PixelFont.scaleOf(one.size)) return one
        return Fit(a, b, two, true, false)
    }

    /**
     * [label] in lines of at most [room] pixels at [size], filled word by word ([fit]'s two lines split
     * near the middle instead), at most [most] of them: null when it needs more, or a word is wider
     * than [room]. Runs of spaces inside a line are kept (the credits' "  •  "); a line never starts or
     * ends with a space.
     */
    fun wrap(label: String, size: Float, room: Float, most: Int, measure: TextMeasure): List<String>? {
        val out = ArrayList<String>()
        var start = 0
        while (start < label.length) {
            while (start < label.length && label[start] == ' ') start++
            if (start >= label.length) break
            if (out.size == most) return null
            // The longest run from [start] that ends at a word's end and fits.
            var end = -1
            var i = start
            while (i <= label.length) {
                if (i == label.length || label[i] == ' ') {
                    if (i > start && label[i - 1] != ' ' && measure(label.substring(start, i), size) <= room) end = i
                    else if (i > start && label[i - 1] != ' ') break
                }
                i++
            }
            if (end < 0) return null
            out += label.substring(start, end)
            start = end
        }
        return out
    }

    /**
     * [label] in at most [most] lines of at most [room] pixels at [size], each line ending at a sentence's end
     * (a full stop before a space): whole sentences packed in turn. Null when it needs more lines, or one
     * sentence alone is wider than [room] (#31 review: "Ask a grown-up / first" broke the instruction in two).
     */
    fun sentences(label: String, size: Float, room: Float, most: Int, measure: TextMeasure): List<String>? {
        val parts = ArrayList<String>()
        var start = 0
        for (i in label.indices) if (label[i] == '.' && i + 1 < label.length && label[i + 1] == ' ') {
            parts += label.substring(start, i + 1)
            start = i + 2
        }
        if (start < label.length) parts += label.substring(start)
        val out = ArrayList<String>()
        var line = ""
        for (p in parts) {
            val joined = if (line.isEmpty()) p else "$line $p"
            if (measure(joined, size) <= room) {
                line = joined
            } else {
                if (line.isEmpty() || measure(p, size) > room) return null
                out += line
                line = p
            }
        }
        if (line.isNotEmpty()) out += line
        return if (out.size <= most) out else null
    }

    /** The index of the space nearest the middle of [s], or -1 when it has none. */
    fun splitAt(s: String): Int {
        var best = -1
        for (i in s.indices) if (s[i] == ' ' && (best < 0 || abs(i - s.length / 2) < abs(best - s.length / 2))) best = i
        return best
    }

    /** [s] at [size], cut short with [ELLIPSIS] until it fits [room] (unchanged when it already does). */
    fun cut(s: String, size: Float, room: Float, measure: TextMeasure): String {
        if (measure(s, size) <= room * 1.001f) return s
        var n = s.length - 1
        while (n > 0 && measure(s.substring(0, n).trimEnd() + ELLIPSIS, size) > room) n--
        return s.substring(0, n).trimEnd() + ELLIPSIS
    }
}
