package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
/**
 * The Full Flight upsell's two moving pictures (#277), pure Kotlin so the JVM tests drive them
 * with [Menu]; the renderer only draws what they say. Draw-only: neither touches the sim, its
 * digests or the save.
 *
 * - **The shop trailer** on the Full Flight screen ([Screen.Paywall], reached only through the
 *   grown-up check, #32): a few seconds passing each locked world's scenery with its boss as a dark
 *   silhouette, one world after another, in a box between the fine print and the one-time-purchase
 *   line ([trailerBox]): clear of BUY, NOT NOW, RESTORE and BACK (`UpsellTest`). It plays once per
 *   visit; a tap on it skips it. When it ends, is skipped, or REDUCED MOTION (or the phone's Remove
 *   animations) is on, the box shows a still strip: every locked world side by side.
 * - **The glimpse** ([Screen.Glimpse]): after the first clear of the World 2 boss, once
 *   ([Menu.bossPaywallShown]), a look at World 3 ([GLIMPSE_WORLD]). It waits for a tap (#32: it no
 *   longer goes on by itself into an offer): ASK A GROWN-UP ([askButton]) opens the grown-up check,
 *   and a tap anywhere else, SKIP or back goes on to the map. No price and no offer on it. With
 *   reduced motion its scenery stands still.
 *
 * Families rules (owner decision on #277): no timer, no urgency, no reward for buying, and no call
 * to action aimed at a child. The words say what is there, never "buy".
 */
object Upsell {
    // ------------------------------------------------------------------ the trailer (menu ticks, 60 a second)

    /** How long each locked world is on show. */
    const val TRAILER_WORLD_TICKS = 36

    /** The cross-fade into the next world, at the end of each world's turn. */
    const val TRAILER_FADE_TICKS = 10

    /** The whole trailer for [worlds] locked worlds: 8 worlds, 4.8 s. */
    fun trailerTicks(worlds: Int): Long = worlds.toLong() * TRAILER_WORLD_TICKS

    /** The trailer is moving: not skipped, not done after [ticks] on this visit, and motion allowed. */
    fun trailerPlaying(ticks: Long, worlds: Int, skipped: Boolean, reducedMotion: Boolean): Boolean =
        !reducedMotion && !skipped && worlds > 0 && ticks in 0 until trailerTicks(worlds)

    /** Which of the [worlds] locked worlds is on show [ticks] into the trailer (the last one after it ends). */
    fun trailerSlot(ticks: Long, worlds: Int): Int =
        if (worlds <= 0) 0 else (ticks.coerceAtLeast(0) / TRAILER_WORLD_TICKS).toInt().coerceAtMost(worlds - 1)

    /** How far (0..1) the world on show has faded into the next one, [ticks] into the trailer. */
    fun trailerFade(ticks: Long, worlds: Int): Float {
        val slot = trailerSlot(ticks, worlds)
        if (slot >= worlds - 1) return 0f
        val into = ticks - slot.toLong() * TRAILER_WORLD_TICKS
        val start = TRAILER_WORLD_TICKS - TRAILER_FADE_TICKS
        return if (into < start) 0f else ((into - start).toFloat() / TRAILER_FADE_TICKS).coerceIn(0f, 1f)
    }

    /** How far (0..1) the world on show has panned during its turn. */
    fun trailerPan(ticks: Long, worlds: Int): Float {
        val slot = trailerSlot(ticks, worlds)
        val into = ticks.coerceAtLeast(0) - slot.toLong() * TRAILER_WORLD_TICKS
        return (into.toFloat() / TRAILER_WORLD_TICKS).coerceIn(0f, 1f)
    }

    // ------------------------------------------------------------------ the trailer's box (units of the safe height)

    /** The box's top and bottom: under the fine print, above the one-time-purchase line (68.5). */
    const val TRAILER_TOP = 52.5f
    const val TRAILER_BOTTOM = 65.5f

    /** The box's half width, narrower on a screen with less room. */
    const val TRAILER_HALF_W = 48f

    /**
     * The drawn box starts under the fine print's last line when that ends low (a long line wraps,
     * or a bigger TEXT SIZE), down to this height; with less room no trailer is drawn at all.
     */
    const val TRAILER_MIN_H = 7f

    /** The drawn box's top for fine print whose last line has its baseline at [fineBaseline] in size [fineSize] (pixels, units [u]). */
    fun trailerTop(fineBaseline: Float, fineSize: Float, u: Float): Float = maxOf(TRAILER_TOP * u, fineBaseline + 0.3f * fineSize + 1.5f * u)

    /** There is room to draw the trailer under fine print ending at [fineBaseline]. */
    fun trailerFits(fineBaseline: Float, fineSize: Float, u: Float): Boolean = TRAILER_BOTTOM * u - trailerTop(fineBaseline, fineSize, u) >= TRAILER_MIN_H * u

    /**
     * The trailer's box on a [w]-wide safe rectangle ([u] its height / 100), as a button: a tap
     * on it skips the trailer. Never drawn as a button (the renderer draws the trailer in it).
     */
    fun trailerBox(w: Float, u: Float): Button {
        val half = minOf(TRAILER_HALF_W * u, w / 2 - 4 * u)
        return Button(Menu.TRAILER, w / 2 - half, TRAILER_TOP * u, w / 2 + half, TRAILER_BOTTOM * u, label = "")
    }

    // ------------------------------------------------------------------ the glimpse

    /** The world it looks at: the first that needs Full Flight, whose first stage is free (#277). */
    const val GLIMPSE_WORLD = FullFlightRules.FIRST_PAID_WORLD

    /**
     * How long its scenery takes to pan across once, in menu ticks: 2 s at normal speed. (Until #32
     * the glimpse went on by itself after this long, into the offer; now it waits for a tap.)
     */
    const val GLIMPSE_TICKS = 120

    /** Its big line: the world's name. */
    fun glimpseTitle(): String = Words.worldName(GLIMPSE_WORLD).uppercase()

    /** Its small line: what is there, plainly; no "buy", no hurry. */
    fun glimpseLine(): String = Text.format("glimpse_line", GLIMPSE_WORLD)

    /** SKIP: top right, small, like the ending's. */
    fun skipButton(w: Float, u: Float) = Button(Menu.GLIMPSE_SKIP, w - 19 * u, 3 * u, w - 4 * u, 10.5f * u, label = Text["button_skip"])

    /** Its button's words (#32): the way on to Full Flight is through a grown-up. */
    val ASK_LABEL get() = Text["full_flight_tag"]

    /** ASK A GROWN-UP (#32): under the words, centred; it opens the grown-up check, never a price. */
    fun askButton(w: Float, u: Float) = Button(Menu.GLIMPSE_ASK, w / 2 - 30 * u, 70 * u, w / 2 + 30 * u, 82 * u, label = ASK_LABEL)

    /** The rest of the screen: a tap anywhere goes on. Never drawn. */
    fun nextButton(w: Float, h: Float) = Button(Menu.GLIMPSE_NEXT, 0f, 0f, w, h, label = "")
}
