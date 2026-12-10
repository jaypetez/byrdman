package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.TimeOfDay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * World 8's own pixel art (batch 37): the Kenney pack has no jellyfish, pufferfish, air bubbles,
 * coral or hermit crab, so they are made here in the house style (one character per pixel, a dark
 * outline) and turned into bitmaps once, when the renderer starts. The round things are built from
 * ellipses rather than typed by hand, so every picture is an exact rectangle.
 *
 * Every hazard has the deep navy outline and a bright fill (pink jellyfish, a yellow pufferfish, a
 * red crab, coral pink coral), so it reads against the blue water by day (the outline) and by night
 * (the fill): `ReefSpritesTest` keeps 3:1 against every water colour. Only safe things are pale
 * cyan and white (air bubbles); the crab's own bubbles, which hurt, have the navy outline. Critters
 * face left, towards the bird.
 */
object ReefSprites {
    /** Pixel colours (ARGB). '.' is transparent. */
    val PALETTE: Map<Char, Int> = mapOf(
        'K' to 0xFF14203A.toInt(), // outline: deep navy
        'E' to 0xFF0C0C16.toInt(), // eye
        'w' to 0xFFFFFFFF.toInt(), // white: a highlight, an eye's shine
        'P' to 0xFFFFB4DE.toInt(), // jellyfish pink, pale (it reads against dusk water too)
        'p' to 0xFFD8509A.toInt(), // jellyfish, deep pink (its rim and tentacles)
        'Y' to 0xFFFFD23C.toInt(), // pufferfish yellow
        'y' to 0xFFE08A1E.toInt(), // pufferfish, orange shade (its fins)
        'S' to 0xFFFFF4D2.toInt(), // pufferfish belly and spines, pale
        'R' to 0xFFFF6A3C.toInt(), // crab red, bright (it reads against its tide pool at night)
        'r' to 0xFF9C2A16.toInt(), // crab, dark red
        'O' to 0xFFFF9A4A.toInt(), // crab claw, lit
        'o' to 0xFFFF946A.toInt(), // crab, a lit spot on its back
        'H' to 0xFFA884F4.toInt(), // the crab's shell, a bright lilac
        'h' to 0xFF6C50B8.toInt(), // the shell's dark coil
        'L' to 0xFFC2AAF8.toInt(), // the shell's light coil
        'C' to 0xFFFFA290.toInt(), // coral, a light salmon pink
        'c' to 0xFFB8382A.toInt(), // coral, dark
        'T' to 0xFFFFDCC4.toInt(), // coral tips, pale
        'U' to 0xFFE8A8FF.toInt(), // sea urchin, pale orchid (bright enough for dark water)
        'u' to 0xFFF8E0FF.toInt(), // sea urchin spines, pale
        'B' to 0x66B8F0FF, // a bubble's inside: see-through cyan
        'b' to 0xFFDDF8FF.toInt(), // a bubble's rim: pale cyan
    )

    private class Grid(val w: Int, val h: Int) {
        val px = Array(h) { CharArray(w) { '.' } }
        fun put(x: Int, y: Int, ch: Char) {
            if (x in 0 until w && y in 0 until h) px[y][x] = ch
        }
        fun get(x: Int, y: Int) = if (x in 0 until w && y in 0 until h) px[y][x] else '.'

        /** A filled ellipse of [fill] (pixel centres inside it), [y0] and [y1] limiting the rows. */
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

        fun rows(): List<String> = px.map { it.concatToString() }
    }

    /** A jellyfish (its 14 x 14 box): a pink bell, a pale shine, deep pink tentacles; [squeezed] while it pulses up. */
    private fun jelly(squeezed: Boolean): List<String> {
        val g = Grid(14, 14)
        val rx = if (squeezed) 5.0f else 6.0f
        val ry = if (squeezed) 6.5f else 5.5f
        g.ellipse(7f, if (squeezed) 6.5f else 6f, rx, ry, 'P', y1 = 6)
        g.ellipse(7f, if (squeezed) 6.5f else 6f, rx, ry, 'p', y0 = 6, y1 = 7)
        g.put(9, 2, 'w'); g.put(10, 3, 'w'); g.put(9, 3, 'w')
        // Four tentacles, waving the other way when it pulses.
        for ((i, x) in listOf(3, 6, 8, 11).withIndex()) for (y in 8..12) {
            val sway = if (((y / 2) + i + if (squeezed) 1 else 0) % 2 == 0) 0 else 1
            g.put(x - sway, y, 'p')
        }
        g.outline()
        return g.rows()
    }

    val JELLY_1 = jelly(squeezed = false)
    val JELLY_2 = jelly(squeezed = true)

