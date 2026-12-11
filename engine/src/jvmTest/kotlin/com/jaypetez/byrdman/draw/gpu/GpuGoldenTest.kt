package com.jaypetez.byrdman.draw.gpu

import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.DrawPlatform
import com.jaypetez.byrdman.draw.GoldenScenes
import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.draw.Paint
import com.jaypetez.byrdman.draw.ReferenceBackend
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The GPU path (#33) on the JVM: every golden scene is recorded, turned into triangles by [GpuBuilder]
 * and drawn by [GpuSoftware] (what the Metal backend does, in software), then compared with the
 * reference backend's frame (the golden, but with the pixel font's mask drawn white until the GPU path
 * tints masks, #31) by [GoldenDiff]: the anti-aliasing tolerance the simulator test uses.
 * A failing run writes its frames to `build/gpu-actual/`.
 */
class GpuGoldenTest {
    private fun draw(canvas: Canvas, w: Int, h: Int): BufferedImage {
        val atlas = GpuAtlas()
        val b = GpuBuilder(atlas)
        val prev = DrawPlatform.release
        DrawPlatform.release = { atlas.release(it) }
        try {
            b.build(canvas.list)
        } finally {
            DrawPlatform.release = prev
        }
        assertEquals(0, b.skipped, "commands the GPU path can't draw")
        val sw = GpuSoftware(w, h, atlas)
        sw.run(b.frame)
        return sw.image()
    }

    /**
     * [s] as the reference backend draws it with the pixel font's mask drawn white (#31): the GPU path
     * doesn't draw masks in the paint's colour yet (a follow-up wires it). Everything else is the golden
     * frame: `GoldenFramesTest` holds the reference backend to the golden PNGs.
     */
    private fun untinted(s: GoldenScenes.Scene): BufferedImage =
        ReferenceBackend(s.width, s.height).apply { tintMasks = false; replay(GoldenScenes.record(s, JvmImages).list) }.image

    private fun pixels(img: BufferedImage) = img.getRGB(0, 0, img.width, img.height, null, 0, img.width)

    @Test
    fun theGpuPathDrawsEveryGoldenSceneWithinTolerance() {
        val failed = ArrayList<String>()
        val report = ArrayList<String>()
        for (s in GoldenScenes.all) {
            val got = draw(GoldenScenes.record(s, JvmImages), s.width, s.height)
            val want = untinted(s)
            val r = GoldenDiff.compare(pixels(want), pixels(got), s.width, s.height)
            report += "${s.name}: $r"
            if (!r.passes) {
                failed += "${s.name}: $r"
                File("build/gpu-actual").apply { mkdirs() }.let { ImageIO.write(got, "png", File(it, "${s.name}.png")) }
            }
        }
        println(report.joinToString("\n"))
        assertEquals(emptyList(), failed, "GPU frames differ from the goldens (see build/gpu-actual/)")
    }

    /**
     * Stage 1-2's golden against the GPU path's frame of the same scene with [mistake] drawn on top. Each
     * draw records the scene again and uses its own atlas, as a real backend would.
     */
    private fun withMistake(mistake: (Canvas) -> Unit): GoldenDiff.Result {
        val s = GoldenScenes.stage("1-2")
        val want = pixels(untinted(s))
        val clean = GoldenDiff.compare(want, pixels(draw(GoldenScenes.record(s, JvmImages), s.width, s.height)), s.width, s.height)
        assertTrue(clean.passes, "the scene without the mistake: $clean")
        val canvas = GoldenScenes.record(s, JvmImages)
        mistake(canvas)
        return GoldenDiff.compare(want, pixels(draw(canvas, s.width, s.height)), s.width, s.height)
    }

    @Test
    fun aCommandDrawnWrongFailsTheComparison() {
        // The tolerance forgives edges, not mistakes: one 10 x 10 rectangle more fails, and the patch is that rectangle.
        val r = withMistake { it.drawRect(100f, 100f, 110f, 110f, Paint().apply { color = Color.MAGENTA }) }
        assertFalse(r.passes, "an extra rectangle passed: $r")
        assertTrue(r.solid > 0, "found by the solid-patch rule: $r")
        assertTrue(r.solidLeft >= 100 && r.solidTop >= 100 && r.solidRight <= 110 && r.solidBottom <= 110, "the patch is the rectangle: $r")
    }

    @Test
    fun aFaintOverlayMissingFailsTheComparison() {
        // A see-through overlay (alpha 32, under the per-pixel threshold) drawn where the golden has none.
        val r = withMistake { it.drawRect(40f, 40f, 104f, 88f, Paint().apply { color = Color.argb(32, 0, 0, 0) }) }
        assertFalse(r.passes, "a faint overlay passed: $r")
    }

    @Test
    fun aSmallSpriteMissingFailsTheComparison() {
        val r = withMistake { it.drawRect(200f, 60f, 206f, 66f, Paint().apply { color = Color.MAGENTA }) }
        assertFalse(r.passes, "a 6 x 6 sprite passed: $r")
    }

    @Test
    fun aThinStrokeMissingFailsTheComparison() {
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f; color = Color.MAGENTA }
        val r = withMistake { it.drawLine(60f, 180f, 260f, 190f, stroke) }
        assertFalse(r.passes, "a thin stroke passed: $r")
    }
}
