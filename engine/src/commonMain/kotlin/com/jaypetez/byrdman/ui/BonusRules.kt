package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.text.Text
import com.jaypetez.byrdman.core.Bonus
import com.jaypetez.byrdman.core.Content

/**
 * The secret bonus stages on the world map (batch 28; see core [Bonus]).
 *
 * - **Unlock** (owner decision on #43): world W's bonus stage opens once every tier-1 (Sky)
 *   feather of W is found ([FeatherRecord.tier1CompleteForWorld]). It is worked out, never saved,
 *   so it can't disagree with the feathers.
 * - **Full Flight**: a bonus stage is in its world (`FullFlightRules.WorldContent.BONUS`), so worlds
 *   2–7's need Full Flight. A free player never sees their cards at all: no lock that only money
 *   opens, no hint they can't follow (their feathers are locked too), and nothing to tap (the
 *   Families policy: no purchase prompts outside the Full Flight screen).
 * - **The card**: under the world's stage cards. Locked, it shows a lock and a hint with the
 *   feathers found so far; open, the stage's name and the coin best.
 */
object BonusRules {
    /** World [world]'s bonus card is on its map: it has a bonus stage, and its world can be played now. */
    fun shown(world: Int, content: Content, fullFlight: Boolean): Boolean =
        content.bonusFor(world) != null && (fullFlight || !FullFlightRules.needsFullFlight(FullFlightRules.WorldContent.BONUS, world))

    /** World [world]'s bonus stage can be played: its card is shown and every tier-1 feather of the world is found. */
    fun open(world: Int, content: Content, progress: Progress, fullFlight: Boolean): Boolean =
        shown(world, content, fullFlight) && progress.feathers.tier1CompleteForWorld(world)

    /** Stage [stageId] may start now: any stage but a bonus stage that isn't [open] (a launch extra can't skip the lock). */
    fun startable(stageId: String, content: Content, progress: Progress, fullFlight: Boolean): Boolean {
        val world = Bonus.worldOf(stageId) ?: return true
        return open(world, content, progress, fullFlight)
    }

    /** The locked card's hint, e.g. "Find every Sky feather in Buttercup Meadows: 12/25". */
    fun hint(world: Int, worldName: String, progress: Progress): String {
        val (found, total) = progress.feathers.foundInWorld(1, world)
        return Text.format("bonus_hint_world", com.jaypetez.byrdman.art.FeatherArt.name(1), worldName, found, total)
    }

    /**
     * [hint] without the world's name (the map's heading already says it), e.g. "Find every Sky feather: 12/25":
     * the card shows it when the whole hint would wrap (#16: at 854 x 480 the pixel font's floor is 25 px,
     * and a title over a two-row hint is taller than the card).
     */
    fun shortHint(world: Int, progress: Progress): String {
        val (found, total) = progress.feathers.foundInWorld(1, world)
        return Text.format("bonus_hint", com.jaypetez.byrdman.art.FeatherArt.name(1), found, total)
    }

    /** The open card's second line: the coin best, or what is in it before the first clear. */
    fun bestLine(world: Int, progress: Progress): String = bestLine(progress.bonus.total(world), progress.bonus.best(world))

    /** [bestLine] for a stage holding [total] coins with coin best [best] (null: not cleared yet). Counts say "1 coin" (#210). */
    fun bestLine(total: Int, best: Int?): String = when {
        best == null -> Text.format("bonus_to_grab", Counts.coins(total))
        best >= total -> Text.format("bonus_all", Counts.coins(total))
        else -> Text.format("bonus_best", best, Counts.coins(total))
    }

    // ------------------------------------------------------------------ layout (units of h/100)

    /**
     * The card under the stage cards, centred: below the lowest PRACTICE button (82: a 20 unit card
     * at 40, Iron's 14, PRACTICE's 8), above the bottom edge. 14.5 units, so the title over one row of
     * hint fits at the pixel font's 25 px floor on an 854 x 480 screen, rows and capitals' rims inside
     * the card (#16: at 10 units the hint ran onto the card's edge; at 12, under it).
     */
    const val TOP = 84f
    const val BOTTOM = 98.5f

    /**
     * Its width, and the narrowest screen it must fit (4:3 is 133 units wide). 120 since #31: in the pixel
     * font the longest hint ("Find every Sky feather in Buttercup Meadows: 25/25") is about 98 units at
     * the floor on a 1080-pixel screen, and the 92 it was wrapped it over the title and out of the card.
     */
    const val WIDTH = 120f

    /** The card's box on a [w] x [h] screen: left, top, right, bottom in pixels. */
    fun box(w: Float, h: Float): FloatArray {
        val u = h / 100f
        // Too wide for the screen: 4 units from each side, exactly.
        if (WIDTH * u > w - 8 * u) return floatArrayOf(4 * u, TOP * u, w - 4 * u, BOTTOM * u)
        return floatArrayOf(w / 2 - WIDTH * u / 2, TOP * u, w / 2 + WIDTH * u / 2, BOTTOM * u)
    }

    /** The results' coin line: a coin icon, a gap, then "coins / total" (sizes in units of h/100). */
    const val COIN_ICON = 9f
    const val COIN_GAP = 2f
    const val COIN_TEXT = 8f

    /**
     * Where the results' coin line goes on a [w]-wide screen ([u] = h/100): the icon and [label]
     * centred as one group, so the text starts past the icon however wide it is. [measure] is a
     * text's width at text size 1. Returns the icon's left, the text's left and the text's width (pixels).
     */
    fun coinLine(w: Float, u: Float, label: String, measure: (String) -> Float): FloatArray {
        val textWidth = measure(label) * COIN_TEXT * u
        val left = w / 2 - ((COIN_ICON + COIN_GAP) * u + textWidth) / 2
        return floatArrayOf(left, left + (COIN_ICON + COIN_GAP) * u, textWidth)
    }

    // ------------------------------------------------------------------ colours (ARGB, opaque)

    /** A locked card: a dark plum panel (the tutorial's look), its title in gold and its hint in white. */
    const val LOCKED_FILL = 0xFF3E2731.toInt()
    const val LOCKED_TITLE = 0xFFFFD65C.toInt()
    const val LOCKED_HINT = 0xFFFFFFFF.toInt()

    /** An open card: warm gold, with dark text. */
    const val OPEN_FILL = 0xFFFEAE34.toInt()
    const val OPEN_TEXT = 0xFF181425.toInt()

    /** The card's text pairs (text on its fill): each must read at WCAG's 4.5:1 for body text. */
    val TEXT_PAIRS = listOf(LOCKED_TITLE to LOCKED_FILL, LOCKED_HINT to LOCKED_FILL, OPEN_TEXT to OPEN_FILL)
}
