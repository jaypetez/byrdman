package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.draw.PixelFont

/**
 * Where a world map's stage card puts its Iron badge, its time star's clock badge and the target
 * time (#153: on the card, beside the clock it earns, rather than under the IRON button, where it
 * read as Iron's). Units are hundredths of the screen height ([u]). Pure, so tests can check that
 * the time stays on the card, between the two badges and above the stage's name, on every card size.
 */
object StageCard {
    /** Each badge's centre from the card's top corner, and its radius. */
    const val BADGE_INSET = 2.8f
    const val BADGE_R = 1.8f

    /** The target time's text size, its baseline below the card's top, and its gap to a badge. */
    const val TARGET_SIZE = 2.4f
    const val TARGET_BASELINE = 3.4f
    private const val TARGET_GAP = 0.6f

    /** [target]'s slots in its array: the time is right-aligned at [RIGHT] on [BASELINE], at most [ROOM] wide (shrunk to fit), at [SIZE]. */
    const val RIGHT = 0
    const val BASELINE = 1
    const val ROOM = 2
    const val SIZE = 3

    /** The target time's place on [card] into [out] (four floats, see [RIGHT]): an array, as each card is drawn every frame (#293). */
    fun target(card: Button, u: Float, out: FloatArray) {
        val right = card.right - (BADGE_INSET + BADGE_R + TARGET_GAP) * u
        val left = card.left + (BADGE_INSET + BADGE_R + TARGET_GAP) * u
        out[RIGHT] = right
        out[BASELINE] = targetBaseline(card, u)
        out[ROOM] = maxOf(0f, right - left)
        out[SIZE] = TARGET_SIZE * u
    }

    /** The pixel font's floor at [u] ([TextFit.MIN_UNITS] rounded up to a whole scale). */
    private fun floor(u: Float) = PixelFont.atLeast(TextFit.MIN_UNITS * u)

    /** True where the floor's capitals are taller than [TARGET_BASELINE] (#76: 854 x 480). */
    private fun tall(u: Float) = PixelFont.CAP * PixelFont.scaleOf(floor(u)) > TARGET_BASELINE * u

    /**
     * The target time's baseline (#76): [TARGET_BASELINE] below the card's top, or, where the floor's capitals
     * are taller than that, just low enough that they don't stand above the card's top, even after the font
     * puts the baseline on a whole pixel (it rounds; a safe area can make the top fractional).
     */
    fun targetBaseline(card: Button, u: Float): Float =
        if (!tall(u)) card.top + TARGET_BASELINE * u
        else kotlin.math.ceil(card.top + PixelFont.CAP * PixelFont.scaleOf(floor(u)))

    /** The stage's name: its text size and its baseline below the card's top, with the feather row and without. */
    const val NAME_SIZE = 5f
    const val NAME_BASELINE = 9f
    const val FEATHER_NAME_SIZE = 4.4f
    const val FEATHER_NAME_BASELINE = 7.4f

    /**
     * The stage name's baseline on [card] ([featherRow]: a stage hiding feathers, its name higher and smaller).
     * Where the floor's capitals push the target time down (#76), the name starts at least a font pixel under
     * the time's last row, both on whole pixels, so the two never touch.
     */
    fun nameBaseline(card: Button, u: Float, featherRow: Boolean): Float {
        val asked = card.top + (if (featherRow) FEATHER_NAME_BASELINE else NAME_BASELINE) * u
        if (!tall(u)) return asked
        val time = kotlin.math.floor(targetBaseline(card, u) + 0.5f)
        val name = PixelFont.CAP * PixelFont.scaleOf((if (featherRow) FEATHER_NAME_SIZE else NAME_SIZE) * u)
        return maxOf(asked, time + PixelFont.scaleOf(floor(u)) + name)
    }

    /** The widest target time ("m:ss" in the Bold face), in font pixels: "1:16" is 30 (`TextLayoutTest` checks every one). */
    const val TIME_WIDE = 30

    /**
     * The narrowest a stage card may be (#76): its target time at the floor between its two badges. Over 20 units
     * only where the floor is big for the screen (854 x 480 and 960 x 540, where "1:16" was cut to "1…").
     */
    fun leastWidth(u: Float): Float = TIME_WIDE * PixelFont.scaleOf(floor(u)) + 2 * (BADGE_INSET + BADGE_R + TARGET_GAP) * u

    /**
     * The target time printed on stage [id]'s card, in ticks (0: none): the one the run its PLAY
     * button starts is judged against (#291). That run always has power-ups ([Upgrades.powerUps] is
     * always on; `CardTargetTest` builds the run with it and fails if that changes), so its time star
     * is earned on [com.jaypetez.byrdman.core.TargetTimes.POWER_TICKS], not the no-power-up table an
     * Iron run is judged on. A constant, not `upgrades.powerUps().on`: that builds a `PowerUps` per
     * card per frame, and the map draws with no garbage (#293).
     */
    fun targetTicks(id: String): Int = com.jaypetez.byrdman.core.TargetTimes.ticksFor(id, powerUps = true)
}
