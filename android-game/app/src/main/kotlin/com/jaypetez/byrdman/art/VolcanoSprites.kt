package com.jaypetez.byrdman.art

/**
 * World 5's own pixel art: the Kenney pack has no lava, fire spout, fire bat, phoenix or fireball,
 * so they are drawn here like [DesertSprites] (one character per pixel, the pack's outline colour)
 * and turned into bitmaps once, when the renderer starts.
 *
 * Lava is hot and bright (yellow, orange, red) so it reads as deadly next to the dark basalt
 * ground; nothing safe in the volcano uses those colours. Critters face left, towards the bird.
 */
object VolcanoSprites {
    /** Pixel colours (ARGB). '.' is transparent. */
    val PALETTE: Map<Char, Int> = mapOf(
        'K' to 0xFF3E2731.toInt(), // outline, as in the pack
        'E' to 0xFF181425.toInt(), // eye
        'Y' to 0xFFFFE35A.toInt(), // white-hot yellow
        'M' to 0xFFFFB02E.toInt(), // molten orange-yellow
        'L' to 0xFFFF7A1E.toInt(), // lava orange
        'N' to 0xFFE0401C.toInt(), // lava red
        'D' to 0xFF9A2414.toInt(), // deep lava
        'B' to 0xFF4A1E30.toInt(), // fire bat body
        'W' to 0xFF7E2A3C.toInt(), // fire bat wing
        'R' to 0xFFD8342A.toInt(), // phoenix red
        'O' to 0xFFFF8F26.toInt(), // phoenix orange
        'P' to 0xFFFFD45A.toInt(), // phoenix gold (crest and tail)
        'G' to 0xFF5C4C55.toInt(), // vent rock
        'g' to 0xFF3A2F37.toInt(), // vent rock shade
        'H' to 0xFF1C1418.toInt(), // the vent's mouth
        'S' to 0xFF4E414B.toInt(), // basalt slab
        's' to 0xFF342A33.toInt(), // basalt shade
        'A' to 0xFFF4EEF0.toInt(), // the slab's ash crust (#197)
        'a' to 0xFFB6AAB2.toInt(), // the crust's shade
    )

    /** Lava on top of a pool: its surface a little under the ground's top, bubbling (two frames). */
    val LAVA_TOP_1 = listOf(
        "..................",
        "..................",
        "MMYMMMMMYYMMMMMYMM",
        "LMMLLLMMMLLLLMMLLL",
        "LLLLMLLLLLLMLLLLLL",
        "LLLMYMLLLLLLLLNLLL",
        "LLLLMLLLLNLLLLLLLL",
        "NLLLLLLLLLLLLMLLLN",
        "LLNLLLLLLLLLMYMLLL",
        "LLLLLLNLLLLLLMLLLL",
        "NLLLLLLLLLNLLLLLLN",
        "NNLLLLLLLLLLLLLNLN",
        "NNNLLNLLLLNLLLLLNN",
        "NNNNNNNLLLNNLNNNNN",
        "NNNDNNNNNNNNNNNDNN",
        "NDNNNNDNNNNDNNNNND",
        "DNNDNNNNDNNNNDNNDD",
        "DDNNDDNNNNDDNNDDDD",
    )

    val LAVA_TOP_2 = listOf(
        "..................",
        "..................",
        "MMMMMYMMMMMMMYYMMM",
        "LLMMLLLMMLLLMMLLLM",
        "LLLLLLLLLMLLLLLLLL",
        "LLLLLLNLMYMLLLLLLL",
        "NLLLLLLLLMLLLLLLNL",
        "LLLMLLLLLLLLLLLLLL",
        "LLMYMLLLLLLNLLLLLL",
        "LLLMLLLLLLLLLLLMLL",
        "NLLLLLLLNLLLLLMYML",
        "NNLLLLLLLLLLLLLMLN",
        "NNNLLLLNLLLLLNLLNN",
        "NNNNNLLLNNNNLLNNNN",
        "NDNNNNNNNNNNNNDNNN",
        "NNNNDNNNNDNNNNNNDN",
        "DNNNNNDNNNNDNNDNND",
        "DDDNNDDNNDDNNDDNDD",
    )

