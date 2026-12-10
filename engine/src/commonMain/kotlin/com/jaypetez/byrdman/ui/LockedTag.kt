package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.draw.PixelFont

/**
 * Where a stage card locked behind Full Flight puts its stage number, its big lock or earned
 * stars, and its "ASK A GROWN-UP" tag ([FullFlightRules.TAG]; "FULL FLIGHT" until #32, issue
 * #289). Pure, so a JVM test can check that the words sit inside the tag.
 *
 * - One line across the whole tag when the words fit there at [TextFit.MIN_UNITS] or more (a
 *   short tag; "ASK A GROWN-UP" never does on a 20-unit card).
 * - Otherwise two lines ("ASK A" over "GROWN-UP"), each across the whole tag, shrunk to the room
 *   but never under the floor on any card the grid makes.
 * - The lock: the big one above the tag when it fits there at the floor size or more and no
 *   stars take its place; otherwise a small one in the tag, left of the shorter first line.
 * - A card with earned stars (Full Flight lost after they were won) shows them where the big
 *   lock goes, and the stage number moves up a little when the stars would otherwise be under
 *   [STAR_MIN].
 */
object LockedTag {
    /** The words' asked size (units of h/100), before the player's text size. */
    const val SIZE = 3f

    /**
     * The tag's gap from the card's sides and foot, and the words' gap from the tag's edges (units).
     * Small: measureText's width already holds the letters' side bearings, and a 4:3 screen's
     * 17.9-unit card must hold "GROWN-UP" on one line at the floor size.
     */
    const val INSET = 0.3f
    const val PAD_X = 0.15f
    const val PAD_Y = 0.35f

    /** The one-line tag's height (units). */
    const val ONE_LINE_HEIGHT = 4.8f

    /** The small lock in a two-line tag, at most (units). */
    const val SMALL_LOCK = 3.6f

    /** The gap between the small lock and the first line's words (units). */
    const val LOCK_GAP = 0.4f

    /**
     * Per pixel of text size: how far capitals reach above the baseline (the pixel font's 9 pixels and
     * the rim's one at 12.5 a pixel, #31: sizes are whole steps, [PixelFont.atMost]), the room kept under it, and from one line's baseline to the next. The words are all
     * capitals, so the gap between two lines can be small.
     */
    const val CAP = 0.8f
    const val DESCENT = 0.12f
    const val PITCH = 1.0f

    /** The stage number's baseline below the card's top, and the highest it may move to for stars (units). */
    const val NUMBER_BASELINE = 7.5f
    const val NUMBER_MIN_BASELINE = 6.3f

    /** The big lock's (or the earned stars') top, below the card's top, and its size (units); the tag never reaches above it. */
    const val MARK_TOP = 8f
    const val LOCK = 5f

    /** Earned stars' size, and the smallest they are drawn (units). */
    const val STAR = 3.5f
    const val STAR_MIN = 3f

    /** The gap between the big lock (or stars) and the tag (units). */
    const val GAP = 0.4f

    /**
     * A card's layout: the stage number's baseline, the tag strip, its words (one line, or two),
     * their size and baselines (pixels, each line centred on [textX]), the [room] each line may
     * take, the small lock in the strip ([lock] 0: none), and the square above the strip for the
     * big lock or the earned stars ([markTop], [mark] across; [bigLock] false: the strip carries
     * the lock, draw none above).
     */
    class Layout(
        val numberBaseline: Float,
        val tag: Button,
        val lines: List<String>,
        val size: Float,
        val baselines: List<Float>,
        val textX: Float,
        val room: Float,
        val lockLeft: Float,
        val lockTop: Float,
        val lock: Float,
        val markTop: Float,
        val mark: Float,
        val bigLock: Boolean,
    ) {
        /** Drawn in the Bold face (the menus'); false: the narrower Regular, when Bold won't fit at the floor (#31). */
        var bold = true
    }

