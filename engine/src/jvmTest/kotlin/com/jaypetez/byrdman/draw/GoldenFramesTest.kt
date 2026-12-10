package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.art.TileArt
import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.ui.EndingRules
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.ParentGate
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import kotlinx.datetime.LocalDate
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The reference backend's golden frames (#30): fixed scenes (menus at 16:9 and 4:3, the paywall, a
 * stage from worlds 1, 4, 5, 8 and 9, the bosses of worlds 3 and 10, an ending panel) recorded into a
 * draw list and drawn by [ReferenceBackend], compared pixel for pixel with the PNGs in
 * `src/jvmTest/resources/golden/`. A change to what the renderer records changes them, and this fails;
 * the iOS backend's simulator frames (#33) are compared against the same files.
 *
 * To accept a change on purpose: `./gradlew :engine:jvmTest --tests '*GoldenFramesTest*' -PupdateGoldens`,
 * look at the new PNGs, and commit them. Only that writes a golden: a missing one fails. A failing run
 * writes what it drew to `build/golden-actual/`.
 */
class GoldenFramesTest {
    private class Scene(val name: String, val w: Int, val h: Int, val draw: (GameRenderer, Canvas) -> Unit)

    private val today = LocalDate(2026, 3, 3)

    init {
        DrawPlatform.text = FixedTextMeasurer
    }

    private fun clear(id: String) = StageResult(id, 1000, 40, 0, 3, 1, 0, 0)

    private fun menu(upTo: String = "3-5"): Menu {
        val p = Progress()
        for (s in Content.default.stages) {
            p.record(clear(s.id))
            if (s.id == upTo) break
        }
        val m = Menu(Content.default, p, Settings(tutorialDone = true), { 0L }, { today })
        m.setFullFlight(false, Entitlement.NONE, "$4.99")
        return m
    }

    private fun play(id: String, ticks: Int): Game {
        val g = Game.stage(id)
        val bot = Autopilot()
        repeat(ticks) { if (g.phase != Phase.FINISHED) g.step(bot.decide(g)) }
        return g
    }

    private fun stage(id: String) = Scene("stage-$id", W, H) { r, c ->
        r.theme = TileArt.forWorld(id.substringBefore('-').toInt())
        r.draw(c, play(id, 420), demo = false)
    }

    private fun boss(id: String) = Scene("boss-$id", W, H) { r, c ->
        val g = Game.stage(id)
        val bot = Autopilot()
        var n = 0
        while (!(g.boss != null && g.enemyShots.isNotEmpty()) && n++ < 60 * 300 && g.phase != Phase.FINISHED) g.step(bot.decide(g))
        r.theme = TileArt.forWorld(id.substringBefore('-').toInt())
        r.draw(c, g, demo = false)
    }

    private fun scenes(): List<Scene> = listOf(
        Scene("title", W, H) { r, c -> r.drawMenu(c, menu().also { it.tick(30) }) },
        Scene("map", W, H) { r, c -> r.drawMenu(c, menu().also { it.press("play"); it.tick(30) }) },
        // A 4:3 menu (an iPad, a 4:3 tablet): the shop's grid lays out differently from 16:9.
        Scene("shop-4x3", 1024, 768) { r, c -> r.drawMenu(c, menu().also { it.press("shop"); it.tick(30) }) },
        Scene("paywall", W, H) { r, c ->
            val m = menu("2-5")
            m.press("play")
            m.press("stage:3-2")
            // The grown-up check comes first (#32): answer it to reach the paywall.
            val gate = m.screen as Screen.ParentGate
            for (ch in gate.question.answer.toString()) m.press(ParentGate.id(ch.toString()))
            m.press(ParentGate.id(ParentGate.OK))
            check(m.screen is Screen.Paywall) { "paywall: ${m.screen}" }
            m.tick(5)
            r.drawMenu(c, m)
        },
        stage("1-2"), stage("4-2"), stage("5-2"), stage("8-2"), stage("9-2"),
        boss("3-5"), boss("10-5"),
        Scene("ending-last", W, H) { r, c -> r.drawEnding(c, Screen.Ending(EndingRules.PANELS.size - 1), menu()) },
    )

    /** Compares (or, with [update], writes) every scene's frame against [dir]; returns what failed. */
    private fun compare(scenes: List<Scene>, dir: File, update: Boolean): List<String> {
        val failed = ArrayList<String>()
        for (s in scenes) {
            val r = GameRenderer(JvmImages)
            val canvas = Canvas()
            canvas.begin(s.w, s.h)
            s.draw(r, canvas)
            val got = ReferenceBackend(s.w, s.h).apply { replay(canvas.list) }.image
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
            if (want.width == s.w && want.height == s.h) {
                for (y in 0 until s.h) for (x in 0 until s.w) if (want.getRGB(x, y) != got.getRGB(x, y)) differ++
            }
            if (differ > 0 || want.width != s.w || want.height != s.h) {
                failed += "${s.name}: " + if (differ > 0) "$differ pixels differ" else "${want.width}x${want.height}, not ${s.w}x${s.h}"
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
        val failed = compare(scenes(), dir, update = System.getProperty("updateGoldens") != null)
        assertEquals(emptyList(), failed, "golden frames changed (see build/golden-actual/)")
    }

    @Test
    fun aMissingGoldenFailsAndIsNotWritten() {
        // A deleted golden (or a renamed scene) is a failure, not a new baseline drawn during the test.
        val dir = Files.createTempDirectory("golden").toFile()
        try {
            val one = listOf(stage("1-2"))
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
        const val W = 960
        const val H = 540
    }
}
