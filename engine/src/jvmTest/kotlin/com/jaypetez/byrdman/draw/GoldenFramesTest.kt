package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The reference backend's golden frames (#30): the fixed scenes of [GoldenScenes] recorded into a
 * draw list and drawn by [ReferenceBackend], compared pixel for pixel with the PNGs in
 * `src/jvmTest/resources/golden/`. A change to what the renderer records changes them, and this fails;
 * the iOS backend's simulator frames (#33) are compared against the same files.
 *
 * To accept a change on purpose: `./gradlew :engine:jvmTest --tests '*GoldenFramesTest*' -PupdateGoldens`,
 * look at the new PNGs, and commit them. Only that writes a golden: a missing one fails. A failing run
 * writes what it drew to `build/golden-actual/`.
 */
class GoldenFramesTest {
    init {
        DrawPlatform.text = FixedTextMeasurer
    }

    private fun play(id: String, ticks: Int): Game {
        val g = Game.stage(id)
        val bot = Autopilot()
        repeat(ticks) { if (g.phase != Phase.FINISHED) g.step(bot.decide(g)) }
        return g
    }

    /** Compares (or, with [update], writes) every scene's frame against [dir]; returns what failed. */
    private fun compare(scenes: List<GoldenScenes.Scene>, dir: File, update: Boolean): List<String> {
        val failed = ArrayList<String>()
        for (s in scenes) {
            val canvas = GoldenScenes.record(s, JvmImages)
            val got = ReferenceBackend(s.width, s.height).apply { replay(canvas.list) }.image
            val file = File(dir, "${s.name}.png")
            if (update) {
                ImageIO.write(got, "png", file)
                continue
            }
            if (!file.isFile) {
                failed += "no golden for ${s.name}; run with -PupdateGoldens"
                continue
            }
            val want = ImageIO.read(file)
            var differ = 0
            if (want.width == s.width && want.height == s.height) {
                for (y in 0 until s.height) for (x in 0 until s.width) if (want.getRGB(x, y) != got.getRGB(x, y)) differ++
            }
            if (differ > 0 || want.width != s.width || want.height != s.height) {
                failed += "${s.name}: " + if (differ > 0) "$differ pixels differ" else "${want.width}x${want.height}, not ${s.width}x${s.height}"
                File("build/golden-actual").apply { mkdirs() }.let { ImageIO.write(got, "png", File(it, "${s.name}.png")) }
            }
        }
        return failed
    }

    @Test
    fun theReferenceBackendDrawsTheGoldenFrames() {
        // The build passes the directory (engine/build.gradle.kts): no guessing from the working directory.
        val path = System.getProperty("goldenDir")
        assertTrue(path != null, "goldenDir is not set: run through Gradle")
        val dir = File(path)
        assertTrue(dir.isDirectory, "no golden directory at $dir")
        val failed = compare(GoldenScenes.all, dir, update = System.getProperty("updateGoldens") != null)
        assertEquals(emptyList(), failed, "golden frames changed (see build/golden-actual/)")
    }

    @Test
    fun aMissingGoldenFailsAndIsNotWritten() {
        // A deleted golden (or a renamed scene) is a failure, not a new baseline drawn during the test.
        val dir = Files.createTempDirectory("golden").toFile()
        try {
            val one = listOf(GoldenScenes.stage("1-2"))
            assertEquals(listOf("no golden for stage-1-2; run with -PupdateGoldens"), compare(one, dir, update = false))
            assertTrue(dir.listFiles()!!.isEmpty(), "nothing was written")
            assertEquals(emptyList(), compare(one, dir, update = true))
            assertEquals(emptyList(), compare(one, dir, update = false))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aChangeToTheDrawListChangesTheFrame() {
        // The comparison above can see a change: the same stage, with one more rectangle in the list.
        val r = GameRenderer(JvmImages)
        val canvas = Canvas()
        canvas.begin(W, H)
        r.draw(canvas, play("1-2", 420), demo = false)
        val a = ReferenceBackend(W, H).apply { replay(canvas.list) }.image
        canvas.drawRect(10f, 10f, 20f, 20f, Paint().apply { color = Color.MAGENTA })
        val b = ReferenceBackend(W, H).apply { replay(canvas.list) }.image
        var differ = 0
        for (y in 0 until H) for (x in 0 until W) if (a.getRGB(x, y) != b.getRGB(x, y)) differ++
        assertEquals(100, differ)
    }

    private companion object {
        const val W = GoldenScenes.W
        const val H = GoldenScenes.H
    }
}
