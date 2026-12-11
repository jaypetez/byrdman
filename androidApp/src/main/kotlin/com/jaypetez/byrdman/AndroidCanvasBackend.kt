package com.jaypetez.byrdman

import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.ColorFilter
import com.jaypetez.byrdman.draw.ColorMatrixColorFilter
import com.jaypetez.byrdman.draw.DashPathEffect
import com.jaypetez.byrdman.draw.DrawList
import com.jaypetez.byrdman.draw.LightingColorFilter
import com.jaypetez.byrdman.draw.LinearGradient
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.PathEffect
import com.jaypetez.byrdman.draw.PorterDuffColorFilter
import com.jaypetez.byrdman.draw.PorterDuffXfermode
import com.jaypetez.byrdman.draw.RadialGradient
import com.jaypetez.byrdman.draw.Shader

/**
 * Replays a [DrawList] onto an Android [android.graphics.Canvas] (#30): `lockHardwareCanvas()`'s in the
 * game, a bitmap's in tests. Each command becomes the very `Canvas` call the renderer made before the
 * draw list, with a `Paint` in the very same state, so a frame looks exactly as it did.
 *
 * One `android.graphics.Paint` per renderer paint, set again only when that paint changed; one
 * Android shader, filter or bitmap per renderer one, made the first time it is drawn. A frame
 * allocates nothing.
 */
class AndroidCanvasBackend {
    private val src = android.graphics.Rect()
    private val dst = android.graphics.RectF()
    private val matrix = android.graphics.Matrix()
    private val matrixValues = FloatArray(9)
    private val path = android.graphics.Path()

    /** Paths put aside while a boolean op's second shape is built ([DrawList.PATH_OP_BEGIN]). */
    private val pathStack = Array(4) { android.graphics.Path() }

    /** Replays [list] onto [c]. The canvas's save count is the same afterwards. */
    fun replay(list: DrawList, c: android.graphics.Canvas) {
        val base = c.saveCount
        val ops = list.ops
        val f = list.floats
        val n = list.ints
        var fi = 0
        var ii = 0
        for (k in 0 until list.opCount) {
            when (ops[k]) {
                DrawList.SAVE -> c.save()
                DrawList.RESTORE -> c.restore()
                DrawList.RESTORE_TO -> c.restoreToCount(base - 1 + n[ii++])
                DrawList.SAVE_LAYER -> {
                    c.saveLayer(f[fi], f[fi + 1], f[fi + 2], f[fi + 3], paint(list, n[ii]))
                    fi += 4
                    ii += 1
                }
                DrawList.SAVE_LAYER_ALPHA -> {
                    c.saveLayerAlpha(f[fi], f[fi + 1], f[fi + 2], f[fi + 3], n[ii])
                    fi += 4
                    ii += 1
                }
                DrawList.TRANSLATE -> {
                    c.translate(f[fi], f[fi + 1])
                    fi += 2
                }
                DrawList.SCALE -> {
                    c.scale(f[fi], f[fi + 1])
                    fi += 2
                }
                DrawList.SCALE_AT -> {
                    c.scale(f[fi], f[fi + 1], f[fi + 2], f[fi + 3])
                    fi += 4
                }
                DrawList.ROTATE -> c.rotate(f[fi++])
                DrawList.ROTATE_AT -> {
                    c.rotate(f[fi], f[fi + 1], f[fi + 2])
                    fi += 3
                }
                DrawList.CLIP_RECT -> {
                    c.clipRect(f[fi], f[fi + 1], f[fi + 2], f[fi + 3])
                    fi += 4
                }
                DrawList.CLIP_PATH -> {
                    c.clipPath(path(list, n[ii], n[ii + 1], n[ii + 2]))
                    ii += 3
                }
                DrawList.RECT -> {
                    c.drawRect(f[fi], f[fi + 1], f[fi + 2], f[fi + 3], paint(list, n[ii])!!)
                    fi += 4
                    ii += 1
                }
                DrawList.ROUND_RECT -> {
                    c.drawRoundRect(f[fi], f[fi + 1], f[fi + 2], f[fi + 3], f[fi + 4], f[fi + 5], paint(list, n[ii])!!)
                    fi += 6
                    ii += 1
                }
                DrawList.OVAL -> {
                    c.drawOval(f[fi], f[fi + 1], f[fi + 2], f[fi + 3], paint(list, n[ii])!!)
                    fi += 4
                    ii += 1
                }
                DrawList.CIRCLE -> {
                    c.drawCircle(f[fi], f[fi + 1], f[fi + 2], paint(list, n[ii])!!)
                    fi += 3
                    ii += 1
                }
                DrawList.LINE -> {
                    c.drawLine(f[fi], f[fi + 1], f[fi + 2], f[fi + 3], paint(list, n[ii])!!)
                    fi += 4
                    ii += 1
                }
                DrawList.ARC -> {
                    c.drawArc(f[fi], f[fi + 1], f[fi + 2], f[fi + 3], f[fi + 4], f[fi + 5], n[ii] != 0, paint(list, n[ii + 1])!!)
                    fi += 6
                    ii += 2
                }
                DrawList.PATH -> {
                    val p = path(list, n[ii], n[ii + 1], n[ii + 2])
                    c.drawPath(p, paint(list, n[ii + 3])!!)
                    ii += 4
                }
                DrawList.BITMAP -> {
                    val bmp = bitmap(list.refs[n[ii]] as Bitmap)
                    val hasSrc = n[ii + 1] != 0
                    if (hasSrc) src.set(n[ii + 2], n[ii + 3], n[ii + 4], n[ii + 5])
                    dst.set(f[fi], f[fi + 1], f[fi + 2], f[fi + 3])
                    c.drawBitmap(bmp, if (hasSrc) src else null, dst, paint(list, n[ii + 6]))
                    fi += 4
                    ii += 7
                }
                DrawList.TEXT -> {
                    c.drawText(list.chars, n[ii], n[ii + 1], f[fi], f[fi + 1], paint(list, n[ii + 2])!!)
                    fi += 2
                    ii += 3
                }
                DrawList.PAINT -> c.drawPaint(paint(list, n[ii++])!!)
                DrawList.COLOR -> c.drawColor(n[ii++])
                else -> error("unknown op ${ops[k]}")
            }
        }
        c.restoreToCount(base)
    }

