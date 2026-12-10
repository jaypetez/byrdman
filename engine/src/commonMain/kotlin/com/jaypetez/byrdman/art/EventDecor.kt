package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.ui.SeasonEvent
import kotlin.math.sqrt

/**
 * Seasonal event decorations (batch 34), as pixel art and placement rules. Looks only: nothing
 * here reaches `:core`, so the sim and its golden digests never change.
 *
 * Decorations must never be mistaken for a hazard or a pickup (the lessons of the desert sprouts
 * and the volcano's lava blobs), so:
 * - **Ground pieces** (pumpkins, flowers and eggs, shells and starfish, winter's snow and lights;
 *   since #154 snowmen, nests, acorns and presents)
 *   are drawn *inside* the top tile of plain solid ground, below its surface, never in the open
 *   air where coins, critters and hazards are, and never on a gimmick tile (ice, quicksand, ...).
 * - **Sky pieces** (bats, snowflakes, kites, gulls, songbirds, leaves, balloons) are small (at most 7 art pixels, under half a
 *   tile), see-through, drawn behind every tile in the top [SKY_BAND] of the screen.
 * - Their fill colours keep away from every hazard and pickup colour ([HAZARD_AND_PICKUP],
 *   [MIN_DISTANCE]); only dark detail (outlines, faces, stems) may come close.
 * - With reduced motion they stand still: no drift, flapping or twinkling.
 */
object EventDecor {
    class Piece(val name: String, val rows: List<String>, val colors: Map<Char, Int>) {
        val width get() = rows[0].length
        val height get() = rows.size
    }

    private fun argb(rgb: Int) = 0xFF000000.toInt() or rgb

    // Dark detail, allowed near anything (every sprite has a dark outline).
    private val DARK = argb(0x2A1A35)

    private val PUMPKIN = Piece(
        "pumpkin",
        listOf(
            "...s...",
            ".kPPPk.",
            "kPpPpPk",
            "kPkPkPk",
            "kPPkPPk",
            ".kkkkk.",
        ),
        mapOf('P' to argb(0x7A4E9A), 'p' to argb(0x9C74BC), 's' to argb(0x3A3328), 'k' to DARK),
    )
    private val BAT = listOf(
        Piece("bat1", listOf("b.....b", "bb.b.bb", "..bbb.."), mapOf('b' to argb(0x6A7090))),
        Piece("bat2", listOf(".......", "bbbbbbb", "b.bbb.b"), mapOf('b' to argb(0x6A7090))),
    )
    private val FLAKE = Piece("flake", listOf(".w.", "www", ".w."), mapOf('w' to argb(0xC8DCF5)))
    private val FLOWER_PINK = Piece(
        "flowerPink",
        listOf(".p.p.", "ppcpp", ".pcp.", "..g..", "..g.."),
        mapOf('p' to argb(0xF2A6C8), 'c' to argb(0xB0507A), 'g' to argb(0x2F4A36)),
    )
    private val FLOWER_LILAC = Piece(
        "flowerLilac",
        listOf(".p.p.", "ppcpp", ".pcp.", "..g..", "..g.."),
        mapOf('p' to argb(0xB79CE8), 'c' to argb(0xB0507A), 'g' to argb(0x2F4A36)),
    )
    private val EGG = Piece(
        "egg",
        listOf(".ee.", "eeee", "ssss", "eeee", ".ee."),
        mapOf('e' to argb(0x9EE3C8), 's' to argb(0xC8B4F0)),
    )
    private val KITE = Piece(
        "kite",
        listOf("..q..", ".qqq.", "qqQqq", ".qqq.", "..q..", "..t..", ".t..."),
        mapOf('q' to argb(0xF2A6C8), 'Q' to argb(0xB79CE8), 't' to argb(0x3A3048)),
    )
    private val SHELL = Piece(
        "shell",
        listOf(".aaa.", "aAaAa", "aAaAa", ".kkk."),
        mapOf('a' to argb(0x7FC8C0), 'A' to argb(0x4F9A94), 'k' to DARK),
    )
    private val STAR = Piece(
        "starfish",
        listOf("..v..", "vvvvv", ".vvv.", "v...v"),
        mapOf('v' to argb(0x9A6AC8)),
    )
    private val GULL = Piece("gull", listOf("g...g", ".g.g.", "..g.."), mapOf('g' to argb(0x6A7090)))

