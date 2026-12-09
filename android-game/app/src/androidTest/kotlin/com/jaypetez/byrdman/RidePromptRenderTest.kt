package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Credits
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.RideKind
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.ui.Button
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.RidePrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Launch batch 04, drawn for real: a ride's prompt goes up when the bird gets on (#204), and the
 * credits flight waiting for its first tap draws none of the credits roll under its card (#222).
 */
@RunWith(AndroidJUnit4::class)
class RidePromptRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val canvas = Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888))

    @Test
    fun gettingOnTheGliderDrawsItsPrompt() {
        val g = Game.stage("1-3")
        val bot = Autopilot()
        renderer.reset()
        var n = 0
        while (g.ride == null && g.phase != Phase.FINISHED && n++ < 60 * 200) {
            g.step(if (g.phase == Phase.READY) Input.JUMP else bot.decide(g))
            renderer.onTick(g)
        }
        assertEquals(RideKind.GLIDER, g.ride)
        renderer.draw(canvas, g, demo = false)
        assertEquals(RidePrompt.of(RideKind.GLIDER).title, renderer.ridePromptDrawn)
        // A goal toast while the prompt is up goes elsewhere: the renderer hands the drawn panel to the
        // toast layout (its centre strip stands in for the panel, whatever the text's width).
        val menu = Menu(Content.default, Progress()).apply { press("stage:0-1") }
        val centre = RidePrompt.panel(1920f, 1080f, 40f)
        for (wide in listOf(300f, 900f)) {
            val toast = renderer.toastBox(menu, 1920f, wide, playing = true)
            assertFalse("a ${wide.toInt()} px toast ($toast) clear of the prompt", overlaps(toast, centre))
        }
        // Gone once its time is up (still on the glider).
        repeat(RidePrompt.SHOW_TICKS) { if (g.ride != null) { g.step(bot.decide(g)); renderer.onTick(g) } }
        assertEquals(RideKind.GLIDER, g.ride)
        assertEquals(Phase.RUNNING, g.phase)
        renderer.draw(canvas, g, demo = false)
        assertNull(renderer.ridePromptDrawn)
    }

    private fun overlaps(a: Button, b: Button) = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    @Test
    fun theCreditsStartCardHasNoRollBehindIt() {
        val g = Game.stage(Credits.STAGE_ID)
        assertEquals(Phase.READY, g.phase)
        renderer.reset()
        renderer.draw(canvas, g, demo = false)
        assertEquals("no credits line under the start card", 0, renderer.creditsLinesDrawn)
        assertEquals(1, renderer.readyLayout(1920f, 1080f, credits = true).rows.size)
    }
}
