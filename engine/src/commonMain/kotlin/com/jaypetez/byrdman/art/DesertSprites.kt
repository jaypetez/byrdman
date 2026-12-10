package com.jaypetez.byrdman.art

/**
 * World 4's own pixel art: the Kenney pack has no scorpion, tumbleweed, spiky cactus, vulture
 * or quicksand, so they are drawn here like [ByrdmanSprites] (one character per pixel, the pack's
 * outline colour) and turned into bitmaps once, when the renderer starts.
 *
 * Every frame's bottom row is where it touches the ground. Critters face left, towards the bird.
 */
object DesertSprites {
    /** Pixel colours (ARGB). '.' is transparent. */
    val PALETTE: Map<Char, Int> = mapOf(
        'K' to 0xFF3E2731.toInt(), // outline, as in the pack
        'S' to 0xFFC0632F.toInt(), // scorpion
        's' to 0xFF7E3A22.toInt(), // scorpion shade
        'T' to 0xFFFEE761.toInt(), // stinger
        'E' to 0xFF181425.toInt(), // eye
        'G' to 0xFF3E8948.toInt(), // cactus
        'g' to 0xFF63C74D.toInt(), // cactus light
        'W' to 0xFFFFF6E0.toInt(), // cactus spines
        'B' to 0xFFC28A55.toInt(), // tumbleweed
        'b' to 0xFF8A5A3B.toInt(), // tumbleweed dark
        'P' to 0xFFE8A09A.toInt(), // vulture's bald head
        'D' to 0xFF3B2A35.toInt(), // vulture body
        'd' to 0xFF5E4452.toInt(), // vulture wing
        'R' to 0xFFEDE4DA.toInt(), // vulture's ruff
        'O' to 0xFFF7A541.toInt(), // beak and legs
        'I' to 0xFFF2EAD8.toInt(), // bone
        'Q' to 0xFFE2B873.toInt(), // quicksand
        'q' to 0xFFC99A5B.toInt(), // quicksand shade
        'Z' to 0xFF9C6B3A.toInt(), // quicksand swirl
    )

    val SCORPION_1 = listOf(
        "...........KKK..",
        "..........KTTK..",
        "...........KSK..",
        "............KSK.",
        "............KSK.",
        "KK.........KSK..",
        "KSK.KKKKKKKSSK..",
        ".KSKSSSSSSSSK...",
        "..KESSSSSSSsK...",
        "..KSSSSSSSssK...",
        "...KsKsKsKsK....",
        "...K.K.K.K.K....",
    )

    val SCORPION_2 = listOf(
        "...........KKK..",
        "..........KTTK..",
        "...........KSK..",
        "............KSK.",
        "...........KSK..",
        ".KK........KSK..",
        ".KSKKKKKKKKSSK..",
        "..KSSSSSSSSSK...",
        "..KESSSSSSSsK...",
        "..KSSSSSSSssK...",
        "...KsKsKsKsK....",
        "....K.K.K.K.....",
    )

    val TUMBLEWEED = listOf(
        "....KKKKKK....",
        "..KKbBbBBbKK..",
        ".KbB.b..B.bBK.",
        ".KB.Bb.bB.B.K.",
        "KbB.b.BB.b.BbK",
        "KB.B.b..bB.B.K",
        "Kb.bB.BB.b.bBK",
        "KB.b.Bb.B.Bb.K",
        "Kb.B.b..b.B.bK",
        "KBb.B.bB.Bb.BK",
        ".KB.bB..bB.bK.",
        ".KbB.b.B.b.BK.",
        "..KKBbBbBBKK..",
        "....KKKKKK....",
    )

    /** The top of a cactus (or a lone one): arms and a rounded crown, 16 pixels tall like its hitbox. */
    val CACTUS_TOP = listOf(
        "..................",
        "..................",
        ".......KKKK.......",
        "......KgGGgK......",
        ".....WKgGGgKW.....",
        "......KgGGgK......",
        "..KK..KgGGgK..KK..",
        ".KgGK.KgGGgK.KgGK.",
        "WKgGK.KgGGgK.KgGKW",
        ".KgGKKKgGGgKKKgGK.",
        "..KgGGGgGGgGGGgK..",
        "...KKKKgGGgKKKK...",
        "......KgGGgK......",
        ".....WKgGGgKW.....",
        "......KgGGgK......",
        "......KgGGgK......",
        ".....WKgGGgKW.....",
        "......KgGGgK......",
    )