    // Launch batch 13 (#154): Snow Day, Birdwatch, Autumn Leaves and Byrdman's Birthday.
    private val SNOWMAN = Piece(
        "snowman",
        listOf(".www.", ".wkw.", "wwwww", "wwkww", "wwwww", ".www."),
        mapOf('w' to argb(0xC8DCF5), 'k' to DARK),
    )
    private val NEST = Piece(
        "nest",
        listOf(".e.e.", "nenen", "nnnnn", ".nnn."),
        mapOf('e' to argb(0x9EE3C8), 'n' to argb(0x4A3A2E)),
    )
    private val SONGBIRD = listOf(
        Piece("songbird1", listOf("..bb.", "bbbbb", ".bb.."), mapOf('b' to argb(0x7FA0D8))),
        Piece("songbird2", listOf("b.bb.", ".bbbb", ".bb.."), mapOf('b' to argb(0x7FA0D8))),
    )
    private val ACORN = Piece(
        "acorn",
        listOf("..k..", ".kkk.", "kkkkk", ".aaa.", ".aaa.", "..a.."),
        mapOf('k' to argb(0x4A3A2E), 'a' to argb(0x7A8A5A)),
    )
    private val LEAF = listOf(
        Piece("leaf1", listOf("..l", ".ll", "ll."), mapOf('l' to argb(0x8A4A78))),
        Piece("leaf2", listOf("l..", "ll.", ".ll"), mapOf('l' to argb(0x8A4A78))),
    )
    private val PRESENT = Piece(
        "present",
        listOf("..r..", "bbrbb", "bbrbb", "bbrbb"),
        mapOf('b' to argb(0x6A7CF0), 'r' to argb(0xF2A6C8)),
    )
    private val BALLOON = Piece(
        "balloon",
        listOf(".pp.", "pppp", "pppp", ".pp.", "..t.", ".t.."),
        mapOf('p' to argb(0xB79CE8), 't' to argb(0x3A3048)),
    )

    /** Winter's snow on the ground's top edge, and its string of lights (wire, then bulbs in turn). */
    val SNOW = argb(0xC8DCF5)
    val WIRE = argb(0x2E3A2E)
    val BULBS = intArrayOf(argb(0xB04A8C), argb(0x3FA88A), argb(0x6A7CF0))

    /** Ground pieces for [event] (winter has its snow and lights instead). */
    fun ground(event: SeasonEvent): List<Piece> = when (event) {
        SeasonEvent.HALLOWEEN -> listOf(PUMPKIN)
        SeasonEvent.WINTER -> emptyList()
        SeasonEvent.SPRING -> listOf(FLOWER_PINK, EGG, FLOWER_LILAC)
        SeasonEvent.SUMMER -> listOf(SHELL, STAR)
        SeasonEvent.SNOW_DAY -> listOf(SNOWMAN)
        SeasonEvent.BIRDWATCH -> listOf(NEST)
        SeasonEvent.AUTUMN -> listOf(ACORN)
        SeasonEvent.BIRTHDAY -> listOf(PRESENT)
    }

    /** The sky piece's frames for [event] (two for a flapping bat; one otherwise). */
    fun sky(event: SeasonEvent): List<Piece> = when (event) {
        SeasonEvent.HALLOWEEN -> BAT
        SeasonEvent.WINTER -> listOf(FLAKE)
        SeasonEvent.SPRING -> listOf(KITE)
        SeasonEvent.SUMMER -> listOf(GULL)
        SeasonEvent.SNOW_DAY -> listOf(FLAKE)
        SeasonEvent.BIRDWATCH -> SONGBIRD
        SeasonEvent.AUTUMN -> LEAF
        SeasonEvent.BIRTHDAY -> listOf(BALLOON)
    }

    /** Every piece of every event (tests, and the renderer's bitmaps). */
    val ALL: List<Piece> = (SeasonEvent.entries.flatMap { ground(it) + sky(it) }).distinctBy { it.name }

