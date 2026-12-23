package com.jaypetez.byrdman.draw

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * The game's one font (#31): Pixel Operator by Jayvee Enaguas (CC0 1.0, docs/research/FONT.md), its
 * Regular and Bold baked at 16 px an em into [PixelOperatorData] by `scripts/font/gen_pixel_font.py`.
 * Text never reaches a backend: [Canvas.drawText] turns each character into a sprite from one alpha-mask
 * atlas ([Bitmap.isMask]), drawn in the paint's colour, and [Paint.measureText] measures with the same
 * advances. Android, the JVM reference backend and the iOS backend draw the same pixels, with no
 * platform font, so text looks and measures the same everywhere.
 *
 * Sizes: a paint's text size T draws each font pixel as [scaleOf] T screen pixels, a whole number
 * (×1, ×2, ×3 …), the one closest to T / [EM]. [EM] is chosen so a capital (9 font pixels) is as tall as
 * the system font's was at the same text size (0.72 of it), so layouts made for it keep their room.
 *
 * Paint state it honours: colour (with alpha), bold ([Paint.isFakeBoldText] picks the Bold face),
 * alignment, a stroke style (the rim under outlined text: the glyphs grown by one font pixel all round,
 * baked into the atlas too), a shadow layer (the glyphs again, a whole font pixel off, in the shadow's
 * colour; no blur: hard pixel shadows), and a colour filter or blend mode, passed on.
 */
object PixelFont {
    /** The text size that draws at ×1: a capital (9 px) is then 0.72 of the text size. */
    const val EM = 12.5f

    /** How far the font's ink can reach above the baseline (accented capitals) and below it, in font pixels. */
    const val ASCENT = 13
    const val DESCENT = 3

    /** A capital's height in font pixels. */
    const val CAP = 9

    /** Drawn for a character the font has no glyph or mapping for. */
    const val FALLBACK = '?'

    /** One face: its glyphs, sorted by code point, with their metrics in font pixels and their cells in the atlas. */
    class Face internal constructor(
        internal val codes: IntArray,
        internal val advance: IntArray,
        internal val left: IntArray,
        internal val top: IntArray,
        internal val w: IntArray,
        internal val h: IntArray,
        internal val rows: Array<IntArray>,
    ) {
        /** Where each glyph's own pixels, and its grown (rim) pixels, are in the atlas. */
        internal val fillX = IntArray(codes.size)
        internal val fillY = IntArray(codes.size)
        internal val rimX = IntArray(codes.size)
        internal val rimY = IntArray(codes.size)

        /** The glyph index for code point [cp], or -1. */
        fun index(cp: Int): Int {
            var lo = 0
            var hi = codes.size - 1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                val c = codes[mid]
                if (c < cp) lo = mid + 1 else if (c > cp) hi = mid - 1 else return mid
            }
            return -1
        }

        /** True when the face has its own glyph for [cp]. */
        fun has(cp: Int): Boolean = index(cp) >= 0

        /** Every code point with a glyph, in order. */
        fun codePoints(): IntArray = codes.copyOf()

        /** Glyph [cp]'s advance in font pixels (the fallback's when it has none). */
        fun advanceOf(cp: Int): Int {
            val i = index(cp)
            return advance[if (i >= 0) i else index(FALLBACK.code)]
        }

        /** Glyph [cp]'s pixel at column [x], row [y] of its ink box (tests). */
        fun pixel(cp: Int, x: Int, y: Int): Boolean {
            val i = index(cp)
            return i >= 0 && y in 0 until h[i] && x in 0 until w[i] && (rows[i][y] shr (w[i] - 1 - x)) and 1 != 0
        }

