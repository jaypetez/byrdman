package com.jaypetez.byrdman.draw

import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Composite
import java.awt.Graphics2D
import java.awt.LinearGradientPaint
import java.awt.MultipleGradientPaint
import java.awt.RadialGradientPaint
import java.awt.RenderingHints
import java.awt.Shape
import java.awt.geom.AffineTransform
import java.awt.geom.Arc2D
import java.awt.geom.Area
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.geom.Path2D
import java.awt.geom.Point2D
import java.awt.geom.Rectangle2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage

/**
 * The JVM reference backend (#30): replays a [DrawList] into a `BufferedImage` with Java2D, in
 * software, the same on every machine. Its frames are the golden frames the iOS Metal backend's
 * simulator renders are compared against (#33), and a test fails when the draw list changes them.
 *
 * It follows Android's meaning of each command (angles clockwise from 3 o'clock, a rotate's pivot,
 * a layer's alpha, SRC_IN and lighting tints, DST_OUT). Text is drawn as a box per character, in the
 * paint's colour and at the advance [FixedTextMeasurer] gives: fonts differ between machines, and #31
 * replaces text with a pixel font from the atlas.
 */
class ReferenceBackend(val width: Int, val height: Int) {
    val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)

    private class Layer(val image: BufferedImage, val g: Graphics2D, val alpha: Int, val composite: Composite?)

    private class Saved(val transform: AffineTransform, val clip: Shape?, val layer: Layer?)

    private var g: Graphics2D = image.createGraphics()
    private val stack = ArrayList<Saved>()
    private val tinted = HashMap<Pair<Int, Any>, BufferedImage>()
    private val plain = HashMap<Int, BufferedImage>()

    /**
     * Tests only (#16's contrast audit): called before each op is drawn, with the list, the op's index
     * and where its numbers start in [DrawList.floats] and [DrawList.ints]. [shown] and [transform]
     * then give what is already on screen and where the op's coordinates land.
     */
    var beforeOp: ((list: DrawList, k: Int, fi: Int, ii: Int) -> Unit)? = null

    /** What the next op's coordinates are drawn through. */
    val transform: AffineTransform get() = g.transform

    /** The pixel at ([x], [y]) as the screen would show it if every open layer were closed now (opaque 0xRRGGBB over black). */
    fun shown(x: Int, y: Int): Int {
        var px = image.getRGB(x, y)
        for (s in stack) {
            val l = s.layer ?: continue
            val top = l.image.getRGB(x, y)
            val a = ((top ushr 24) and 0xFF) * l.alpha / 255.0 / 255.0
            fun mix(sh: Int) = (((top shr sh) and 0xFF) * a + ((px shr sh) and 0xFF) * (1 - a)).toInt().coerceIn(0, 255)
            px = (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
        }
        // Over black where nothing was drawn (the frame starts clear).
        val a = ((px ushr 24) and 0xFF) / 255.0
        fun flat(sh: Int) = (((px shr sh) and 0xFF) * a).toInt()
        return (flat(16) shl 16) or (flat(8) shl 8) or flat(0)
    }

    /** Clears the image to transparent black and replays [list] onto it. */
    fun replay(list: DrawList) {
        g.dispose()
        g = image.createGraphics()
        g.composite = AlphaComposite.Clear
        g.fillRect(0, 0, width, height)
        g.composite = AlphaComposite.SrcOver
        stack.clear()
        val f = list.floats
        val n = list.ints
        var fi = 0
        var ii = 0
        val hook = beforeOp
        for (k in 0 until list.opCount) {
            hook?.invoke(list, k, fi, ii)
            when (val op = list.ops[k]) {
                DrawList.SAVE -> save(null)
                DrawList.RESTORE -> restore()
                DrawList.RESTORE_TO -> while (stack.size + 1 > n[ii]) restore()
                DrawList.SAVE_LAYER -> {
                    val row = n[ii]
                    val alpha = if (row < 0) 255 else Color.alpha(list.paintInts[row * DrawList.PI_STRIDE + DrawList.PI_COLOR])
                    saveLayer(alpha, null)
                }
                DrawList.SAVE_LAYER_ALPHA -> saveLayer(n[ii], null)
                DrawList.TRANSLATE -> g.translate(f[fi].toDouble(), f[fi + 1].toDouble())
                DrawList.SCALE -> g.scale(f[fi].toDouble(), f[fi + 1].toDouble())
                DrawList.SCALE_AT -> {
                    g.translate(f[fi + 2].toDouble(), f[fi + 3].toDouble())
                    g.scale(f[fi].toDouble(), f[fi + 1].toDouble())
                    g.translate(-f[fi + 2].toDouble(), -f[fi + 3].toDouble())
                }
                DrawList.ROTATE -> g.rotate(Math.toRadians(f[fi].toDouble()))
                DrawList.ROTATE_AT -> g.rotate(Math.toRadians(f[fi].toDouble()), f[fi + 1].toDouble(), f[fi + 2].toDouble())
                DrawList.CLIP_RECT -> g.clip(rect(f, fi))
                DrawList.CLIP_PATH -> g.clip(path(list, n[ii], n[ii + 1], n[ii + 2]))
                DrawList.RECT -> shape(list, n[ii], rect(f, fi))
                DrawList.ROUND_RECT -> shape(
                    list, n[ii],
                    RoundRectangle2D.Float(f[fi], f[fi + 1], f[fi + 2] - f[fi], f[fi + 3] - f[fi + 1], 2 * f[fi + 4], 2 * f[fi + 5]),
                )
                DrawList.OVAL -> shape(list, n[ii], Ellipse2D.Float(f[fi], f[fi + 1], f[fi + 2] - f[fi], f[fi + 3] - f[fi + 1]))
                DrawList.CIRCLE -> shape(list, n[ii], Ellipse2D.Float(f[fi] - f[fi + 2], f[fi + 1] - f[fi + 2], 2 * f[fi + 2], 2 * f[fi + 2]))
                DrawList.LINE -> line(list, n[ii], Line2D.Float(f[fi], f[fi + 1], f[fi + 2], f[fi + 3]))
                DrawList.ARC -> {
                    val type = if (n[ii] != 0) Arc2D.PIE else Arc2D.OPEN
                    shape(list, n[ii + 1], Arc2D.Float(f[fi], f[fi + 1], f[fi + 2] - f[fi], f[fi + 3] - f[fi + 1], -f[fi + 4], -f[fi + 5], type))
                }
                DrawList.PATH -> shape(list, n[ii + 3], path(list, n[ii], n[ii + 1], n[ii + 2]))
                DrawList.BITMAP -> bitmap(list, list.refs[n[ii]] as Bitmap, n, ii, f, fi)
                DrawList.TEXT -> text(list, n[ii], n[ii + 1], n[ii + 2], f[fi], f[fi + 1])
                DrawList.PAINT -> shape(list, n[ii], everywhere())
                DrawList.COLOR -> {
                    g.paint = java.awt.Color(n[ii], true)
                    g.fill(everywhere())
                }
                else -> error("unknown op $op")
            }
            fi += DrawList.floatsOf(list.ops[k])
            ii += DrawList.intsOf(list.ops[k])
        }
        while (stack.isNotEmpty()) restore()
    }

    private fun everywhere(): Shape = g.transform.createInverse().createTransformedShape(Rectangle2D.Float(-1f, -1f, width + 2f, height + 2f))

    private fun rect(f: FloatArray, i: Int) = Rectangle2D.Float(f[i], f[i + 1], f[i + 2] - f[i], f[i + 3] - f[i + 1])

    private fun save(layer: Layer?) {
        stack += Saved(g.transform, g.clip, layer)
    }

    private fun saveLayer(alpha: Int, composite: Composite?) {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val lg = img.createGraphics()
        lg.transform = g.transform
        lg.clip = g.clip
        save(Layer(img, g, alpha, composite))
        g = lg
    }

    private fun restore() {
        if (stack.isEmpty()) return
        val s = stack.removeAt(stack.size - 1)
        val layer = s.layer
        if (layer != null) {
            g.dispose()
            g = layer.g
            val t = g.transform
            val clip = g.clip
            g.transform = AffineTransform()
            g.clip = null
            g.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, layer.alpha / 255f)
            g.drawImage(layer.image, 0, 0, null)
            g.composite = AlphaComposite.SrcOver
            g.transform = t
            g.clip = clip
        }
        g.transform = s.transform
        g.clip = s.clip
    }

    private fun paintRow(list: DrawList, row: Int) = row * DrawList.PI_STRIDE

    private fun tri(list: DrawList, row: Int, shift: Int, default: Boolean): Boolean =
        when ((list.paintInts[paintRow(list, row) + DrawList.PI_TRI_FLAGS] shr shift) and 3) {
            1 -> false
            2 -> true
            else -> default
        }

    private fun aa(list: DrawList, row: Int): Boolean {
        val flags = list.paintInts[paintRow(list, row) + DrawList.PI_CTOR_FLAGS]
        return tri(list, row, Paint.AA_SHIFT, flags and Paint.ANTI_ALIAS_FLAG != 0)
    }

    /** Sets [g] up for paint [row]: colour or gradient, anti-aliasing, blend mode. */
    private fun use(list: DrawList, row: Int) {
        val a = paintRow(list, row)
        val pi = list.paintInts
        val pf = list.paintFloats
        val b = row * DrawList.PF_STRIDE
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, if (aa(list, row)) RenderingHints.VALUE_ANTIALIAS_ON else RenderingHints.VALUE_ANTIALIAS_OFF)
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
        val color = pi[a + DrawList.PI_COLOR]
        val shaderRef = pi[a + DrawList.PI_SHADER]
        g.paint = if (shaderRef < 0) java.awt.Color(color, true) else gradient(list.refs[shaderRef] as Shader, pf, b, Color.alpha(color))
        val xf = pi[a + DrawList.PI_XFERMODE]
        g.composite = if (xf >= 0 && (list.refs[xf] as PorterDuffXfermode).mode == PorterDuff.Mode.DST_OUT) AlphaComposite.DstOut else AlphaComposite.SrcOver
    }

    private fun gradient(s: Shader, pf: FloatArray, b: Int, alpha: Int): java.awt.Paint {
        val m = FloatArray(9) { pf[b + DrawList.PF_SHADER_MATRIX + it] }
        val t = AffineTransform(m[0].toDouble(), m[3].toDouble(), m[1].toDouble(), m[4].toDouble(), m[2].toDouble(), m[5].toDouble())
        fun colors(cs: IntArray) = Array(cs.size) {
            val c = cs[it]
            java.awt.Color(Color.red(c), Color.green(c), Color.blue(c), Color.alpha(c) * alpha / 255)
        }
        fun fractions(n: Int, pos: FloatArray?): FloatArray {
            val out = pos?.copyOf() ?: FloatArray(n) { it / (n - 1f) }
            // Java2D wants them strictly increasing.
            for (i in 1 until out.size) if (out[i] <= out[i - 1]) out[i] = Math.nextUp(out[i - 1])
            return out
        }
        return when (s) {
            is LinearGradient -> {
                val p0 = Point2D.Float(s.x0, s.y0)
                val p1 = if (s.x0 == s.x1 && s.y0 == s.y1) Point2D.Float(s.x1, s.y1 + 0.001f) else Point2D.Float(s.x1, s.y1)
                LinearGradientPaint(p0, p1, fractions(s.colors.size, s.positions), colors(s.colors), cycle(s.tile), MultipleGradientPaint.ColorSpaceType.SRGB, t)
            }
            is RadialGradient -> {
                val c = Point2D.Float(s.cx, s.cy)
                RadialGradientPaint(c, s.radius, c, fractions(s.colors.size, s.positions), colors(s.colors), cycle(s.tile), MultipleGradientPaint.ColorSpaceType.SRGB, t)
            }
            else -> error("unknown shader $s")
        }
    }

    private fun cycle(t: Shader.TileMode) = when (t) {
        Shader.TileMode.CLAMP -> MultipleGradientPaint.CycleMethod.NO_CYCLE
        Shader.TileMode.REPEAT -> MultipleGradientPaint.CycleMethod.REPEAT
        Shader.TileMode.MIRROR -> MultipleGradientPaint.CycleMethod.REFLECT
    }

    private fun stroke(list: DrawList, row: Int): BasicStroke {
        val a = paintRow(list, row)
        val b = row * DrawList.PF_STRIDE
        val pi = list.paintInts
        val pf = list.paintFloats
        val width = pf[b + DrawList.PF_STROKE_WIDTH].let { if (it.isNaN()) 0f else it }
        val cap = when (pi[a + DrawList.PI_CAP]) {
            Paint.Cap.ROUND.ordinal -> BasicStroke.CAP_ROUND
            Paint.Cap.SQUARE.ordinal -> BasicStroke.CAP_SQUARE
            else -> BasicStroke.CAP_BUTT
        }
        val join = when (pi[a + DrawList.PI_JOIN]) {
            Paint.Join.ROUND.ordinal -> BasicStroke.JOIN_ROUND
            Paint.Join.BEVEL.ordinal -> BasicStroke.JOIN_BEVEL
            else -> BasicStroke.JOIN_MITER
        }
        val miter = pf[b + DrawList.PF_STROKE_MITER].let { if (it.isNaN()) 4f else it }.coerceAtLeast(1f)
        val pe = pi[a + DrawList.PI_PATH_EFFECT]
        val dash = if (pe >= 0) list.refs[pe] as DashPathEffect else null
        return if (dash != null) BasicStroke(maxOf(width, 1f), cap, join, miter, dash.intervals, dash.phase)
        else BasicStroke(if (width == 0f) 1f else width, cap, join, miter)
    }

    private fun style(list: DrawList, row: Int): Int = list.paintInts[paintRow(list, row) + DrawList.PI_STYLE].let { if (it < 0) 0 else it }

    private fun shape(list: DrawList, row: Int, s: Shape) {
        use(list, row)
        val st = style(list, row)
        if (st == Paint.Style.FILL.ordinal || st == Paint.Style.FILL_AND_STROKE.ordinal) g.fill(s)
        if (st == Paint.Style.STROKE.ordinal || st == Paint.Style.FILL_AND_STROKE.ordinal) {
            g.stroke = stroke(list, row)
            g.draw(s)
        }
    }

    private fun line(list: DrawList, row: Int, s: Line2D) {
        use(list, row)
        g.stroke = stroke(list, row)
        g.draw(s)
    }

    private fun path(list: DrawList, first: Int, count: Int, firstPoint: Int): Shape {
        val v = list.pathVerbs
        val p = list.pathPoints
        var i = firstPoint
        val stack = ArrayList<Path2D.Float>()
        var cur = Path2D.Float(Path2D.WIND_NON_ZERO)
        for (k in first until first + count) {
            when (v[k]) {
                DrawList.PATH_MOVE -> { cur.moveTo(p[i], p[i + 1]); i += 2 }
                DrawList.PATH_LINE -> { cur.lineTo(p[i], p[i + 1]); i += 2 }
                DrawList.PATH_CLOSE -> cur.closePath()
                DrawList.PATH_CIRCLE -> { cur.append(Ellipse2D.Float(p[i] - p[i + 2], p[i + 1] - p[i + 2], 2 * p[i + 2], 2 * p[i + 2]), false); i += 4 }
                DrawList.PATH_OVAL -> { cur.append(Ellipse2D.Float(p[i], p[i + 1], p[i + 2] - p[i], p[i + 3] - p[i + 1]), false); i += 5 }
                DrawList.PATH_ARC -> {
                    cur.append(Arc2D.Float(p[i], p[i + 1], p[i + 2] - p[i], p[i + 3] - p[i + 1], -p[i + 4], -p[i + 5], Arc2D.OPEN), false)
                    i += 6
                }
                DrawList.PATH_RECT -> { cur.append(Rectangle2D.Float(p[i], p[i + 1], p[i + 2] - p[i], p[i + 3] - p[i + 1]), false); i += 5 }
                DrawList.PATH_OP_BEGIN -> {
                    stack += cur
                    cur = Path2D.Float(Path2D.WIND_NON_ZERO)
                }
                DrawList.PATH_OP_END -> {
                    val op = Path.Op.entries[p[i++].toInt()]
                    val left = Area(stack.removeAt(stack.size - 1))
                    val right = Area(cur)
                    when (op) {
                        Path.Op.DIFFERENCE -> left.subtract(right)
                        Path.Op.INTERSECT -> left.intersect(right)
                        Path.Op.UNION -> left.add(right)
                        Path.Op.XOR -> left.exclusiveOr(right)
                        Path.Op.REVERSE_DIFFERENCE -> { right.subtract(left); left.reset(); left.add(right) }
                    }
                    cur = Path2D.Float(left)
                }
            }
        }
        return cur
    }

    private fun bitmap(list: DrawList, b: Bitmap, n: IntArray, ii: Int, f: FloatArray, fi: Int) {
        val row = n[ii + 6]
        var img = picture(b)
        var alpha = 255
        var smooth = true
        if (row >= 0) {
            val a = paintRow(list, row)
            alpha = Color.alpha(list.paintInts[a + DrawList.PI_COLOR])
            smooth = tri(list, row, Paint.FILTER_SHIFT, list.paintInts[a + DrawList.PI_CTOR_FLAGS] and Paint.FILTER_BITMAP_FLAG != 0 || true)
            val cf = list.paintInts[a + DrawList.PI_COLOR_FILTER]
            if (cf >= 0) img = tint(b, list.refs[cf] as ColorFilter)
            use(list, row)
        } else {
            g.composite = AlphaComposite.SrcOver
        }
        g.setRenderingHint(
            RenderingHints.KEY_INTERPOLATION,
            if (smooth) RenderingHints.VALUE_INTERPOLATION_BILINEAR else RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR,
        )
        val sx0: Int
        val sy0: Int
        val sx1: Int
        val sy1: Int
        if (n[ii + 1] != 0) {
            sx0 = n[ii + 2]; sy0 = n[ii + 3]; sx1 = n[ii + 4]; sy1 = n[ii + 5]
        } else {
            sx0 = 0; sy0 = 0; sx1 = b.width; sy1 = b.height
        }
        val old = g.composite
        if (alpha < 255) g.composite = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha / 255f)
        // Into the destination rectangle through the transform, as Canvas does (a float rectangle).
        val t = g.transform
        val dx0 = f[fi].toDouble()
        val dy0 = f[fi + 1].toDouble()
        val dw = f[fi + 2] - f[fi].toDouble()
        val dh = f[fi + 3] - f[fi + 1].toDouble()
        g.translate(dx0, dy0)
        g.scale(dw / (sx1 - sx0), dh / (sy1 - sy0))
        g.drawImage(img, 0, 0, sx1 - sx0, sy1 - sy0, sx0, sy0, sx1, sy1, null)
        g.transform = t
        g.composite = old
    }

    /** [b] as a Java image (a region's pixels copied out of its sheet). */
    private fun picture(b: Bitmap): BufferedImage = plain.getOrPut(b.id) {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        BufferedImage(b.width, b.height, BufferedImage.TYPE_INT_ARGB).apply { setRGB(0, 0, b.width, b.height, px, 0, b.width) }
    }

    /** [b] through colour filter [cf], as Android tints it. */
    private fun tint(b: Bitmap, cf: ColorFilter): BufferedImage = tinted.getOrPut(b.id to cf) {
        val src = picture(b)
        val out = BufferedImage(b.width, b.height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until b.height) for (x in 0 until b.width) out.setRGB(x, y, filter(src.getRGB(x, y), cf))
        out
    }

    private fun filter(c: Int, cf: ColorFilter): Int {
        val a = Color.alpha(c)
        val r = Color.red(c)
        val gr = Color.green(c)
        val bl = Color.blue(c)
        return when (cf) {
            is PorterDuffColorFilter -> when (cf.mode) {
                PorterDuff.Mode.SRC_IN -> Color.argb(Color.alpha(cf.color) * a / 255, Color.red(cf.color), Color.green(cf.color), Color.blue(cf.color))
                else -> c
            }
            is LightingColorFilter -> Color.argb(
                a,
                (r * Color.red(cf.mul) / 255 + Color.red(cf.add)).coerceAtMost(255),
                (gr * Color.green(cf.mul) / 255 + Color.green(cf.add)).coerceAtMost(255),
                (bl * Color.blue(cf.mul) / 255 + Color.blue(cf.add)).coerceAtMost(255),
            )
            is ColorMatrixColorFilter -> {
                val m = cf.array
                fun ch(i: Int) = (m[i] * r + m[i + 1] * gr + m[i + 2] * bl + m[i + 3] * a + m[i + 4]).toInt().coerceIn(0, 255)
                Color.argb(ch(15), ch(0), ch(5), ch(10))
            }
            else -> c
        }
    }

    /** A box a character, at the fixed measure's advance, from the baseline up 0.7 of the size. */
    private fun text(list: DrawList, start: Int, count: Int, row: Int, x: Float, y: Float) {
        val a = paintRow(list, row)
        val b = row * DrawList.PF_STRIDE
        val size = list.paintFloats[b + DrawList.PF_TEXT_SIZE].let { if (it.isNaN()) Paint.DEFAULT_TEXT_SIZE else it }
        val bold = tri(list, row, Paint.BOLD_SHIFT, list.paintInts[a + DrawList.PI_CTOR_FLAGS] and Paint.FAKE_BOLD_TEXT_FLAG != 0)
        val adv = size * if (bold) 0.6f else 0.55f
        val wide = adv * count
        val left = when (list.paintInts[a + DrawList.PI_ALIGN]) {
            Paint.Align.CENTER.ordinal -> x - wide / 2
            Paint.Align.RIGHT.ordinal -> x - wide
            else -> x
        }
        val outline = Path2D.Float()
        for (k in 0 until count) {
            if (list.chars[start + k] == ' ') continue
            outline.append(Rectangle2D.Float(left + k * adv + adv * 0.1f, y - size * 0.7f, adv * 0.8f, size * 0.7f), false)
        }
        shape(list, row, outline)
    }
}
