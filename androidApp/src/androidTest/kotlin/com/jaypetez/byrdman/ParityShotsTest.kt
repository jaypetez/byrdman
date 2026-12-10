package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.ParentGate
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The screens #30's pixel-identity check compares (R4, the draw list): the title, a menu of each
 * kind, the paywall, a stage from each world, a boss and the ending, at 16:9, 20:9, 16:10 and 4:3.
 * Each is drawn the way the game draws a frame, onto a hardware canvas ([android.view.Surface.lockHardwareCanvas],
 * here an [ImageReader]'s surface instead of the SurfaceView's), and saved to `files/parity/` as a PNG.
 * Run it before and after a renderer change, pull both sets, and compare them pixel by pixel.
 *
 * Every scene is fixed: a fresh renderer each, a fixed date, autopilot runs (seeded), no wall clock.
 *
 * Nothing checks exact identity with the renderer before #30 automatically: that was done by hand
 * (the before and after captures in #55). The device render tests (GimmickRenderTest, EndingFadeRenderTest,
 * KingRespawnSuitRenderTest and the rest) cover the replay on every run.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 29)
class ParityShotsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val outDir = File(context.getExternalFilesDir(null), "parity").apply { mkdirs() }
    private val sizes = listOf(1920 to 1080, 2400 to 1080, 2560 to 1600, 2048 to 1536)
    private val today = LocalDate(2026, 3, 3)

    private fun clear(id: String) = StageResult(id, 1000, 40, 0, 3, 1, 0, 0)

    /** A free player who has cleared every stage up to [upTo], with coins to spend. */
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

    private fun playTo(id: String, limit: Int, cond: (Game) -> Boolean): Game {
        val g = Game.stage(id)
        val bot = Autopilot()
        var n = 0
        while (!cond(g) && n++ < limit && g.phase != Phase.FINISHED) g.step(bot.decide(g))
        return g
    }

    private class Scene(val name: String, val draw: (GameRenderer, Canvas) -> Unit)

    private fun menuScene(name: String, vararg presses: String, setup: (Menu) -> Unit = {}) = Scene(name) { r, c ->
        val m = menu()
        setup(m)
        for (id in presses) m.press(id)
        m.tick(30)
        r.drawMenu(c, m)
    }

    private fun scenes(): List<Scene> {
        val list = ArrayList<Scene>()
        list += menuScene("title")
        list += menuScene("map", "play")
        list += menuScene("shop", "shop")
        list += menuScene("birds", "shop", "birds")
        list += menuScene("settings", "settings")
        list += menuScene("goals", "goals")
        list += Scene("paywall") { r, c ->
            val m = menu("2-5")
            m.press("play")
            m.press("stage:3-2")
            // The grown-up check comes first (#32): answer it to reach the paywall.
            val gate = m.screen
            check(gate is Screen.ParentGate) { "gate: $gate" }
            for (ch in gate.question.answer.toString()) m.press(ParentGate.id(ch.toString()))
            m.press(ParentGate.id(ParentGate.OK))
            check(m.screen is Screen.Paywall) { "paywall: ${m.screen}" }
            m.tick(5)
            r.drawMenu(c, m)
        }
        list += Scene("results") { r, c ->
            val m = menu()
            m.press("play")
            m.press("stage:3-1")
            m.finished(clear("3-1"))
            r.drawMenu(c, m)
        }
        for (world in 1..10) {
            val id = "$world-2"
            list += Scene("stage-$id") { r, c ->
                val g = play(id, 420)
                r.theme = com.jaypetez.byrdman.art.TileArt.forWorld(world)
                r.draw(c, g, demo = false)
            }
        }
        list += Scene("boss-3-5") { r, c ->
            val g = playTo("3-5", 60 * 300) { it.boss != null && it.enemyShots.isNotEmpty() }
            r.theme = com.jaypetez.byrdman.art.TileArt.forWorld(3)
            r.draw(c, g, demo = false)
        }
        list += Scene("boss-10-5") { r, c ->
            val g = playTo("10-5", 60 * 300) { it.boss != null && it.enemyShots.isNotEmpty() }
            r.theme = com.jaypetez.byrdman.art.TileArt.forWorld(10)
            r.draw(c, g, demo = false)
        }
        for (step in listOf(0, 3, com.jaypetez.byrdman.ui.EndingRules.PANELS.size - 1)) {
            list += Scene("ending-$step") { r, c ->
                val m = menu()
                r.drawEnding(c, Screen.Ending(step), m)
            }
        }
        return list
    }

    @Test
    fun drawsEveryParityScreenOnAHardwareCanvas() {
        // A capture tool, not a check: the aosp_atd test AVDs give no hardware-canvas frames. Run it on byrdman_render.
        assumeTrue("run with -e parity 1", InstrumentationRegistry.getArguments().getString("parity") == "1")
        var saved = 0
        for ((w, h) in sizes) {
            val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2, HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_CPU_READ_OFTEN)
            try {
                for (s in scenes()) {
                    val r = GameRenderer(context.assets)
                    val canvas = reader.surface.lockHardwareCanvas()
                    try {
                        s.draw(r, canvas)
                    } finally {
                        reader.surface.unlockCanvasAndPost(canvas)
                    }
                    val bmp = take(reader, w, h)
                    File(outDir, "${s.name}-${w}x$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    bmp.recycle()
                    saved++
                }
            } finally {
                reader.close()
            }
        }
        assertTrue("saved $saved frames", saved > 0)
    }

    /** The next frame [reader] got, as a bitmap. */
    private fun take(reader: ImageReader, w: Int, h: Int): Bitmap {
        val until = SystemClock.uptimeMillis() + 10_000
        var image = reader.acquireNextImage()
        while (image == null) {
            check(SystemClock.uptimeMillis() < until) { "no frame came" }
            Thread.sleep(5)
            image = reader.acquireNextImage()
        }
        image.use {
            val plane = it.planes[0]
            val buf = plane.buffer
            val row = plane.rowStride
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            if (row == w * 4) {
                bmp.copyPixelsFromBuffer(buf)
            } else {
                val tight = java.nio.ByteBuffer.allocate(w * h * 4)
                val line = ByteArray(w * 4)
                for (y in 0 until h) {
                    buf.position(y * row)
                    buf.get(line)
                    tight.put(line)
                }
                tight.rewind()
                bmp.copyPixelsFromBuffer(tight)
            }
            return bmp
        }
    }
}