    /** The Android path for verbs [first] (and [count] more) and points from [firstPoint] of [list]. */
    private fun path(list: DrawList, first: Int, count: Int, firstPoint: Int): android.graphics.Path {
        val verbs = list.pathVerbs
        val pts = list.pathPoints
        var p = firstPoint
        var depth = 0
        path.rewind()
        var cur = path
        for (k in first until first + count) {
            when (verbs[k]) {
                DrawList.PATH_MOVE -> {
                    cur.moveTo(pts[p], pts[p + 1])
                    p += 2
                }
                DrawList.PATH_LINE -> {
                    cur.lineTo(pts[p], pts[p + 1])
                    p += 2
                }
                DrawList.PATH_CLOSE -> cur.close()
                DrawList.PATH_CIRCLE -> {
                    cur.addCircle(pts[p], pts[p + 1], pts[p + 2], DIRECTIONS[pts[p + 3].toInt()])
                    p += 4
                }
                DrawList.PATH_OVAL -> {
                    cur.addOval(pts[p], pts[p + 1], pts[p + 2], pts[p + 3], DIRECTIONS[pts[p + 4].toInt()])
                    p += 5
                }
                DrawList.PATH_ARC -> {
                    cur.addArc(pts[p], pts[p + 1], pts[p + 2], pts[p + 3], pts[p + 4], pts[p + 5])
                    p += 6
                }
                DrawList.PATH_RECT -> {
                    cur.addRect(pts[p], pts[p + 1], pts[p + 2], pts[p + 3], DIRECTIONS[pts[p + 4].toInt()])
                    p += 5
                }
                DrawList.PATH_OP_BEGIN -> {
                    // The shape so far waits below; the next shape is built in the next free path.
                    val next = pathStack[depth++]
                    next.rewind()
                    cur = next
                }
                DrawList.PATH_OP_END -> {
                    val op = PATH_OPS[pts[p++].toInt()]
                    val right = cur
                    depth--
                    cur = if (depth == 0) path else pathStack[depth - 1]
                    cur.op(right, op)
                }
            }
        }
        return path
    }

