package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Bird
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Byrdman in pixel art, to sit with the Kenney sprites: a round yellow bird with a red scarf.
 * The pack has no bird, so he's drawn here, one character per pixel, and turned into bitmaps
 * at start-up. Same outline colour and chunky style as the pack.
 *
 * Frames are 16 wide and written 22 rows tall (the slide 12). [trim] drops the blank rows
 * below the feet, so the bottom of a drawn frame is where the feet touch the ground.
 */
object ByrdmanSprites {
    /** Pixel colours (ARGB). '.' is transparent. */
    val PALETTE: Map<Char, Int> = mapOf(
        'K' to 0xFF3E2731.toInt(), // outline, as in the pack
        'Y' to 0xFFFFD541.toInt(), // body
        'y' to 0xFFE8A33C.toInt(), // body shade
        'W' to 0xFFFFFFFF.toInt(), // eye
        'B' to 0xFF181425.toInt(), // pupil
        'O' to 0xFFF77622.toInt(), // beak and legs
        'R' to 0xFFE43B44.toInt(), // scarf
        'r' to 0xFFA22633.toInt(), // scarf shade
    )

    private val HEAD = listOf(
        "................",
        "......KKKKK.....",
        "....KKYYYYYKK...",
        "...KYYYYYYYYYK..",
        "...KYYYYYYWWYK..",
        "..KYYYYYYYWBYKK.",
        "..KYYYYYYYWBYOOK",
        "..KYYYYYYYYYYKKK",
        "RRRRRRRRYYYYYK..",
        "rRRRrrRRYYYYYK..",
        "..rrKYYYYYYYYK..",
        "..KyYYYYYYYYYK..",
        "..KyyYYYYYYYyK..",
        "...KyyyyyyyyK...",
        "....KKKKKKKK....",
    )

    val RUN_1 = HEAD + listOf(
        ".....KO..KO.....",
        ".....KO..KO.....",
        "....KO....KO....",
        "....KO....KO....",
        "...KOO....OOK...",
        "...KKK....KKK...",
        "................",
    )

    val RUN_2 = HEAD + listOf(
        "......KOKO......",
        "......KOKO......",
        "......KOKO......",
        "......KOKO......",
        ".....KOOOOK.....",
        ".....KKKKKK.....",
        "................",
    )

    /** Rising: wing up, legs tucked. */
    val JUMP = listOf(
        "......KKKKK.....",
        "....KKYYYYYKK...",
        "...KYYYYYYYYYK..",
        "..KKYYYYYYWWYK..",
        ".KYKYYYYYYWBYKK.",
        ".KYYKYYYYYWBYOOK",
        ".KYYYKYYYYYYYKKK",
        "RRRRRRRRYYYYYK..",
        "rRRRrrRRYYYYYK..",
        "..rrKYYYYYYYYK..",
        "..KyYYYYYYYYYK..",
        "..KyyYYYYYYYyK..",
        "...KyyyyyyyyK...",
        "....KKKKKKKK....",
        ".....KOKKOK.....",
        ".....KOOKOOK....",
        "......KK.KK.....",
        "................",
        "................",
        "................",
        "................",
        "................",
    )

    /** Falling: wing down, legs reaching for the ground. */
    val FALL = HEAD + listOf(
        ".....KO..KO.....",
        "....KO....KO....",
        "...KOO....OOK...",
        "...KKK....KKK...",
        "................",
        "................",
        "................",
    )

    /** Sliding: squashed flat, head forward. */
    val SLIDE = listOf(
        "........KKKKK...",
        "......KKYYYYYKK.",
        "...KKKYYYYYWWYK.",
        "RRRRRRRYYYYWBYOK",
        "rRRrrRRYYYYWBYOK",
        "..KYYYYYYYYYYYKK",
        "..KyYYYYYYYYYyK.",
        "..KyyyyyyyyyyyK.",
        "...KKKKKKKKKKK..",
        "...KOOK..KOOK...",
        "...KKK....KKK...",
        "................",
    )

    val ALL = mapOf("run1" to RUN_1, "run2" to RUN_2, "jump" to JUMP, "fall" to FALL, "slide" to SLIDE)

    /** [rows] without the blank rows at the bottom. */
    fun trim(rows: List<String>): List<String> = rows.dropLastWhile { row -> row.all { it == '.' } }

    /** ARGB pixels of [rows], row by row from the top, in [palette] (the classic colours by default). */
    fun pixels(rows: List<String>, palette: Map<Char, Int> = PALETTE): IntArray {
        val w = rows[0].length
        require(rows.all { it.length == w }) { "every row must be $w wide" }
        return IntArray(w * rows.size) { i ->
            val ch = rows[i / w][i % w]
            if (ch == '.') 0 else palette[ch] ?: error("unknown colour '$ch'")
        }
    }

