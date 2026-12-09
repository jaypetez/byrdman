package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Level
import com.jaypetez.byrdman.core.PowerUps
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.PowerRings
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Upgrade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Batch 30 drawn for real: mega (the big bird), the rocket (its flame), the HUD's timer rings, the
 * pickups (and none in Iron), and the shop's power-up shelf. Frames are saved as PNGs (app files
 * dir, `frames/powerups-*.png`) for a person to look at.
 */
@RunWith(AndroidJUnit4::class)
class PowerUpRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }
    private val scale = 1080f / (Config.VIEW_ROWS * Config.TILE)

    private fun draw(g: Game, w: Int = 1920): Bitmap {
        val bmp = Bitmap.createBitmap(w, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        return bmp
    }

    private fun save(bmp: Bitmap, name: String) =
        File(outDir, "powerups-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun level(vararg rows: String): Level {
        val width = 300
        return Level.fromRows(*(rows.map { it.padEnd(width, '.') } + "#".repeat(width) + "#".repeat(width)).toTypedArray())
    }

    /** A running game on [lvl] stepped (and its effects ticked) until [cond]. */
    private fun play(g: Game, limit: Int = 2000, cond: (Game) -> Boolean): Game {
        g.step(Input.JUMP)
        g.step(Input.NONE)
        var n = 0
        while (!cond(g)) {
            check(n++ < limit) { "never got there (tick ${g.tick})" }
            g.step(Input.NONE)
            renderer.onTick(g)
        }
        return g
    }

    private fun near(c: Int, target: Int, tol: Int = 40) =
        abs(Color.red(c) - Color.red(target)) <= tol && abs(Color.green(c) - Color.green(target)) <= tol && abs(Color.blue(c) - Color.blue(target)) <= tol

    /** Pixels of [color] (roughly) within a circle of [r] px about ([cx], [cy]). */
    private fun countIn(bmp: Bitmap, cx: Float, cy: Float, r: Float, color: Int): Int {
        var n = 0
        for (y in (cy - r).toInt()..(cy + r).toInt()) for (x in (cx - r).toInt()..(cx + r).toInt()) {
            if (x !in 0 until bmp.width || y !in 0 until bmp.height) continue
            if (hypot(x - cx, y - cy) <= r && near(bmp.getPixel(x, y), color)) n++
        }
        return n
    }

    private fun ring(i: Int, zen: Boolean = false) = Triple(PowerRings.centerX(i) * scale, PowerRings.centerY(zen) * scale, PowerRings.RADIUS * scale)

    @Test
    fun megaIsDrawnBig_withItsRingOnTheHud() {
        val g = play(Game.custom(level("...g"), powerUps = PowerUps(on = true, mega = 2))) { GameEvent.MEGA in it.events }
        repeat(30) { g.step(Input.NONE); renderer.onTick(g) }
        val bmp = draw(g)
        save(bmp, "mega")
        assertEquals(Config.MEGA_SCALE, renderer.lastDrawnScale, 0f)
        assertEquals(1, renderer.ringsDrawn)
        val (cx, cy, r) = ring(0)
        val arc = countIn(bmp, cx, cy, r, PowerRings.Ring.MEGA.color)
        assertTrue("the mega ring's gold arc is drawn ($arc px)", arc > 200)
        // Inside the arc, between it and the icon, the disc is dark over the bright sky.
        val disc = bmp.getPixel((cx - 0.39f * r).toInt(), (cy + 0.39f * r).toInt())
        assertTrue("dark disc: ${Integer.toHexString(disc)}", Color.red(disc) + Color.green(disc) + Color.blue(disc) < 120)
        val plain = play(Game.custom(level("...."))) { it.tick > 40 }
        draw(plain)
        assertEquals(1f, renderer.lastDrawnScale, 0f)
        assertEquals(0, renderer.ringsDrawn)
    }

    @Test
    fun theRocketHasAFlame_andTheHudShowsEveryRingRunning() {
        val g = play(Game.custom(level("...G..g..y"), powerUps = PowerUps(on = true, rocket = 3))) { GameEvent.ROCKET in it.events }
        repeat(20) { g.step(Input.NONE); renderer.onTick(g) }
        assertTrue(g.magnetTicks > 0 && g.megaTicks > 0 && g.rocketTicks > 0)
        val bmp = draw(g)
        save(bmp, "hud")
        assertEquals(3, renderer.ringsDrawn)
        for ((i, ringKind) in listOf(PowerRings.Ring.MAGNET, PowerRings.Ring.MEGA, PowerRings.Ring.ROCKET).withIndex()) {
            val (cx, cy, r) = ring(i)
            assertTrue("$ringKind ring in place $i", countIn(bmp, cx, cy, r, ringKind.color) > 150)
        }
        // The flame: orange, just behind (left of) the bird.
        val px = (Config.PLAYER_SCREEN_X) * scale
        val py = 1080 - (g.player.y + 4f) * scale
        val flame = countIn(bmp, px - 6 * scale, py, 6 * scale, Color.rgb(247, 118, 34))
        assertTrue("a flame behind him ($flame px)", flame > 30)

        val rocketOnly = play(Game.custom(level("...y"), powerUps = PowerUps.ON)) { GameEvent.ROCKET in it.events }
        repeat(25) { rocketOnly.step(Input.NONE); renderer.onTick(rocketOnly) }
        save(draw(rocketOnly), "rocket")
        assertEquals(1, renderer.ringsDrawn)
    }

    @Test
    fun ringsHoldStill_withReducedMotionOrNot() {
        val g = play(Game.custom(level("...g"), powerUps = PowerUps.ON)) { GameEvent.MEGA in it.events }
        repeat(50) { g.step(Input.NONE) }
        val (cx, cy, r) = ring(0)
        fun ringPixels(): IntArray {
            val bmp = draw(g)
            val side = (2 * r).toInt()
            val out = IntArray(side * side)
            bmp.getPixels(out, 0, side, (cx - r).toInt(), (cy - r).toInt(), side, side)
            return out
        }
        renderer.reducedMotion = false
        val a = ringPixels()
        val b = ringPixels()
        renderer.reducedMotion = true
        val c = ringPixels()
        renderer.reducedMotion = false
        assertTrue("the same state draws the same ring (nothing pulses)", a.contentEquals(b))
        assertTrue("and reduced motion draws it the same (it never moves)", a.contentEquals(c))
    }

    @Test
    fun ironDrawsNoMegaOrRocketPickup_butItsPlacedMagnet() {
        val rows = arrayOf(".....G...g...y")
        // Running (the start screen's panel is gone), the pickups still ahead.
        val stage = play(Game.custom(level(*rows))) { it.tick >= 2 }
        val iron = play(Game.custom(level(*rows), iron = true)) { it.tick >= 2 }
        // Iron with only its placed magnet: a magnet works there as it always did, so it is drawn.
        val ironEmpty = play(Game.custom(level(".....G"), iron = true)) { it.tick >= 2 }
        val a = draw(stage)
        save(a, "pickups")
        val b = draw(iron)
        val c = draw(ironEmpty)
        // The world part of the frame (below the HUD rows).
        fun count(bmp: Bitmap, color: Int): Int {
            var n = 0
            for (y in 300 until 1080 step 2) for (x in 0 until 1920 step 2) if (near(bmp.getPixel(x, y), color, 20)) n++
            return n
        }
        for (k in listOf(PowerRings.Ring.MEGA, PowerRings.Ring.ROCKET)) {
            // The sky may hold some of a colour (the sun): count against the same frame with no mega or rocket.
            assertTrue("$k pickup drawn in a stage", count(a, k.color) > count(c, k.color) + 20)
            assertEquals("$k pickup not drawn in Iron", count(c, k.color), count(b, k.color))
        }
        val bare = play(Game.custom(level("."), iron = true)) { it.tick >= 2 }
        assertTrue("the placed magnet is drawn in Iron", count(b, PowerRings.Ring.MAGNET.color) > count(draw(bare), PowerRings.Ring.MAGNET.color) + 20)
        // Not only those colours: the Iron frame is the magnet-only Iron frame, pixel for pixel, below the HUD.
        val rowsB = IntArray(1920 * 700)
        val rowsC = IntArray(1920 * 700)
        b.getPixels(rowsB, 0, 1920, 0, 380, 1920, 700)
        c.getPixels(rowsC, 0, 1920, 0, 380, 1920, 700)
        assertTrue("Iron draws nothing where its mega and rocket stand", rowsB.contentEquals(rowsC))
    }

    @Test
    fun theRingsAllocateNothingPerFrame() {
        val busy = play(Game.custom(level("...G..g..y"), powerUps = PowerUps.ON)) { GameEvent.ROCKET in it.events }
        // The same level in Iron: the same things in view (listing them costs the same), none picked up or drawn.
        val calm = play(Game.custom(level("...G..g..y"), iron = true)) { it.tick >= busy.tick }
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // Counted on this (the drawing) thread only, so other threads can't add to it (issue #65).
        fun perFrame(g: Game): Long = Allocations.perFrame { renderer.draw(canvas, g, demo = false) }
        renderer.draw(canvas, busy, demo = false)
        assertEquals(3, renderer.ringsDrawn)
        val a = perFrame(busy)
        val b = perFrame(calm)
        assertTrue("three rings, a big bird and a flame allocate ${a - b} more bytes a frame ($a vs $b)", kotlin.math.abs(a - b) < 16)
    }

    @Test
    fun theShopsPowerUpShelf() {
        for ((w, tag) in listOf(1920 to "", 1440 to "-4x3")) {
            val p = Progress.decode("v=5;0-1=3;wallet=700")
            p.upgrades.buy(Upgrade.MAGNET, p.goals)
            p.upgrades.buy(Upgrade.MAGNET, p.goals)
            val menu = Menu(Content.default, p)
            menu.press("shop")
            menu.press("shop:power-ups")
            menu.press("item:mega")
            val bmp = Bitmap.createBitmap(w, 1080, Bitmap.Config.ARGB_8888)
            renderer.drawMenu(Canvas(bmp), menu)
            save(bmp, "shop$tag")
            // Each card's ring is drawn: its colour shows in the grid.
            for (k in listOf(PowerRings.Ring.MAGNET, PowerRings.Ring.MEGA, PowerRings.Ring.ROCKET)) {
                var n = 0
                for (y in 0 until 1080 step 2) for (x in 0 until w step 2) if (near(bmp.getPixel(x, y), k.color, 20)) n++
                assertTrue("$k on the shelf ($n)", n > 30)
            }
            menu.press("shopAction")
            val confirm = Bitmap.createBitmap(w, 1080, Bitmap.Config.ARGB_8888)
            renderer.drawMenu(Canvas(confirm), menu)
            save(confirm, "shop-confirm$tag")
            assertEquals("TAP AGAIN TO UPGRADE", menu.upgradeAction(Upgrade.MEGA).first)
        }
    }
}
