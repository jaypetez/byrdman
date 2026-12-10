package com.jaypetez.byrdman.ui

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
 */
object TextFit {
    /**
     * The smallest text, in units (hundredths of the screen's height). On a 1080 x 2400 phone at
     * 420 dpi, 3 units is 32 px, 12 sp: Android's smallest comfortable body size. The old menus
     * drew some lines at 2.1 to 2.8 units, and shrank long lines with no floor at all.
     */
    const val MIN_UNITS = 3f

    /** From one wrapped line's baseline to the next, as a share of the text size. */
    const val LINE_GAP = 1.15f

    /**
     * Fake bold (the menus' paint, issue #289): Skia strokes each glyph's outline by up to 1/24 of
     * the text size, so the ink reaches a little past what measureText says. Rounded up.
     */
    const val FAKE_BOLD_EM = 0.05f

    /** A line [wide] pixels across by measureText, at [size] pixels, as wide as fake bold draws it. */
    fun inked(wide: Float, size: Float): Float = wide + size * FAKE_BOLD_EM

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
     */
    fun scaled(size: Float, scale: Float, u: Float): Float {
        val body = BODY_MAX_UNITS * u
        val grown = if (size >= body) size else minOf(size * scale, body)
        return maxOf(grown, MIN_UNITS * u)
    }

    /**
     * The menus' text scale over [screen] for the player's [textScale]: 1 during an unpaused run
     * (its toasts and SKIP TUTORIAL / RETRY keep the HUD's own size), [textScale] everywhere else.
     */
    fun menuScale(screen: Screen, textScale: Float): Float =
        if (screen is Screen.Playing && !screen.paused) 1f else textScale

    /** A one-line text [wide] pixels across at [size], fitted to [room]: shrunk to fit, never below [min]. */
    fun size(size: Float, wide: Float, room: Float, min: Float): Float {
        val s = if (wide > room && room > 0f && wide > 0f) size * room / wide else size
        return maxOf(s, min)
    }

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
        var one = size(size, wide, room, min)
        // Width isn't quite in proportion to size (hinting): one more step closes the gap.
        if (measure(label, one) > room && one > min) one = size(one, measure(label, one), room, min)
        // Above the floor a shrunk line stays one line; only at the floor does it wrap.
        if (one > min || measure(label, one) <= room * 1.001f) return Fit(label, null, one, true, false)
        // Too long even at the floor: two lines, split at the space nearest the middle.
        val split = splitAt(label)
        if (split > 0) {
            val a = label.substring(0, split)
            val b = label.substring(split + 1)
            val widest = maxOf(measure(a, size), measure(b, size))
            val two = size(size, widest, room, min)
            return Fit(cut(a, two, room, measure), cut(b, two, room, measure), two, true, measure(a, two) > room * 1.001f || measure(b, two) > room * 1.001f)
        }
        return Fit(cut(label, min, room, measure), null, min, true, true)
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
