package com.jaypetez.byrdman.art

/**
 * World 6's own pixel art: the Kenney pack has no bouncy cloud, rampart, storm cloud, storm eagle
 * or lightning, so they are drawn here like [VolcanoSprites] (one character per pixel, the pack's
 * outline colour) and turned into bitmaps once, when the renderer starts.
 *
 * The things you touch to bounce or stand on are outlined pale clouds and stone; only lightning
 * (and the eagle's crackling strikes) is electric yellow and white, and nothing safe uses those
 * colours. The eagle faces left, towards the bird.
 */
object SkySprites {
    /** Pixel colours (ARGB). '.' is transparent. */
    val PALETTE: Map<Char, Int> = mapOf(
        'K' to 0xFF3E2731.toInt(), // outline, as in the pack
        'E' to 0xFF181425.toInt(), // eye
        'C' to 0xFFFF9ED8.toInt(), // bouncy cloud: candy pink, like nothing else in the sky
        'c' to 0xFFE070BC.toInt(), // bouncy cloud shade
        'p' to 0xFFB0206C.toInt(), // bouncy cloud's spring coil, deep magenta
        'S' to 0xFFB9BCCB.toInt(), // rampart stone
        's' to 0xFF8F93A6.toInt(), // mortar
        'h' to 0xFFDADCE6.toInt(), // stone lit from above
        'd' to 0xFF6A6E82.toInt(), // a crenel's recess
        'X' to 0xFF2A2C38.toInt(), // an arrow slit
        'G' to 0xFF5A5E70.toInt(), // storm cloud
        'g' to 0xFF43465A.toInt(), // storm cloud shade
        'B' to 0xFF34406A.toInt(), // storm eagle
        'b' to 0xFF5468A0.toInt(), // its wings, lit
        'W' to 0xFF8C9AC8.toInt(), // its head, storm grey-blue: a hawk's, not a bald eagle's white (#207)
        'Y' to 0xFFFFE04A.toInt(), // electric yellow (its beak and crest, a crackle)
        'V' to 0xFFFFFFC8.toInt(), // white-hot
        'A' to 0xFF8FD8FF.toInt(), // a blue arc
        'U' to 0xFFEAF4FF.toInt(), // a gust
        'u' to 0xFFB8D4EE.toInt(), // a gust, shaded
    )

    /** A bouncy cloud: puffy and candy pink, a deep magenta spring coil through it (it bounces). Its top is the tile's top. */
    val CLOUD = listOf(
        "....KKKK..KKKK....",
        "...KCCCCKKCCCCK...",
        "..KCCCCCCCCCCCCK..",
        ".KCCCCCCCCCCCCCCK.",
        "KCCppCCppCCppCCCCK",
        "KCCCppCCppCCppCCCK",
        "KcCCCCCCCCCCCCCCcK",
        "KccCCCCCCCCCCCCccK",
        ".KcccCCCCCCCCcccK.",
        "..KKcccccccccccKK.",
        "....KKKKKKKKKKK...",
    )

    /** The top of a rampart: merlons and crenels (the recesses are dark stone, not air), over bricks. */
    val RAMPART_TOP = listOf(
        "KKKKKddddKKKKKdddd",
        "KhhhKddddKhhhKdddd",
        "KSSSKddddKSSSKdddd",
        "KSSSSKKKKSSSSSKKKK",
        "SSSSSSSSSSSSSSSSSS",
        "hhhhhhhhhhhhhhhhhh",
        "SSSSSSSSsSSSSSSSSs",
        "SSSSSSSSsSSSSSSSSs",
        "SSSSSSSSsSSSSSSSSs",
        "ssssssssssssssssss",
        "SSSSsSSSSSSSSsSSSS",
        "SSSSsSSSSSSSSsSSSS",
        "SSSSsSSSSSSSSsSSSS",
        "ssssssssssssssssss",
        "SSSSSSSSsSSSSSSSSs",
        "SSSSSSSSsSSSSSSSSs",
        "SSSSSSSSsSSSSSSSSs",
        "ssssssssssssssssss",
    )

    /** A rampart's wall below its top: dressed stone. */
    val RAMPART_WALL = listOf(
        "SSSSSSSSsSSSSSSSSs",
        "SSSSSSSSsSSSSSSSSs",
        "SSSSSSSSsSSSSSSSSs",
        "ssssssssssssssssss",
        "SSSSsSSSSSSSSsSSSS",
        "SSSSsSSSSSSSSsSSSS",
        "SSSSsSSSSSSSSsSSSS",
        "ssssssssssssssssss",
        "SSSSSSSSsSSSSSSSSs",
        "SSSSSSSSsSSSSSSSSs",
        "SSSSSSSSsSSSSSSSSs",
        "ssssssssssssssssss",
        "SSSSsSSSSSSSSsSSSS",
        "SSSSsSSSSSSSSsSSSS",
        "SSSSsSSSSSSSSsSSSS",
        "ssssssssssssssssss",
        "SSSSSSSSsSSSSSSSSs",
        "ssssssssssssssssss",
    )

