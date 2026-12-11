package com.jaypetez.byrdman.draw.gpu

import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A software stand-in for the iOS Metal backend (#33), on the JVM: it executes a [GpuFrame] exactly as
 * `iosApp/Byrdman/Renderer.swift` and `Shaders.metal` do (the same ops, stencil rules, blend modes and
 * fragment kinds), with 4× multisampling at Metal's standard sample positions and one fragment a pixel
 * at its centre. So the tessellation, the stencil passes and the shaders' maths are checked on any
 * machine, against the same golden frames the simulator is compared with.
 */
class GpuSoftware(val width: Int, val height: Int, private val atlas: GpuAtlas) {
    private class Target(w: Int, h: Int) {
        val color = FloatArray(w * h * S * 4)
        val stencil = IntArray(w * h * S)
    }

    private val pages = HashMap<Int, IntArray>()
    private val pageSizes = HashMap<Int, Pair<Int, Int>>()
    private val stack = ArrayList<Target>()
    private var t = Target(width, height)

    private var sl = 0
    private var st = 0
    private var sr = width
    private var sb = height

    /** Takes this frame's uploads into the pages, as the app copies them into its textures. */
    fun upload() {
        for (i in 0 until atlas.uploadCount) {
            val page = atlas.uploadPage(i)
            val pw = atlas.pageWidth(page)
            val ph = atlas.pageHeight(page)
            val tex = pages.getOrPut(page) { IntArray(pw * ph) }.let { if (it.size != pw * ph) IntArray(pw * ph).also { n -> pages[page] = n } else it }
            pageSizes[page] = pw to ph
            val w = atlas.uploadWidth(i)
            val h = atlas.uploadHeight(i)
            val px = IntArray(w * h)
            atlas.writeUpload(i, px)
            val x0 = atlas.uploadX(i)
            val y0 = atlas.uploadY(i)
            for (y in 0 until h) for (x in 0 until w) tex[(y0 + y) * pw + x0 + x] = px[y * w + x]
        }
        atlas.acknowledgeUploads()
    }

    /** Draws [f] onto a cleared target. */
    fun run(f: GpuFrame) {
        upload()
        t = Target(width, height)
        stack.clear()
        sl = 0; st = 0; sr = width; sb = height
        val c = f.cmds
        var i = 0
        while (i < f.cmdCount) {
            when (c[i]) {
                GpuFrame.LAYER_BEGIN -> {
                    stack += t
                    t = Target(width, height)
                }
                GpuFrame.LAYER_END -> {
                    val layer = t
                    t = stack.removeAt(stack.size - 1)
                    composite(layer, c[i + 1] / 255f)
                }
                GpuFrame.SCISSOR -> {
                    sl = c[i + 1]; st = c[i + 2]; sr = sl + c[i + 3]; sb = st + c[i + 4]
                }
                GpuFrame.DRAW -> draw(f, c, i + 1)
            }
            i += 1 + GpuFrame.intsOf(c[i])
        }
    }

    /** The frame as a straight-alpha image (samples averaged). */
    fun image(): BufferedImage {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until height) for (x in 0 until width) {
            var r = 0f; var g = 0f; var b = 0f; var a = 0f
            for (s in 0 until S) {
                val k = ((y * width + x) * S + s) * 4
                r += t.color[k]; g += t.color[k + 1]; b += t.color[k + 2]; a += t.color[k + 3]
            }
            r /= S; g /= S; b /= S; a /= S
            val ai = (a * 255f + 0.5f).toInt().coerceIn(0, 255)
            fun ch(v: Float) = if (a <= 0f) 0 else ((v / a) * 255f + 0.5f).toInt().coerceIn(0, 255)
            img.setRGB(x, y, (ai shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b))
        }
        return img
    }

    private fun composite(layer: Target, alpha: Float) {
        // Unclipped, source over, the layer's samples onto the ones under it.
        for (k in 0 until width * height * S) {
            val o = k * 4
            val sa = layer.color[o + 3] * alpha
            for (ch in 0 until 4) t.color[o + ch] = layer.color[o + ch] * alpha + t.color[o + ch] * (1 - sa)
        }
    }

    private fun draw(f: GpuFrame, c: IntArray, at: Int) {
        val block = c[at]
        val blend = c[at + 1]
        val page = c[at + 2]
        val smooth = c[at + 3] != 0
        val first = c[at + 4]
        val count = c[at + 5]
        val op = c[at + 6]
        val ref = c[at + 7]
        val read = c[at + 8]
        val write = c[at + 9]
        val v = f.verts
        val p = f.params
        var k = 0
        while (k + 2 < count) {
            val a = (first + k) * GpuFrame.VERTEX_FLOATS
            tri(v, a, a + GpuFrame.VERTEX_FLOATS, a + 2 * GpuFrame.VERTEX_FLOATS, p, block, blend, page, smooth, op, ref, read, write)
            k += 3
        }
    }

    private val frag = FloatArray(4)

    private fun tri(
        v: FloatArray, a: Int, b: Int, cc: Int, p: FloatArray, block: Int, blend: Int, page: Int, smooth: Boolean,
        op: Int, ref: Int, read: Int, write: Int,
    ) {
        val x0 = v[a]; val y0 = v[a + 1]
        val x1 = v[b]; val y1 = v[b + 1]
        val x2 = v[cc]; val y2 = v[cc + 1]
        val area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
        if (area == 0f) return
        val front = area > 0f
        val minX = max(sl, floor(min(x0, min(x1, x2))).toInt())
        val maxX = min(sr - 1, ceil(max(x0, max(x1, x2))).toInt())
        val minY = max(st, floor(min(y0, min(y1, y2))).toInt())
        val maxY = min(sb - 1, ceil(max(y0, max(y1, y2))).toInt())
        for (py in minY..maxY) for (px in minX..maxX) {
            var covered = 0
            for (s in 0 until S) {
                val sx = px + SX[s]
                val sy = py + SY[s]
                if (inside(x0, y0, x1, y1, x2, y2, sx, sy, area)) covered = covered or (1 shl s)
            }
            if (covered == 0) continue
            // One fragment a pixel, at its centre (extrapolated when the centre is outside).
            val cx = px + 0.5f
            val cy = py + 0.5f
            val w0 = ((x1 - cx) * (y2 - cy) - (x2 - cx) * (y1 - cy)) / area
            val w1 = ((x2 - cx) * (y0 - cy) - (x0 - cx) * (y2 - cy)) / area
            val w2 = 1f - w0 - w1
            // Texture coordinates at the centroid (Shaders.metal's [[centroid_perspective]]): the
            // centre when every sample is covered, else the mean of the covered samples, which lies
            // inside the triangle, so an edge pixel never reads the next cell of a sheet.
            var ux = cx
            var uy = cy
            if (covered != ALL) {
                var sx = 0f
                var sy = 0f
                var n = 0
                for (s in 0 until S) if (covered and (1 shl s) != 0) { sx += px + SX[s]; sy += py + SY[s]; n++ }
                ux = sx / n
                uy = sy / n
            }
            val u0 = ((x1 - ux) * (y2 - uy) - (x2 - ux) * (y1 - uy)) / area
            val u1 = ((x2 - ux) * (y0 - uy) - (x0 - ux) * (y2 - uy)) / area
            val u2 = 1f - u0 - u1
            var colorDone = false
            for (s in 0 until S) {
                if (covered and (1 shl s) == 0) continue
                val si = (py * width + px) * S + s
                val sv = t.stencil[si]
                val pass = when (op) {
                    GpuFrame.ST_EQUAL, GpuFrame.ST_CLIP_AND -> (sv and read) == ref
                    GpuFrame.ST_COVER, GpuFrame.ST_CLIP_SET -> ref < (sv and read)
                    else -> true
                }
                // Stencil writes.
                when (op) {
                    GpuFrame.ST_WINDING -> t.stencil[si] = (sv and write.inv()) or ((if (front) sv + 1 else sv - 1) and write and 0xFF)
                    GpuFrame.ST_INVERT -> t.stencil[si] = sv xor write
                    GpuFrame.ST_SET -> t.stencil[si] = (sv and write.inv()) or (ref and write)
                    GpuFrame.ST_COVER -> t.stencil[si] = sv and write.inv()
                    GpuFrame.ST_CLEAR -> t.stencil[si] = sv and write.inv()
                    GpuFrame.ST_CLIP_SET -> if (pass) t.stencil[si] = sv xor write
                    GpuFrame.ST_CLIP_AND -> if (pass) t.stencil[si] = sv and write.inv()
                }
                if (!pass || blend == GpuFrame.BLEND_NONE) continue
                if (!colorDone) {
                    shade(v, a, b, cc, w0, w1, w2, u0, u1, u2, p, block, page, smooth, cx, cy)
                    colorDone = true
                }
                val o = si * 4
                val sa = frag[3]
                val col = t.color
                if (blend == GpuFrame.BLEND_DST_OUT) {
                    for (ch in 0 until 4) col[o + ch] = col[o + ch] * (1 - sa)
                } else {
                    for (ch in 0 until 4) col[o + ch] = frag[ch] + col[o + ch] * (1 - sa)
                }
            }
        }
    }

    private fun inside(x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, px: Float, py: Float, area: Float): Boolean {
        val e0 = (x1 - x0) * (py - y0) - (y1 - y0) * (px - x0)
        val e1 = (x2 - x1) * (py - y1) - (y2 - y1) * (px - x1)
        val e2 = (x0 - x2) * (py - y2) - (y0 - y2) * (px - x2)
        return if (area > 0) e0 >= 0 && e1 >= 0 && e2 >= 0 else e0 <= 0 && e1 <= 0 && e2 <= 0
    }

    /** The fragment shader: writes the premultiplied colour into [frag]. */
    private fun shade(v: FloatArray, a: Int, b: Int, c: Int, w0: Float, w1: Float, w2: Float, u0: Float, u1: Float, u2: Float, p: FloatArray, block: Int, page: Int, smooth: Boolean, x: Float, y: Float) {
        fun at(k: Int) = v[a + k] * w0 + v[b + k] * w1 + v[c + k] * w2
        fun uv(k: Int) = v[a + k] * u0 + v[b + k] * u1 + v[c + k] * u2
        val cr = at(4); val cg = at(5); val cb = at(6); val ca = at(7)
        when (p[block + GpuFrame.P_KIND].toInt()) {
            GpuFrame.KIND_SOLID -> { frag[0] = cr; frag[1] = cg; frag[2] = cb; frag[3] = ca }
            GpuFrame.KIND_SPRITE -> {
                sample(page, uv(2), uv(3), smooth)
                if (p[block + GpuFrame.P_HAS_FILTER] != 0f) filter(p, block + GpuFrame.P_FILTER)
                for (k in 0 until 4) frag[k] *= ca
            }
            GpuFrame.KIND_MASK -> {
                sample(page, uv(2), uv(3), smooth)
                val m = frag[3]
                frag[0] = cr * m; frag[1] = cg * m; frag[2] = cb * m; frag[3] = ca * m
            }
            GpuFrame.KIND_GRADIENT -> gradient(p, block, x, y)
        }
    }

    private fun texel(tex: IntArray, pw: Int, ph: Int, x: Int, y: Int, out: FloatArray, weight: Float) {
        val px = tex[y.coerceIn(0, ph - 1) * pw + x.coerceIn(0, pw - 1)]
        out[0] += (px and 0xFF) / 255f * weight
        out[1] += ((px shr 8) and 0xFF) / 255f * weight
        out[2] += ((px shr 16) and 0xFF) / 255f * weight
        out[3] += (px ushr 24) / 255f * weight
    }

    private fun sample(page: Int, u: Float, v: Float, smooth: Boolean) {
        frag.fill(0f)
        val tex = pages[page] ?: return
        val (pw, ph) = pageSizes.getValue(page)
        val fx = u * pw
        val fy = v * ph
        if (!smooth) {
            texel(tex, pw, ph, floor(fx).toInt(), floor(fy).toInt(), frag, 1f)
            return
        }
        val gx = fx - 0.5f
        val gy = fy - 0.5f
        val ix = floor(gx).toInt()
        val iy = floor(gy).toInt()
        val ax = gx - ix
        val ay = gy - iy
        texel(tex, pw, ph, ix, iy, frag, (1 - ax) * (1 - ay))
        texel(tex, pw, ph, ix + 1, iy, frag, ax * (1 - ay))
        texel(tex, pw, ph, ix, iy + 1, frag, (1 - ax) * ay)
        texel(tex, pw, ph, ix + 1, iy + 1, frag, ax * ay)
    }

    /** The colour matrix at [m] on the premultiplied colour in [frag], as the shader does it. */
    private fun filter(p: FloatArray, m: Int) {
        val a = frag[3]
        val r = if (a > 0f) frag[0] / a else 0f
        val g = if (a > 0f) frag[1] / a else 0f
        val b = if (a > 0f) frag[2] / a else 0f
        fun row(k: Int) = (p[m + k] * r + p[m + k + 1] * g + p[m + k + 2] * b + p[m + k + 3] * a + p[m + k + 4] / 255f).coerceIn(0f, 1f)
        val nr = row(0); val ng = row(5); val nb = row(10); val na = row(15)
        frag[0] = nr * na; frag[1] = ng * na; frag[2] = nb * na; frag[3] = na
    }

    private fun gradient(p: FloatArray, b: Int, x: Float, y: Float) {
        val i = b + GpuFrame.P_GRAD_INV
        val gx = p[i] * x + p[i + 1] * y + p[i + 2]
        val gy = p[i + 3] * x + p[i + 4] * y + p[i + 5]
        val g = b + GpuFrame.P_GRAD_GEOM
        var tt = if (p[b + GpuFrame.P_GRAD_TYPE].toInt() == 1) {
            val dx = p[g + 2] - p[g]
            val dy = p[g + 3] - p[g + 1]
            val len2 = dx * dx + dy * dy
            if (len2 <= 0f) 0f else ((gx - p[g]) * dx + (gy - p[g + 1]) * dy) / len2
        } else {
            val r = p[g + 2]
            if (r <= 0f) 0f else sqrt((gx - p[g]) * (gx - p[g]) + (gy - p[g + 1]) * (gy - p[g + 1])) / r
        }
        tt = when (p[b + GpuFrame.P_GRAD_TILE].toInt()) {
            1 -> tt - floor(tt)
            2 -> { val m = abs(tt) % 2f; if (m > 1f) 2f - m else m }
            else -> tt.coerceIn(0f, 1f)
        }
        val n = p[b + GpuFrame.P_GRAD_STOPS].toInt()
        val pos = b + GpuFrame.P_GRAD_POS
        val col = b + GpuFrame.P_GRAD_COLORS
        var lo = 0
        while (lo < n - 1 && tt > p[pos + lo + 1]) lo++
        val hi = min(lo + 1, n - 1)
        val span = p[pos + hi] - p[pos + lo]
        val f = if (hi == lo || span <= 0f) (if (tt >= p[pos + hi]) 1f else 0f) else ((tt - p[pos + lo]) / span).coerceIn(0f, 1f)
        val r = p[col + lo * 4] + (p[col + hi * 4] - p[col + lo * 4]) * f
        val gg = p[col + lo * 4 + 1] + (p[col + hi * 4 + 1] - p[col + lo * 4 + 1]) * f
        val bb = p[col + lo * 4 + 2] + (p[col + hi * 4 + 2] - p[col + lo * 4 + 2]) * f
        val a = p[col + lo * 4 + 3] + (p[col + hi * 4 + 3] - p[col + lo * 4 + 3]) * f
        frag[0] = r * a; frag[1] = gg * a; frag[2] = bb * a; frag[3] = a
    }

    companion object {
        const val S = 4
        private const val ALL = (1 shl S) - 1
        /** Metal's standard 4× sample positions in a pixel. */
        private val SX = floatArrayOf(0.375f, 0.875f, 0.125f, 0.625f)
        private val SY = floatArrayOf(0.125f, 0.375f, 0.625f, 0.875f)
    }
}
