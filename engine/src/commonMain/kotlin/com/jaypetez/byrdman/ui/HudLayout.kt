package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Names
import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.core.Bonus
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Credits
import kotlin.math.roundToInt

/**
 * Where the in-game HUD's corners go (pure Kotlin, so tests can check that nothing drawn over a
 * game covers them). Sizes are in HUD units: a screen [h] pixels high has at least
 * `h / 270` pixels a unit (15 rows of 18-unit tiles).
 *
 * The HUD stays visible behind the pause dim, so the pause menu's buttons must keep clear of both
 * columns (issue #95).
 */
object HudLayout {
    /** World units from the screen's edges to the HUD. */
    const val PAD = 6f

    /** A heart, seed, coin or big-coin icon. */
    const val ICON = 12f

    /** The right column's first line (stage label, ZEN, SCORE, REMIX): its baseline below [PAD]. */
    const val LABEL_BASELINE = 9f

    /** The label's text size. */
    const val LABEL_SIZE = 9f

    /** The big-coin slots' top, below [PAD]. */
    const val SLOTS_TOP = 12f

    /** The feather count's baseline, below [PAD] (its icon's top is at 26). */
    const val FEATHERS_BASELINE = 37f

    /**
     * The longest right-column line ("DAILY BEST 123456 • ASSISTED", "REMIX 12  •  SEED 1234567"),
     * in characters, and a glyph's width per unit of text size. `PolishRenderTest` checks every HUD
     * pixel the renderer draws lies inside these columns.
     */
    private const val LABEL_CHARS = 30
    private const val GLYPH = 0.62f

    /** An uncollected big coin's slot (issue #96): a near-black disc with a pale gold ring inside. */
    const val SLOT_FILL: Int = (235 shl 24) or (24 shl 16) or (20 shl 8) or 37
    const val SLOT_RING: Int = (0xFF shl 24) or (254 shl 16) or (231 shl 8) or 97

    /** The big coins a stage has, at most. */
    const val MAX_SLOTS = 5

    /**
     * #195: the HUD's smallest size, in density-independent pixels per HUD unit. A heart (12 units)
     * is then at least 27 dp, about 4.3 mm: on a 420 dpi phone that is 1.48 times the world scale
     * (hearts were 2.9 mm). Tablets already draw it larger and keep the world scale.
     */
    const val MIN_DP_PER_UNIT = 2.25f

    /**
     * Issue #191: an icon's box for a [size] square at ([x], [y]), snapped to whole pixels (left, top,
     * right, bottom into [out]). Every icon of one size gets the same whole-pixel width, and no edge
     * falls part-way through a pixel, where nearest-neighbour sampling would pick up a stray column.
     */
    fun iconBox(x: Float, y: Float, size: Float, out: FloatArray) {
        val left = x.roundToInt().toFloat()
        val top = y.roundToInt().toFloat()
        val side = maxOf(1, size.roundToInt()).toFloat()
        out[0] = left
        out[1] = top
        out[2] = left + side
        out[3] = top + side
    }

    /**
     * #296: the dark plate a chasing wall puts behind the left column (hearts, seeds and coins), in
     * HUD units from the HUD's origin (the safe area's corner), drawn at the HUD's own unit so it
     * grows with the HUD on a phone (#195). Its bottom is a little under the coin row
     * ([PowerRings.rowAbove]); [CHASE_PLATE_W] wide at least, wider for more than four hearts.
     */
    const val CHASE_PLATE_H = 52f
    const val CHASE_PLATE_W = 62f

    /** The chase plate's corner radius (HUD units); it also reaches this far past the screen's corner. */
    const val CHASE_PLATE_R = 5f

    /** The chase plate's right edge (HUD units) with [hearts] hearts in the top row: past the last heart and a 3-digit count. */
    fun chasePlateRight(hearts: Int): Float {
        val heartsRight = PAD + hearts * (ICON + 2f) - 2f
        val countRight = PAD + ICON + 3f + 3 * GLYPH * LABEL_SIZE
        return maxOf(CHASE_PLATE_W, heartsRight + 4f, countRight + 4f)
    }

