package com.jaypetez.byrdman.art

/**
 * The first three worlds' bosses (batch 15, #164): the Giant Crow, the Great Owl and the Snow Hawk,
 * our own pixel art in the style of the vulture and the phoenix (one character per pixel, the pack's
 * outline colour), turned into bitmaps once, when the renderer starts. They used to be the pack's
 * flyer at three sizes, so none of them looked like the bird in its stage's name.
 *
 * Each has two frames, wings up and wings down, and faces left, towards the bird. Nothing is scary:
 * round eyes with a shine, no teeth, no claws out.
 */
object BossSprites {
    /** Pixel colours (ARGB). '.' is transparent. */
    val PALETTE: Map<Char, Int> = mapOf(
        'K' to 0xFF3E2731.toInt(), // outline, as in the pack
        'E' to 0xFF181425.toInt(), // eye
        'w' to 0xFFFFFFFF.toInt(), // an eye's white or shine
        'N' to 0xFF2B2838.toInt(), // the crow, ink black
        'n' to 0xFF4A4866.toInt(), // its wing
        'm' to 0xFF6A6890.toInt(), // its wing's lit edge
        'O' to 0xFFF7A12B.toInt(), // beaks and feet
        'o' to 0xFFC86A18.toInt(), // a beak's shade
        'B' to 0xFF8C5A3C.toInt(), // the owl, brown
        'b' to 0xFFB98252.toInt(), // its wing tips and chevrons
        'F' to 0xFFF4DEB0.toInt(), // its face, pale
        'f' to 0xFFD9B888.toInt(), // its belly
        'Y' to 0xFFFFD23C.toInt(), // its big yellow eyes
        'I' to 0xFFF4F8FF.toInt(), // the snow hawk, snow white
        'i' to 0xFFB8D4EE.toInt(), // its ice-blue bars
        'j' to 0xFF6F92BE.toInt(), // its wing tips and brow, deep ice
    )

    /** The Giant Crow (World 1, 22 x 15): ink black, a cross little brow, an orange beak; wings up. */
    val CROW_1 = listOf(
        "........K..KKKKKKKK...",
        "......KKNKKmmmmmmmmK..",
        "....KKNNKKnmnnnnnnK...",
        "...KNNNNKKnmnnNnNnK...",
        "..KNEEENNKmnnnnnnK.K..",
        ".KKNEwNNNNmnnnnNnKKNK.",
        "KOOONNNNNnmnnnnnNNNNnK",
        "KoOONNNNNnnnnnnnNNNNK.",
        ".KooNNNNNNnnnnnNNNNNnK",
        "..KKKKNNNNNNNNNNNNNNK.",
        "......KNNNNNNNNNKKKK..",
        ".......KNNNNNNNK......",
        "........KKOKKOK.......",
        "..........K..K........",
        "......................",
    )

    val CROW_2 = listOf(
        "........K.............",
        "......KKNK............",
        "....KKNNK.............",
        "...KNNNNK.............",
        "..KNEEENNKKKKKK....K..",
        ".KKNEwNNNNNNNNNKKKKNK.",
        "KOOONNNNNNNNNNNNNNNNnK",
        "KoOONNNNNNNNNNNNNNNNK.",
        ".KooNNNNNnnnnnnNNNNNnK",
        "..KKKKNNNNnnnnnNNNNNK.",
        "......KNNNnnnnnNKKKK..",
        ".......KNNNnnnnnK.....",
        "........KKKnnnnnK.....",
        "...........KnmmnK.....",
        "............KKKK......",
    )

    /** The Great Owl (World 2, 24 x 19): round and brown, ear tufts, a pale face with big yellow eyes; wings up. */
    val OWL_1 = listOf(
        ".KK...K..........K...KK.",
        "KBBKKKBK........KBKKKBBK",
        "KbbBBKBBK......KBBKBBbbK",
        ".KBBBBBBBKKKKKKBBBBBBBK.",
        ".KBBBBBBFFFBBFFFBBBBBBK.",
        ".KBBBBBFYYYFFYYYFBBBBBK.",
        "..KBBBBFYEwFFYEwFBBBBK..",
        "..KBBBBFYEYFFYEYFBBBBK..",
        "...KBBBFYYYOOYYYFBBBK...",
        "....KBBBFFFoOFFFBBBK....",
        "....KBBBffffffffBBBK....",
        "....KBBBffffffffBBBK....",
        ".....KBBffbffbffBBK.....",
        ".....KBBffffffffBBK.....",
        "......KBfffbffbfBK......",
        "......KBBffffffBBK......",
        ".......KKBBfbBBKK.......",
        "........KOOKKOOK........",
        ".........KK..KK.........",
    )