    /** A pufferfish, calm (14 x 10, its box), facing left: yellow, a pale belly, an orange tail. */
    private fun puffer(w: Int, h: Int, spines: Boolean): List<String> {
        val g = Grid(w, h)
        val bodyW = w - 4
        g.ellipse(bodyW / 2f + 0.5f, h / 2f, bodyW / 2f, h / 2f - 1f, 'Y')
        g.ellipse(bodyW / 2f + 0.5f, h / 2f + h / 4f, bodyW / 2f - 1.5f, h / 4f, 'S', y0 = h / 2 + 1)
        // The tail fin at the back (right).
        for (y in h / 2 - 2..h / 2 + 1) for (x in bodyW..w - 2) if (abs(y - h / 2f + 0.5f) <= (x - bodyW + 1) * 0.8f) g.put(x, y, 'y')
        g.put(2, h / 2 - 2, 'E'); g.put(3, h / 2 - 2, 'w')
        if (spines) for (x in 2 until bodyW step 3) { g.put(x, 0, 'S'); g.put(x, h - 1, 'S') }
        g.outline()
        return g.rows()
    }

    val PUFFER_CALM = puffer(14, 10, spines = false)
    /** Wobbling, swelling a little: the tell before it puffs up. */
    val PUFFER_SWELL = puffer(16, 12, spines = true)

    /** Puffed up big (15 x 15, drawn at 2 units a pixel: its 30-unit box), spines all round. */
    val PUFFER_BIG: List<String> = run {
        val g = Grid(15, 15)
        g.ellipse(7.5f, 7.5f, 5.6f, 5.6f, 'Y')
        g.ellipse(7.5f, 9.5f, 3.8f, 2.4f, 'S', y0 = 9)
        for (k in 0 until 12) {
            val a = PI * 2 * k / 12
            val x = (7.5 + 6.6 * cos(a)).toInt()
            val y = (7.5 + 6.6 * sin(a)).toInt()
            g.put(x, y, 'S')
        }
        g.put(4, 5, 'E'); g.put(5, 5, 'w'); g.put(4, 6, 'E')
        g.outline()
        g.rows()
    }

    /** How many screen units each pixel of the puffed pufferfish and the crab is drawn (they are big). */
    const val BIG_SCALE = 2

    /**
     * The giant hermit crab (27 x 21 pixels at [BIG_SCALE], standing on its 30 x 24 box's bottom and
     * drawn bigger than it, see [BossLooks]; batch 15 redrew it at this size, #224): a red crab in a
     * lilac spiral shell, friendly eyes on stalks, facing left. The poses: at rest (two steps of its
     * legs), its big front claw held low and forward (a snap along the sand is coming: hop), and
     * raised high (a snap at head height is coming: slide). Its claw is the only lit orange ('O').
     */
    val CRAB_1: List<String> = listOf(
        "...........................",
        "................KKKKKK.....",
        "...............KHHHHHHK....",
        "..............KHHLLHHHHK...",
        ".............KHHLHHHHHHHK..",
        "......KK..KKKHHLHHHhhHHHHK.",
        ".....KwwKKwwKHHHHHHHHhHHHK.",
        ".....KEwKKEwHHLHHhhhHHhHHHK",
        "..KK..KrK.KrHHHHhHLLhHhHHHK",
        ".KOOK.KrKKKrHHHHhHHhhHhHHHK",
        "KrOOOKRRRRRRRRRRHhHHHhHHHHK",
        "KOOOORRRRRRRRRRRRHhhhHHHHK.",
        ".KOORRRRRRooRRRRRRHHHHHHHK.",
        "..KRRRRRRoRRRRRRRRHHHHHHK..",
        "...KRrRRRRRRRRRRRRHHHHHK...",
        "....KRrrRRRRRRRRRHHHHHK....",
        "....KrrrrrrrrrRRRKKKKK.....",
        ".....KKKrKKKrKRRRKrK.......",
        "......KrK.KrKrKKKrK........",
        "......KrK.KrKrK.KrK........",
        ".......K...K.K...K.........",
    )

    val CRAB_2: List<String> = listOf(
        "...........................",
        "................KKKKKK.....",
        "...............KHHHHHHK....",
        "..............KHHLLHHHHK...",
        ".............KHHLHHHHHHHK..",
        "......KK..KKKHHLHHHhhHHHHK.",
        ".....KwwKKwwKHHHHHHHHhHHHK.",
        ".....KEwKKEwHHLHHhhhHHhHHHK",
        "..KK..KrK.KrHHHHhHLLhHhHHHK",
        ".KOOK.KrKKKrHHHHhHHhhHhHHHK",
        "KrOOOKRRRRRRRRRRHhHHHhHHHHK",
        "KOOOORRRRRRRRRRRRHhhhHHHHK.",
        ".KOORRRRRRooRRRRRRHHHHHHHK.",
        "..KRRRRRRoRRRRRRRRHHHHHHK..",
        "...KRrRRRRRRRRRRRRHHHHHK...",
        "....KRrrRRRRRRRRRHHHHHK....",
        "....KrrrrrrrrrRRRKKKKK.....",
        ".....KKKKrKrKKRRRrK........",
        ".......KrKrK.KrKrK.........",
        ".......KrKrK.KrKrK.........",
        "........K.K...K.K..........",
    )

