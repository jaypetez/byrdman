package com.jaypetez.byrdman.draw

import com.jaypetez.byrdman.GameRenderer
import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.ParentGate
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Settings
import kotlinx.datetime.LocalDate
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The reference backend's golden frames (#30): fixed scenes (a menu, the paywall, stages, a boss)
 * recorded into a draw list and drawn by [ReferenceBackend], compared pixel for pixel with the PNGs in
 * `src/jvmTest/resources/golden/`. A change to what the renderer records changes them, and this fails;
 * the iOS backend's simulator frames (#33) are compared against the same files.
 *
 * To accept a change on purpose: `./gradlew :engine:jvmTest --tests '*GoldenFramesTest*' -PupdateGoldens`,
 * look at the new PNGs, and commit them. A failing run writes what it drew to `build/golden-actual/`.
 */
class GoldenFramesTest {
    private val dir = listOf(File("src/jvmTest/resources/golden"), File("engine/src/jvmTest/resources/golden")).firstOrNull { it.parentFile.isDirectory }
        ?: File("src/jvmTest/resources/golden")
    private val update = System.getProperty("updateGoldens") != null
    private val w = 960
    private val h = 540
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

    private fun scenes(): List<Pair<String, (GameRenderer, Canvas) -> Unit>> = listOf(
        "title" to { r, c -> r.drawMenu(c, menu().also { it.tick(30) }) },
        "map" to { r, c -> r.drawMenu(c, menu().also { it.press("play"); it.tick(30) }) },
        "paywall" to { r, c ->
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
        "stage-1-2" to { r, c -> r.draw(c, play("1-2", 420), demo = false) },
        "stage-5-2" to { r, c -> r.draw(c, play("5-2", 420), demo = false) },
        "stage-8-2" to { r, c -> r.draw(c, play("8-2", 420), demo = false) },
        "stage-9-2" to { r, c -> r.draw(c, play("9-2", 420), demo = false) },
        "boss-3-5" to { r, c ->
            val g = Game.stage("3-5")
            val bot = Autopilot()
            var n = 0
            while (!(g.boss != null && g.enemyShots.isNotEmpty()) && n++ < 60 * 300 && g.phase != Phase.FINISHED) g.step(bot.decide(g))
            r.draw(c, g, demo = false)
        },
    )

    @Test
    fun theReferenceBackendDrawsTheGoldenFrames() {
        val failed = ArrayList<String>()
        for ((name, draw) in scenes()) {
            val r = GameRenderer(JvmImages)
            val canvas = Canvas()
            canvas.begin(w, h)
            draw(r, canvas)
            val backend = ReferenceBackend(w, h)
            backend.replay(canvas.list)
            val file = File(dir, "$name.png")
            if (update || !file.isFile) {
                dir.mkdirs()
                ImageIO.write(backend.image, "png", file)
                continue
            }
            val want = ImageIO.read(file)
            val got = backend.image
            var differ = 0
            for (y in 0 until h) for (x in 0 until w) if (want.getRGB(x, y) != got.getRGB(x, y)) differ++
            if (differ > 0 || want.width != w || want.height != h) {
                failed += "$name: $differ pixels differ"
                File("build/golden-actual").apply { mkdirs() }.let { ImageIO.write(got, "png", File(it, "$name.png")) }
            }
        }
        assertEquals(emptyList(), failed, "golden frames changed (see build/golden-actual/)")
        assertTrue(dir.listFiles { f -> f.extension == "png" }!!.size >= scenes().size, "the goldens are in $dir")
    }

    @Test
    fun aChangeToTheDrawListChangesTheFrame() {
        // The comparison above can see a change: the same stage, with one more rectangle in the list.
        val r = GameRenderer(JvmImages)
        val canvas = Canvas()
        canvas.begin(w, h)
        r.draw(canvas, play("1-2", 420), demo = false)
        val a = ReferenceBackend(w, h).apply { replay(canvas.list) }.image
        canvas.drawRect(10f, 10f, 20f, 20f, Paint().apply { color = Color.MAGENTA })
        val b = ReferenceBackend(w, h).apply { replay(canvas.list) }.image
        var differ = 0
        for (y in 0 until h) for (x in 0 until w) if (a.getRGB(x, y) != b.getRGB(x, y)) differ++
        assertEquals(100, differ)
    }
}
