package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.TimeOfDay

/**
 * World 9's own pixel art (batch 38): the Kenney pack has no rovers, fuel cans, meteors, moon
 * crystals or flying saucers, so they are made here in the house style (one character per pixel,
 * a dark outline) and turned into bitmaps once, when the renderer starts. Round things are built
 * from ellipses, so every picture is an exact rectangle.
 *
 * Every hazard has the deep outline and a bright, warm fill (an orange rover, glowing meteors,
 * pale violet crystals, a silver and red saucer), so it reads against the black of space and the
 * grey of the dust: `MoonSpritesTest` keeps 3:1 against every Moon sky and the dust. The only
 * pale green thing is the fuel can, which only helps. Critters face left, towards the bird.
 */
object MoonSprites {
    /** Pixel colours (ARGB). '.' is transparent. */
    val PALETTE: Map<Char, Int> = mapOf(
        'K' to 0xFF181428.toInt(), // outline: near-black violet
        'E' to 0xFF0C0C16.toInt(), // eye, a dark lens
        'w' to 0xFFFFFFFF.toInt(), // white: a shine
        'O' to 0xFFFF9A2E.toInt(), // rover body: bright orange
        'o' to 0xFFC4601A.toInt(), // rover, shaded orange
        'G' to 0xFF9AA4B4.toInt(), // rover wheels and the saucer's metal: light grey
        'g' to 0xFF5A6274.toInt(), // dark metal
        'L' to 0xFFFFE066.toInt(), // a steady lamp: yellow
        'F' to 0xFF8CF0A0.toInt(), // fuel can: pale green
        'f' to 0xFF3AA05A.toInt(), // fuel can, its shade
        'M' to 0xFFFFB45A.toInt(), // meteor, glowing orange
        'm' to 0xFFE0542A.toInt(), // meteor, its hot red side
        'Y' to 0xFFFFF0B4.toInt(), // meteor core, white-hot
        'C' to 0xFFD8B4FF.toInt(), // moon crystal, pale violet
        'c' to 0xFF8A5AD8.toInt(), // moon crystal, deep violet
        'S' to 0xFFE6ECF6.toInt(), // the saucer, silver
        's' to 0xFFA8B2C4.toInt(), // the saucer's shaded rim
        'D' to 0xFF9CE8FF.toInt(), // the saucer's glass dome
        'A' to 0xFF7CE07C.toInt(), // the little alien inside
        'R' to 0xFFFF4A5A.toInt(), // the saucer's red lights, and its glowing eye (the ray's tell)
        'H' to 0xFFFFE066.toInt(), // the hatch glowing (the probe's tell)
        'P' to 0xFFC8D0DC.toInt(), // a probe's metal
        'B' to 0xFFFF5AD2.toInt(), // the ray: hot pink
        'b' to 0xFFFFC8F0.toInt(), // the ray's core, pale pink
    )

    private class Grid(val w: Int, val h: Int) {
        val px = Array(h) { CharArray(w) { '.' } }
        fun put(x: Int, y: Int, ch: Char) {
            if (x in 0 until w && y in 0 until h) px[y][x] = ch
        }
        fun get(x: Int, y: Int) = if (x in 0 until w && y in 0 until h) px[y][x] else '.'
        fun rect(x0: Int, y0: Int, x1: Int, y1: Int, ch: Char) {
            for (y in y0..y1) for (x in x0..x1) put(x, y, ch)
        }

        fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, fill: Char, y0: Int = 0, y1: Int = h - 1) {
            for (y in y0..y1) for (x in 0 until w) {
                val dx = (x + 0.5f - cx) / rx
                val dy = (y + 0.5f - cy) / ry
                if (dx * dx + dy * dy <= 1f) put(x, y, fill)
            }
        }

