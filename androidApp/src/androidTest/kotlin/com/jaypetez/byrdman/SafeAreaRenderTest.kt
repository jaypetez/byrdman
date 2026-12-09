package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.HudLayout
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.SafeArea
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Settings
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #135 and #195, drawn: with a phone's safe area (a 136 px punch hole on the left and the bars) and
 * the phone's larger HUD, the HUD and the pause button are drawn where the layouts (and so the taps)
 * put them: every pixel the HUD or the menu adds lies inside the moved rectangles, none in the insets.
 */
@RunWith(AndroidJUnit4::class)
class SafeAreaRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val w = 2400
    private val h = 1080
    private val safe = SafeArea(left = 136f, top = 63f, bottom = 63f)

    private fun playTo(g: Game, cond: (Game) -> Boolean): Boolean {
        val bot = Autopilot()
        var n = 0
        while (!cond(g)) {
            if (n++ >= 60 * 60 || g.phase == Phase.FINISHED) return false
            g.step(bot.decide(g))
            renderer.onTick(g)
        }
        return true
    }

    private fun menu(): Menu = Menu(Content.default, Progress(mapOf("1-1" to 1)), Settings(tutorialDone = true)).apply {
        safe = this@SafeAreaRenderTest.safe
        hudMinUnit = HudLayout.minUnit(2.625f)
        press("play")
        press("stage:1-1")
    }

    private fun frame(g: Game, hud: Boolean, menu: Menu?): Bitmap {
        renderer.showHud = hud
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        renderer.draw(c, g, demo = false)
        if (menu != null) renderer.drawMenu(c, menu)
        renderer.showHud = true
        return bmp
    }

    private fun inside(x: Int, y: Int, b: com.jaypetez.byrdman.ui.Button, slack: Float = 2f) =
        x >= b.left - slack && x <= b.right + slack && y >= b.top - slack && y <= b.bottom + slack

    @Test
    fun theHudAndThePauseButtonAreDrawnInsideTheSafeArea() {
        renderer.safe = safe
        renderer.hudMinUnit = HudLayout.minUnit(2.625f)
        val m = menu()
        assertTrue(m.screen is Screen.Playing)
        val g = Game.stage("1-1")
        assertTrue(playTo(g) { it.phase == Phase.RUNNING && it.tick > 90 })

        // The HUD: every pixel it adds lies in its columns, moved into the safe area.
        val iw = safe.width(w.toFloat())
        val ih = safe.height(h.toFloat())
        val unit = m.hudUnit(ih)
        val columns = listOf(HudLayout.leftColumn(iw, ih, unit), HudLayout.rightColumn(iw, ih, unit)).map(safe::toScreen)
        val with = frame(g, hud = true, menu = null)
        val without = frame(g, hud = false, menu = null)
        var hud = 0
        for (y in 0 until h) for (x in 0 until w) {
            if (with.getPixel(x, y) == without.getPixel(x, y)) continue
            hud++
            assertTrue("a HUD pixel at ($x, $y) in the inset", x >= safe.left - 2 && y >= safe.top - 2)
            assertTrue("a HUD pixel at ($x, $y) outside the moved columns $columns", columns.any { inside(x, y, it) })
        }
        assertTrue("the HUD drawn ($hud px)", hud > 1000)

        // The pause button: every pixel the menu adds lies on it, where Menu.buttons (the taps) has it.
        val pause = m.buttons(w.toFloat(), h.toFloat()).single { it.id == "pause" }
        val withMenu = frame(g, hud = true, menu = m)
        var added = 0
        for (y in 0 until h) for (x in 0 until w) {
            if (withMenu.getPixel(x, y) == with.getPixel(x, y)) continue
            added++
            assertTrue("a menu pixel at ($x, $y) off the pause button $pause", inside(x, y, pause, slack = 4f))
        }
        assertTrue("the pause button drawn ($added px)", added > 200)
    }
}