    /** A cactus with another stacked on it: plain trunk all the way up. */
    val CACTUS_TRUNK = listOf(
        "......KgGGgK......",
        "......KgGGgK......",
        ".....WKgGGgKW.....",
        "......KgGGgK......",
        "......KgGGgK......",
        "......KgGGgK......",
        ".....WKgGGgKW.....",
        "......KgGGgK......",
        "......KgGGgK......",
        "......KgGGgK......",
        ".....WKgGGgKW.....",
        "......KgGGgK......",
        "......KgGGgK......",
        "......KgGGgK......",
        ".....WKgGGgKW.....",
        "......KgGGgK......",
        "......KgGGgK......",
        "......KgGGgK......",
    )

    /** The vulture, wings up. */
    val VULTURE_1 = listOf(
        "..............KK....KK......",
        ".............KdK...KddK.....",
        "............KddK..KdddK.....",
        "...........KdddK.KddddK.....",
        "..........KddddKKdddddK.....",
        "..KKK....KdddddKddddddK.....",
        ".KPPPK..KddddddddddddK......",
        "KOEPPPKKRRDDDDDDDDDDDDK.....",
        "KOOPPPKRRRDDDDDDDDDDDDDKKK..",
        ".KKPPKRRRDDDDDDDDDDDDDDDDDK.",
        "...KKRRRDDDDDDDDDDDDDDDdddK.",
        ".....KKDDDDDDDDDDDDDDKKKKK..",
        ".......KKDDDDDDDDDDKK.......",
        ".........KKKDDDDKKK.........",
        "...........KOK.KOK..........",
        "...........KOK.KOK..........",
        "..........KOOK.KOOK.........",
        "..........KKK...KKK.........",
    )

    /** The vulture, wings down. */
    val VULTURE_2 = listOf(
        "............................",
        "............................",
        "............................",
        "............................",
        "............................",
        "..KKK.......................",
        ".KPPPK......................",
        "KOEPPPKKRRDDDDDDDDDDDDK.....",
        "KOOPPPKRRRDDDDDDDDDDDDDKKK..",
        ".KKPPKRRRDDDDDDDDDDDDDDDDDK.",
        "...KKRRRDDDdddddddddDDDdddK.",
        ".....KKDDDKdddddddddKKKKKK..",
        ".......KKDKddddddddddK......",
        ".........KKdddddddddK.......",
        "...........KdddKdddK........",
        "...........KddK.KdK.........",
        "...........KdK...K..........",
        "............K...............",
    )

    /** One of the vulture's bones, lying on the ground. */
    val BONE = listOf(
        ".KK....KK.",
        "KIIK..KIIK",
        ".KIIIIIIK.",
        ".KIIIIIIK.",
        "KIIK..KIIK",
        ".KK....KK.",
    )

    /** A quicksand tile: sand with dark swirls, a darker lip on top so it reads apart from plain ground. */
    val QUICKSAND = listOf(
        "qqqqqqqqqqqqqqqqqq",
        "QqQQQQQqQQQQQQqQQQ",
        "QQQZZZQQQQQZZZQQQQ",
        "QQZQQQZQQQZQQQZQQQ",
        "QQQQQQQQQQQQQQQQQQ",
        "qQQQQqQQQQQQqQQQQQ",
        "QQQQZZZQQQQQQQZZZQ",
        "QQQZQQQZQQQQQZQQQZ",
        "QQQQQQQQQQqQQQQQQQ",
        "QQqQQQQQQQQQQQQqQQ",
        "QQQQQZZZQQQQZZZQQQ",
        "QQQQZQQQZQQZQQQZQQ",
        "QqQQQQQQQQQQQQQQQQ",
        "QQQQQQQQqQQQQQQQqQ",
        "QZZZQQQQQQQZZZQQQQ",
        "ZQQQZQQQQQZQQQZQQQ",
        "QQQQQQqQQQQQQQQQQQ",
        "QQQQQQQQQQQQQQQQQQ",
    )

    /** Every sprite by name, for the renderer to turn into bitmaps and the tests to check. */
    val ALL: Map<String, List<String>> = mapOf(
        "scorpion1" to SCORPION_1, "scorpion2" to SCORPION_2, "tumbleweed" to TUMBLEWEED,
        "cactusTop" to CACTUS_TOP, "cactusTrunk" to CACTUS_TRUNK,
        "vulture1" to VULTURE_1, "vulture2" to VULTURE_2, "bone" to BONE, "quicksand" to QUICKSAND,
    )

    /** ARGB pixels of [rows], row by row from the top. */
    fun pixels(rows: List<String>): IntArray = ByrdmanSprites.pixels(rows, PALETTE)
}