    /** The Android paint for row [row] of [list]'s paint table, set to that row's state (null for -1). */
    private fun paint(list: DrawList, row: Int): android.graphics.Paint? {
        if (row < 0) return null
        val pi = list.paintInts
        val a = row * DrawList.PI_STRIDE
        val owner = list.refs[pi[a + DrawList.PI_PAINT]] as Paint
        val slot = slot(owner)
        val version = pi[a + DrawList.PI_VERSION]
        val shaderVersion = pi[a + DrawList.PI_SHADER_VERSION]
        if (slot.version == version && slot.shaderVersion == shaderVersion) return slot.paint
        slot.version = version
        slot.shaderVersion = shaderVersion
        val ap = slot.paint
        val pf = list.paintFloats
        val b = row * DrawList.PF_STRIDE
        ap.color = pi[a + DrawList.PI_COLOR]
        val tri = pi[a + DrawList.PI_TRI_FLAGS]
        triFlag(tri, Paint.AA_SHIFT)?.let { ap.isAntiAlias = it }
        triFlag(tri, Paint.FILTER_SHIFT)?.let { ap.isFilterBitmap = it }
        triFlag(tri, Paint.BOLD_SHIFT)?.let { ap.isFakeBoldText = it }
        triFlag(tri, Paint.DITHER_SHIFT)?.let { ap.isDither = it }
        val style = pi[a + DrawList.PI_STYLE]
        if (style >= 0) ap.style = STYLES[style]
        val cap = pi[a + DrawList.PI_CAP]
        if (cap >= 0) ap.strokeCap = CAPS[cap]
        val join = pi[a + DrawList.PI_JOIN]
        if (join >= 0) ap.strokeJoin = JOINS[join]
        val align = pi[a + DrawList.PI_ALIGN]
        if (align >= 0) ap.textAlign = ALIGNS[align]
        val sw = pf[b + DrawList.PF_STROKE_WIDTH]
        if (!sw.isNaN()) ap.strokeWidth = sw
        val ts = pf[b + DrawList.PF_TEXT_SIZE]
        if (!ts.isNaN()) ap.textSize = ts
        val miter = pf[b + DrawList.PF_STROKE_MITER]
        if (!miter.isNaN()) ap.strokeMiter = miter
        val shaderRef = pi[a + DrawList.PI_SHADER]
        if (shaderRef < 0) {
            ap.shader = null
        } else {
            val s = shader(list.refs[shaderRef] as Shader)
            for (k in 0 until 9) matrixValues[k] = pf[b + DrawList.PF_SHADER_MATRIX + k]
            matrix.setValues(matrixValues)
            s.setLocalMatrix(matrix)
            ap.shader = s
        }
        val cf = pi[a + DrawList.PI_COLOR_FILTER]
        ap.colorFilter = if (cf < 0) null else colorFilter(list.refs[cf] as ColorFilter)
        val xf = pi[a + DrawList.PI_XFERMODE]
        ap.xfermode = if (xf < 0) null else xfermode(list.refs[xf] as PorterDuffXfermode)
        val pe = pi[a + DrawList.PI_PATH_EFFECT]
        ap.pathEffect = if (pe < 0) null else pathEffect(list.refs[pe] as PathEffect)
        val shadowRadius = pf[b + DrawList.PF_SHADOW_RADIUS]
        if (shadowRadius > 0f) {
            ap.setShadowLayer(shadowRadius, pf[b + DrawList.PF_SHADOW_DX], pf[b + DrawList.PF_SHADOW_DY], pi[a + DrawList.PI_SHADOW_COLOR])
        } else {
            ap.clearShadowLayer()
        }
        return ap
    }