        fun inkWidth(cp: Int): Int = w[index(cp)]
        fun inkLeft(cp: Int): Int = left[index(cp)]
        fun inkHeight(cp: Int): Int = h[index(cp)]
        fun inkTop(cp: Int): Int = top[index(cp)]
    }

    /**
     * `→` (U+2192): Pixel Operator has no arrow, so it is drawn here as a glyph of the atlas, in the
     * font's style (one pixel strokes in Regular, two in Bold), on the capitals' middle.
     */
    internal val ARROW_REGULAR = listOf(
        "....#...",
        ".....#..",
        "......#.",
        "########",
        "......#.",
        ".....#..",
        "....#...",
    )
    internal val ARROW_BOLD = listOf(
        "....##...",
        ".....##..",
        "......##.",
        "#########",
        "#########",
        "......##.",
        ".....##..",
        "....##...",
    )
    const val ARROW = '→'

    val REGULAR: Face get() = built.regular
    val BOLD: Face get() = built.bold

    /** The atlas both faces' glyphs (and their rims) are drawn from: an alpha mask. */
    val atlas: Bitmap get() = built.atlas

    private class Built(val regular: Face, val bold: Face, val atlas: Bitmap)

    private val built: Built by lazy { build() }

    private fun parse(data: String, arrow: List<String>, arrowAdvance: Int, arrowTop: Int): Face {
        val lines = data.split('\n').filter { it.isNotBlank() }.toMutableList()
        val ah = arrow.size
        val aw = arrow[0].length
        val arrowRows = arrow.joinToString(".") { r -> r.fold(0) { acc, ch -> (acc shl 1) or (if (ch == '#') 1 else 0) }.toString(16) }
        lines += "${ARROW.code.toString(16).uppercase()} $arrowAdvance 0 $arrowTop $aw $ah $arrowRows"
        lines.sortBy { it.substringBefore(' ').toInt(16) }
        val n = lines.size
        val codes = IntArray(n)
        val adv = IntArray(n)
        val left = IntArray(n)
        val top = IntArray(n)
        val w = IntArray(n)
        val h = IntArray(n)
        val rows = arrayOfNulls<IntArray>(n)
        for ((i, line) in lines.withIndex()) {
            val p = line.trim().split(' ')
            codes[i] = p[0].toInt(16)
            adv[i] = p[1].toInt()
            left[i] = p[2].toInt()
            top[i] = p[3].toInt()
            w[i] = p[4].toInt()
            h[i] = p[5].toInt()
            rows[i] = if (h[i] == 0 || p.size < 7) IntArray(0) else p[6].split('.').map { it.toInt(16) }.toIntArray()
        }
        @Suppress("UNCHECKED_CAST")
        return Face(codes, adv, left, top, w, h, rows as Array<IntArray>)
    }

    private fun build(): Built {
        val regular = parse(PixelOperatorData.REGULAR, ARROW_REGULAR, 9, 7)
        val bold = parse(PixelOperatorData.BOLD, ARROW_BOLD, 10, 7)
        // Shelf-pack every glyph and its rim (one pixel bigger all round) into one sheet, a pixel apart.
        val width = 512
        var x = 0
        var y = 0
        var shelf = 0
        fun place(cw: Int, ch: Int): Int {
            if (x + cw > width) {
                x = 0
                y += shelf + 1
                shelf = 0
            }
            val at = (y shl 16) or x
            x += cw + 1
            if (ch > shelf) shelf = ch
            return at
        }
        for (f in listOf(regular, bold)) for (i in f.codes.indices) {
            if (f.h[i] == 0) continue
            val a = place(f.w[i], f.h[i])
            f.fillX[i] = a and 0xFFFF
            f.fillY[i] = a ushr 16
            val b = place(f.w[i] + 2, f.h[i] + 2)
            f.rimX[i] = b and 0xFFFF
            f.rimY[i] = b ushr 16
        }
        val height = y + shelf + 1
        val px = IntArray(width * height)
        for (f in listOf(regular, bold)) for (i in f.codes.indices) {
            val gw = f.w[i]
            val gh = f.h[i]
            if (gh == 0) continue
            for (r in 0 until gh) for (cx in 0 until gw) {
                if ((f.rows[i][r] shr (gw - 1 - cx)) and 1 == 0) continue
                px[(f.fillY[i] + r) * width + f.fillX[i] + cx] = Color.WHITE
                // The rim: this pixel and its eight neighbours, in the bigger cell.
                for (dy in 0..2) for (dx in 0..2) px[(f.rimY[i] + r + dy) * width + f.rimX[i] + cx + dx] = Color.WHITE
            }
        }
        return Built(regular, bold, Bitmap.createMask(px, width, height))
    }

    // ------------------------------------------------------------------ sizes

    /** The whole number of screen pixels a font pixel takes at text size [size]: the closest to [size] / [EM], at least 1. */
    fun scaleOf(size: Float): Int = maxOf(1, (size / EM).roundToInt())

    /** The text size that draws at [scale] exactly. */
    fun sizeOf(scale: Int): Float = scale * EM

    /** A line's height as drawn at [size]: capitals and the rim above the baseline, descenders and the rim below. */
    fun lineHeight(size: Float): Float = ((CAP + 1 + DESCENT + 1) * scaleOf(size)).toFloat()

    /**
     * How far [s]'s ink reaches above its baseline in [face], in font pixels, rim left out: at least a capital's
     * [CAP], more where an accent sits on a capital or a tall letter (`É` is 12; #169: a translation's lines,
     * stacked a capital apart, ran into each other). English letters and digits never reach past [CAP].
     */
    fun above(face: Face, s: CharSequence): Int {
        var a = CAP
        for (k in s.indices) {
            val cp = map(s[k])
            if (cp < 0) continue
            var i = face.index(cp)
            if (i < 0) i = face.index(FALLBACK.code)
            if (face.h[i] > 0 && face.top[i] > a) a = face.top[i]
        }
        return a
    }

    /** How far [s]'s ink reaches below its baseline in [face], in font pixels, rim left out: at least [DESCENT]. */
    fun below(face: Face, s: CharSequence): Int {
        var b = DESCENT
        for (k in s.indices) {
            val cp = map(s[k])
            if (cp < 0) continue
            var i = face.index(cp)
            if (i < 0) i = face.index(FALLBACK.code)
            if (face.h[i] > 0 && face.h[i] - face.top[i] > b) b = face.h[i] - face.top[i]
        }
        return b
    }

    /**
     * [s]'s line as drawn at [size] in [face], the rim included: [lineHeight] for a line whose ink stays within a
     * capital and a descender (every English one), taller for one whose accents reach higher (#169).
     */
    fun lineHeight(face: Face, s: CharSequence, size: Float): Float = ((above(face, s) + 1 + below(face, s) + 1) * scaleOf(size)).toFloat()

    /** The smallest text size at least [min] tall when drawn: [min] rounded up to a whole scale (#16's floors). */
    fun atLeast(min: Float): Float = sizeOf(maxOf(1, ceil(min / EM - 1e-4f).toInt()))

    /** The biggest whole-scale size no bigger than [size] (at least ×1): drawn, it is never wider than [size] predicts. */
    fun atMost(size: Float): Float = sizeOf(maxOf(1, floor(size / EM + 1e-4f).toInt()))

    /**
     * Text [wide] pixels across at [size], made to fit [room]: [size] when it fits, else the biggest whole
     * scale below it whose width fits (×1 at the least). Widths are in proportion to the scale, so this is
     * exact for a width [Paint.measureText] gave at [size].
     */
    fun fit(size: Float, wide: Float, room: Float): Float {
        if (wide <= room || wide <= 0f || room <= 0f) return size
        val s0 = scaleOf(size)
        val s = floor(room * s0 / wide).toInt().coerceIn(1, s0)
        return if (s == s0) sizeOf(maxOf(1, s0 - 1)) else sizeOf(s)
    }

    // ------------------------------------------------------------------ characters

    /**
     * The code point drawn for [ch]: itself when the font has it, a stand-in for the spaces, hyphens
     * and minus signs it lacks, -1 for an invisible character (bidi marks, zero-width spaces: nothing
     * drawn, no advance), and [FALLBACK] for anything else.
     */
    fun map(ch: Char): Int {
        val c = ch.code
        if (REGULAR.has(c)) return c
        return when (c) {
            // Spaces: the narrow no-break space prices use (U+202F), figure, thin and hair spaces, and the rest.
            0x2000, 0x2001, 0x2002, 0x2003, 0x2004, 0x2005, 0x2006, 0x2007, 0x2008, 0x2009, 0x200A, 0x202F, 0x205F, 0x3000, 0x09 -> ' '.code
            // Zero width: bidi marks a right-to-left price can carry, joiners, the BOM.
            0x200B, 0x200C, 0x200D, 0x200E, 0x200F, 0x061C, 0x2060, 0xFEFF,
            0x202A, 0x202B, 0x202C, 0x202D, 0x202E, 0x2066, 0x2067, 0x2068, 0x2069 -> -1
            // Hyphens and the minus sign.
            0x2010, 0x2011, 0x2012, 0x2212 -> '-'.code
            else -> FALLBACK.code
        }
    }

    /** True when [ch] draws as itself or a faithful stand-in (not as [FALLBACK]). */
    fun covers(ch: Char): Boolean = ch == FALLBACK || map(ch) != FALLBACK.code

    /** True when every character of [s] is [covers]ed. */
    fun covers(s: CharSequence): Boolean {
        for (k in s.indices) if (!covers(s[k])) return false
        return true
    }

    // ------------------------------------------------------------------ measuring

    /** Font pixels across [count] characters of [text] from [start], in [face]. */
    fun advance(face: Face, text: CharArray, start: Int, count: Int): Int {
        var a = 0
        for (k in start until start + count) {
            val cp = map(text[k])
            if (cp >= 0) a += face.advanceOf(cp)
        }
        return a
    }

    fun advance(face: Face, text: CharSequence, start: Int, count: Int): Int {
        var a = 0
        for (k in start until start + count) {
            val cp = map(text[k])
            if (cp >= 0) a += face.advanceOf(cp)
        }
        return a
    }

    /** The face [paint] draws in. */
    fun faceOf(paint: Paint): Face = if (paint.isFakeBoldText) BOLD else REGULAR

    /** Screen pixels across [count] characters of [text] from [start], drawn with [paint]. */
    fun measure(paint: Paint, text: CharSequence, start: Int, count: Int): Float =
        (advance(faceOf(paint), text, start, count) * scaleOf(paint.textSize)).toFloat()

    fun measure(paint: Paint, text: CharArray, start: Int, count: Int): Float =
        (advance(faceOf(paint), text, start, count) * scaleOf(paint.textSize)).toFloat()

    // ------------------------------------------------------------------ drawing

    /**
     * Writes [count] characters of [text] from [start] into [list] as glyph sprites ([DrawList.BITMAP]
     * from [atlas]), with [paint]'s state, at ([x], baseline [y]). [glyph] and [shadow] are the caller's
     * own paints, set here to the colour (nothing is allocated).
     */
    internal fun draw(list: DrawList, text: CharArray, start: Int, count: Int, x: Float, y: Float, paint: Paint, glyph: Paint, shadow: Paint) {
        if (count <= 0) return
        val face = faceOf(paint)
        val s = scaleOf(paint.textSize)
        val wide = advance(face, text, start, count) * s
        val left0 = when (paint.textAlign) {
            Paint.Align.CENTER -> x - wide / 2f
            Paint.Align.RIGHT -> x - wide
            Paint.Align.LEFT -> x
        }
        // On whole screen pixels, so every font pixel is the same size.
        val left = floor(left0 + 0.5f)
        val base = floor(y + 0.5f)
        val rim = paint.style != Paint.Style.FILL
        if (paint.shadowRadius > 0f && Color.alpha(paint.shadowColor) > 0) {
            val ox = (paint.shadowDx / s).roundToInt().let { if (it == 0 && paint.shadowDx != 0f) (if (paint.shadowDx > 0) 1 else -1) else it }
            val oy = (paint.shadowDy / s).roundToInt().let { if (it == 0 && paint.shadowDy != 0f) (if (paint.shadowDy > 0) 1 else -1) else it }
            copy(shadow, paint, paint.shadowColor)
            glyphs(list, face, text, start, count, left + ox * s, base + oy * s, s, rim, list.paint(shadow))
        }
        copy(glyph, paint, paint.color)
        glyphs(list, face, text, start, count, left, base, s, rim, list.paint(glyph))
    }

    /**
     * How many font pixels [text]'s ink reaches above its baseline in [face] (an accent over a capital
     * reaches past [CAP]; #169), as [box] has it without the rim. 0 when nothing would be drawn.
     */
    fun above(face: Face, text: CharSequence): Int {
        var most = 0
        for (k in text.indices) {
            val cp = map(text[k])
            if (cp < 0) continue
            var i = face.index(cp)
            if (i < 0) i = face.index(FALLBACK.code)
            if (face.h[i] > 0) most = maxOf(most, face.top[i])
        }
        return most
    }

    /** How many font pixels [text]'s ink reaches below its baseline in [face] (a descender, a cedilla), as [above]. */
    fun below(face: Face, text: CharSequence): Int {
        var most = 0
        for (k in text.indices) {
            val cp = map(text[k])
            if (cp < 0) continue
            var i = face.index(cp)
            if (i < 0) i = face.index(FALLBACK.code)
            if (face.h[i] > 0) most = maxOf(most, face.h[i] - face.top[i])
        }
        return most
    }

    /**
     * The ink box (left, top, right, bottom into [out]) [draw] fills for the same text: the glyphs' own
     * pixels, grown by the rim for a stroked paint. False when nothing would be drawn (spaces only).
     */
    fun box(text: CharArray, start: Int, count: Int, x: Float, y: Float, paint: Paint, out: FloatArray): Boolean {
        val face = faceOf(paint)
        val s = scaleOf(paint.textSize)
        val wide = advance(face, text, start, count) * s
        val left0 = when (paint.textAlign) {
            Paint.Align.CENTER -> x - wide / 2f
            Paint.Align.RIGHT -> x - wide
            Paint.Align.LEFT -> x
        }
        val g = if (paint.style != Paint.Style.FILL) 1 else 0
        var pen = floor(left0 + 0.5f)
        val base = floor(y + 0.5f)
        var l = Float.MAX_VALUE
        var t = Float.MAX_VALUE
        var r = -Float.MAX_VALUE
        var b = -Float.MAX_VALUE
        for (k in start until start + count) {
            val cp = map(text[k])
            if (cp < 0) continue
            var i = face.index(cp)
            if (i < 0) i = face.index(FALLBACK.code)
            if (face.h[i] > 0) {
                l = minOf(l, pen + (face.left[i] - g) * s)
                r = maxOf(r, pen + (face.left[i] + face.w[i] + g) * s)
                t = minOf(t, base - (face.top[i] + g) * s)
                b = maxOf(b, base + (face.h[i] - face.top[i] + g) * s)
            }
            pen += face.advance[i] * s
        }
        if (l > r) return false
        out[0] = l
        out[1] = t
        out[2] = r
        out[3] = b
        return true
    }

    /** Sets [to] to draw [paint]'s glyphs in [color] (each only when it changed, so an unchanged paint is recorded once). */
    private fun copy(to: Paint, paint: Paint, color: Int) {
        if (to.color != color) to.color = color
        if (to.colorFilter !== paint.colorFilter) to.colorFilter = paint.colorFilter
        if (to.xfermode !== paint.xfermode) to.xfermode = paint.xfermode
    }

    private fun glyphs(list: DrawList, face: Face, text: CharArray, start: Int, count: Int, left: Float, base: Float, s: Int, rim: Boolean, row: Int) {
        val ref = list.ref(atlas)
        var pen = left
        for (k in start until start + count) {
            val cp = map(text[k])
            if (cp < 0) continue
            var i = face.index(cp)
            if (i < 0) i = face.index(FALLBACK.code)
            val gw = face.w[i]
            val gh = face.h[i]
            if (gh > 0) {
                val g = if (rim) 1 else 0
                val sx = if (rim) face.rimX[i] else face.fillX[i]
                val sy = if (rim) face.rimY[i] else face.fillY[i]
                val dl = pen + (face.left[i] - g) * s
                val dt = base - (face.top[i] + g) * s
                list.op(DrawList.BITMAP)
                list.i(ref)
                list.i(1)
                list.i(sx)
                list.i(sy)
                list.i(sx + gw + 2 * g)
                list.i(sy + gh + 2 * g)
                list.i(row)
                list.f4(dl, dt, dl + (gw + 2 * g) * s, dt + (gh + 2 * g) * s)
            }
            pen += face.advance[i] * s
        }
    }
}
