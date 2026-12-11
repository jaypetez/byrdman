package com.jaypetez.byrdman.draw.gpu

import com.jaypetez.byrdman.draw.Canvas
import com.jaypetez.byrdman.draw.Color
import com.jaypetez.byrdman.draw.DrawPlatform
import com.jaypetez.byrdman.draw.FixedTextMeasurer
import com.jaypetez.byrdman.draw.GoldenScenes
import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.draw.Paint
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
 * reference backend's golden PNG by [GoldenDiff]: the anti-aliasing tolerance the simulator test uses.
 * A failing run writes its frames to `build/gpu-actual/`.
 */
class GpuGoldenTest {
    init {
        DrawPlatform.text = FixedTextMeasurer
    }

    private fun goldenDir(): File {
        val path = System.getProperty("goldenDir")
        assertTrue(path != null, "goldenDir is not set: run through Gradle")
        return File(path)
    }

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

    private fun pixels(img: BufferedImage) = img.getRGB(0, 0, img.width, img.height, null, 0, img.width)

    @Test
    fun theGpuPathDrawsEveryGoldenSceneWithinTolerance() {
        val dir = goldenDir()
        val failed = ArrayList<String>()
        val report = ArrayList<String>()
        for (s in GoldenScenes.all) {
            val got = draw(GoldenScenes.record(s, JvmImages), s.width, s.height)
            val want = ImageIO.read(File(dir, "${s.name}.png"))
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

    @Test
    fun aCommandDrawnWrongFailsTheComparison() {
        // The tolerance forgives edges, not mistakes: one 10 x 10 rectangle more fails.
        val s = GoldenScenes.stage("1-2")
        val want = pixels(ImageIO.read(File(goldenDir(), "${s.name}.png")))
        val canvas = GoldenScenes.record(s, JvmImages)
        assertTrue(GoldenDiff.compare(want, pixels(draw(canvas, s.width, s.height)), s.width, s.height).passes)
        canvas.drawRect(100f, 100f, 110f, 110f, Paint().apply { color = Color.MAGENTA })
        val r = GoldenDiff.compare(want, pixels(draw(canvas, s.width, s.height)), s.width, s.height)
        assertFalse(r.passes, "an extra rectangle passed: $r")
    }
}