    companion object {
        private val STYLES = android.graphics.Paint.Style.values()
        private val CAPS = android.graphics.Paint.Cap.values()
        private val JOINS = android.graphics.Paint.Join.values()
        private val ALIGNS = android.graphics.Paint.Align.values()
        private val DIRECTIONS = android.graphics.Path.Direction.values()
        private val PATH_OPS = com.jaypetez.byrdman.draw.Path.Op.entries.map { android.graphics.Path.Op.valueOf(it.name) }.toTypedArray()
        private val TILES = Shader.TileMode.entries.map { android.graphics.Shader.TileMode.valueOf(it.name) }.toTypedArray()
        private val MODES = com.jaypetez.byrdman.draw.PorterDuff.Mode.entries.map { android.graphics.PorterDuff.Mode.valueOf(it.name) }.toTypedArray()

        /** An engine paint's Android paints: one to draw with, one to measure with, and the versions they were set to. */
        class Slot(flags: Int) {
            val paint = android.graphics.Paint(flags)
            var version = -1
            var shaderVersion = -1
            val measure: android.graphics.Paint by lazy(LazyThreadSafetyMode.NONE) { android.graphics.Paint(flags) }
            var measureVersion = -1
        }

        fun slot(p: Paint): Slot = (p.platform as Slot?) ?: Slot(p.constructorFlags).also { p.platform = it }

        /** A tri-state flag ([Paint.triFlags]): null when the renderer never set it. */
        private fun triFlag(tri: Int, shift: Int): Boolean? = when ((tri shr shift) and 3) {
            1 -> false
            2 -> true
            else -> null
        }

        fun bitmap(b: Bitmap): android.graphics.Bitmap {
            (b.platform as android.graphics.Bitmap?)?.let { return it }
            check(!b.isRecycled) { "drawing a recycled bitmap" }
            val parent = b.parent
            val made = when {
                parent != null -> android.graphics.Bitmap.createBitmap(bitmap(parent), b.srcX, b.srcY, b.width, b.height)
                else -> android.graphics.Bitmap.createBitmap(requireNotNull(b.ownPixels()) { "a picture with no pixels" }, b.width, b.height, android.graphics.Bitmap.Config.ARGB_8888)
            }
            b.platform = made
            return made
        }

        private fun shader(s: Shader): android.graphics.Shader {
            (s.platform as android.graphics.Shader?)?.let { return it }
            val made = when (s) {
                is LinearGradient ->
                    if (s.twoColor) android.graphics.LinearGradient(s.x0, s.y0, s.x1, s.y1, s.colors[0], s.colors[1], TILES[s.tile.ordinal])
                    else android.graphics.LinearGradient(s.x0, s.y0, s.x1, s.y1, s.colors, s.positions, TILES[s.tile.ordinal])
                is RadialGradient ->
                    if (s.twoColor) android.graphics.RadialGradient(s.cx, s.cy, s.radius, s.colors[0], s.colors[1], TILES[s.tile.ordinal])
                    else android.graphics.RadialGradient(s.cx, s.cy, s.radius, s.colors, s.positions, TILES[s.tile.ordinal])
                else -> error("unknown shader $s")
            }
            s.platform = made
            return made
        }

        private fun colorFilter(f: ColorFilter): android.graphics.ColorFilter {
            (f.platform as android.graphics.ColorFilter?)?.let { return it }
            val made = when (f) {
                is LightingColorFilter -> android.graphics.LightingColorFilter(f.mul, f.add)
                is PorterDuffColorFilter -> android.graphics.PorterDuffColorFilter(f.color, MODES[f.mode.ordinal])
                is ColorMatrixColorFilter -> android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(f.array))
                else -> error("unknown colour filter $f")
            }
            f.platform = made
            return made
        }

        private fun xfermode(x: PorterDuffXfermode): android.graphics.Xfermode {
            (x.platform as android.graphics.Xfermode?)?.let { return it }
            return android.graphics.PorterDuffXfermode(MODES[x.mode.ordinal]).also { x.platform = it }
        }

        private fun pathEffect(e: PathEffect): android.graphics.PathEffect {
            (e.platform as android.graphics.PathEffect?)?.let { return it }
            val made = when (e) {
                is DashPathEffect -> android.graphics.DashPathEffect(e.intervals, e.phase)
                else -> error("unknown path effect $e")
            }
            e.platform = made
            return made
        }
    }
}