        /** Every transparent pixel next to (not diagonally) a filled one becomes the outline. */
        fun outline(ch: Char = 'K') {
            val edge = ArrayList<Pair<Int, Int>>()
            for (y in 0 until h) for (x in 0 until w) {
                if (px[y][x] != '.') continue
                if (listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1).any { (a, b) -> get(a, b) != '.' && get(a, b) != ch }) edge += x to y
            }
            for ((x, y) in edge) px[y][x] = ch
        }

        /** A second ring of outline: every transparent pixel next to the outline becomes outline too. */
        fun thicken(ch: Char = 'K') {
            val edge = ArrayList<Pair<Int, Int>>()
            for (y in 0 until h) for (x in 0 until w) {
                if (px[y][x] != '.') continue
                if (listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1).any { (a, b) -> get(a, b) == ch }) edge += x to y
            }
            for ((x, y) in edge) px[y][x] = ch
        }

        fun rows(): List<String> = px.map { it.concatToString() }
    }

    /** A rover (16 x 12, its box), facing left: an orange body, a steady lamp on an antenna, three wheels ([step] turns them). */
    private fun rover(step: Int): List<String> {
        val g = Grid(16, 12)
        g.rect(2, 4, 13, 8, 'O')
        g.rect(2, 8, 13, 8, 'o')
        g.rect(3, 5, 5, 6, 'E') // its camera eye, at the front (left)
        g.put(3, 5, 'w')
        for (y in 1..3) g.put(11, y, 'g')
        g.put(11, 0, 'L')
        for ((i, x) in listOf(3, 7, 11).withIndex()) {
            g.ellipse(x + 0.5f, 10.5f, 1.6f, 1.5f, 'G')
            g.put(x + if ((i + step) % 2 == 0) 0 else 1, 10, 'g')
        }
        g.outline()
        return g.rows()
    }

    val ROVER_1 = rover(0)
    val ROVER_2 = rover(1)

    /** A fuel can (12 x 12, a pickup's box): pale green with a white plus. It only helps: no dark outline. */
    val FUEL: List<String> = run {
        val g = Grid(12, 12)
        g.rect(2, 2, 9, 11, 'F')
        g.rect(8, 3, 9, 11, 'f')
        g.rect(3, 0, 5, 1, 'f')
        for (k in 4..8) g.put(5, k, 'w')
        for (k in 3..7) g.put(k, 6, 'w')
        g.rows()
    }

    /**
     * A meteor (14 x 14): a glowing rock with a white-hot core, falling, in a doubled dark outline
     * (it is seen against pale dust and scenery as well as the black sky).
     */
    val METEOR: List<String> = run {
        val g = Grid(14, 14)
        g.ellipse(7f, 7f, 4.6f, 4.4f, 'M')
        g.ellipse(8.5f, 8.5f, 2.6f, 2.4f, 'm')
        g.ellipse(5.5f, 5.5f, 1.6f, 1.5f, 'Y')
        g.outline()
        g.thicken()
        g.rows()
    }

    /**
     * Moon crystals on the dust (a spike tile, 18 x 18): violet shards in the bottom of the cell, as
     * tall as the spike's hurting box and no taller, so what you see is what hurts.
     */
    val CRYSTAL: List<String> = run {
        val g = Grid(18, 18)
        for ((x, top, wide) in listOf(Triple(4, 10, 2), Triple(8, 8, 3), Triple(13, 10, 2))) {
            for (y in top..16) {
                val half = ((y - top) * wide) / 8
                for (dx in -half..half) g.put(x + dx, y, if (dx < 0) 'c' else 'C')
            }
            g.put(x, top, 'w')
        }
        g.rect(2, 17, 15, 17, 'c')
        g.outline()
        g.rows()
    }

    /** Crystals hanging from a rock roof (a ceiling spike, 18 x 18), pointing down. */
    val CRYSTAL_DOWN: List<String> = CRYSTAL.reversed()

    /** How many screen units each pixel of the saucer is drawn (batch 15, #224: 3, so it is 45 x 36 round its 30 x 24 box, see [BossLooks]). */
    const val BIG_SCALE = 3

    /**
     * The giant UFO (15 x 12 pixels at [BIG_SCALE], drawn round its 30 x 24 box): a silver saucer with a glass
     * dome and a little green alien in it. [tell] lights what is coming: 1 its hatch underneath glows
     * (a probe is about to drop), 2 its eye glows red (a ray at head height is coming). [blink]
     * moves which of its rim lights is lit (once every few ticks: never a flash).
     */
    private fun ufo(tell: Int, blink: Int): List<String> {
        val g = Grid(15, 12)
        g.ellipse(7.5f, 3.5f, 3.6f, 3.6f, 'D', y1 = 5)
        g.ellipse(7.5f, 4.5f, 1.4f, 1.6f, 'A', y1 = 5)
        g.put(7, 3, 'E'); g.put(8, 3, 'E')
        g.ellipse(7.5f, 7.5f, 7.4f, 2.6f, 'S')
        g.rect(1, 8, 13, 8, 's')
        for (k in 0..3) g.put(2 + k * 3 + 1, 7, if (k == blink % 4) 'L' else 's')
        // Its eye on the front (left) of the rim, and the hatch underneath.
        g.put(1, 7, if (tell == 2) 'R' else 'g')
        g.put(0, 7, if (tell == 2) 'R' else 'S')
        g.rect(6, 10, 9, 10, if (tell == 1) 'H' else 'g')
        // Each tell changes the saucer's shape too, not just a colour (#145): the hatch drops open
        // (a nub below it), and the eye grows a pixel taller.
        if (tell == 1) for (x in 6..9) g.put(x, 11, 'H')
        if (tell == 2) { g.put(0, 6, 'R'); g.put(1, 6, 'R') }
        g.outline()
        return g.rows()
    }

    val UFO_1 = ufo(0, 0)
    val UFO_2 = ufo(0, 2)
    val UFO_HATCH = ufo(1, 0)
    val UFO_EYE = ufo(2, 0)

    /** A probe (10 x 10, its box): a little metal ball on legs with a steady lamp. */
    val PROBE: List<String> = run {
        val g = Grid(10, 10)
        g.ellipse(5f, 5f, 3.4f, 3f, 'P')
        g.put(2, 8, 'g'); g.put(7, 8, 'g'); g.put(1, 9, 'g'); g.put(8, 9, 'g')
        g.put(5, 1, 'g'); g.put(5, 0, 'L')
        g.put(4, 4, 'E'); g.put(3, 4, 'w')
        g.outline()
        g.rows()
    }

    /** The ray (12 x 12, its box): a hot pink bolt with a pale core, outlined so it reads on dust and sky. */
    val RAY: List<String> = run {
        val g = Grid(12, 12)
        g.ellipse(6f, 6f, 5.6f, 3.6f, 'B')
        g.ellipse(5f, 6f, 3.2f, 1.6f, 'b')
        g.outline()
        g.rows()
    }

    /** Every sprite by name, for the renderer to turn into bitmaps and the tests to check. */
    val ALL: Map<String, List<String>> = mapOf(
        "rover1" to ROVER_1, "rover2" to ROVER_2, "fuel" to FUEL, "meteor" to METEOR,
        "crystal" to CRYSTAL, "crystalDown" to CRYSTAL_DOWN,
        "ufo1" to UFO_1, "ufo2" to UFO_2, "ufoHatch" to UFO_HATCH, "ufoEye" to UFO_EYE,
        "probe" to PROBE, "ray" to RAY,
    )

    /** Every hazard (they hurt): each must read against the Moon's skies and its dust. */
    val HAZARDS = listOf("rover1", "rover2", "meteor", "crystal", "crystalDown", "ufo1", "ufo2", "ufoHatch", "ufoEye", "probe", "ray")

    /**
     * The sky over the Moon at each time of day, its top here and its horizon in [spaceBottom]:
     * always the black of space, the time of day only warming or cooling it a little and lifting
     * the horizon. Two plain functions (no pair), as the renderer asks every frame. Looks only.
     */
    fun spaceTop(time: TimeOfDay): Int = when (time) {
        TimeOfDay.DAWN -> 0xFF0E0C22.toInt()
        TimeOfDay.NOON -> 0xFF0A1028.toInt()
        TimeOfDay.SUNSET -> 0xFF120C20.toInt()
        TimeOfDay.DUSK -> 0xFF0A0A1E.toInt()
        TimeOfDay.NIGHT -> 0xFF06081A.toInt()
        TimeOfDay.MIDNIGHT, TimeOfDay.STOPPED -> 0xFF040512.toInt()
    }

    fun spaceBottom(time: TimeOfDay): Int = when (time) {
        TimeOfDay.DAWN -> 0xFF3A2A4E.toInt()
        TimeOfDay.NOON -> 0xFF243458.toInt()
        TimeOfDay.SUNSET -> 0xFF4A2C40.toInt()
        TimeOfDay.DUSK -> 0xFF2C2648.toInt()
        TimeOfDay.NIGHT -> 0xFF1A2040.toInt()
        TimeOfDay.MIDNIGHT, TimeOfDay.STOPPED -> 0xFF141830.toInt()
    }

    /**
     * The Moon's dust: the sheet's snow-capped ground (80-83) turned a pale lunar grey, every channel
     * the same mix of the tile's colour plus a cool lift (snow (255, 255, 255) to about (239, 239,
     * 243); earth (203, 129, 94) to about (141, 141, 145)).
     */
    val DUST = floatArrayOf(
        0.28f, 0.46f, 0.16f, 0f, 10f,
        0.28f, 0.46f, 0.16f, 0f, 10f,
        0.28f, 0.46f, 0.16f, 0f, 14f,
        0f, 0f, 0f, 1f, 0f,
    )

    /** The Moon's dust colours a hazard on the ground must read against (the top crust and the rock under it). */
    val DUST_COLORS: List<Int> = listOf(0xFFEFEFF3.toInt(), 0xFF8D8D91.toInt())

    /** ARGB pixels of [rows], row by row from the top. */
    fun pixels(rows: List<String>): IntArray = ByrdmanSprites.pixels(rows, PALETTE)
}
