package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.TileArt
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Level
import com.jaypetez.byrdman.core.Motion
import com.jaypetez.byrdman.core.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs
import kotlin.math.floor

/**
 * World 10 drawn for real (batch 39): the tower's brass floors and belts, a piston's rod drawn
 * exactly as the box that hurts, a pendulum's rod behind the bird riding its bob, a rung bell's
 * tint, and the Mecha Crow King in each phase, his stagger, his phase-3 bell and his defeat. Frames
 * are saved as PNGs (app files dir, `frames/clock-*.png`).
 */
@RunWith(AndroidJUnit4::class)
class ClockRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }

    private fun draw(g: Game): Bitmap {
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        return bmp
    }

    private fun save(bmp: Bitmap, name: String) =
        File(outDir, "clock-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun playTo(g: Game, limit: Int = 60 * 200, cond: (Game) -> Boolean) {
        val bot = Autopilot()
        var n = 0
        while (!cond(g)) {
            check(n++ < limit && g.phase != Phase.FINISHED) { "never got there in ${g.stageId} (tick ${g.tick})" }
            g.step(bot.decide(g))
            renderer.onTick(g)
        }
    }

    /** The renderer's camera for [g] (no shake: [GameRenderer.reset] first): world to screen pixels. */
    private val scale = 1080f / (Config.VIEW_ROWS * Config.TILE)
    private fun camX(g: Game) = floor((g.player.x - Config.PLAYER_SCREEN_X) * scale) / scale
    private fun sx(g: Game, x: Float) = (x - camX(g)) * scale
    private fun sy(y: Float) = 1080f - y * scale

    @Test
    fun theTowerIsDrawnOnItsBrassFloorsWithItsBelts() {
        val g = Game.stage("10-1")
        playTo(g) { it.player.x > 40 * Config.TILE }
        renderer.reset()
        val frame = draw(g)
        save(frame, "10-1")
        assertEquals(TileArt.CLOCK, renderer.theme)
        assertTrue("a belt", renderer.clock.beltDrawn)
    }

    @Test
    fun withReducedMotionABeltHoldsStill() {
        val g = Game.custom(Level.fromRows(".".repeat(60), "]".repeat(60), "#".repeat(60)))
        g.step(Input.JUMP)
        renderer.reducedMotion = true
        try {
            renderer.reset()
            // The same camera, five ticks of the run's clock apart: the band's chevrons are where they were.
            val a = draw(g)
            val clock = Game::class.java.getDeclaredField("tick").apply { isAccessible = true }
            clock.setInt(g, g.tick + 5)
            val b = draw(g)
            val y = sy(2 * Config.TILE - 3f).toInt()
            for (x in 400 until 1400 step 2) assertEquals("at $x", a.getPixel(x, y), b.getPixel(x, y))
            // Without it they drift the belt's way (so the check above can fail).
            renderer.reducedMotion = false
            val c = draw(g)
            clock.setInt(g, g.tick - 5)
            val d = draw(g)
            assertTrue("the chevrons drift", (400 until 1400 step 2).any { c.getPixel(it, y) != d.getPixel(it, y) })
        } finally {
            renderer.reducedMotion = false
        }
    }

    @Test
    fun aPistonsRodIsDrawnExactlyWhereItHurts() {
        val level = Level.fromRows(".".repeat(60), ".".repeat(16) + "\\" + ".".repeat(43), "#".repeat(60), "#".repeat(60))
        val p = level.entities.single { it.kind == EntityKind.PISTON }
        val start = (0 until 3600).first { s -> Motion.pistonState(p, s + 3) == Motion.Spout.FLAME }
        val g = Game.custom(level, startTick = start)
        g.step(Input.JUMP)
        repeat(3) { g.step(Input.NONE) }
        assertEquals(Motion.Spout.FLAME, Motion.pistonState(p, g.hazardTick))
        renderer.reset()
        val frame = draw(g)
        save(frame, "piston")
        assertTrue(renderer.clock.pistonDrawn)
        // The rod as drawn is the piston's box, mapped to the screen.
        val r = renderer.clock.pistonRod
        val x = Motion.pistonX(p)
        val y = Motion.pistonY(p, false)
        assertEquals(sx(g, x), r.left, 1f)
        assertEquals(sx(g, x + Config.PISTON_W), r.right, 1f)
        assertEquals(sy(y + Config.PISTON_REACH), r.top, 1f)
        assertEquals(sy(y), r.bottom, 1f)
        // And its steel is there on the screen, in the middle of that box.
        val mid = frame.getPixel(r.centerX().toInt(), r.centerY().toInt())
        assertTrue("steel: ${Integer.toHexString(mid)}", Color.red(mid) > 200 && Color.green(mid) > 200 && Color.blue(mid) > 200)
    }

    @Test
    fun aPendulumsRodIsBehindTheBirdRidingItsBob() {
        val g = Game.stage("10-3")
        val pend = g.level.entities.first { it.kind == EntityKind.PENDULUM }
        playTo(g) { it.player.platform == pend.id && it.player.onGround }
        renderer.reset()
        // Where the rod meets the bird's body: up from the bob towards the pivot, through him.
        val bobX = Motion.pendulumBobX(pend, g.hazardTick)
        val bobY = Motion.pendulumBobY(pend, g.hazardTick)
        val px = pend.x + Config.TILE / 2
        val py = pend.y + Config.TILE / 2
        val t = (g.player.y + 12f - bobY) / (py - bobY)
        val wx = bobX + (px - bobX) * t
        val at = (sx(g, wx).toInt()) to (sy(g.player.y + 12f).toInt())
        val with = draw(g)
        renderer.drawPlayer = false
        val without = try { draw(g) } finally { renderer.drawPlayer = true }
        save(with, "10-3-bob")
        assertTrue(renderer.clock.rodDrawn && renderer.clock.bobDrawn)
        // Without the bird, the rod's dark wood is there; with him, his sprite covers it.
        fun rodColour(c: Int) = abs(Color.red(c) - 54) < 30 && abs(Color.green(c) - 44) < 30 && abs(Color.blue(c) - 34) < 30 ||
            abs(Color.red(c) - 120) < 20 && abs(Color.green(c) - 96) < 20 && abs(Color.blue(c) - 60) < 20
        val near = (-3..3).map { without.getPixel(at.first + it, at.second) }
        assertTrue("the rod passes behind him: ${near.map(Integer::toHexString)}", near.any(::rodColour))
        assertTrue("he is drawn over it", (-3..3).any { with.getPixel(at.first + it, at.second) != without.getPixel(at.first + it, at.second) })
    }

    @Test
    fun aRungBellTintsTheTowerSteadilyWhileItsSlowLasts() {
        val g = Game.custom(Level.fromRows(".".repeat(10) + "\"" + ".".repeat(49), ".".repeat(60), "#".repeat(60), "#".repeat(60)))
        g.step(Input.JUMP)
        g.step(Input.NONE)
        g.step(Input.THROW)
        var n = 0
        while (g.slowTicks == 0 && n++ < 60) g.step(Input.NONE)
        assertTrue(g.slowTicks > 0)
        draw(g)
        assertTrue("the tint", renderer.clock.tintDrawn)
        save(draw(g), "bell")
        // It stays on, the same, for the whole slow (no flashing), and is gone after it.
        repeat(60) { g.step(Input.NONE); draw(g); assertTrue(renderer.clock.tintDrawn) }
        while (g.slowTicks > 0) g.step(Input.NONE)
        draw(g)
        assertTrue(!renderer.clock.tintDrawn)
    }

    @Test
    fun theCrowKingIsDrawnInEachPhaseStaggersAndFallsApart() {
        val g = Game.practice("10-5", 2)
        val seen = HashSet<String>()
        var stagger = false
        var bell = false
        playTo(g, limit = 60 * 120) {
            draw(it)
            seen += renderer.clock.drawn
            stagger = stagger || renderer.clock.staggerDrawn
            bell = bell || renderer.clock.kingBellDrawn
            if (renderer.clock.staggerDrawn && it.bossPhase == 1) save(draw(it), "king-stagger")
            GameEventSeen.defeated(it)
        }
        assertTrue("every phase's suit: $seen", listOf("king1a", "king2a", "king3a").all { it in seen })
        assertTrue("the stagger", stagger)
        assertTrue("phase 3's bell", bell)
        assertTrue("his gears: $seen", "gearSaw" in seen && "gearSpin" in seen)
        // Beaten: his suit falls apart and the little crow flaps away.
        draw(g)
        assertTrue("the wreck", renderer.clock.wreckDrawn)
        save(draw(g), "king-wreck")
        repeat(ClockPainter.WRECK_TICKS + 5) { g.step(Input.NONE) }
        draw(g)
        assertTrue("gone after", !renderer.clock.wreckDrawn)
    }

    private object GameEventSeen {
        fun defeated(g: Game) = com.jaypetez.byrdman.core.GameEvent.BOSS_DEFEATED in g.events
    }
}