    /**
     * #296: the chase plate on screen, in pixels (left, top, right, bottom into [out]), for a HUD
     * whose corner is at ([left], [top]) (the safe area's) drawn at [hudUnit] pixels a HUD unit (0:
     * [worldScale], as before the renderer says), with [hearts] hearts. It is measured from the HUD's
     * corner in the HUD's unit, so it holds the phone's larger HUD (#195), and reaches
     * [CHASE_PLATE_R] past the screen's corner, so only its outer corner shows rounded.
     */
    fun chasePlate(left: Float, top: Float, hudUnit: Float, worldScale: Float, hearts: Int, out: FloatArray) {
        val u = if (hudUnit > 0f) hudUnit else worldScale
        out[0] = -CHASE_PLATE_R * u
        out[1] = -CHASE_PLATE_R * u
        out[2] = left + chasePlateRight(hearts) * u
        out[3] = top + CHASE_PLATE_H * u
    }

    /** The smallest pixels per HUD unit on a screen of [density] pixels per dp. */
    fun minUnit(density: Float): Float = MIN_DP_PER_UNIT * density

    /** Pixels per HUD unit on a screen [screenH] pixels high: the world's scale, or [minUnit] if larger. */
    fun unit(screenH: Float, minUnit: Float = 0f): Float = maxOf(screenH / 270f, minUnit)

    /**
     * The right column's label on a stage (#184, #222): the player's name for it, never a raw id.
     * The credits flight is "THE CREDITS" (its name in `credits.txt`), a bonus stage is "BONUS: "
     * and its name ("BONUS: PETAL SKYWAY"), and a world or training stage stays "STAGE 1-3"
     * ("IRON 1-3" on an Iron run). Each fits in [LABEL_CHARS].
     */
    fun stageLabel(stageId: String, iron: Boolean, content: Content = Content.default): String = when {
        Credits.isCredits(stageId) -> (content.credits?.let(Names::of) ?: Text["hud_credits_fallback"]).uppercase()
        Bonus.isBonus(stageId) -> Bonus.worldOf(stageId)?.let { content.bonusFor(it) }?.let { Text.format("bonus_card_open", Names.of(it).uppercase()) } ?: Text["hud_bonus"]
        iron -> Text.format("hud_iron_stage", stageId)
        else -> Text.format("hud_stage", stageId)
    }

    /**
     * The HUD's unit in a stage with a boss: always the world's scale. Core keeps a boss and its
     * heart dots out of the HUD's corner ([com.jaypetez.byrdman.core.Config.HUD_CORNER_W] by
     * [com.jaypetez.byrdman.core.Config.HUD_CORNER_H] world units, #215), which only holds while the
     * counters are drawn at world scale; the larger phone HUD (#195) would cover the dots again.
     */
    fun unit(screenH: Float, minUnit: Float, bossStage: Boolean): Float = if (bossStage) screenH / 270f else unit(screenH, minUnit)

    /**
     * The HUD's right column on a [w] x [h] area at [unit] pixels per HUD unit: the stage label,
     * the big-coin slots and the feather count, with room for the longest label and the most slots.
     */
    fun rightColumn(w: Float, h: Float, unit: Float = unit(h)): Button {
        val s = unit
        val label = LABEL_CHARS * GLYPH * LABEL_SIZE
        val slots = MAX_SLOTS * (ICON + 2f)
        val wide = maxOf(label, slots)
        // The feather line's glyphs reach about a third of their size below the baseline.
        return Button("hudRight", w - (PAD + wide) * s, 0f, w, (PAD + FEATHERS_BASELINE + 0.35f * LABEL_SIZE) * s, enabled = false)
    }

    /** The HUD's left column: hearts, seeds, coins and the power-up timer rings under them. */
    fun leftColumn(w: Float, h: Float, unit: Float = unit(h)): Button {
        val s = unit
        val hearts = PAD + 6 * (ICON + 2f)
        val rings = PowerRings.centerX(PowerRings.RINGS.size - 1) + PowerRings.RADIUS
        // Hearts, seeds and coins, then the row of power-up rings under them.
        return Button("hudLeft", 0f, 0f, maxOf(hearts, rings) * s, (PowerRings.centerY(false) + PowerRings.RADIUS) * s, enabled = false)
    }
}
