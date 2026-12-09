package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Motion
import com.jaypetez.byrdman.core.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Drawing between ticks for real (#170): a frame drawn part way from one tick to the next puts the
 * bird part way, through the view's [GameView.drawFrame] as the loop calls it, and everything that
 * follows the bird (the ghost, the King's bell, the dark's lantern) goes with him.
 */
@RunWith(AndroidJUnit4::class)
class BlendRenderTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val renderer = GameRenderer(context.assets)
    private val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)

    private val ground = "#".repeat(200)

    /** A flat run, started and running. */
    private fun running(rows: Array<String> = arrayOf(".".repeat(200), ground, ground)): Game =
        Game.fromRows(*rows).also { g ->
            g.step(Input.JUMP)
            repeat(30) { g.step(Input.NONE) }
        }

    /** Steps [g] (and [ghost]) one tick and tells the renderer, as the view does. */
    private fun tick(g: Game, ghost: Game? = null, input: Input = Input.NONE) {
        g.step(input)
        ghost?.step(Input.NONE)
        renderer.onTick(g, ghost)
    }

    @Test
    fun aFrameDrawnHalfWayBetweenTwoTicksDrawsTheBirdBetweenThem() {
        lateinit var view: GameView
        // No surface: the view's own loop never runs, so only these frames draw.
        instrumentation.runOnMainSync { view = GameView(context) }
        view.manualTicks = true
        view.setGame(running())
        view.step(1)
        val before = view.withGame { it.player.x }
        view.step(1)
        val now = view.withGame { it.player.x }
        assertTrue("he runs ($before -> $now)", now > before)
        // Drawn and read under the game's lock, so no other frame can slip in between.
        val half = view.withGame { view.drawFrame(Canvas(bmp), 0.5f); view.drawnPlayerX }
        assertTrue("half way: $before < $half < $now", half > before && half < now)
        val whole = view.withGame { view.drawFrame(Canvas(bmp), 1f); view.drawnPlayerX }
        assertEquals("a whole tick: where he is", now, whole, 0f)
    }

    @Test
    fun theGhostIsDrawnBetweenItsTicksToo() {
        val g = running()
        val ghost = running()
        repeat(2) { tick(g, ghost) }
        val before = ghost.player.x
        tick(g, ghost)
        val now = ghost.player.x
        assertTrue("the ghost runs ($before -> $now)", now > before)
        renderer.draw(Canvas(bmp), g, demo = false, ghost = ghost, fraction = 0.5f)
        assertTrue(renderer.ghostDrawn)
        val x = renderer.drawnGhostX
        assertTrue("half way: $before < $x < $now", x > before && x < now)
        renderer.draw(Canvas(bmp), g, demo = false, ghost = ghost, fraction = 1f)
        assertEquals(now, renderer.drawnGhostX, 0f)
    }

    @Test
    fun theLanternIsRoundTheBirdWhereHeIsDrawn() {
        // A dark section from column 2 (as GimmickRenderTest's).
        val dark = "..D" + ".".repeat(197)
        val g = running(arrayOf(dark, ground, ground))
        repeat(60) { tick(g) }
        renderer.draw(Canvas(bmp), g, demo = false, fraction = 0.5f)
        assertTrue("in the dark", renderer.gimmicks.darkDrawn)
        val shift = renderer.drawnPlayerX - g.player.x
        assertTrue("drawn between ticks (shift $shift)", shift < 0f)
        assertEquals(g.player.centerX + shift, renderer.gimmicks.lanternX, 1e-3f)
    }

    @Test
    fun theKingsBellHangsAheadOfTheBirdWhereHeIsDrawn() {
        val g = Game.practice("10-5", 2)
        val bot = Autopilot()
        var n = 0
        var lastX = g.player.x
        // Into his last phase, on a tick the bird moved forward.
        while (!(g.kingBellUp && g.phase == Phase.RUNNING && g.player.x > lastX)) {
            check(n++ < 60 * 200 && g.phase != Phase.FINISHED) { "never reached the bell (tick ${g.tick})" }
            lastX = g.player.x
            tick(g, input = bot.decide(g))
        }
        renderer.draw(Canvas(bmp), g, demo = false, fraction = 0.5f)
        assertTrue("the bell", renderer.clock.kingBellDrawn)
        val shift = renderer.drawnPlayerX - g.player.x
        assertTrue("drawn between ticks (shift $shift)", shift < 0f)
        assertEquals(Motion.kingBellX(g.player.centerX + shift), renderer.clock.kingBellX, 1e-3f)
    }
}