    /**
     * The colours of Byrdman in [skin] wearing [hat], as [bird]: the classic palette, the skin's
     * swaps, the hat's digits, the chest mark's ink ('M'), and, for every bird but the standard one,
     * its own scarf ([SCARVES]).
     */
    fun palette(skin: Cosmetics.Skin, hat: Cosmetics.Hat, bird: Bird = Bird.STANDARD): Map<Char, Int> {
        val base = PALETTE + skin.colors + hat.colors + ('M' to markInk(skin))
        val scarf = scarf(skin, bird) ?: return base
        return base + ('R' to scarf.first) + ('r' to scarf.second)
    }

    /** The scarf colours birds pick from (colour, shade), by name. */
    val SCARF_COLOURS: Map<String, Pair<Int, Int>> = mapOf(
        "green" to (0xFF63C74D.toInt() to 0xFF265C42.toInt()),
        "blue" to (0xFF0099DB.toInt() to 0xFF124E89.toInt()),
        "white" to (0xFFFFFFFF.toInt() to 0xFF8B9BB4.toInt()),
        "purple" to (0xFFB55088.toInt() to 0xFF68386C.toInt()),
        "orange" to (0xFFF77622.toInt() to 0xFFA2481E.toInt()),
        "teal" to (0xFF2CE8F5.toInt() to 0xFF0095E9.toInt()),
        "yellow" to (0xFFFEE761.toInt() to 0xFFF0B541.toInt()),
        "red" to (0xFFE43B44.toInt() to 0xFFA22633.toInt()),
    )

    /**
     * Issue #100: each bird's scarf colours, most wanted first: green for the high jumper, blue for
     * the dasher, white for the glider, purple for the tough bird. The standard bird keeps the skin's
     * scarf. On each skin a bird takes the first colour at least [SCARF_DELTA_E] (CIE76) from the
     * skin's body, belly, outline and own scarf and from the birds before it ([scarves]), so on
     * every skin the scarf reads on the bird and the five birds read apart at a glance.
     */
    val SCARVES: Map<Bird, List<String>> = mapOf(
        Bird.HOPPER to listOf("green", "teal", "orange", "yellow", "red", "blue", "purple", "white"),
        Bird.DASHER to listOf("blue", "teal", "purple", "red", "orange", "green", "white", "yellow"),
        Bird.GLIDER to listOf("white", "yellow", "teal", "orange", "green", "blue", "red", "purple"),
        Bird.TOUGH to listOf("purple", "red", "orange", "blue", "green", "white", "yellow", "teal"),
    )

    /** How far (CIE76 ΔE) a bird's scarf stays from its skin's colours and the other birds' scarves. */
    const val SCARF_DELTA_E = 30.0

    /** Every bird's scarf on [skin] (the standard bird has none of its own), picked in [Bird] order. */
    fun scarves(skin: Cosmetics.Skin): Map<Bird, Pair<Int, Int>> {
        val own = { k: Char -> skin.colors[k] ?: PALETTE.getValue(k) }
        val avoid = arrayListOf(own('Y'), own('y'), own('K'), own('R'))
        val out = LinkedHashMap<Bird, Pair<Int, Int>>()
        for (bird in Bird.entries) {
            val names = SCARVES[bird] ?: continue
            val pick = names.map { SCARF_COLOURS.getValue(it) }.firstOrNull { c -> avoid.all { deltaE(c.first, it) >= SCARF_DELTA_E } }
                ?: SCARF_COLOURS.getValue(names.first())
            out[bird] = pick
            avoid += pick.first
        }
        return out
    }

    /** [bird]'s scarf on [skin] (null: the standard bird, who keeps the skin's own). */
    fun scarf(skin: Cosmetics.Skin, bird: Bird): Pair<Int, Int>? = scarves(skin)[bird]

    /** CIE76 colour difference of two RGB colours (sRGB, D65). */
    fun deltaE(a: Int, b: Int): Double {
        val p = lab(a)
        val q = lab(b)
        return sqrt((p[0] - q[0]) * (p[0] - q[0]) + (p[1] - q[1]) * (p[1] - q[1]) + (p[2] - q[2]) * (p[2] - q[2]))
    }

