package com.jaypetez.byrdman

import kotlin.concurrent.Volatile
import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.LinearGradient
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.RectF
import com.jaypetez.byrdman.draw.Shader
import com.jaypetez.byrdman.art.BackdropArt
import com.jaypetez.byrdman.art.BackdropCache
import com.jaypetez.byrdman.art.StageLooks
import com.jaypetez.byrdman.core.TimeOfDay
import kotlin.math.roundToInt

/**
 * Draws a stage's parallax backdrop set ([BackdropArt]) over its sky: each layer a prerendered
 * strip, already tinted for the time of day, tiled across the screen and shifted by its own
 * parallax. A set is prepared once per (set, screen height, time) and kept in a [BackdropCache]:
 * the strips stay at art resolution (small textures, a few hundred kB a set) and are scaled up
 * with nearest-neighbour as they're drawn, to whole screen pixels worked out for that height. A
 * frame only blits them, so drawing allocates nothing.
 */
class BackdropRenderer(capacity: Int = 2) {
    /** A set ready to draw: one bitmap per layer, with where it goes and how fast it scrolls. */
    class Prepared(
        val layers: Array<Bitmap>,
        /** Each strip's top and bottom on screen (pixels). */
        val tops: IntArray,
        val bottoms: IntArray,
        /** Below each layer's strip, a plain band of its foot colour down to [fillBottoms] (none when [fillPaints] is null). */
        val fillBottoms: IntArray,
        val fillPaints: Array<Paint?>,
        val parallax: FloatArray,
        /** How wide a strip is on screen. */
        val stripPx: Int,
        /** The far haze, drawn after layer [hazeAfter] (-1: none) between [hazeTop] and [hazeBottom]. */
        val hazeAfter: Int,
        val hazeTop: Float,
        val hazeBottom: Float,
        val hazePaint: Paint,
        /** Below the ground's top: the pit colour, so gaps read as drops. */
        val pitTop: Float,
        val pitPaint: Paint,
    )

    /** An evicted set's bitmaps are freed at once: only the drawing thread uses the cache, and it never evicts the set it draws. */
    private val cache = BackdropCache(capacity = capacity, build = ::prepare, release = { p -> p.layers.forEach(Bitmap::recycle) })
    private val pixel = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val dst = RectF()

    /** The set last drawn (tests). */
    @Volatile var lastSet: String? = null
        private set

    /** Each layer's strip offset in the last frame, in screen pixels (tests). */
    val lastOffsets = IntArray(MAX_LAYERS)

    /** How many times a set was prepared (tests: no rebuilding while the same stage plays). */
    val builds get() = cache.builds

    fun prepared(set: String, height: Int, time: TimeOfDay): Prepared = cache.get(set, height, time)

    /**
     * Draws [set] at [time] on a screen [w] × [height], for a camera [camPx] screen pixels along.
     * With [reducedMotion] the layers don't drift.
     */
    fun draw(c: Canvas, set: String, time: TimeOfDay, w: Float, height: Int, camPx: Float, reducedMotion: Boolean) {
        val p = cache.get(set, height, time)
        lastSet = set
        for (i in p.layers.indices) {
            val bmp = p.layers[i]
            val off = BackdropArt.offset(camPx, p.parallax[i], p.stripPx, reducedMotion)
            if (i < lastOffsets.size) lastOffsets[i] = off
            val top = p.tops[i].toFloat()
            val bottom = p.bottoms[i].toFloat()
            var x = -off
            while (x < w) {
                dst.set(x.toFloat(), top, (x + p.stripPx).toFloat(), bottom)
                c.drawBitmap(bmp, null, dst, pixel)
                x += p.stripPx
            }
            val fill = p.fillPaints[i]
            if (fill != null) c.drawRect(0f, bottom, w, p.fillBottoms[i].toFloat(), fill)
            if (i == p.hazeAfter) c.drawRect(0f, p.hazeTop, w, p.hazeBottom, p.hazePaint)
        }
        c.drawRect(0f, p.pitTop, w, height.toFloat(), p.pitPaint)
    }

    private fun prepare(key: BackdropCache.Key): Prepared {
        val set = BackdropArt.of(key.set)
        val baked = BackdropArt.bake(set, key.time)
        require(baked.size <= MAX_LAYERS) { "${key.set}: too many layers" }
        val scale = key.height / BackdropArt.ART_H.toFloat()
        val stripPx = (BackdropArt.STRIP_W * scale).roundToInt().coerceAtLeast(1)
        val tops = IntArray(baked.size)
        val bottoms = IntArray(baked.size)
        val fillBottoms = IntArray(baked.size)
        val fillPaints = arrayOfNulls<Paint>(baked.size)
        val layers = Array(baked.size) { i ->
            val b = baked[i]
            tops[i] = (b.top * scale).roundToInt()
            bottoms[i] = ((b.top + b.height) * scale).roundToInt().coerceAtLeast(tops[i] + 1)
            if (b.fillRows > 0) {
                fillBottoms[i] = (b.bottom * scale).roundToInt()
                fillPaints[i] = Paint().apply { color = b.fill }
            }
            Bitmap.createBitmap(b.pixels, b.width, b.height, Bitmap.Config.ARGB_8888)
        }
        val horizon = StageLooks.sky(key.time).bottom
        val haze = set.haze
        val hazeTop = haze.top * scale
        val hazeBottom = haze.bottom * scale
        val clear = Color.argb(0, Color.red(horizon), Color.green(horizon), Color.blue(horizon))
        val thick = Color.argb(haze.alpha, Color.red(horizon), Color.green(horizon), Color.blue(horizon))
        val paint = Paint().apply {
            shader = LinearGradient(0f, hazeTop, 0f, hazeBottom, intArrayOf(clear, thick, clear), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        }
        val pitTop = (BackdropArt.PIT_TOP * scale).roundToInt().toFloat()
        val pitPaint = Paint().apply {
            color = BackdropArt.pit(set, key.time)
            // Open air (the sky castle): a pit fades from the horizon's colour into a deep blue far below, a long fall.
            if (set.openAir) {
                shader = LinearGradient(0f, pitTop, 0f, key.height.toFloat(), BackdropArt.pit(set, key.time), BackdropArt.pitDeep(set, key.time), Shader.TileMode.CLAMP)
            }
        }
        return Prepared(
            layers, tops, bottoms, fillBottoms, fillPaints, FloatArray(baked.size) { baked[it].parallax }, stripPx,
            baked.indexOfFirst { it.hazeAfter }, hazeTop, hazeBottom, paint,
            pitTop, pitPaint,
        )
    }

    companion object {
        const val MAX_LAYERS = 8
    }
}
