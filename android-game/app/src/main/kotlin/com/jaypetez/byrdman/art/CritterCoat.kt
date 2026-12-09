package com.jaypetez.byrdman.art

/**
 * Issue #206: the ground critters' (squirrels, cannons, scorpions) daytime dark coat on a bright
 * band, as bright as it can be while the critter still stands 3:1 off the band (issue #99).
 *
 * The coat is a multiply: each colour channel times [mul] / 255. The old coat was a fixed 45 (18% of
 * each channel, darker still in luminance), which left a cannon a featureless black box on 3-3's snow.
 * Now the brighter the band, the brighter the coat: on snow a cannon keeps its pale barrel and its
 * face, and on a dim band the coat stays as dark as 3:1 needs. The dark rim stays on in both cases.
 * No Android types: unit-tested.
 */
object CritterCoat {
    /** The darkest coat, the old fixed one: on a band only just bright enough for a dark coat. */
    const val DARKEST = 45

    /** The brightest coat: the sprite's own colours at about 60%, so it still reads as a dark shape against the band. */
    const val BRIGHTEST = 150

    /** The contrast the coat keeps against its band: 3:1 (issue #99), with a margin for the rim and the weather. */
    const val RATIO = 3.3

    /** A critter band at least this bright (mean WCAG luminance) gets the dark coat; a dimmer one the light coat. */
    const val BRIGHT_BAND = 0.17

    /** How much fog lifts a critter band's brightness (its pale puffs drift through the band). */
    const val FOG_LIFT = 0.08

    /** The coat is tried in steps of this, brightest first. */
    private const val STEP = 5

    /** The characters sheet's cells (24 px, [TileArt.CHAR_COLUMNS] a row) a ground critter is drawn from: the squirrel's and the cannon's frames. */
    val SHEET_CELLS: IntArray = (TileArt.character(com.jaypetez.byrdman.core.EntityKind.SQUIRREL) + TileArt.character(com.jaypetez.byrdman.core.EntityKind.CANNON)).distinct().toIntArray()

    /** The scorpion's frames ([DesertSprites]): it wears the same coat. */
    val DESERT_FRAMES = listOf("scorpion1", "scorpion2")

    /** Every ground critter's pixels: [sheetCell] gives a sheet cell's 24 x 24 ARGB pixels. */
    fun critterPixels(sheetCell: (Int) -> IntArray): IntArray {
        val parts = SHEET_CELLS.map(sheetCell) + DESERT_FRAMES.map { DesertSprites.pixels(DesertSprites.ALL.getValue(it)) }
        return parts.reduce { a, b -> a + b }
    }

    /** The mean WCAG luminance of [pixels]' opaque pixels after the coat [mul] (each channel times mul / 255). */
    fun meanLuminance(pixels: IntArray, mul: Int): Double {
        var sum = 0.0
        var n = 0
        for (p in pixels) {
            if ((p ushr 24) == 0) continue
            sum += ByrdmanSprites.luminance(coated(p, mul))
            n++
        }
        return if (n == 0) 0.0 else sum / n
    }

    /** [argb] through the coat [mul], as `LightingColorFilter(rgb(mul, mul, mul), 0)` draws it. */
    fun coated(argb: Int, mul: Int): Int {
        val r = ((argb shr 16) and 255) * mul / 255
        val g = ((argb shr 8) and 255) * mul / 255
        val b = (argb and 255) * mul / 255
        return (argb and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
    }

    /**
     * The coat for a band of mean luminance [band] (fog's lift included): the brightest coat from
     * [BRIGHTEST] down to [DARKEST] whose critter ([pixels]: every ground critter's frames) keeps
     * [RATIO] against the band. [DARKEST] if none does.
     */
    fun mul(band: Double, pixels: IntArray): Int {
        var m = BRIGHTEST
        while (m > DARKEST) {
            if (ratio(band, meanLuminance(pixels, m)) >= RATIO) return m
            m -= STEP
        }
        return DARKEST
    }

    /** The WCAG contrast of two luminances. */
    fun ratio(a: Double, b: Double): Double = (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
}
