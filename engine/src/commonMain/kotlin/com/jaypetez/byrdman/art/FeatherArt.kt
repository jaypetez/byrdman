package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.text.Text
import kotlin.math.PI

/**
 * The hidden feathers' looks (batch 27): one pixel feather, coloured per tier. Pure Kotlin (JVM
 * tested): the renderer turns [pixels] into bitmaps.
 *
 * Readable on every backdrop: a thick dark outline ('K') reads over bright skies and the light
 * fill reads over dark ones (`FeatherArtTest` checks both against every sky). The three tiers
 * differ in colour (cyan, pink, violet) and in their stripes (1, 2 or 3 dark bands on the vane),
 * so they tell apart without colour too. They never flash: a found feather is drawn faint, and the
 * only movement is a slow bob that stops with reduced motion ([bob]).
 */
object FeatherArt {
    /** 10 x 14 pixels, one world unit each: it fits inside its cell around the pickup box. */
    private val BASE = listOf(
        "......KKK.",
        ".....K111K",
        "....K1112K",
        "....K1122K",
        "...K11122K",
        "...KA112K.",
        "..K11122K.",
        "..KA112K..",
        ".K11122K..",
        ".KA112K...",
        ".K1122K...",
        "K3KKKK....",
        "K3K.......",
        "KK........",
    )

    /** Rows of [BASE] whose 'A' marks a stripe; tier n draws the first n as dark bands, the rest plain. */
    private val STRIPE_ROWS = BASE.indices.filter { 'A' in BASE[it] }

    /** The sprite of [tier] (1..3). */
    fun rows(tier: Int): List<String> {
        val bands = STRIPE_ROWS.take(tier).toSet()
        return BASE.mapIndexed { i, r -> if (i in bands) r.replace('A', '2').replace("112", "222") else r.replace('A', '1') }
    }

    val WIDTH get() = BASE[0].length
    val HEIGHT get() = BASE.size

    private fun argb(rgb: Int) = 0xFF000000.toInt() or rgb

    /** The shared dark outline: it is what reads over a bright sky. */
    val OUTLINE = argb(0x1A1033)

    /**
     * Each tier's fill (light), shade (its stripes and inner edge), quill, and [pip]: a found
     * feather's dot on a stage card, dark enough to read 3:1 against the card ([CARD]), where a
     * feather not found is a hollow dot.
     */
    class Colors(val fill: Int, val shade: Int, val quill: Int, val pip: Int)

    val TIERS = listOf(
        Colors(argb(0x7FE6FF), argb(0x2A93C9), argb(0xFFFFFF), argb(0x1C6A99)), // tier 1: sky cyan
        Colors(argb(0xFF8FDD), argb(0xC2379C), argb(0xFFF0FA), argb(0xB02A8A)), // tier 2: pink
        Colors(argb(0xC2A8FF), argb(0x6C4BD8), argb(0xFFFFFF), argb(0x5B3CC4)), // tier 3: violet
    )

    /** The stage card's cream (the renderer draws cards in it): the pips' background. */
    val CARD = argb(0xFFEEC8)

    fun colors(tier: Int): Colors = TIERS[(tier - 1).coerceIn(0, TIERS.size - 1)]

    /** Tier names, as the menus say them. */
    fun name(tier: Int) = Text[
        when (tier) {
            1 -> "feather_sky"
            2 -> "feather_rose"
            else -> "feather_violet"
        },
    ]

    fun palette(tier: Int): Map<Char, Int> {
        val c = colors(tier)
        return mapOf('K' to OUTLINE, '1' to c.fill, '2' to c.shade, '3' to c.quill)
    }

    /** [tier]'s sprite as ARGB pixels, [WIDTH] x [HEIGHT]. */
    fun pixels(tier: Int): IntArray = ByrdmanSprites.pixels(rows(tier), palette(tier))

    /** How high a feather floats above its rest at [tick] (world units): a slow 3 s bob, none with reduced motion. */
    fun bob(tick: Int, index: Int, reducedMotion: Boolean): Float =
        if (reducedMotion) 0f else (1.5 * kotlin.math.sin((tick + index * 37) * 2 * PI / BOB_TICKS)).toFloat()

    const val BOB_TICKS = 180

    /** How opaque a feather already found is (out of 255): faint, so it reads as done. */
    const val FOUND_ALPHA = 80
}
