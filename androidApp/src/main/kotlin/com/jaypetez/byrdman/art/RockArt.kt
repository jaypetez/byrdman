package com.jaypetez.byrdman.art

/**
 * Falling rocks and icicles (issue #229): the Kenney sheet has neither, and its dirt square read as a
 * piece of ground (a landed one looked like a step, and still hurt). Drawn here like [DesertSprites],
 * one character a pixel, with a dark outline so they stand off any sky, cave or ground; turned into
 * bitmaps once. Snowy Peaks drops icicles, every other world boulders.
 *
 * A rock that has landed still hurts (it is "something to jump over"), so it changes to a cracked
 * boulder with sharp jagged edges on top, and a landed icicle to a heap of upright ice shards: both
 * read as a hazard, never as terrain. Each is 18 x 18, the size of the tile the rock fills.
 *
 * The rock hurts over a [com.jaypetez.byrdman.core.Config.ROCK_SIZE] square inset 2 px in that tile
 * ([HURT_BOX]: rows and columns 2 to 15 of the picture), so every picture fills that square: a hit
 * never comes from empty air beside the art.
 */
object RockArt {
    /** Pixel colours (ARGB). '.' is transparent. */
    val PALETTE: Map<Char, Int> = mapOf(
        'K' to 0xFF3E2731.toInt(), // outline, as in the pack
        'h' to 0xFFD6D0D8.toInt(), // stone highlight
        'R' to 0xFF9C929E.toInt(), // stone
        's' to 0xFF655A6A.toInt(), // stone shade
        'k' to 0xFF1E2C4E.toInt(), // ice outline, a deep blue
        'W' to 0xFFFFFFFF.toInt(), // ice glint
        'I' to 0xFFAEE4FA.toInt(), // ice
        'B' to 0xFF5AA6DC.toInt(), // ice shade
    )

    /** A boulder falling: round, lit from the top left. */
    val ROCK = listOf(
        "..................",
        "......KKKKKK......",
        "....KKhhhhRRKK....",
        "...KhhhRRRRRRRK...",
        "..KhhRRRRRRRRRsK..",
        "..KhRRRRRRRRRRsK..",
        ".KhRRRRRRRRRsRRsK.",
        ".KhRRRRRRRRRRRRsK.",
        ".KRRRRRRsRRRRRRsK.",
        ".KRRRRRRRRRRRRRsK.",
        ".KRRRRRRRRRRRRssK.",
        ".KRRRsRRRRRRRRssK.",
        "..KRRRRRRRRRRssK..",
        "..KsRRRRRRRRsssK..",
        "...KssRRRRsssssK..",
        "....KKssssssKK....",
        "......KKKKKK......",
        "..................",
    )

    /** A boulder that has landed: split by a crack, its top broken into sharp points that reach the hurt box's top. */
    val ROCK_LANDED = listOf(
        "..................",
        "....K.....K.......",
        "...KhK...KhK..K...",
        "..KhRRK.KRRRKKhK..",
        "..KhRRRKRRRRRRRK..",
        ".KhRRRRRKRRRRRRsK.",
        ".KhRRRRRRKRRRRRsK.",
        ".KhRRRRRKRRRRRRsK.",
        ".KRRRRRRRKRRRRRsK.",
        ".KRRRRRRKRRRRRRsK.",
        ".KRRRRRRRKRRRRRsK.",
        ".KRRRRRRKRRRRRssK.",
        ".KsRRRRRRKRRRRssK.",
        ".KssRRRRRKRRRsssK.",
        "..KKssssssssssKK..",
        "...KKKKKKKKKKKK...",
        "..................",
        "..................",
    )

    /** An icicle falling: wide at the top, tapering to a blunt tip that still fills the hurt box's bottom rows. */
    val ICICLE = listOf(
        "..................",
        ".kkkkkkkkkkkkkkkk.",
        ".kWWWWWWWWWWWWIBk.",
        ".kWWIIIIIIIIIIIBk.",
        ".kWIIIIIIIIIIIBBk.",
        "..kWIIIIIIIIIIBk..",
        "..kWIIIIIIIIIBBk..",
        "..kWIIIIIIIIIIBk..",
        "...kWIIIIIIIIBk...",
        "...kWIIIIIIIBBk...",
        "...kWIIIIIIIIBk...",
        "....kWIIIIIIBk....",
        "....kWIIIIIBBk....",
        "....kWIIIIIIBk....",
        ".....kWIIIIBk.....",
        ".....kkWIIBkk.....",
        ".......kkkk.......",
        "..................",
    )

    /** An icicle that has landed: a heap of upright ice shards, the tallest reaching the hurt box's top. */
    val ICICLE_LANDED = listOf(
        "..................",
        "......k...........",
        ".....kWk......k...",
        "..k..kWIk....kWk..",
        ".kWk.kWIk...kWIk..",
        ".kWk.kWIBk..kWIBk.",
        ".kWIkkWIBk.kkWIBk.",
        ".kWIkkWIBkkWkWIBk.",
        ".kWIBkWIBkWIkWIBk.",
        ".kWIBkWIBkWIkWIBk.",
        "kWWIBkWIIBWIkWIIBk",
        "kWIIBkWIIBWIIkWIBk",
        "kWIIIBWIIIIBWIIIBk",
        "kWIIIIIIIIIIIIIIBk",
        "kkWIIIIIIIIIIIIBkk",
        ".kkkkkkkkkkkkkkkk.",
        "..................",
        "..................",
    )

    /** The first and last row and column of the 18 x 18 picture the rock hurts over (14 px, inset 2: the core's rock box). */
    val HURT_BOX = 2..15

    /** Every picture by name, for the renderer to turn into bitmaps and the tests to check. */
    val ALL: Map<String, List<String>> = mapOf(
        "rock" to ROCK, "rockLanded" to ROCK_LANDED, "icicle" to ICICLE, "icicleLanded" to ICICLE_LANDED,
    )

    /** The picture for a rock in [theme], falling or [landed]: icicles in Snowy Peaks, boulders elsewhere. */
    fun name(theme: TileArt.Theme, landed: Boolean): String = when {
        theme === TileArt.SNOW -> if (landed) "icicleLanded" else "icicle"
        else -> if (landed) "rockLanded" else "rock"
    }

    /** ARGB pixels of [rows], row by row from the top. */
    fun pixels(rows: List<String>): IntArray = ByrdmanSprites.pixels(rows, PALETTE)
}
