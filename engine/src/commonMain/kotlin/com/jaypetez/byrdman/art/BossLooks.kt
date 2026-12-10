package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Box
import com.jaypetez.byrdman.core.EntityKind

/**
 * How big each boss is drawn, and where, round its box (batch 15, #224): one table for the
 * renderer, the ending's panels and the tests. Draw only: every box stays 30 x 24 (Config.BOSS_W,
 * BOSS_H), so the sim, its hits and the golden digests don't change.
 *
 * Every boss is drawn bigger than its box, at a whole number of screen units per pixel. A flying
 * boss is centred on its box; the crab stands on the sand, its feet on the box's bottom. The
 * picture reaches no further past the box than its heart dots do (Config.BOSS_HEARTS_LEFT and
 * BOSS_HEARTS_UP), so `BossFairnessTest`'s HUD-corner check covers the picture too
 * (`BossLooksTest` sweeps it over every beat as well).
 */
object BossLooks {
    /**
     * One boss's picture: [frames] (its poses, all one size) drawn [scale] units a pixel, centred on
     * its box, or standing on its box's bottom when [onGround]. [pixels] turns a frame into ARGB.
     */
    class Look(
        val kind: EntityKind,
        val frames: List<List<String>>,
        val scale: Int,
        val onGround: Boolean,
        val pixels: (List<String>) -> IntArray,
    ) {
        val pixelsWide get() = frames[0][0].length
        val pixelsHigh get() = frames[0].size
        val width get() = (pixelsWide * scale).toFloat()
        val height get() = (pixelsHigh * scale).toFloat()

        /** The picture's left edge for a boss in [box]. */
        fun left(box: Box) = box.x + box.w / 2 - width / 2

        /** The picture's bottom edge (world y, up is up) for a boss in [box]. */
        fun bottom(box: Box) = if (onGround) box.y else box.y + box.h / 2 - height / 2

        /** [left] and [bottom] for a box filled in for drawing (#30). */
        fun left(box: com.jaypetez.byrdman.core.MutableBox) = box.x + box.w / 2 - width / 2
        fun bottom(box: com.jaypetez.byrdman.core.MutableBox) = if (onGround) box.y else box.y + box.h / 2 - height / 2
    }

    /** The bosses in world order, Worlds 1 to 10 (the King in his first suit). */
    val ALL: List<Look> = listOf(
        Look(EntityKind.CROW, listOf(BossSprites.CROW_1, BossSprites.CROW_2), BossSprites.SCALE, false, BossSprites::pixels),
        Look(EntityKind.OWL, listOf(BossSprites.OWL_1, BossSprites.OWL_2), BossSprites.SCALE, false, BossSprites::pixels),
        Look(EntityKind.HAWK, listOf(BossSprites.HAWK_1, BossSprites.HAWK_2), BossSprites.SCALE, false, BossSprites::pixels),
        Look(EntityKind.VULTURE, listOf(DesertSprites.VULTURE_1, DesertSprites.VULTURE_2), 2, false, DesertSprites::pixels),
        Look(EntityKind.PHOENIX, listOf(VolcanoSprites.PHOENIX_1, VolcanoSprites.PHOENIX_2), 2, false, VolcanoSprites::pixels),
        Look(EntityKind.STORM_EAGLE, listOf(SkySprites.EAGLE_1, SkySprites.EAGLE_2), 2, false, SkySprites::pixels),
        Look(EntityKind.BAT, listOf(NightSprites.BAT_1, NightSprites.BAT_2), NightSprites.BAT_SCALE, false, NightSprites::pixels),
        Look(EntityKind.CRAB, listOf(ReefSprites.CRAB_1, ReefSprites.CRAB_2, ReefSprites.CRAB_LOW, ReefSprites.CRAB_HIGH), ReefSprites.BIG_SCALE, true, ReefSprites::pixels),
        Look(EntityKind.UFO, listOf(MoonSprites.UFO_1, MoonSprites.UFO_2, MoonSprites.UFO_HATCH, MoonSprites.UFO_EYE), MoonSprites.BIG_SCALE, false, MoonSprites::pixels),
        Look(
            EntityKind.CROW_KING,
            listOf(ClockSprites.KING_1A, ClockSprites.KING_1B, ClockSprites.KING_2A, ClockSprites.KING_2B, ClockSprites.KING_3A, ClockSprites.KING_3B),
            ClockSprites.BIG_SCALE, false, ClockSprites::pixels,
        ),
    )

    /**
     * The crab's heart dots: their centres this far over its box, over its bigger shell, and their
     * radius. Dot and all, they stay under Config.BOSS_HEARTS_UP (`BossLooksTest`); `BossFairnessTest`
     * in `:core` mirrors these numbers, so keep the two in step.
     */
    const val CRAB_DOTS_UP = 15.5f
    const val CRAB_DOT_R = 1.5f

    private val byKind: Map<EntityKind, Look> = ALL.associateBy { it.kind }

    /** [kind]'s look. */
    fun of(kind: EntityKind): Look = byKind.getValue(kind)

    /** Is [kind] a boss with a look here? */
    fun has(kind: EntityKind): Boolean = kind in byKind
}
