package com.jaypetez.byrdman.draw.gpu

import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.ColorFilter
import com.jaypetez.byrdman.draw.ColorMatrixColorFilter
import com.jaypetez.byrdman.draw.DashPathEffect
import com.jaypetez.byrdman.draw.DrawList
import com.jaypetez.byrdman.draw.LightingColorFilter
import com.jaypetez.byrdman.draw.LinearGradient
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.Path
import com.jaypetez.byrdman.draw.PorterDuff
import com.jaypetez.byrdman.draw.PorterDuffColorFilter
import com.jaypetez.byrdman.draw.PorterDuffXfermode
import com.jaypetez.byrdman.draw.RadialGradient
import com.jaypetez.byrdman.draw.Shader
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Turns a [DrawList] into a [GpuFrame] (#33): every command becomes triangles in target pixels, with
 * the transform, the clip and the paint already applied, so the Metal backend only uploads and draws.
 * It follows the JVM reference backend's (and Android's) meaning of each command: angles clockwise
 * from 3 o'clock, a layer's alpha, SRC_IN and lighting tints as colour matrices, DST_OUT.
 *
 * How each command is drawn:
 * - Sprites: one quad each from the [atlas] page (a picture is uploaded the first frame it is drawn).
 * - Rectangles, round rectangles, ovals, circles and convex paths: a triangle fan.
 * - Other paths (concave, several contours): stencil then cover (the stencil counts the winding, a
 *   box over the shape draws where it is non-zero). A boolean path ([Path.op], the magnet icon): each
 *   operand inverts a stencil bit of its own, and the box draws where the bits make the operation true.
 * - Strokes: a quad a segment, with joins and caps; a see-through one goes through the stencil, so
 *   its overlaps aren't drawn twice.
 * - A clip rectangle is a scissor (a rotated one, and a clip path, set the stencil's clip bit).
 * - A layer is a pass of its own, drawn onto the one under it at its alpha when it is restored.
 *
 * Text (until the pixel font, #31) is a box a character, as the reference backend draws it. A paint's
 * shadow layer is not drawn (nor by the reference). Nothing is allocated per frame once warmed up.
 */
class GpuBuilder(val atlas: GpuAtlas = GpuAtlas()) {
    val frame = GpuFrame()

    private lateinit var list: DrawList

    // The transform: x' = m00 x + m01 y + m02, y' = m10 x + m11 y + m12.
    private var m00 = 1f
    private var m01 = 0f
    private var m02 = 0f
    private var m10 = 0f
    private var m11 = 1f
    private var m12 = 0f

    // The scissor, in target pixels (right and bottom exclusive).
    private var sl = 0
    private var st = 0
    private var sr = 0
    private var sb = 0

    /** A clip path is in force: draws test the stencil's clip bit. */
    private var clipOn = false

    // The save stack.
    private var depth = 0
    private var stackM = FloatArray(6 * 32)
    private var stackS = IntArray(4 * 32)
    private var stackFlags = IntArray(32)
    private var stackAlpha = IntArray(32)

    // The batch being written: its state and its first vertex.
    private var bBlock = -1
    private var bBlend = 0
    private var bPage = -1
    private var bSmooth = 1
    private var bStOp = 0
    private var bStRef = 0
    private var bStRead = 0
    private var bStWrite = 0
    private var bFirst = 0

    // The scissor last sent (-1: none since a pass began).
    private var eL = -1
    private var eT = -1
    private var eR = -1
    private var eB = -1

    // Colour filters given a block this frame.
    private var filterRefs = arrayOfNulls<Any>(16)
    private var filterBlocks = IntArray(16)
    private var filterCount = 0

    private val geo = GpuGeometry()

    /** Commands of kinds it can't draw, seen since it was made (tests check it stays 0). */
    var skipped = 0
        private set

    /** Builds [list]'s frame into [frame]. */
    fun build(list: DrawList) = build(list, 0f, 0f, list.width, list.height)

    /**
     * Builds [list]'s frame into a [width] × [height] target with the list's origin at ([x], [y]): the
     * iOS app's window, with the game's band somewhere in it and the bars drawn round it (GameHost),
     * the list drawn [scale] times its size (a window narrower than the game's minimum, GameHost.bandScale).
     */
    fun build(list: DrawList, x: Float, y: Float, width: Int, height: Int, scale: Float = 1f) {
        this.list = list
        val w = width
        val h = height
        frame.reset(w, h)
        atlas.beginFrame()
        m00 = scale; m01 = 0f; m02 = x; m10 = 0f; m11 = scale; m12 = y
        sl = 0; st = 0; sr = w; sb = h
        clipOn = false
        depth = 0
        bBlock = -1
        bFirst = 0
        eL = -1
        for (i in 0 until filterCount) filterRefs[i] = null
        filterCount = 0
        val f = list.floats
        val n = list.ints
        var fi = 0
        var ii = 0
        for (k in 0 until list.opCount) {
            val op = list.ops[k]
            when (op) {
                DrawList.SAVE -> push(0, 255)
                DrawList.RESTORE -> pop()
                DrawList.RESTORE_TO -> while (depth + 1 > n[ii] && depth > 0) pop()
                DrawList.SAVE_LAYER -> {
                    val row = n[ii]
                    layer(if (row < 0) 255 else Color.alpha(paintInt(row, DrawList.PI_COLOR)))
                }
                DrawList.SAVE_LAYER_ALPHA -> layer(n[ii].coerceIn(0, 255))
                DrawList.TRANSLATE -> translate(f[fi], f[fi + 1])
                DrawList.SCALE -> scale(f[fi], f[fi + 1])
                DrawList.SCALE_AT -> {
                    translate(f[fi + 2], f[fi + 3])
                    scale(f[fi], f[fi + 1])
                    translate(-f[fi + 2], -f[fi + 3])
                }
                DrawList.ROTATE -> rotate(f[fi])
                DrawList.ROTATE_AT -> {
                    translate(f[fi + 1], f[fi + 2])
                    rotate(f[fi])
                    translate(-f[fi + 1], -f[fi + 2])
                }
                DrawList.CLIP_RECT -> clipRect(f[fi], f[fi + 1], f[fi + 2], f[fi + 3])
                DrawList.CLIP_PATH -> {
                    geo.begin()
                    if (geo.path(list, n[ii], n[ii + 1], n[ii + 2], scaleOf())) clipShape()
                }
                DrawList.RECT -> {
                    geo.begin()
                    geo.rect(f[fi], f[fi + 1], f[fi + 2], f[fi + 3])
                    shape(n[ii], convex = true, closedForStroke = true)
                }
                DrawList.ROUND_RECT -> {
                    geo.begin()
                    geo.roundRect(f[fi], f[fi + 1], f[fi + 2], f[fi + 3], f[fi + 4], f[fi + 5], scaleOf())
                    shape(n[ii], convex = true, closedForStroke = true)
                }
                DrawList.OVAL -> {
                    geo.begin()
                    geo.oval(f[fi], f[fi + 1], f[fi + 2], f[fi + 3], scaleOf())
                    shape(n[ii], convex = true, closedForStroke = true)
                }
                DrawList.CIRCLE -> {
                    val r = f[fi + 2]
                    if (r > 0f) {
                        geo.begin()
                        geo.oval(f[fi] - r, f[fi + 1] - r, f[fi] + r, f[fi + 1] + r, scaleOf())
                        shape(n[ii], convex = true, closedForStroke = true)
                    }
                }
                DrawList.LINE -> {
                    geo.begin()
                    geo.moveTo(f[fi], f[fi + 1])
                    geo.lineTo(f[fi + 2], f[fi + 3])
                    stroke(n[ii])
                }
                DrawList.ARC -> {
                    geo.begin()
                    val center = n[ii] != 0
                    val sweep = f[fi + 5]
                    geo.arc(f[fi], f[fi + 1], f[fi + 2], f[fi + 3], f[fi + 4], sweep, center, scaleOf())
                    shape(n[ii + 1], convex = abs(sweep) <= 180f || abs(sweep) >= 360f || !center, closedForStroke = center || abs(sweep) >= 360f)
                }
                DrawList.PATH -> {
                    geo.begin()
                    if (geo.path(list, n[ii], n[ii + 1], n[ii + 2], scaleOf())) shape(n[ii + 3], convex = false, closedForStroke = false)
                }
                DrawList.BITMAP -> bitmap(list.refs[n[ii]] as Bitmap, n, ii, f, fi)
                DrawList.TEXT -> text(n[ii], n[ii + 1], n[ii + 2], f[fi], f[fi + 1])
                DrawList.PAINT -> everywhere(n[ii], 0)
                DrawList.COLOR -> everywhere(-1, n[ii])
                else -> skipped++
            }
            fi += DrawList.floatsOf(op)
            ii += DrawList.intsOf(op)
        }
        while (depth > 0) pop()
        flush()
    }

    // ------------------------------------------------------------------ the transform

    private fun translate(dx: Float, dy: Float) {
        m02 += m00 * dx + m01 * dy
        m12 += m10 * dx + m11 * dy
    }

    private fun scale(sx: Float, sy: Float) {
        m00 *= sx
        m10 *= sx
        m01 *= sy
        m11 *= sy
    }

    private fun rotate(degrees: Float) {
        val r = degrees * (kotlin.math.PI.toFloat() / 180f)
        val c = cos(r)
        val s = sin(r)
        val a = m00 * c + m01 * s
        val b = -m00 * s + m01 * c
        val d = m10 * c + m11 * s
        val e = -m10 * s + m11 * c
        m00 = a
        m01 = b
        m10 = d
        m11 = e
    }

    /** How much the transform scales lengths (the larger axis): curves are cut finer the bigger they are drawn. */
    private fun scaleOf(): Float = sqrt(max(m00 * m00 + m10 * m10, m01 * m01 + m11 * m11))

    private fun tx(x: Float, y: Float): Float = m00 * x + m01 * y + m02
    private fun ty(x: Float, y: Float): Float = m10 * x + m11 * y + m12

    // ------------------------------------------------------------------ save, restore, layers, clips

    private fun push(flags: Int, alpha: Int) {
        if (depth == stackFlags.size) {
            val n = depth * 2
            stackM = stackM.copyOf(n * 6)
            stackS = stackS.copyOf(n * 4)
            stackFlags = stackFlags.copyOf(n)
            stackAlpha = stackAlpha.copyOf(n)
        }
        val a = depth * 6
        stackM[a] = m00; stackM[a + 1] = m01; stackM[a + 2] = m02
        stackM[a + 3] = m10; stackM[a + 4] = m11; stackM[a + 5] = m12
        val s = depth * 4
        stackS[s] = sl; stackS[s + 1] = st; stackS[s + 2] = sr; stackS[s + 3] = sb
        stackFlags[depth] = flags or (if (clipOn) F_CLIP_BEFORE else 0)
        stackAlpha[depth] = alpha
        depth++
    }

    private fun pop() {
        if (depth == 0) return
        depth--
        val flags = stackFlags[depth]
        if (flags and F_SET_CLIP != 0) {
            // The clip bit off everywhere: the clip ends here (a nested clip ends the outer one too).
            stencilPass(GpuFrame.ST_CLEAR, 0, 0, GpuFrame.CLIP_BIT, 0f, 0f, frame.width.toFloat(), frame.height.toFloat(), wholeTarget = true)
            clipOn = false
        } else {
            clipOn = flags and F_CLIP_BEFORE != 0 && clipOn
        }
        if (flags and F_LAYER != 0) {
            flush()
            frame.cmd(GpuFrame.LAYER_END)
            frame.cmd(stackAlpha[depth])
            eL = -1
            // The layer's own stencil is gone; the clip under it was the parent's.
            clipOn = flags and F_CLIP_BEFORE != 0
        }
        val a = depth * 6
        m00 = stackM[a]; m01 = stackM[a + 1]; m02 = stackM[a + 2]
        m10 = stackM[a + 3]; m11 = stackM[a + 4]; m12 = stackM[a + 5]
        val s = depth * 4
        sl = stackS[s]; st = stackS[s + 1]; sr = stackS[s + 2]; sb = stackS[s + 3]
    }

    private fun layer(alpha: Int) {
        push(F_LAYER, alpha)
        flush()
        frame.cmd(GpuFrame.LAYER_BEGIN)
        eL = -1
        // A new layer's stencil is clear: a clip path in force under it doesn't reach into it. Nothing
        // draws that today; counted as skipped, so a test fails the day something does.
        if (clipOn) skipped++
        clipOn = false
    }

    private fun clipRect(l: Float, t: Float, r: Float, b: Float) {
        if (m01 == 0f && m10 == 0f) {
            val x0 = tx(l, t)
            val y0 = ty(l, t)
            val x1 = tx(r, b)
            val y1 = ty(r, b)
            // A pixel is inside when its centre is.
            intersectScissor(
                ceil(min(x0, x1) - 0.5f).toInt(), ceil(min(y0, y1) - 0.5f).toInt(),
                ceil(max(x0, x1) - 0.5f).toInt(), ceil(max(y0, y1) - 0.5f).toInt(),
            )
            return
        }
        geo.begin()
        geo.rect(l, t, r, b)
        clipShape()
    }

    private fun intersectScissor(l: Int, t: Int, r: Int, b: Int) {
        sl = max(sl, l)
        st = max(st, t)
        sr = min(sr, r)
        sb = min(sb, b)
    }

    /** The shape in [geo] becomes the clip: its winding into the low bits, then the clip bit set where it isn't zero. */
    private fun clipShape() {
        transformShape()
        val x0 = geo.minX
        val y0 = geo.minY
        val x1 = geo.maxX
        val y1 = geo.maxY
        if (depth > 0) stackFlags[depth - 1] = stackFlags[depth - 1] or F_SET_CLIP
        windingFans()
        if (clipOn) {
            // A clip inside a clip: the clip bit stays only where the new shape is, but it ends with the
            // inner one (the outer is lost at its restore). Nothing draws that today; counted as skipped,
            // so a test fails the day something does.
            skipped++
            stencilPass(GpuFrame.ST_CLIP_AND, 0, GpuFrame.LOW_BITS, GpuFrame.CLIP_BIT, 0f, 0f, frame.width.toFloat(), frame.height.toFloat(), wholeTarget = true)
        } else {
            stencilPass(GpuFrame.ST_CLIP_SET, 0, GpuFrame.LOW_BITS, GpuFrame.CLIP_BIT, x0, y0, x1, y1, wholeTarget = false)
        }
        stencilPass(GpuFrame.ST_CLEAR, 0, 0, GpuFrame.LOW_BITS, x0, y0, x1, y1, wholeTarget = false)
        clipOn = true
        // Nothing is drawn outside its box either.
        intersectScissor(floor(x0).toInt(), floor(y0).toInt(), ceil(x1).toInt(), ceil(y1).toInt())
    }

    // ------------------------------------------------------------------ batches

    private fun scissorEmpty(): Boolean = sl >= sr || st >= sb

    /** Starts (or continues) a batch with this state; false when the scissor leaves nothing to draw. */
    private fun use(block: Int, blend: Int, page: Int, smooth: Int, stOp: Int, stRef: Int, stRead: Int, stWrite: Int): Boolean {
        if (scissorEmpty()) return false
        val w = frame.width
        val h = frame.height
        val l = sl.coerceIn(0, w)
        val t = st.coerceIn(0, h)
        val r = sr.coerceIn(0, w)
        val b = sb.coerceIn(0, h)
        if (l >= r || t >= b) return false
        val scissorStale = l != eL || t != eT || r != eR || b != eB
        if (scissorStale || block != bBlock || blend != bBlend || page != bPage || smooth != bSmooth ||
            stOp != bStOp || stRef != bStRef || stRead != bStRead || stWrite != bStWrite
        ) {
            flush()
            if (scissorStale) {
                frame.cmd(GpuFrame.SCISSOR)
                frame.cmd(l)
                frame.cmd(t)
                frame.cmd(r - l)
                frame.cmd(b - t)
                eL = l; eT = t; eR = r; eB = b
            }
            bBlock = block
            bBlend = blend
            bPage = page
            bSmooth = smooth
            bStOp = stOp
            bStRef = stRef
            bStRead = stRead
            bStWrite = stWrite
            bFirst = frame.vertexCount
        }
        return true
    }

    /** Ends the batch being written: a draw of its vertices, if it has any. */
    private fun flush() {
        val count = frame.vertexCount - bFirst
        if (count > 0 && bBlock >= 0) {
            val c = frame
            c.cmd(GpuFrame.DRAW)
            c.cmd(bBlock)
            c.cmd(bBlend)
            c.cmd(bPage)
            c.cmd(bSmooth)
            c.cmd(bFirst)
            c.cmd(count)
            c.cmd(bStOp)
            c.cmd(bStRef)
            c.cmd(bStRead)
            c.cmd(bStWrite)
        }
        bFirst = frame.vertexCount
    }

    /** A plain draw's stencil state: none, or the clip bit's test. */
    private fun useColor(block: Int, blend: Int, page: Int = -1, smooth: Int = 1): Boolean =
        if (clipOn) use(block, blend, page, smooth, GpuFrame.ST_EQUAL, GpuFrame.CLIP_BIT, GpuFrame.CLIP_BIT, 0)
        else use(block, blend, page, smooth, GpuFrame.ST_OFF, 0, 0, 0)

    /** A box (target pixels) drawn into the stencil only, with [op]. */
    private fun stencilPass(op: Int, ref: Int, read: Int, write: Int, x0: Float, y0: Float, x1: Float, y1: Float, wholeTarget: Boolean) {
        if (wholeTarget) {
            // Past the scissor too: a pass that clears must reach every pixel the shape could have set.
            val ol = sl; val ot = st; val or = sr; val ob = sb
            sl = 0; st = 0; sr = frame.width; sb = frame.height
            if (use(0, GpuFrame.BLEND_NONE, -1, 1, op, ref, read, write)) box(x0, y0, x1, y1, 0f, 0f, 0f, 0f)
            sl = ol; st = ot; sr = or; sb = ob
        } else if (use(0, GpuFrame.BLEND_NONE, -1, 1, op, ref, read, write)) {
            box(x0, y0, x1, y1, 0f, 0f, 0f, 0f)
        }
    }

    // ------------------------------------------------------------------ paint

    private fun paintInt(row: Int, field: Int): Int = list.paintInts[row * DrawList.PI_STRIDE + field]
    private fun paintFloat(row: Int, field: Int): Float = list.paintFloats[row * DrawList.PF_STRIDE + field]

    private fun tri(row: Int, shift: Int, default: Boolean): Boolean = when ((paintInt(row, DrawList.PI_TRI_FLAGS) shr shift) and 3) {
        1 -> false
        2 -> true
        else -> default
    }

    private fun blendOf(row: Int): Int {
        if (row < 0) return GpuFrame.BLEND_SRC_OVER
        val xf = paintInt(row, DrawList.PI_XFERMODE)
        if (xf < 0) return GpuFrame.BLEND_SRC_OVER
        return if ((list.refs[xf] as PorterDuffXfermode).mode == PorterDuff.Mode.DST_OUT) GpuFrame.BLEND_DST_OUT else GpuFrame.BLEND_SRC_OVER
    }

    private fun styleOf(row: Int): Int = paintInt(row, DrawList.PI_STYLE).let { if (it < 0) Paint.Style.FILL.ordinal else it }

    // The colour a solid draw writes (premultiplied), set by [solid].
    private var cr = 0f
    private var cg = 0f
    private var cb = 0f
    private var ca = 0f

    private fun solid(argb: Int) {
        val a = (argb ushr 24) / 255f
        ca = a
        cr = ((argb shr 16) and 0xFF) / 255f * a
        cg = ((argb shr 8) and 0xFF) / 255f * a
        cb = (argb and 0xFF) / 255f * a
    }

    /** The block for [row]'s fill (a gradient's own block, or the solid one) and sets the vertex colour. */
    private fun fillBlock(row: Int): Int {
        val color = paintInt(row, DrawList.PI_COLOR)
        val sh = paintInt(row, DrawList.PI_SHADER)
        if (sh < 0) {
            solid(color)
            return 0
        }
        cr = 1f; cg = 1f; cb = 1f; ca = 1f
        return gradientBlock(list.refs[sh] as Shader, row, Color.alpha(color))
    }

    private fun gradientBlock(s: Shader, row: Int, alpha: Int): Int {
        val fr = frame
        val b = fr.newBlock()
        val p = fr.params
        p[b + GpuFrame.P_KIND] = GpuFrame.KIND_GRADIENT.toFloat()
        val pf = list.paintFloats
        val lm = row * DrawList.PF_STRIDE + DrawList.PF_SHADER_MATRIX
        val l0 = pf[lm]; val l1 = pf[lm + 1]; val l2 = pf[lm + 2]
        val l3 = pf[lm + 3]; val l4 = pf[lm + 4]; val l5 = pf[lm + 5]
        // The whole map from the gradient's own space to target pixels, then its inverse.
        val t00 = m00 * l0 + m01 * l3
        val t01 = m00 * l1 + m01 * l4
        val t02 = m00 * l2 + m01 * l5 + m02
        val t10 = m10 * l0 + m11 * l3
        val t11 = m10 * l1 + m11 * l4
        val t12 = m10 * l2 + m11 * l5 + m12
        val det = t00 * t11 - t01 * t10
        val inv = if (det == 0f) 0f else 1f / det
        val i00 = t11 * inv
        val i01 = -t01 * inv
        val i10 = -t10 * inv
        val i11 = t00 * inv
        p[b + GpuFrame.P_GRAD_INV] = i00
        p[b + GpuFrame.P_GRAD_INV + 1] = i01
        p[b + GpuFrame.P_GRAD_INV + 2] = -(i00 * t02 + i01 * t12)
        p[b + GpuFrame.P_GRAD_INV + 3] = i10
        p[b + GpuFrame.P_GRAD_INV + 4] = i11
        p[b + GpuFrame.P_GRAD_INV + 5] = -(i10 * t02 + i11 * t12)
        val colors: IntArray
        val positions: FloatArray?
        val tile: Shader.TileMode
        when (s) {
            is LinearGradient -> {
                p[b + GpuFrame.P_GRAD_TYPE] = 1f
                p[b + GpuFrame.P_GRAD_GEOM] = s.x0
                p[b + GpuFrame.P_GRAD_GEOM + 1] = s.y0
                p[b + GpuFrame.P_GRAD_GEOM + 2] = s.x1
                p[b + GpuFrame.P_GRAD_GEOM + 3] = s.y1
                colors = s.colors; positions = s.positions; tile = s.tile
            }
            is RadialGradient -> {
                p[b + GpuFrame.P_GRAD_TYPE] = 2f
                p[b + GpuFrame.P_GRAD_GEOM] = s.cx
                p[b + GpuFrame.P_GRAD_GEOM + 1] = s.cy
                p[b + GpuFrame.P_GRAD_GEOM + 2] = s.radius
                colors = s.colors; positions = s.positions; tile = s.tile
            }
            else -> {
                skipped++
                return 0
            }
        }
        p[b + GpuFrame.P_GRAD_TILE] = tile.ordinal.toFloat()
        // More stops than a block holds are cut (none in use has more than 3): counted, so a test sees it.
        if (colors.size > GpuFrame.MAX_STOPS) skipped++
        val n = min(colors.size, GpuFrame.MAX_STOPS)
        p[b + GpuFrame.P_GRAD_STOPS] = n.toFloat()
        var last = -1f
        for (k in 0 until n) {
            var pos = if (positions != null) positions[k] else if (n == 1) 0f else k / (n - 1f)
            if (pos < last) pos = last
            last = pos
            p[b + GpuFrame.P_GRAD_POS + k] = pos
            val c = colors[k]
            val at = b + GpuFrame.P_GRAD_COLORS + k * 4
            p[at] = ((c shr 16) and 0xFF) / 255f
            p[at + 1] = ((c shr 8) and 0xFF) / 255f
            p[at + 2] = (c and 0xFF) / 255f
            p[at + 3] = (c ushr 24) / 255f * (alpha / 255f)
        }
        return b
    }

    /** The block for a sprite through [cf] (made once a frame per filter). */
    private fun filterBlock(cf: ColorFilter): Int {
        for (i in 0 until filterCount) if (filterRefs[i] === cf) return filterBlocks[i]
        val fr = frame
        val b = fr.newBlock()
        val p = fr.params
        p[b + GpuFrame.P_KIND] = GpuFrame.KIND_SPRITE.toFloat()
        p[b + GpuFrame.P_HAS_FILTER] = 1f
        val m = b + GpuFrame.P_FILTER
        when (cf) {
            is PorterDuffColorFilter -> if (cf.mode == PorterDuff.Mode.SRC_IN) {
                // Every pixel the filter's colour, its alpha times the sprite's.
                p[m + 4] = Color.red(cf.color).toFloat()
                p[m + 9] = Color.green(cf.color).toFloat()
                p[m + 14] = Color.blue(cf.color).toFloat()
                p[m + 18] = Color.alpha(cf.color) / 255f
            } else {
                identity(p, m)
                skipped++
            }
            is LightingColorFilter -> {
                p[m] = Color.red(cf.mul) / 255f
                p[m + 4] = Color.red(cf.add).toFloat()
                p[m + 6] = Color.green(cf.mul) / 255f
                p[m + 9] = Color.green(cf.add).toFloat()
                p[m + 12] = Color.blue(cf.mul) / 255f
                p[m + 14] = Color.blue(cf.add).toFloat()
                p[m + 18] = 1f
            }
            is ColorMatrixColorFilter -> for (k in 0 until 20) p[m + k] = cf.array[k]
            else -> {
                identity(p, m)
                skipped++
            }
        }
        if (filterCount == filterRefs.size) {
            filterRefs = filterRefs.copyOf(filterCount * 2)
            filterBlocks = filterBlocks.copyOf(filterCount * 2)
        }
        filterRefs[filterCount] = cf
        filterBlocks[filterCount] = b
        filterCount++
        return b
    }

    private fun identity(p: FloatArray, m: Int) {
        p[m] = 1f
        p[m + 6] = 1f
        p[m + 12] = 1f
        p[m + 18] = 1f
    }

    // ------------------------------------------------------------------ drawing

    /** The shape in [geo] (local coordinates) with paint [row]: filled, stroked or both, as its style says. */
    private fun shape(row: Int, convex: Boolean, closedForStroke: Boolean) {
        if (row < 0) return
        val style = styleOf(row)
        if (style == Paint.Style.FILL.ordinal || style == Paint.Style.FILL_AND_STROKE.ordinal) fill(row, convex)
        if (style == Paint.Style.STROKE.ordinal || style == Paint.Style.FILL_AND_STROKE.ordinal) {
            if (closedForStroke) geo.closeAll()
            stroke(row)
        }
    }

    private fun transformShape() {
        geo.transform(m00, m01, m02, m10, m11, m12)
    }

    private fun fill(row: Int, convex: Boolean) {
        if (geo.pointCount == 0) return
        transformShape()
        val block = fillBlock(row)
        val blend = blendOf(row)
        if (geo.hasBoolean) {
            booleanFill(block, blend)
            return
        }
        if (geo.contourCount == 1 && (convex || geo.isConvex(0))) {
            if (useColor(block, blend)) fan(0)
            return
        }
        if (geo.allDisjointConvex) {
            if (useColor(block, blend)) for (c in 0 until geo.contourCount) fan(c)
            return
        }
        windingFans()
        cover(block, blend, geo.minX, geo.minY, geo.maxX, geo.maxY)
    }

    /** Every contour's fan into the stencil's low bits, counting the winding. */
    private fun windingFans() {
        if (!use(0, GpuFrame.BLEND_NONE, -1, 1, GpuFrame.ST_WINDING, 0, 0, GpuFrame.LOW_BITS)) return
        for (c in 0 until geo.contourCount) fan(c)
    }

    /** A box drawn where the stencil's low bits aren't zero (inside the clip), zeroing them. */
    private fun cover(block: Int, blend: Int, x0: Float, y0: Float, x1: Float, y1: Float) {
        val ok = if (clipOn) use(block, blend, -1, 1, GpuFrame.ST_COVER, GpuFrame.CLIP_BIT, 0xFF, GpuFrame.LOW_BITS)
        else use(block, blend, -1, 1, GpuFrame.ST_COVER, 0, GpuFrame.LOW_BITS, GpuFrame.LOW_BITS)
        if (ok) box(x0, y0, x1, y1, cr, cg, cb, ca)
    }

    /** A boolean path ([Path.op]): each operand inverts a bit; the box draws for every bit pattern the operation holds for. */
    private fun booleanFill(block: Int, blend: Int) {
        val leaves = geo.leafCount
        if (leaves == 0 || leaves > 6) {
            skipped++
            return
        }
        for (leaf in 0 until leaves) {
            if (!use(0, GpuFrame.BLEND_NONE, -1, 1, GpuFrame.ST_INVERT, 0, 0, 1 shl leaf)) return
            for (c in 0 until geo.contourCount) if (geo.leafOf(c) == leaf) fan(c)
        }
        val mask = (1 shl leaves) - 1
        for (pattern in 1..mask) {
            if (!geo.holds(pattern)) continue
            val ok = if (clipOn) use(block, blend, -1, 1, GpuFrame.ST_EQUAL, pattern or GpuFrame.CLIP_BIT, mask or GpuFrame.CLIP_BIT, 0)
            else use(block, blend, -1, 1, GpuFrame.ST_EQUAL, pattern, mask, 0)
            if (ok) box(geo.minX, geo.minY, geo.maxX, geo.maxY, cr, cg, cb, ca)
        }
        stencilPass(GpuFrame.ST_CLEAR, 0, 0, mask, geo.minX, geo.minY, geo.maxX, geo.maxY, wholeTarget = false)
    }

    /** The outline of the contours in [geo] with paint [row]'s stroke. */
    private fun stroke(row: Int) {
        if (row < 0 || geo.pointCount == 0) return
        val width = paintFloat(row, DrawList.PF_STROKE_WIDTH).let { if (it.isNaN()) 0f else it }
        val s = scaleOf()
        // Width 0 is a hairline: one target pixel whatever the transform (as Android draws it).
        val hw = if (width <= 0f) (if (s > 0f) 0.5f / s else 0.5f) else width / 2f
        val cap = paintInt(row, DrawList.PI_CAP).let { if (it < 0) 0 else it }
        val join = paintInt(row, DrawList.PI_JOIN).let { if (it < 0) 0 else it }
        val miter = paintFloat(row, DrawList.PF_STROKE_MITER).let { if (it.isNaN()) 4f else it }.coerceAtLeast(1f)
        val pe = paintInt(row, DrawList.PI_PATH_EFFECT)
        val dash = if (pe >= 0) list.refs[pe] as? DashPathEffect else null
        geo.stroke(hw, cap, join, miter, s, dash?.intervals, dash?.phase ?: 0f)
        if (geo.strokeFloats == 0) return
        geo.transformStroke(m00, m01, m02, m10, m11, m12)
        val block = fillBlock(row)
        val blend = blendOf(row)
        val opaque = block == 0 && ca >= 1f && blend == GpuFrame.BLEND_SRC_OVER
        if (opaque) {
            if (useColor(block, blend)) strokeTriangles()
            return
        }
        // Overlapping quads and joins would draw a see-through stroke twice: mark them, then cover once.
        if (!use(0, GpuFrame.BLEND_NONE, -1, 1, GpuFrame.ST_SET, 1, 0, GpuFrame.LOW_BITS)) return
        strokeTriangles()
        cover(block, blend, geo.strokeMinX, geo.strokeMinY, geo.strokeMaxX, geo.strokeMaxY)
    }

    private fun strokeTriangles() {
        val t = geo.strokeOut
        val n = geo.strokeFloats
        frame.ensureVerts(n / 2)
        var i = 0
        while (i < n) {
            frame.vertex(t[i], t[i + 1], 0f, 0f, cr, cg, cb, ca)
            i += 2
        }
    }

    /** Contour [c] (already in target pixels) as a triangle fan. */
    private fun fan(c: Int) {
        val d = geo.dev
        val start = geo.contourStart(c)
        val count = geo.contourSize(c)
        if (count < 3) return
        frame.ensureVerts((count - 2) * 3)
        val x0 = d[start * 2]
        val y0 = d[start * 2 + 1]
        for (k in 1 until count - 1) {
            val a = (start + k) * 2
            frame.vertex(x0, y0, 0f, 0f, cr, cg, cb, ca)
            frame.vertex(d[a], d[a + 1], 0f, 0f, cr, cg, cb, ca)
            frame.vertex(d[a + 2], d[a + 3], 0f, 0f, cr, cg, cb, ca)
        }
    }

    /** An axis-aligned box in target pixels. */
    private fun box(x0: Float, y0: Float, x1: Float, y1: Float, r: Float, g: Float, b: Float, a: Float) {
        frame.ensureVerts(6)
        frame.vertex(x0, y0, 0f, 0f, r, g, b, a)
        frame.vertex(x1, y0, 0f, 0f, r, g, b, a)
        frame.vertex(x1, y1, 0f, 0f, r, g, b, a)
        frame.vertex(x0, y0, 0f, 0f, r, g, b, a)
        frame.vertex(x1, y1, 0f, 0f, r, g, b, a)
        frame.vertex(x0, y1, 0f, 0f, r, g, b, a)
    }

    /** drawPaint ([row] ≥ 0) or drawColor ([argb]): the whole clip. */
    private fun everywhere(row: Int, argb: Int) {
        val block: Int
        val blend: Int
        if (row >= 0) {
            block = fillBlock(row)
            blend = blendOf(row)
        } else {
            solid(argb)
            block = 0
            blend = GpuFrame.BLEND_SRC_OVER
        }
        if (useColor(block, blend)) box(0f, 0f, frame.width.toFloat(), frame.height.toFloat(), cr, cg, cb, ca)
    }

    private fun bitmap(b: Bitmap, n: IntArray, ii: Int, f: FloatArray, fi: Int) {
        val row = n[ii + 6]
        var alpha = 1f
        var smooth = 1
        var block = GpuFrame.BLOCK_SPRITE
        var blend = GpuFrame.BLEND_SRC_OVER
        if (row >= 0) {
            alpha = Color.alpha(paintInt(row, DrawList.PI_COLOR)) / 255f
            // Android paints filter bitmaps unless told not to (FILTER_BITMAP_FLAG is a default flag).
            smooth = if (tri(row, Paint.FILTER_SHIFT, true)) 1 else 0
            val cf = paintInt(row, DrawList.PI_COLOR_FILTER)
            if (cf >= 0) block = filterBlock(list.refs[cf] as ColorFilter)
            blend = blendOf(row)
        }
        if (alpha <= 0f) return
        val e = atlas.locate(b)
        val sx0: Int
        val sy0: Int
        val sx1: Int
        val sy1: Int
        if (n[ii + 1] != 0) {
            sx0 = n[ii + 2]; sy0 = n[ii + 3]; sx1 = n[ii + 4]; sy1 = n[ii + 5]
        } else {
            sx0 = 0; sy0 = 0; sx1 = b.width; sy1 = b.height
        }
        val pw = atlas.pageWidth(e.page).toFloat()
        val ph = atlas.pageHeight(e.page).toFloat()
        val ox = e.x + b.rootX
        val oy = e.y + b.rootY
        val u0 = (ox + sx0) / pw
        val v0 = (oy + sy0) / ph
        val u1 = (ox + sx1) / pw
        val v1 = (oy + sy1) / ph
        if (!useColor(block, blend, e.page, smooth)) return
        val l = f[fi]
        val t = f[fi + 1]
        val r = f[fi + 2]
        val bo = f[fi + 3]
        val ax = tx(l, t); val ay = ty(l, t)
        val bx = tx(r, t); val by = ty(r, t)
        val cx = tx(r, bo); val cy = ty(r, bo)
        val dx = tx(l, bo); val dy = ty(l, bo)
        frame.ensureVerts(6)
        val fr = frame
        fr.vertex(ax, ay, u0, v0, alpha, alpha, alpha, alpha)
        fr.vertex(bx, by, u1, v0, alpha, alpha, alpha, alpha)
        fr.vertex(cx, cy, u1, v1, alpha, alpha, alpha, alpha)
        fr.vertex(ax, ay, u0, v0, alpha, alpha, alpha, alpha)
        fr.vertex(cx, cy, u1, v1, alpha, alpha, alpha, alpha)
        fr.vertex(dx, dy, u0, v1, alpha, alpha, alpha, alpha)
    }

    /** A box a character, as the reference backend draws text until the pixel font (#31). */
    private fun text(start: Int, count: Int, row: Int, x: Float, y: Float) {
        if (row < 0) return
        val size = paintFloat(row, DrawList.PF_TEXT_SIZE).let { if (it.isNaN()) Paint.DEFAULT_TEXT_SIZE else it }
        val bold = tri(row, Paint.BOLD_SHIFT, paintInt(row, DrawList.PI_CTOR_FLAGS) and Paint.FAKE_BOLD_TEXT_FLAG != 0)
        val adv = size * if (bold) 0.6f else 0.55f
        val wide = adv * count
        val left = when (paintInt(row, DrawList.PI_ALIGN)) {
            Paint.Align.CENTER.ordinal -> x - wide / 2
            Paint.Align.RIGHT.ordinal -> x - wide
            else -> x
        }
        geo.begin()
        val chars = list.chars
        for (k in 0 until count) {
            if (chars[start + k] == ' ') continue
            val l = left + k * adv + adv * 0.1f
            geo.rect(l, y - size * 0.7f, l + adv * 0.8f, y)
        }
        geo.markDisjointConvex()
        shape(row, convex = false, closedForStroke = true)
    }

    private companion object {
        const val F_LAYER = 1
        const val F_SET_CLIP = 2
        const val F_CLIP_BEFORE = 4
    }
}