    /** A rampart's wall with an arrow slit in it. */
    val RAMPART_SLIT = listOf(
        "SSSSSSSSsSSSSSSSSs",
        "SSSSSSSSsSSSSSSSSs",
        "SSSSSSSKKSSSSSSSSs",
        "sssssssKXKssssssss",
        "SSSSsSSKXKSSSsSSSS",
        "SSSSsSSKXKSSSsSSSS",
        "SSSSsSSKXKSSSsSSSS",
        "sssssssKXKssssssss",
        "SSSSSSSKXKSSSSSSSs",
        "SSSSSSSSKKSSSSSSSs",
        "SSSSSSSSsSSSSSSSSs",
        "ssssssssssssssssss",
        "SSSSsSSSSSSSSsSSSS",
        "SSSSsSSSSSSSSsSSSS",
        "SSSSsSSSSSSSSsSSSS",
        "ssssssssssssssssss",
        "SSSSSSSSsSSSSSSSSs",
        "ssssssssssssssssss",
    )

    /** The little storm cloud lightning comes out of: dark slate, outlined, harmless itself. */
    val STORM_CLOUD = listOf(
        ".....KKKK....KKKK.....",
        "....KGGGGK..KGGGGKK...",
        "..KKGGGGGGKKGGGGGGGK..",
        ".KGGGGGGGGGGGGGGGGGGK.",
        "KGGGGGGGGGGGGGGGGGGGGK",
        "KGGGGGGGGGGGGGGGGGGGGK",
        "KgGGGGGGGGGGGGGGGGGGgK",
        "KggggGGGGGGGGGGGGggggK",
        ".KggggggggggggggggggK.",
        "..KKKKKKKKKKKKKKKKKK..",
    )

    /** The World 6 boss (its name is the stage's, 6-5; #139 renames him the Thunder Hawk, and #207 gave him a hawk's head to match), drawn at twice its pixels: wings raised, then swept down. A storm-grey head, its hooked beak and crest crackle yellow. */
    val EAGLE_1 = listOf(
        "....................KKK.....",
        "...................KbbbK....",
        "..................KbbbbK....",
        "........KK.......KbbbbK.....",
        ".......KYYK.....KbbbbK......",
        "......KWWWWK...KbbbbK.......",
        ".....KWWWWWWKKKbbbbBK.......",
        "....YKWEWWWWBBBBBBBBBK......",
        "...YYKWWWWWBBBBBBBBBBBKKK...",
        "....KKWWWBBBBBBBBBBBBBBYYK..",
        "......KKBBBBBBBBBBBBBKKYYK..",
        "........KBBBBBBBBBBBK..KK...",
        ".........KKBBBBBBBKK........",
        "...........KYK.KYK..........",
        "..........KYK...KYK.........",
        "..........KK.....KK.........",
    )

    val EAGLE_2 = listOf(
        "............................",
        "............................",
        "............................",
        "........KK..................",
        ".......KYYK.................",
        "......KWWWWK................",
        ".....KWWWWWWKKKKKKKKK.......",
        "....YKWEWWWWBBBBBBBBBK......",
        "...YYKWWWWWBBBBBBBBBBBKKK...",
        "....KKWWWBBBBBbbbbBBBBBYYK..",
        "......KKBBBBBbbbbbbBBKKYYK..",
        "........KBBBBKbbbbbbK..KK...",
        ".........KKBBKKbbbbbbK......",
        "...........KYK..KbbbbK......",
        "..........KYK....KbbK.......",
        "..........KK......KK........",
    )

    /** A struck spot crackling on the ground (two frames, the same size and brightness): hop it. */
    val CRACKLE_1 = listOf(
        "...Y....A...",
        "..YV...YV...",
        ".YVY..YVY.A.",
        "YVY.AYVY..Y.",
        ".VYYVY.YYVY.",
        "..YVVYYVVY..",
        ".YVVVVVVVVY.",
        "YVVVVVVVVVVY",
        "KKKKKKKKKKKK",
    )

    val CRACKLE_2 = listOf(
        "..A....Y....",
        "...VY...VY..",
        ".A.YVY..YVY.",
        ".Y..YVYA.YVY",
        ".YVYY.YVYYV.",
        "..YVVYYVVY..",
        ".YVVVVVVVVY.",
        "YVVVVVVVVVVY",
        "KKKKKKKKKKKK",
    )

    /** The eagle's gust at head height: streaks of wind with a curled head, flying left (slide or jump it). */
    val GUST = listOf(
        ".KKKK.........",
        "KUUUUKKKKKKK..",
        "KUuuUUUUUUUUK.",
        ".KKuUKKKKKKKK.",
        "..KUUUUUUUUUUK",
        "..KUuuuuuuUUK.",
        "...KKKKKKKKK..",
    )

    /** Every sprite by name, for the renderer to turn into bitmaps and the tests to check. */
    val ALL: Map<String, List<String>> = mapOf(
        "cloud" to CLOUD, "rampartTop" to RAMPART_TOP, "rampartWall" to RAMPART_WALL, "rampartSlit" to RAMPART_SLIT,
        "stormCloud" to STORM_CLOUD, "eagle1" to EAGLE_1, "eagle2" to EAGLE_2,
        "crackle1" to CRACKLE_1, "crackle2" to CRACKLE_2, "gust" to GUST,
    )

    /** Lightning's colours: electric yellow, white-hot and its blue arcs. Nothing safe in the sky is drawn in them. */
    val ELECTRIC: Set<Int> = setOf('Y', 'V', 'A').map { PALETTE.getValue(it) }.toSet()

    /** ARGB pixels of [rows], row by row from the top. */
    fun pixels(rows: List<String>): IntArray = ByrdmanSprites.pixels(rows, PALETTE)
}
