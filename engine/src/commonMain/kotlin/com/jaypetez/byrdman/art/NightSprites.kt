package com.jaypetez.byrdman.art

/**
 * World 7's own pixel art: the Kenney pack has no rooftops, chimneys, street lamps, pigeons or
 * giant bat, so they are drawn here like [VolcanoSprites] (one character per pixel, an outline
 * colour) and turned into bitmaps once, when the renderer starts.
 *
 * The roofs are slate over brick, cool and dark; the only warm light on them is the lamps'. Critters
 * face left, towards the bird. The neon signs, the chimney smoke and the bat's sonic rings are
 * drawn by hand ([com.jaypetez.byrdman.NightPainter]), sized to their boxes.
 */
object NightSprites {
    /** Pixel colours (ARGB). '.' is transparent. */
    val PALETTE: Map<Char, Int> = mapOf(
        'K' to 0xFF2A2438.toInt(), // outline
        'E' to 0xFF181425.toInt(), // eye
        'S' to 0xFF9AA0B8.toInt(), // slate ledge, moonlit
        's' to 0xFF6A7090.toInt(), // slate shade
        'B' to 0xFF8A4A40.toInt(), // brick
        'b' to 0xFF6E3A34.toInt(), // brick, darker
        'M' to 0xFF4A3A3E.toInt(), // mortar
        'C' to 0xFF3A3444.toInt(), // chimney cap
        'c' to 0xFF5A5466.toInt(), // chimney cap, lit edge
        'L' to 0xFF3A3E52.toInt(), // lamp post
        'l' to 0xFF62687E.toInt(), // lamp post, lit side
        'Y' to 0xFFFFE89A.toInt(), // lamp light
        'y' to 0xFFFFC860.toInt(), // lamp light, warm rim
        'G' to 0xFFA4A8BC.toInt(), // pigeon grey
        'g' to 0xFF70748C.toInt(), // pigeon dark grey
        'N' to 0xFF4EA27C.toInt(), // pigeon neck, green sheen
        'P' to 0xFF8E62A6.toInt(), // pigeon neck, purple sheen
        'O' to 0xFFE07840.toInt(), // pigeon beak and feet
        'W' to 0xFFE8EAF2.toInt(), // pigeon wing bar
        'D' to 0xFF54406A.toInt(), // bat body
        'd' to 0xFF35284A.toInt(), // bat body, dark
        'V' to 0xFF7A5890.toInt(), // bat wing
        'v' to 0xFFB49CC8.toInt(), // bat wing bones
        'R' to 0xFFFF6A5A.toInt(), // bat eyes
        'T' to 0xFFF2EEE2.toInt(), // bat fangs
    )

    private const val T = 18

    /** One brick course pattern row ([row] 0 at the top of a tile), shifted half a brick every course. */
    private fun brickRow(row: Int, shade: Boolean): String {
        if (row % 4 == 3) return "M".repeat(T)
        val shift = if ((row / 4) % 2 == 0) 0 else 4
        return (CharArray(T) { x -> if ((x + shift).mod(8) == 7) 'M' else if (shade && (x + shift).mod(16) < 7) 'b' else 'B' }).concatToString()
    }

    /** Brick wall below a roof's surface (two variants, so a wall doesn't repeat every tile). */
    val BRICK_1: List<String> = List(T) { brickRow(it, shade = false) }
    val BRICK_2: List<String> = List(T) { brickRow(it, shade = true) }

    /**
     * A roof's surface: a moonlit slate ledge (pale, so the edge you land on reads at a glance) with
     * its shade under it, over brick; an outlined end where it stops at a drop ([left], [right]).
     */
    private fun roof(left: Boolean, right: Boolean): List<String> = List(T) { r ->
        val row = when (r) {
            0 -> "K".repeat(T)
            1, 2 -> "S".repeat(T)
            3 -> "s".repeat(T)
            4 -> "K".repeat(T)
            else -> brickRow(r - 5, shade = false)
        }
        val chars = row.toCharArray()
        if (left) chars[0] = 'K'
        if (right) chars[T - 1] = 'K'
        chars.concatToString()
    }

    val ROOF_SINGLE = roof(left = true, right = true)
    val ROOF_LEFT = roof(left = true, right = false)
    val ROOF_MIDDLE = roof(left = false, right = false)
    val ROOF_RIGHT = roof(left = false, right = true)

    /** A chimney stack: brick, a little narrower than its cell, with a dark cap on its top tile. */
    private fun chimney(top: Boolean): List<String> = List(T) { r ->
        val body = brickRow(r, shade = r % 8 < 4).substring(2, T - 2)
        when {
            top && r == 0 -> "K".repeat(T)
            top && r == 1 -> "K" + "c".repeat(T - 2) + "K"
            top && r == 2 -> "K" + "C".repeat(T - 2) + "K"
            top && r == 3 -> ".K" + "K".repeat(T - 4) + "K."
            else -> ".K" + body + "K."
        }
    }

    val CHIMNEY_TOP = chimney(top = true)
    val CHIMNEY = chimney(top = false)