    /** Lava below the surface row. */
    val LAVA_DEEP = listOf(
        "NNNDNNNNNNNNNNNDNN",
        "NDNNNNDNNNLNNNNNND",
        "DNNDNNNNDNNNNDNNDD",
        "DNNNNLNNNNDDNNNNDD",
        "NNDDNNNNDNNNNNDNND",
        "NNNNNNDNNNNNLNNNDN",
        "DNNLNNNNNDNNNNNDND",
        "DNNNNDDNNNNNDNNNDD",
        "NDNNNNNNNLNNNNDNNN",
        "NNNDNNNDNNNNDNNNND",
        "DNNNNNNNNNDNNNLNND",
        "DDNNLNNDNNNNNNNNDD",
        "NDNNNNNNNNDNNDNNND",
        "NNNNDNNNNNNNNNNDNN",
        "DNNNNNNDNNLNNNNNND",
        "DDNNDNNNNNNNDNNDDD",
        "NDDNNNDNNDNNNNDNDD",
        "DDDDNDDDNNDDNDDDDD",
    )

    /** A fire spout's vent: a low mound of rock with a dark mouth, sitting on the ground. */
    val VENT = listOf(
        "....KKKKKK....",
        "..KKGHHHHGKK..",
        ".KGGgHHHHgGGK.",
        "KGGGggggggGGgK",
        "KgGGGGgggGGggK",
    )

    /** A fire bat, wings up and wings down, flames licking off its back. */
    val FIRE_BAT_1 = listOf(
        "KK............KK",
        "KWK....LM....KWK",
        "KWWK..LYML..KWWK",
        ".KWWK.KMMK.KWWK.",
        ".KWWWKBBBBKWWWK.",
        "..KWWBBBBBBWWK..",
        "...KBEBBBBEBK...",
        "...KBBBNNBBBK...",
        "....KBBBBBBK....",
        ".....KBBBBK.....",
        "......KKKK......",
    )

    val FIRE_BAT_2 = listOf(
        "................",
        ".......LM.......",
        "......LYML......",
        "......KMMK......",
        "....KBBBBBBK....",
        "..KKBBBBBBBBKK..",
        ".KWWBEBBBBEBWWK.",
        "KWWWKBBNNBBKWWWK",
        "KWWK.KBBBBK.KWWK",
        "KWK...KBBK...KWK",
        "KK.....KK.....KK",
    )

    /** The phoenix, drawn at twice its pixels: wings raised, then swept down. Its crest and tail are gold. */
    val PHOENIX_1 = listOf(
        "..............KK.............",
        ".KK..........KPPK.........KK.",
        "KOOK........KPYPK........KOOK",
        "KROOK......KRRPK........KOORK",
        ".KROOK....KRRRK........KOORK.",
        ".KRROOK..KRERRK.......KOORRK.",
        "..KRROOKKRRRRRKK.....KOORRK..",
        "..KRRROOKMRRRRRRKKKKKOORRRK..",
        "...KRRRRKYMRRRRRRRRRRRRRRK...",
        "...KKRRRRKMRRRRRRRRRRRRRKKPK.",
        ".....KKRRRKRRRRRRRRRRRRKKPYPK",
        ".......KKKKORRRRRRRRRKKKPYPPK",
        "..........KOORRRRRRKK.KPYPK..",
        "...........KOOOOOOK....KPK...",
        "............KKOOKK......K....",
        ".............K..K............",
        "............KK..KK...........",
    )

    val PHOENIX_2 = listOf(
        "..............KK.............",
        ".............KPPK............",
        "............KPYPK............",
        "...........KRRPK.............",
        "..........KRRRK..............",
        ".........KRERRK..............",
        ".......KKRRRRRKK.............",
        "....KKKOKMRRRRRRKKKKK........",
        "..KKOORRKYMRRRRRRRRRRK...KK..",
        ".KOORRRRRKMRRRRRRRRRRRK.KPPK.",
        "KOORRRRRRRKRRRRRRRRRRRRKKPYPK",
        "KORRRRRKKKKORRRRRRRRRKKKPYPPK",
        ".KKRRKK...KOORRRRRRKKOOKPYPK.",
        "...KK......KOOOOOOKKOORKKPK..",
        "............KKOOKK..KORRK.K..",
        ".............K..K....KKK.....",
        "............KK..KK...........",
    )

