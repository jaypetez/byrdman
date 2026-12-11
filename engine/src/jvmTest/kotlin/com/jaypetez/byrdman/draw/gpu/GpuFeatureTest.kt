package com.jaypetez.byrdman.draw.gpu

import com.jaypetez.byrdman.draw.Bitmap
import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.ColorMatrix
import com.jaypetez.byrdman.draw.ColorMatrixColorFilter
import com.jaypetez.byrdman.draw.DashPathEffect
import com.jaypetez.byrdman.draw.DrawPlatform
import com.jaypetez.byrdman.draw.FixedTextMeasurer
import com.jaypetez.byrdman.draw.LightingColorFilter
import com.jaypetez.byrdman.draw.LinearGradient
import com.jaypetez.byrdman.draw.Matrix
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.Path
import com.jaypetez.byrdman.draw.PorterDuff
import com.jaypetez.byrdman.draw.PorterDuffColorFilter
import com.jaypetez.byrdman.draw.PorterDuffXfermode
import com.jaypetez.byrdman.draw.RadialGradient
import com.jaypetez.byrdman.draw.RectF
import com.jaypetez.byrdman.draw.ReferenceBackend
import com.jaypetez.byrdman.draw.Shader
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Each kind of command the golden scenes draw little or none of (#33), drawn by the GPU path
 * ([GpuBuilder] + [GpuSoftware]) and by the reference backend, and compared with [GoldenDiff]: the
 * darkness's layer and its DST_OUT lantern, the moon's clip path, the magnet icon's boolean path,
 * dashes, caps and joins, arcs, rotated and flipped sprites, colour filters, gradients.
 */
class GpuFeatureTest {
    init {
        DrawPlatform.text = FixedTextMeasurer
    }

    private val w = 320
    private val h = 240

    private fun check(name: String, draw: (Canvas) -> Unit) {
        val canvas = Canvas()
        canvas.begin(w, h)
        canvas.drawColor(Color.rgb(40, 60, 90))
        draw(canvas)
        val want = ReferenceBackend(w, h).apply { replay(canvas.list) }.image
        val atlas = GpuAtlas()
        val b = GpuBuilder(atlas)
        b.build(canvas.list)
        assertEquals(0, b.skipped, "$name: commands skipped")
        val got = GpuSoftware(w, h, atlas).apply { run(b.frame) }.image()
        val r = GoldenDiff.compare(want.getRGB(0, 0, w, h, null, 0, w), got.getRGB(0, 0, w, h, null, 0, w), w, h)
        if (!r.passes) {
            File("build/gpu-features").apply { mkdirs() }.let {
                ImageIO.write(want, "png", File(it, "$name-want.png"))
                ImageIO.write(got, "png", File(it, "$name-got.png"))
            }
        }
        assertTrue(r.passes, "$name: $r (see build/gpu-features/)")
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private val sprite: Bitmap = run {
        val n = 8
        val px = IntArray(n * n) { i -> if ((i % n + i / n) % 2 == 0) Color.rgb(250, 200, 40) else Color.argb(160, 30, 140, 220) }
        Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }

    @Test
    fun shapes() = check("shapes") { c ->
        fill.color = Color.rgb(200, 60, 60)
        c.drawRect(10f, 10f, 70f, 50f, fill)
        c.drawRoundRect(80f, 10f, 160f, 60f, 12f, 12f, fill)
        c.drawOval(170f, 10f, 260f, 70f, fill)
        fill.color = Color.argb(140, 60, 220, 90)
        c.drawCircle(280f, 40f, 30f, fill)
        c.drawArc(RectF(10f, 80f, 90f, 160f), 30f, 250f, true, fill)
        c.drawArc(RectF(100f, 80f, 180f, 160f), -45f, 120f, false, fill)
    }

    @Test
    fun strokes() = check("strokes") { c ->
        stroke.color = Color.WHITE
        stroke.strokeWidth = 6f
        c.drawRect(20f, 20f, 100f, 80f, stroke)
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.color = Color.argb(150, 255, 220, 0)
        stroke.strokeWidth = 10f
        c.drawLine(130f, 30f, 280f, 90f, stroke)
        c.drawArc(RectF(140f, 110f, 220f, 190f), -90f, 270f, false, stroke)
        stroke.strokeCap = Paint.Cap.BUTT
        stroke.strokeJoin = Paint.Join.ROUND
        stroke.color = Color.rgb(120, 230, 255)
        stroke.strokeWidth = 8f
        val p = Path().apply { moveTo(20f, 200f); lineTo(60f, 120f); lineTo(100f, 200f); lineTo(120f, 140f) }
        c.drawPath(p, stroke)
        stroke.strokeJoin = Paint.Join.MITER
        stroke.strokeWidth = 4f
        stroke.pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f)
        c.drawRoundRect(230f, 120f, 310f, 220f, 14f, 14f, stroke)
        stroke.pathEffect = null
        stroke.strokeWidth = 0f
        c.drawLine(10f, 230f, 300f, 230f, stroke)
    }

    @Test
    fun pathsConcaveAndBoolean() = check("paths") { c ->
        fill.color = Color.rgb(255, 200, 60)
        val star = Path()
        for (k in 0 until 10) {
            val r = if (k % 2 == 0) 60f else 25f
            val a = Math.toRadians(-90.0 + k * 36.0)
            val x = 80f + (r * kotlin.math.cos(a)).toFloat()
            val y = 90f + (r * kotlin.math.sin(a)).toFloat()
            if (k == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        c.drawPath(star, fill)
        // The ring HUD's magnet: rectangles united with an arc less an oval (GameRenderer's ringIcons).
        val magnet = Path().apply {
            addRect(-0.8f, -0.8f, -0.35f, 0.1f, Path.Direction.CW)
            addRect(0.35f, -0.8f, 0.8f, 0.1f, Path.Direction.CW)
            val outer = Path().apply { addArc(-0.8f, -0.7f, 0.8f, 0.9f, 0f, 180f); lineTo(-0.8f, 0.1f); lineTo(0.8f, 0.1f); close() }
            val inner = Path().apply { addOval(-0.35f, -0.25f, 0.35f, 0.45f, Path.Direction.CW) }
            outer.op(inner, Path.Op.DIFFERENCE)
            op(outer, Path.Op.UNION)
        }
        c.save()
        c.translate(230f, 100f)
        c.scale(60f, 60f)
        fill.color = Color.WHITE
        c.drawPath(magnet, fill)
        c.restore()
        // Two overlapping circles in one path: non-zero winding fills the overlap once.
        fill.color = Color.argb(150, 90, 255, 160)
        c.drawPath(Path().apply { addCircle(60f, 190f, 35f, Path.Direction.CW); addCircle(100f, 190f, 35f, Path.Direction.CW) }, fill)
    }

    @Test
    fun clipsAndTransforms() = check("clips") { c ->
        // The moon: a crescent's shadow kept inside the moon's circle by a clip path.
        val moon = Path().apply { addCircle(70f, 70f, 45f, Path.Direction.CW) }
        fill.color = Color.rgb(250, 240, 200)
        c.drawCircle(70f, 70f, 45f, fill)
        c.save()
        c.clipPath(moon)
        fill.color = Color.rgb(40, 60, 90)
        c.drawCircle(70f + 20f, 70f - 11f, 38f, fill)
        c.restore()
        c.save()
        c.clipRect(150f, 20f, 260f, 90f)
        fill.color = Color.rgb(230, 90, 160)
        c.drawCircle(200f, 60f, 60f, fill)
        c.restore()
        c.save()
        c.rotate(25f, 230f, 170f)
        fill.color = Color.rgb(100, 220, 120)
        c.drawRect(190f, 140f, 270f, 200f, fill)
        c.restore()
        c.save()
        c.rotate(-30f, 70f, 180f)
        c.clipRect(30f, 150f, 110f, 210f)
        fill.color = Color.rgb(250, 170, 60)
        c.drawCircle(70f, 180f, 50f, fill)
        c.restore()
    }

    @Test
    fun layersAndDstOut() = check("layers") { c ->
        fill.color = Color.rgb(250, 230, 120)
        c.drawRect(0f, 0f, w.toFloat(), h / 2f, fill)
        // The darkness: a layer, darkened, a lantern cut out of it with a DST_OUT radial gradient.
        val layer = c.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), null)
        val dark = Paint().apply { color = Color.argb(220, 6, 8, 20) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), dark)
        val shader = RadialGradient(0f, 0f, 1f, intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        val m = Matrix().apply { setScale(70f, 70f); postTranslate(120f, 110f) }
        shader.setLocalMatrix(m)
        val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT); this.shader = shader }
        c.drawCircle(120f, 110f, 70f, clear)
        // A lamp pool: the unit gradient with the canvas moved instead.
        val pool = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            this.shader = RadialGradient(0f, 0f, 1f, intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        }
        c.save()
        c.translate(250f, 160f)
        c.scale(50f, 50f)
        c.drawCircle(0f, 0f, 1f, pool)
        c.restore()
        c.restoreToCount(layer)
        // A see-through layer over it all.
        c.saveLayerAlpha(0f, 0f, w.toFloat(), h.toFloat(), 120)
        fill.color = Color.rgb(255, 80, 80)
        c.drawRect(20f, 160f, 120f, 230f, fill)
        c.drawRect(60f, 180f, 160f, 220f, fill)
        c.restore()
    }

    @Test
    fun spritesAndFilters() = check("sprites") { c ->
        val px = Paint().apply { isFilterBitmap = false }
        c.drawBitmap(sprite, null, RectF(10f, 10f, 74f, 74f), px)
        c.save()
        c.scale(-1f, 1f, 122f, 42f)
        c.drawBitmap(sprite, null, RectF(90f, 10f, 154f, 74f), px)
        c.restore()
        c.save()
        c.rotate(30f, 202f, 42f)
        c.drawBitmap(sprite, null, RectF(170f, 10f, 234f, 74f), px)
        c.restore()
        c.drawBitmap(sprite, null, RectF(250f, 10f, 314f, 74f), Paint().apply { isFilterBitmap = false; alpha = 120 })
        c.drawBitmap(sprite, null, RectF(10f, 90f, 74f, 154f), Paint().apply { isFilterBitmap = false; colorFilter = PorterDuffColorFilter(Color.rgb(10, 8, 16), PorterDuff.Mode.SRC_IN) })
        c.drawBitmap(sprite, null, RectF(90f, 90f, 154f, 154f), Paint().apply { isFilterBitmap = false; colorFilter = LightingColorFilter(Color.rgb(120, 120, 120), Color.rgb(40, 0, 0)) })
        val cm = ColorMatrix(floatArrayOf(0.3f, 0.6f, 0.1f, 0f, 10f, 0.3f, 0.6f, 0.1f, 0f, 10f, 0.3f, 0.6f, 0.1f, 0f, 10f, 0f, 0f, 0f, 1f, 0f))
        c.drawBitmap(sprite, null, RectF(170f, 90f, 234f, 154f), Paint().apply { isFilterBitmap = false; colorFilter = ColorMatrixColorFilter(cm) })
        val region = Bitmap.createBitmap(sprite, 2, 2, 4, 4)
        c.drawBitmap(region, null, RectF(250f, 90f, 314f, 154f), px)
        // Gradients: a sky and a haze band.
        val sky = Paint().apply { shader = LinearGradient(0f, 170f, 0f, 230f, Color.rgb(90, 160, 255), Color.rgb(255, 200, 150), Shader.TileMode.CLAMP) }
        c.drawRect(10f, 170f, 150f, 230f, sky)
        val haze = Paint().apply {
            shader = LinearGradient(0f, 170f, 0f, 230f, intArrayOf(Color.TRANSPARENT, Color.argb(180, 255, 255, 255), Color.TRANSPARENT), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(170f, 170f, 310f, 230f, haze)
    }

    @Test
    fun aSheetCellAtAFractionalPlaceShowsNoneOfTheCellBesideIt() {
        // A 16 x 8 sheet: a red cell and a green one. The red cell drawn at a fractional place, magnified,
        // unfiltered: a partly covered edge pixel samples at its covered part (the centroid), never the green.
        val n = 8
        val px = IntArray(2 * n * n) { i -> if (i % (2 * n) < n) Color.rgb(230, 30, 30) else Color.rgb(30, 230, 30) }
        val sheet = Bitmap.createBitmap(px, 2 * n, n, Bitmap.Config.ARGB_8888)
        val red = Bitmap.createBitmap(sheet, 0, 0, n, n)
        val canvas = Canvas()
        canvas.begin(w, h)
        canvas.drawColor(Color.BLACK)
        val p = Paint().apply { isFilterBitmap = false }
        canvas.drawBitmap(red, null, RectF(10.3f, 10.3f, 42.3f, 42.3f), p)
        canvas.drawBitmap(red, null, RectF(60.7f, 20.45f, 77.7f, 37.45f), p)
        val atlas = GpuAtlas()
        val b = GpuBuilder(atlas)
        b.build(canvas.list)
        val img = GpuSoftware(w, h, atlas).apply { run(b.frame) }.image()
        for (y in 0 until 60) for (x in 0 until 100) {
            val c = img.getRGB(x, y)
            assertTrue(Color.green(c) <= Color.red(c), "($x, $y) shows the green cell: ${Integer.toHexString(c)}")
        }
    }

    private fun skippedBy(draw: (Canvas) -> Unit): Int {
        val canvas = Canvas()
        canvas.begin(w, h)
        draw(canvas)
        val b = GpuBuilder(GpuAtlas())
        b.build(canvas.list)
        return b.skipped
    }

    private fun circle() = Path().apply { addCircle(100f, 100f, 50f, Path.Direction.CW) }

    @Test
    fun aGradientWithMoreStopsThanABlockHoldsIsCountedAsSkipped() {
        val colors = IntArray(GpuFrame.MAX_STOPS + 1) { Color.rgb(it * 20, 0, 0) }
        val many = Paint().apply { shader = LinearGradient(0f, 0f, 100f, 0f, colors, null, Shader.TileMode.CLAMP) }
        val fits = Paint().apply { shader = LinearGradient(0f, 0f, 100f, 0f, colors.copyOf(GpuFrame.MAX_STOPS), null, Shader.TileMode.CLAMP) }
        assertEquals(0, skippedBy { it.drawRect(0f, 0f, 100f, 100f, fits) })
        assertEquals(1, skippedBy { it.drawRect(0f, 0f, 100f, 100f, many) })
    }

    @Test
    fun aClipPathInsideAClipPathIsCountedAsSkipped() {
        assertEquals(0, skippedBy { c -> c.save(); c.clipPath(circle()); c.drawRect(0f, 0f, 200f, 200f, fill); c.restore() })
        assertEquals(1, skippedBy { c ->
            c.save(); c.clipPath(circle())
            c.save(); c.clipPath(circle()); c.drawRect(0f, 0f, 200f, 200f, fill); c.restore()
            c.restore()
        })
    }

    @Test
    fun aLayerUnderAClipPathIsCountedAsSkipped() {
        assertEquals(0, skippedBy { c -> c.saveLayerAlpha(0f, 0f, 200f, 200f, 128); c.drawRect(0f, 0f, 200f, 200f, fill); c.restore() })
        assertEquals(1, skippedBy { c ->
            c.save(); c.clipPath(circle())
            c.saveLayerAlpha(0f, 0f, 200f, 200f, 128); c.drawRect(0f, 0f, 200f, 200f, fill); c.restore()
            c.restore()
        })
    }
}