    /** A street lamp, two tiles tall: a thin post and a lantern head that glows warm. */
    val LAMP = listOf(
        "..KKKK..",
        ".KyYYyK.",
        ".KYYYYK.",
        ".KyYYyK.",
        "..KKKK..",
        "...Kl...",
        "...KlK..",
    ) + List(26) { "...KlK.." } + listOf(
        "..KKlKK.",
        "..KLLLK.",
        ".KKKKKKK",
    )

    /** A pigeon on the roof, strutting (two steps). */
    val PIGEON_1 = listOf(
        "...KKK........",
        "..KNEPK.......",
        ".OKPNNK.......",
        "..KNNPKKKKK...",
        "..KGGGGGGGgKK.",
        ".KGGGWWWGggggK",
        ".KGGGGGGGgggK.",
        "..KGGGGGgggK..",
        "...KKKKKKKK...",
        "....KO..KO....",
        "....O...O.....",
        "...OO..OO.....",
    )
    val PIGEON_2 = listOf(
        "...KKK........",
        "..KNEPK.......",
        ".OKPNNK.......",
        "..KNNPKKKKK...",
        "..KGGGGGGGgKK.",
        ".KGGGWWWGggggK",
        ".KGGGGGGGgggK.",
        "..KGGGGGgggK..",
        "...KKKKKKKK...",
        ".....KO.KO....",
        ".....O..O.....",
        "....OO.OO.....",
    )

    /** On the roof, wings up: about to take off (the tell). */
    val PIGEON_FLAP = listOf(
        "......K....K..",
        "...KKKgK..KgK.",
        "..KNEPKgKKggK.",
        ".OKPNNKKggggK.",
        "..KNNPKKKKK...",
        "..KGGGGGGGgKK.",
        ".KGGGWWWGggggK",
        "..KGGGGGgggK..",
        "...KKKKKKKK...",
        "....KO..KO....",
        "....O...O.....",
        "...OO..OO.....",
    )

    /** In the air, wings beating (two frames). */
    val PIGEON_FLY_1 = listOf(
        "......KK........",
        ".....KggK.......",
        "..KKKKgggK......",
        ".KNEPKgggK......",
        "OKPNNKKKKKKKKK..",
        ".KNNGGGWWWGGggKK",
        "..KKGGGGGGGgggK.",
        "....KKKKKKKKKK..",
        ".....KOO.KOO....",
        "................",
    )
    val PIGEON_FLY_2 = listOf(
        "................",
        "................",
        "..KKK...........",
        ".KNEPK..........",
        "OKPNNKKKKKKKKK..",
        ".KNNGGGWWWGGggKK",
        "..KKGGGggggggK..",
        "....KKgggggKK...",
        ".....KggggK.....",
        "......KKKK......",
    )

    /** A row of a left-right symmetric sprite from its left half (the right half is its mirror). */
    private fun mirrored(vararg left: String): List<String> = left.map { it + it.reversed() }

    /**
     * The giant bat, the Night City's boss: dark purple, wings spread with pale bones, red eyes and white
     * fangs (two frames, wings up and down). Drawn at [BAT_SCALE] times its pixels it is as tall as
     * its box and its wings reach only a little past it, so what you see is what hits you.
     */
    val BAT_1 = mirrored(
        "KK.........",
        "KvKK.......",
        "KVvvKK..KK.",
        ".KVVvvK.KdK",
        ".KVVVVvKdDD",
        "..KVVVVKDRD",
        "..KVVKVKDDD",
        "...KK.KKdDT",
        "......KKdDD",
        ".......KKdd",
        "........KKK",
        "..........K",
    )
    val BAT_2 = mirrored(
        "...........",
        "........KK.",
        "........KdK",
        "......KKdDD",
        "....KKvKDRD",
        "..KKvVVKDDD",
        ".KvVVVVKdDT",
        "KvVVVVKKKdD",
        "KVVVVK...Kd",
        "KVVKVK....K",
        "KKK.KK.....",
        "..........K",
    )

    /** How many screen units each of the bat's pixels is drawn (it is a big boss). */
    const val BAT_SCALE = 2

    /** Every sprite by name, for the renderer to turn into bitmaps and the tests to check. */
    val ALL: Map<String, List<String>> = mapOf(
        "brick1" to BRICK_1, "brick2" to BRICK_2,
        "roofSingle" to ROOF_SINGLE, "roofLeft" to ROOF_LEFT, "roofMiddle" to ROOF_MIDDLE, "roofRight" to ROOF_RIGHT,
        "chimneyTop" to CHIMNEY_TOP, "chimney" to CHIMNEY, "lamp" to LAMP,
        "pigeon1" to PIGEON_1, "pigeon2" to PIGEON_2, "pigeonFlap" to PIGEON_FLAP, "pigeonFly1" to PIGEON_FLY_1, "pigeonFly2" to PIGEON_FLY_2,
        "bat1" to BAT_1, "bat2" to BAT_2,
    )

    /** ARGB pixels of [rows], row by row from the top. */
    fun pixels(rows: List<String>): IntArray = ByrdmanSprites.pixels(rows, PALETTE)
}