    /** ARGB pixels of [p], row by row ('.' is clear). */
    fun pixels(p: Piece): IntArray = IntArray(p.width * p.height) { i ->
        val ch = p.rows[i / p.width][i % p.width]
        if (ch == '.') 0 else p.colors[ch] ?: error("${p.name}: unknown colour '$ch'")
    }

    /** Pieces sit this many art pixels below the top of their ground tile (all inside the tile). */
    const val INSET = 6

    /** Every [GROUND_EVERY]-th column or so of plain surface ground gets a piece. */
    const val GROUND_EVERY = 4

    /** Which of [count] ground pieces column [col] shows, or -1 for none. Fixed per column. */
    fun groundPieceAt(col: Int, count: Int): Int {
        if (count == 0 || (col * 73 + 11).mod(GROUND_EVERY) != 0) return -1
        return (col * 31 + 7).mod(count)
    }

    /** How many sky pieces are up at once. */
    const val SKY_COUNT = 6

    /** Sky pieces stay in the top part of the screen (a fraction of its height). */
    const val SKY_BAND = 0.25f

    /** Sky pieces are drawn see-through. */
    const val SKY_ALPHA = 150

    /**
     * Sky piece [i] at [tick]: into [out] its x (a fraction of the width), its y (of the height)
     * and its frame. With [reducedMotion] they stand still on frame 0.
     */
    fun skySpot(i: Int, tick: Int, reducedMotion: Boolean, out: FloatArray) {
        val t = if (reducedMotion) 0 else tick
        val x = (i * 0.173f + 0.07f + t * 0.0004f * (1 + i % 3)) % 1f
        out[0] = x
        out[1] = 0.04f + (i * 0.037f) % 0.15f
        out[2] = if (reducedMotion) 0f else ((t / 12 + i) % 2).toFloat()
    }

    /** Colours of hazards and pickups (coins, hearts, power-ups, fire, lava, critters, cacti, bones). */
    val HAZARD_AND_PICKUP: List<Int> = listOf(
        0xFFD641, 0xFEE761, 0xE43B44, 0x78C8FF, // coin, gold, heart, power-up glow
        0xFFE35A, 0xFFB02E, 0xFF7A1E, 0xE0401C, 0x9A2414, 0x4A1E30, 0x7E2A3C, 0xD8342A, 0xFF8F26, 0xFFD45A, // volcano
        0xC0632F, 0x7E3A22, 0x3E8948, 0x63C74D, 0xFFF6E0, 0xC28A55, 0x8A5A3B, 0xE8A09A, 0x3B2A35, 0x5E4452,
        0xEDE4DA, 0xF7A541, 0xF2EAD8, 0xE2B873, 0xC99A5B, 0x9C6B3A, // desert critters, cacti, bones, quicksand
    ).map { argb(it) }

    /** The smallest RGB distance a decoration's fill colour keeps from every colour in [HAZARD_AND_PICKUP]. */
    const val MIN_DISTANCE = 45.0

    /** Dark detail (outlines, faces, stems) may be near anything: luma at most this. */
    const val DETAIL_LUMA = 70.0

    fun luma(c: Int) = 0.299 * (c shr 16 and 255) + 0.587 * (c shr 8 and 255) + 0.114 * (c and 255)

    fun distance(a: Int, b: Int): Double {
        val dr = (a shr 16 and 255) - (b shr 16 and 255)
        val dg = (a shr 8 and 255) - (b shr 8 and 255)
        val db = (a and 255) - (b and 255)
        return sqrt((dr * dr + dg * dg + db * db).toDouble())
    }

    /** True when [c] is a fill colour that could be mistaken for a hazard's or pickup's. */
    fun hazardLike(c: Int) = luma(c) > DETAIL_LUMA && HAZARD_AND_PICKUP.any { distance(c, it) < MIN_DISTANCE }

    /** Every fill colour decorations use. */
    val COLORS: List<Int> get() = (ALL.flatMap { it.colors.values } + SNOW + WIRE + BULBS.toList()).distinct()
}
