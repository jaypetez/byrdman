package com.jaypetez.byrdman.ui

/**
 * Where a stage card locked behind Full Flight puts its stage number, its big lock or earned
 * stars, and its "FULL FLIGHT" tag (issue #289). Pure, so a JVM test can check that the words sit
 * inside the tag.
 *
 * The tag used to keep a small lock of its own at its left and leave the words what was over:
 * on a 20-unit card that was too little for "FULL FLIGHT" at the smallest text size, so the words
 * wrapped onto two lines about the old baseline, one above the tag and one below it. Now:
 * - one line across the whole tag (no small lock: the big lock above already says it), shrunk to
 *   the room but never under [TextFit.MIN_UNITS];
 * - when even that won't fit (a 4:3 screen's narrower cards, or a big TEXT SIZE), two lines,
 *   "FULL" over "FLIGHT", in a taller tag that carries the lock at its left instead of the big one;
 * - a card with earned stars (Full Flight lost after they were won) shows them where the big
 *   lock goes, so its tag is always the two-line one with its own lock, at the floor size, and
 *   the stage number moves up a little when the stars would otherwise be under [STAR_MIN].
 */
object LockedTag {
    /** The words' asked size (units of h/100), before the player's text size. */
    const val SIZE = 3f

    /**
     * The tag's gap from the card's sides and foot, and the words' gap from the tag's edges (units).
     * Small: measureText's width already holds the letters' side bearings (on the device "FULL
     * FLIGHT" measures 5.87 of its size, its ink about 5.1), and a 20-unit card must hold it on
     * one line at 3 units.
     */
    const val INSET = 0.6f
    const val PAD_X = 0.3f
    const val PAD_Y = 0.4f

    /** The one-line tag's height (units). */
    const val ONE_LINE_HEIGHT = 4.8f

    /** The small lock in a two-line tag (units). */
    const val SMALL_LOCK = 3.6f

    /**
     * Per pixel of text size: how far capitals reach above the baseline (Roboto's 0.71, with fake
     * bold), the room kept under it, and from one line's baseline to the next. The words are all
     * capitals, so the gap between two lines can be small.
     */
    const val CAP = 0.75f
    const val DESCENT = 0.2f
    const val PITCH = 1.1f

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
    )

    /**
     * The layout of [card] on a screen whose unit is [u] pixels, at the menu text [scale]; [measure]
     * gives a string's width at a size; [stars]: the card shows earned stars in the big lock's place.
     */
    fun layout(card: Button, u: Float, scale: Float, measure: (String, Float) -> Float, stars: Boolean = false): Layout {
        val label = FullFlightRules.TAG
        val asked = TextFit.scaled(SIZE * u, scale, u)
        val min = TextFit.MIN_UNITS * u
        val left = card.left + INSET * u
        val right = card.right - INSET * u
        val bottom = card.bottom - INSET * u
        val markTop = card.top + MARK_TOP * u
        val number = card.top + NUMBER_BASELINE * u

        // One line across the whole tag, under the big lock (a card with stars has none: it takes two lines and the lock).
        val room1 = right - left - 2 * PAD_X * u
        val tall1 = ONE_LINE_HEIGHT * u
        val one = minOf(asked, fitted(label, asked, room1, measure), (tall1 - 2 * PAD_Y * u) / (CAP + DESCENT))
        if (one >= min && !stars) {
            val top = bottom - tall1
            // The capitals and the room under them, centred in the strip.
            val baseline = (top + bottom) / 2 + (CAP - DESCENT) * one / 2
            return Layout(
                number, Button("tag", left, top, right, bottom, enabled = false), listOf(label), one, listOf(baseline),
                (left + right) / 2, room1, 0f, 0f, 0f, markTop, maxOf(0f, minOf(LOCK * u, top - GAP * u - markTop)), bigLock = true,
            )
        }

        // Two lines, with the small lock at the tag's left; the tag may grow up to the big lock's top.
        val split = TextFit.splitAt(label)
        val first = label.substring(0, split)
        val second = label.substring(split + 1)
        val textLeft = left + PAD_X * u + SMALL_LOCK * u + PAD_X * u
        val room2 = right - PAD_X * u - textLeft
        // With stars the words keep to the floor size, so the stars keep their room at every TEXT SIZE.
        val want = if (stars) maxOf(SIZE * u, min) else asked
        val wider = if (measure(first, want) >= measure(second, want)) first else second
        val block = CAP + PITCH + DESCENT
        val highest = (bottom - markTop - 2 * PAD_Y * u) / block
        // Under the floor only on a card too small to hold two lines at it (narrower than a 4:3 screen's).
        val two = minOf(want, fitted(wider, want, room2, measure), highest)
        val tall2 = block * two + 2 * PAD_Y * u
        val top = bottom - tall2
        val b1 = top + PAD_Y * u + CAP * two
        val lock = minOf(SMALL_LOCK * u, tall2 - 2 * PAD_Y * u)
        // Stars short of their size: the number and the stars move up, as far as the number may go.
        val short = if (stars) maxOf(0f, STAR * u - (top - GAP * u - markTop)) else 0f
        val lift = minOf(short, (NUMBER_BASELINE - NUMBER_MIN_BASELINE) * u)
        return Layout(
            number - lift, Button("tag", left, top, right, bottom, enabled = false), listOf(first, second), two, listOf(b1, b1 + PITCH * two),
            textLeft + room2 / 2, room2, left + PAD_X * u, top + (tall2 - lock) / 2, lock,
            markTop - lift, maxOf(0f, minOf(LOCK * u, top - GAP * u - (markTop - lift))), bigLock = false,
        )
    }

    /** The size, at most [asked], at which [s] is no wider than [room] once inked ([TextFit.inked]). */
    private fun fitted(s: String, asked: Float, room: Float, measure: (String, Float) -> Float): Float {
        var size = asked
        // Width isn't quite in proportion to size (hinting): a few steps close the gap.
        repeat(4) {
            val wide = TextFit.inked(measure(s, size), size)
            if (wide <= room) return size
            size *= room / wide * 0.999f
        }
        return size
    }
}