    /** Its claw held low and forward: a snap along the sand is coming (hop). */
    val CRAB_LOW: List<String> = listOf(
        "...........................",
        "................KKKKKK.....",
        "...............KHHHHHHK....",
        "..............KHHLLHHHHK...",
        ".............KHHLHHHHHHHK..",
        "......KK..KKKHHLHHHhhHHHHK.",
        ".....KwwKKwwKHHHHHHHHhHHHK.",
        ".....KEwKKEwHHLHHhhhHHhHHHK",
        "......KrK.KrHHHHhHLLhHhHHHK",
        "......KrKKKrHHHHhHHhhHhHHHK",
        ".....KRRRRRRRRRRHhHHHhHHHHK",
        "....KRRRRRRRRRRRRHhhhHHHHK.",
        "...KRRRRRRooRRRRRRHHHHHHHK.",
        "...KRRRRRoRRRRRRRRHHHHHHK..",
        ".KKKRrRRRRRRRRRRRRHHHHHK...",
        "KrOORRrrRRRRRRRRRHHHHHK....",
        "KOOOORrrrrrrrrRRRKKKKK.....",
        "KOOOKKKKrKKKrKRRRKrK.......",
        ".KKK..KrK.KrKrKKKrK........",
        "......KrK.KrKrK.KrK........",
        ".......K...K.K...K.........",
    )

    /** Its claw raised high: a snap at head height is coming (slide). */
    val CRAB_HIGH: List<String> = listOf(
        "..KK.......................",
        ".KOOK...........KKKKKK.....",
        "KrrOOK.........KHHHHHHK....",
        "KOOOOK........KHHLLHHHHK...",
        "KOOOOK.......KHHLHHHHHHHK..",
        ".KKRK.KK..KKKHHLHHHhhHHHHK.",
        "..KRKKwwKKwwKHHHHHHHHhHHHK.",
        "...KRKEwKKEwHHLHHhhhHHhHHHK",
        "...KRKKrK.KrHHHHhHLLhHhHHHK",
        "...KRKKrKKKrHHHHhHHhhHhHHHK",
        "...KRKRRRRRRRRRRHhHHHhHHHHK",
        "...KRRRRRRRRRRRRRHhhhHHHHK.",
        "...KRRRRRRooRRRRRRHHHHHHHK.",
        "...KRRRRRoRRRRRRRRHHHHHHK..",
        "...KRrRRRRRRRRRRRRHHHHHK...",
        "....KRrrRRRRRRRRRHHHHHK....",
        "....KrrrrrrrrrRRRKKKKK.....",
        ".....KKKrKKKrKRRRKrK.......",
        "......KrK.KrKrKKKrK........",
        "......KrK.KrKrK.KrK........",
        ".......K...K.K...K.........",
    )

    /**
     * Coral on the sand (a spike tile, 18 x 18): branching coral in the bottom of the cell with pale
     * tips, as tall as the spike's hurting box and no taller, so what you see is what hurts.
     */
    val CORAL_HEAD: List<String> = run {
        val g = Grid(18, 18)
        // Three branches growing from a base in the bottom 11 rows.
        g.ellipse(9f, 16.5f, 6f, 2.2f, 'c', y0 = 15)
        for ((x, top) in listOf(5 to 9, 9 to 7, 13 to 9)) {
            for (y in top..15) { g.put(x, y, 'C'); g.put(x + 1, y, 'C') }
            g.put(x, top, 'T'); g.put(x + 1, top, 'T')
        }
        for (y in 11..13) { g.put(7, y, 'C'); g.put(11, y, 'C') }
        g.put(4, 11, 'C'); g.put(3, 10, 'T'); g.put(14, 11, 'C'); g.put(15, 10, 'T')
        g.outline()
        g.rows()
    }

    /** A sea urchin hanging under a reef ledge (a ceiling spike, 18 x 18): a dark ball, spines pointing down and out. */
    val URCHIN: List<String> = run {
        val g = Grid(18, 18)
        g.ellipse(9f, 3.5f, 5.0f, 3.5f, 'U', y1 = 6)
        for ((x, len) in listOf(4 to 2, 6 to 3, 9 to 4, 12 to 3, 14 to 2)) for (y in 6 until 6 + len) g.put(x, y, 'u')
        g.put(3, 3, 'u'); g.put(2, 2, 'u'); g.put(15, 3, 'u'); g.put(16, 2, 'u')
        g.outline()
        g.rows()
    }