    val OWL_2 = listOf(
        "......K..........K......",
        ".....KBK........KBK.....",
        ".....KBBK......KBBK.....",
        ".....KBBBKKKKKKBBBK.....",
        ".....KBBFFFBBFFFBBK.....",
        ".....KBFYYYFFYYYFBK.....",
        "......KFYEwFFYEwFK......",
        "....KKBFYEYFFYEYFBKK....",
        "...KBBBFYYYOOYYYFBBBK...",
        "...KBBBBFFFoOFFFBBBBK...",
        "..KBBBBBffffffffBBBBBK..",
        ".KBBBBBBffffffffBBBBBBK.",
        ".KBBBBBBffbffbffBBBBBBK.",
        "KBBBBBBBffffffffBBBBBBBK",
        "KbBBBKKBfffbffbfBKKBBBbK",
        ".KKKK.KBBffffffBBK.KKKK.",
        ".......KKBBfbBBKK.......",
        "........KOOKKOOK........",
        ".........KK..KK.........",
    )

    /** The Snow Hawk (World 3, 29 x 18): snow white with ice-blue bars, a hooked beak; wings up. */
    val HAWK_1 = listOf(
        ".............KKKKKKKKKKKK....",
        "............KIjjjjjjjjjjjK...",
        "............KIIjIjIjIjIjK....",
        "............KIIIIIIIIIIIK....",
        "....KKKKK..KIiiiiiiiiiIK.....",
        "...KjjjjIK.KIIIIIIIIIIK......",
        ".KKIIEIIIIKKIIIIIIIIIIK......",
        "KOOOEOIIIIIIIiIiIiIiIK.KKKK..",
        "KOOOIIIIIIIIIIIIIIIIKiKIiIIK.",
        "KOoIIIIIIIIIIIIIIIIIIiIIiIIjK",
        ".KKKIIIIIIIIIIIIIIIIIiIIiIIjK",
        "....KKKIIIIIIIIIIIIIIiIIiIIK.",
        ".......KIIiiiiiiiiiiKKKKKKK..",
        "........KKIiiiiiiiiK.........",
        "..........KKOKKKOKK..........",
        "............K...K............",
        ".............................",
        ".............................",
    )

    val HAWK_2 = listOf(
        ".............................",
        ".............................",
        ".............................",
        ".............................",
        "....KKKKK....................",
        "...KjjjjIK...................",
        ".KKIIEIIIIKKKKKKKK...........",
        "KOOOEOIIIIIIIIIIIIKK.K.KKKK..",
        "KOOOIIIIIIIIIIIIIIIIKiKIiIIK.",
        "KOoIIIIIIIIIIIIIIIIIIiIIiIIjK",
        ".KKKIIIIIIIIIIIIIIIIIiIIiIIjK",
        "....KKKIIIIIIIIIIIIIIiIIiIIK.",
        ".......KIIiiIIIIIIIIKKKKKKK..",
        "........KKIiIIIIIIIIK........",
        "..........KKOiiiiiiiIK.......",
        "............KIIIIIIIIK.......",
        ".............KjjjjjjjK.......",
        "..............KKKKKKK........",
    )

    /** How many screen units each pixel is drawn (they are big). */
    const val SCALE = 2

    /** Every sprite by name, for the renderer to turn into bitmaps and the tests to check. */
    val ALL: Map<String, List<String>> = mapOf(
        "crow1" to CROW_1, "crow2" to CROW_2, "owl1" to OWL_1, "owl2" to OWL_2, "hawk1" to HAWK_1, "hawk2" to HAWK_2,
    )

    /** ARGB pixels of [rows], row by row from the top. */
    fun pixels(rows: List<String>): IntArray = ByrdmanSprites.pixels(rows, PALETTE)
}