    private fun lab(c: Int): DoubleArray {
        fun lin(shift: Int): Double {
            val v = ((c shr shift) and 255) / 255.0
            return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        val r = lin(16)
        val g = lin(8)
        val b = lin(0)
        fun f(t: Double) = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116
        val fx = f((0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047)
        val fy = f(0.2126 * r + 0.7152 * g + 0.0722 * b)
        val fz = f((0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883)
        return doubleArrayOf(116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))
    }

    // ------------------------------------------------------------------ birds (batch 32)

    /**
     * Each bird's chest mark, 3 by 3 ('M' is ink): the high jumper an up caret, the dasher a
     * chevron pointing on, the glider a caret pointing down, the tough bird a plus (its extra
     * heart). The standard bird has none. A mark sits inside the body ([markTop]), so every bird
     * keeps the standard bird's outline and reads against the backdrops exactly as he does; it is
     * the same on every frame and never changes with time (no flashing).
     */
    val MARKS: Map<Bird, List<String>> = mapOf(
        Bird.HOPPER to listOf(".M.", "M.M", "..."),
        Bird.DASHER to listOf("M..", ".M.", "M.."),
        Bird.GLIDER to listOf("...", "M.M", ".M."),
        Bird.TOUGH to listOf(".M.", "MMM", ".M."),
    )

    /** The mark's first column on a frame (the middle of the belly). */
    const val MARK_COL = 6

    /**
     * The mark's top row on [rows]: the lowest three rows whose columns [MARK_COL] - 1 to
     * [MARK_COL] + 3 are all body (no outline, nothing transparent), so the mark, with a pixel of
     * body round it at the sides, is inside the bird.
     */
    fun markTop(rows: List<String>): Int {
        fun body(r: Int) = r in rows.indices && (MARK_COL - 1..MARK_COL + 3).all { rows[r][it] != '.' && rows[r][it] != 'K' }
        val top = (rows.size - 3 downTo 0).firstOrNull { r -> (r until r + 3).all { body(it) } }
        return requireNotNull(top) { "no room for a chest mark" }
    }

    /** [rows] with [bird]'s chest mark on it (unchanged for the standard bird). */
    fun mark(rows: List<String>, bird: Bird): List<String> {
        val m = MARKS[bird] ?: return rows
        val top = markTop(rows)
        return rows.mapIndexed { r, row ->
            val i = r - top
            if (i !in m.indices) row else (CharArray(row.length) { c ->
                val j = c - MARK_COL
                if (j in m[i].indices && m[i][j] == 'M') 'M' else row[c]
            }).concatToString()
        }
    }

    /** The mark's ink on [skin]: near-black on a light body, white on a dark one (so it shows on every skin). */
    fun markInk(skin: Cosmetics.Skin): Int {
        val body = skin.colors['Y'] ?: PALETTE.getValue('Y')
        return if (luminance(body) > 0.2) INK_DARK else INK_LIGHT
    }

    const val INK_DARK = 0xFF181425.toInt()
    const val INK_LIGHT = 0xFFFFFFFF.toInt()

    /** Relative luminance (WCAG) of an RGB colour. */
    fun luminance(c: Int): Double {
        fun ch(shift: Int): Double {
            val v = ((c shr shift) and 255) / 255.0
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch(16) + 0.7152 * ch(8) + 0.0722 * ch(0)
    }

    /** WCAG contrast ratio of two colours (1 to 21). */
    fun contrast(a: Int, b: Int): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    /**
     * Where a hat goes on [rows]: the row its band sits on (the one just above the eyes) and the
     * column of the middle of the head (the middle of the head's top row).
     */
    fun hatSpot(rows: List<String>): Pair<Int, Int> {
        val eyes = rows.indexOfFirst { 'W' in it }
        require(eyes > 0) { "a frame needs eyes below its top row" }
        val top = rows.first { row -> row.any { it != '.' } }
        val centre = (top.indexOfFirst { it != '.' } + top.indexOfLast { it != '.' }) / 2
        return (eyes - 1) to centre
    }

    /**
     * [rows] with [hat] drawn on top. The hat's band sits on the row above the eyes, its column
     * [Cosmetics.CENTER] exactly over the middle of the head. Blank rows are added above when the
     * hat sticks up out of the frame, so the feet stay on the bottom row; when it sticks out at a
     * side, the same number of blank columns is added on both sides ([sidePad]), so the bird stays
     * in the middle of the frame and is drawn where he always is.
     */
    fun dress(rows: List<String>, hat: Cosmetics.Hat): List<String> {
        if (hat.none) return rows
        val side = sidePad(rows, hat)
        val w = rows[0].length + 2 * side
        val (band, centre) = hatSpot(rows)
        val x0 = centre - Cosmetics.CENTER + side
        val top = band - (hat.rows.size - 1)
        val pad = maxOf(0, -top)
        val edge = ".".repeat(side)
        val out = (List(pad) { ".".repeat(w) } + rows.map { edge + it + edge }).map { StringBuilder(it) }
        for ((i, hatRow) in hat.rows.withIndex()) {
            val y = top + pad + i
            for ((j, ch) in hatRow.withIndex()) if (ch != '.') out[y][x0 + j] = ch
        }
        return out.map { it.toString() }
    }

    /** Blank columns [dress] adds on each side of [rows] so [hat], centred on the head, fits. */
    fun sidePad(rows: List<String>, hat: Cosmetics.Hat): Int {
        if (hat.none) return 0
        val x0 = hatSpot(rows).second - Cosmetics.CENTER
        return maxOf(0, -x0, x0 + hat.width - rows[0].length)
    }
}