    /** A chunk of coral the crab tosses (12 x 12, its box): it lies on the sand to be hopped. */
    val CORAL_CHUNK: List<String> = run {
        val g = Grid(12, 12)
        g.ellipse(6f, 8.5f, 4.8f, 3.2f, 'C')
        for ((x, top) in listOf(3 to 3, 6 to 2, 9 to 4)) for (y in top..7) g.put(x, y, 'C')
        g.put(3, 3, 'T'); g.put(6, 2, 'T'); g.put(9, 4, 'T')
        g.ellipse(6f, 10f, 3.5f, 1.2f, 'c', y0 = 10)
        g.outline()
        g.rows()
    }

    /** A bubble [size] pixels across: see-through, a rim of [rim], a white shine. */
    private fun bubble(size: Int, rim: Char): List<String> {
        val g = Grid(size, size)
        val r = size / 2f
        g.ellipse(r, r, r, r, 'B')
        for (y in 0 until size) for (x in 0 until size) {
            val d = sqrt((x + 0.5f - r) * (x + 0.5f - r) + (y + 0.5f - r) * (y + 0.5f - r))
            if (d <= r && d > r - 1.2f) g.put(x, y, rim)
        }
        g.put((size * 0.3f).toInt(), (size * 0.3f).toInt(), 'w')
        g.put((size * 0.3f).toInt() + 1, (size * 0.3f).toInt(), 'w')
        return g.rows()
    }

    /** An air bubble (12 x 12, a pickup's box): pale and see-through, no dark outline: it only helps. */
    val AIR_BUBBLE = bubble(12, 'b')

    /** The crab's bubble (14 x 14, its box): it hurts, so it has a pale rim inside the hazards' navy outline. */
    val CRAB_BUBBLE: List<String> = run {
        val g = Grid(14, 14)
        g.ellipse(7f, 7f, 6f, 6f, 'B')
        for (y in 0 until 14) for (x in 0 until 14) {
            val d = sqrt((x + 0.5f - 7f) * (x + 0.5f - 7f) + (y + 0.5f - 7f) * (y + 0.5f - 7f))
            if (d <= 6f && d > 4.6f) g.put(x, y, 'b')
        }
        g.put(4, 4, 'w'); g.put(5, 4, 'w'); g.put(4, 5, 'w')
        g.outline()
        g.rows()
    }

    /** Every sprite by name, for the renderer to turn into bitmaps and the tests to check. */
    val ALL: Map<String, List<String>> = mapOf(
        "jelly1" to JELLY_1, "jelly2" to JELLY_2,
        "pufferCalm" to PUFFER_CALM, "pufferSwell" to PUFFER_SWELL, "pufferBig" to PUFFER_BIG,
        "crab1" to CRAB_1, "crab2" to CRAB_2, "crabLow" to CRAB_LOW, "crabHigh" to CRAB_HIGH,
        "coralHead" to CORAL_HEAD, "urchin" to URCHIN, "coralChunk" to CORAL_CHUNK,
        "airBubble" to AIR_BUBBLE, "crabBubble" to CRAB_BUBBLE,
    )

    /** The hazards met in the water (they hurt): each must read against it. */
    val WATER_HAZARDS = listOf("jelly1", "jelly2", "pufferCalm", "pufferSwell", "pufferBig", "coralHead", "urchin")

    /** Every hazard (the crab and what it throws are met on the sand of its tide pool, out of the water). */
    val HAZARDS = listOf("jelly1", "jelly2", "pufferCalm", "pufferSwell", "pufferBig", "crab1", "crab2", "crabLow", "crabHigh", "coralHead", "urchin", "coralChunk", "crabBubble")

    /**
     * The water's colour at each time of day: the deep blue the app lays over the scenery under the
     * surface ([WATER_ALPHA] of it), darker after dark. Looks only.
     */
    fun water(time: TimeOfDay): Int = when (time) {
        TimeOfDay.DAWN -> 0xFF3C8CC0.toInt()
        TimeOfDay.NOON -> 0xFF2E9ED2.toInt()
        TimeOfDay.SUNSET -> 0xFF3A7AB0.toInt()
        TimeOfDay.DUSK -> 0xFF2A5C92.toInt()
        TimeOfDay.NIGHT -> 0xFF173C6A.toInt()
        TimeOfDay.MIDNIGHT, TimeOfDay.STOPPED -> 0xFF0E2A50.toInt()
    }

    /** How much of the water's colour covers the scenery behind it (0..255). */
    const val WATER_ALPHA = 150

    /** ARGB pixels of [rows], row by row from the top. */
    fun pixels(rows: List<String>): IntArray = ByrdmanSprites.pixels(rows, PALETTE)
}