    /** A fireball in the air: a hot core in a ring of flame. */
    val FIREBALL = listOf(
        "...KKKK...",
        "..KLLLLK..",
        ".KLMMMMLK.",
        "KLMMYYMMLK",
        "KLMYYYYMLK",
        "KLMYYYYMLK",
        "KLMMYYMMLK",
        ".KLMMMMLK.",
        "..KNLLNK..",
        "...KKKK...",
    )

    /** A fireball burning on the ground, its flames flickering (two frames), as wide as its box. */
    val BURN_1 = listOf(
        "....L.....",
        "...LM..L..",
        "..LMML.ML.",
        ".LMYML.MML",
        ".LMYYMLMYL",
        "LMMYYMMMYL",
        "LMYYYYMMYL",
        "LMYYYYYMML",
        "NLMYYYYMLN",
        "NLMMMMMMLN",
        "KNLLLLLLNK",
        ".KKKKKKKK.",
    )

    val BURN_2 = listOf(
        ".....L....",
        "..L..ML...",
        ".LM.LMML..",
        "LMM.LMYML.",
        "LYMLMYYML.",
        "LYMMMYYMML",
        "LMMYYYYYML",
        "LMMYYYYYML",
        "NLMYYYYMLN",
        "NLMMMMMMLN",
        "KNLLLLLLNK",
        ".KKKKKKKK.",
    )

    /**
     * The phoenix's flat shot at head height: a streak of flame flying left, its hot head first and
     * its tail trailing behind (slide under it or jump it). Long and flat, unlike the round
     * fireballs that arc down to be hopped.
     */
    val STREAK = listOf(
        "..KKKK..........",
        ".KYYMMLLL.......",
        "KYYYYMMMLLLNN...",
        "KYYYYYMMMLLLNNN.",
        "KYYYYMMMLLLNN...",
        ".KYYMMLLL.......",
        "..KKKK..........",
    )

    /**
     * Crumbling basalt: a dark slab of rock with glowing cracks, on top of its tile, under a pale ash
     * crust like the ground's (issue #197): without it the slab vanished into a dusk cave or a night
     * sky (1.1 to 1.5:1), and the break in a bridge looked the same as the bridge.
     */
    val BASALT = listOf(
        "KKKKKKKKKKKKKKKKKK",
        "KAAAAAAAAAAAAAAAAK",
        "KaaaaaaaaaaaaaaaaK",
        "KSSSSNSSSSSSsSSSSK",
        "KSsSSSNSSSSNSSSssK",
        "KssSSSSNSSNSSssssK",
        "KsssssSSNNsssssssK",
        "KKKKKKKKKKKKKKKKKK",
    )

    /** Every sprite by name, for the renderer to turn into bitmaps and the tests to check. */
    val ALL: Map<String, List<String>> = mapOf(
        "lavaTop1" to LAVA_TOP_1, "lavaTop2" to LAVA_TOP_2, "lavaDeep" to LAVA_DEEP,
        "vent" to VENT, "fireBat1" to FIRE_BAT_1, "fireBat2" to FIRE_BAT_2,
        "phoenix1" to PHOENIX_1, "phoenix2" to PHOENIX_2, "fireball" to FIREBALL,
        "burn1" to BURN_1, "burn2" to BURN_2, "basalt" to BASALT, "streak" to STREAK,
    )

    /** The hot colours: lava, flame and fire. Nothing safe to touch in the volcano is drawn in them. */
    val HOT: Set<Int> = setOf('Y', 'M', 'L', 'N', 'D').map { PALETTE.getValue(it) }.toSet()

    /** ARGB pixels of [rows], row by row from the top. */
    fun pixels(rows: List<String>): IntArray = ByrdmanSprites.pixels(rows, PALETTE)
}