    /**
     * The layout of [card] on a screen whose unit is [u] pixels, at the menu text [scale]; [measure]
     * gives a string's width at a size; [stars]: the card shows earned stars in the big lock's place.
     */
    fun layout(card: Button, u: Float, scale: Float, measure: (String, Float) -> Float, stars: Boolean = false, light: ((String, Float) -> Float)? = null): Layout {
        val label = FullFlightRules.TAG
        val asked = TextFit.scaled(SIZE * u, scale, u)
        val min = PixelFont.atLeast(TextFit.MIN_UNITS * u)
        val left = card.left + INSET * u
        val right = card.right - INSET * u
        val bottom = card.bottom - INSET * u
        val markTop = card.top + MARK_TOP * u
        val number = card.top + NUMBER_BASELINE * u
        val room = right - left - 2 * PAD_X * u

        // One line across the whole tag, under the big lock (a card with stars has none: it takes two lines and the lock).
        val tall1 = ONE_LINE_HEIGHT * u
        val one = PixelFont.atMost(minOf(asked, fitted(label, asked, room, measure), (tall1 - 2 * PAD_Y * u) / (CAP + DESCENT)))
        if (one >= min && !stars) {
            val top = bottom - tall1
            // The capitals and the room under them, centred in the strip.
            val baseline = (top + bottom) / 2 + (CAP - DESCENT) * one / 2
            return Layout(
                number, Button("tag", left, top, right, bottom, enabled = false), listOf(label), one, listOf(baseline),
                (left + right) / 2, room, 0f, 0f, 0f, markTop, maxOf(0f, minOf(LOCK * u, top - GAP * u - markTop)), bigLock = true,
            )
        }

        // Two lines, each across the whole tag; the tag may grow up to the big lock's top.
        val split = TextFit.splitAt(label)
        val first = label.substring(0, split)
        val second = label.substring(split + 1)
        // With stars the words keep to the floor size, so the stars keep their room at every TEXT SIZE.
        val want = if (stars) maxOf(SIZE * u, min) else asked
        val wider = if (measure(first, want) >= measure(second, want)) first else second
        val block = CAP + PITCH + DESCENT
        val highest = (bottom - markTop - 2 * PAD_Y * u) / block
        val two = PixelFont.atMost(minOf(want, fitted(wider, want, room, measure), highest))
        // Bold too wide for the floor (a 4:3 screen, #31): the narrower Regular face.
        if (two < min && light != null) return layout(card, u, scale, light, stars).also { it.bold = false }
        val tall2 = block * two + 2 * PAD_Y * u
        val top = bottom - tall2
        val b1 = top + PAD_Y * u + CAP * two
        val textX = (left + right) / 2
        // The big lock above the tag, when it fits there at a readable size and no stars take its place.
        val markRoom = top - GAP * u - markTop
        val big = !stars && markRoom >= TextFit.MIN_UNITS * u
        // Otherwise a small lock in the tag, left of the first (shorter) line, as tall as its band allows.
        val firstLeft = textX - TextFit.inked(measure(first, two), two) / 2
        // Centred on the first line's capitals, kept 0.1 units inside the tag's top.
        val lock = if (big) 0f else maxOf(0f, minOf(SMALL_LOCK * u, firstLeft - LOCK_GAP * u - (left + PAD_X * u), CAP * two + 2 * (PAD_Y - 0.1f) * u))
        val lockLeft = if (big) 0f else firstLeft - LOCK_GAP * u - lock
        val lockTop = if (big) 0f else b1 - CAP * two / 2 - lock / 2
        // Stars short of their size: the number and the stars move up, as far as the number may go.
        val short = if (stars) maxOf(0f, STAR * u - markRoom) else 0f
        val lift = minOf(short, (NUMBER_BASELINE - NUMBER_MIN_BASELINE) * u)
        return Layout(
            number - lift, Button("tag", left, top, right, bottom, enabled = false), listOf(first, second), two, listOf(b1, b1 + PITCH * two),
            textX, room, lockLeft, lockTop, lock,
            markTop - lift, maxOf(0f, minOf(LOCK * u, top - GAP * u - (markTop - lift))), bigLock = big,
        )
    }

    /** The size, at most [asked], at which [s] is no wider than [room] once inked ([TextFit.inked]). */
    private fun fitted(s: String, asked: Float, room: Float, measure: (String, Float) -> Float): Float {
        var size = asked
        // Whole pixel-font steps (#31); a measure not in proportion to them takes a few more.
        repeat(4) {
            val wide = TextFit.inked(measure(s, size), size)
            if (wide <= room) return size
            size = PixelFont.fit(size, wide, room)
        }
        return size
    }
}
