package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Level
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.RideKind
import com.jaypetez.byrdman.core.Tile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The rides (batch 31) drawn for real: the glider (1-3), the bubble (1-4), the snowboard mid-flip,
 * the mine cart on its rails (4-3) and over lava (5-4). Each vehicle is drawn round the bird (and
 * only while riding), reads against what is behind it, with reduced motion too, and costs no
 * allocations a frame. Frames are saved as PNGs (app files dir, `rides/ride-*.png`).
 */
@RunWith(AndroidJUnit4::class)
class RideRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "rides").apply { mkdirs() }
    private val scale = 1080f / (Config.VIEW_ROWS * Config.TILE)
    private val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bmp)

    @After
    fun tearDown() {
        renderer.reducedMotion = false
        renderer.drawRide = true
    }

    private fun draw(g: Game): IntArray {
        renderer.draw(canvas, g, demo = false)
        val px = IntArray(1920 * 1080)
        bmp.getPixels(px, 0, 1920, 0, 0, 1920, 1080)
        return px
    }

    private fun save(g: Game, name: String) {
        renderer.draw(canvas, g, demo = false)
        File(outDir, "ride-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Plays [g] with the autopilot until [cond] holds (fails after [limit] ticks). */
    private fun playTo(g: Game, limit: Int = 60 * 150, cond: (Game) -> Boolean) {
        val bot = Autopilot()
        var n = 0
        while (!cond(g)) {
            check(n++ < limit && g.phase != Phase.FINISHED) { "never got there in ${g.stageId} (tick ${g.tick})" }
            g.step(bot.decide(g))
            renderer.onTick(g)
        }
    }

    private fun channel(v: Int): Double {
        val s = v / 255.0
        return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
    }

    private fun contrast(a: Int, b: Int): Double {
        fun l(c: Int) = 0.2126 * channel(Color.red(c)) + 0.7152 * channel(Color.green(c)) + 0.0722 * channel(Color.blue(c))
        return (maxOf(l(a), l(b)) + 0.05) / (minOf(l(a), l(b)) + 0.05)
    }

    /** The bird's box on screen, widened to hold any vehicle (the glider's wing, the bubble, a spinning board). */
    private fun near(g: Game, x: Int, y: Int): Boolean {
        val p = g.player
        val cx = Config.PLAYER_SCREEN_X + Config.PLAYER_W / 2
        val left = ((cx - 30f) * scale).toInt()
        val right = ((cx + 30f) * scale).toInt()
        val top = (1080 - (p.y + 52f) * scale).toInt()
        val bottom = (1080 - (p.y - 10f) * scale).toInt()
        return x in left..right && y in top..bottom
    }

    /** What the vehicle adds to a frame of [g]: pixels changed near the bird, those that read (contrast 3+), and any changed elsewhere. */
    private data class Vehicle(val changed: Int, val readable: Int, val elsewhere: Int)

    private fun vehicle(g: Game): Vehicle {
        renderer.drawRide = true
        val on = draw(g)
        renderer.drawRide = false
        val off = draw(g)
        renderer.drawRide = true
        var changed = 0
        var readable = 0
        var elsewhere = 0
        for (i in on.indices) {
            if (on[i] == off[i]) continue
            if (near(g, i % 1920, i / 1920)) {
                changed++
                if (contrast(on[i], off[i]) >= 3.0) readable++
            } else {
                elsewhere++
            }
        }
        return Vehicle(changed, readable, elsewhere)
    }

    /** The vehicle is there round the bird, and reads, with reduced motion off and on. */
    private fun assertVehicle(g: Game, what: String, minChanged: Int = 1500, minReadable: Int = 600) {
        for (still in listOf(false, true)) {
            renderer.reducedMotion = still
            val v = vehicle(g)
            assertTrue("$what (reduced motion $still) is drawn round the bird: $v", v.changed > minChanged)
            assertTrue("$what (reduced motion $still) reads against what is behind it: $v", v.readable > minReadable)
            assertEquals("$what (reduced motion $still) is drawn only round the bird: $v", 0, v.elsewhere)
        }
        renderer.reducedMotion = false
    }

    /** Drawing the vehicle costs no allocations a frame (counted on this thread only). */
    private fun assertNoAllocations(g: Game, what: String) {
        for (still in listOf(false, true)) {
            renderer.reducedMotion = still
            renderer.drawRide = true
            val a = Allocations.perFrame(frames = 120, warmUp = 20) { renderer.draw(canvas, g, demo = false) }
            renderer.drawRide = false
            val b = Allocations.perFrame(frames = 120, warmUp = 20) { renderer.draw(canvas, g, demo = false) }
            renderer.drawRide = true
            assertTrue("$what (reduced motion $still) allocates ${a - b} more bytes a frame ($a vs $b)", kotlin.math.abs(a - b) < 16)
        }
        renderer.reducedMotion = false
    }

    @Test
    fun aGliderFlies_onlyWhileRiding() {
        val g = Game.stage("1-3")
        // Not riding yet: no vehicle at all.
        playTo(g) { it.tick > 60 && it.ride == null && it.phase == Phase.RUNNING }
        assertEquals(Vehicle(0, 0, 0), vehicle(g))
        assertTrue(renderer.rides.drawn.isEmpty())
        playTo(g) { it.ride == RideKind.GLIDER && !it.player.onGround && it.player.y > 3 * Config.TILE && !it.rideLanding }
        save(g, "glider")
        assertTrue("the wing: ${renderer.rides.drawn}", "glider" in renderer.rides.drawn)
        assertVehicle(g, "the glider")
        assertNoAllocations(g, "the glider")
    }

    @Test
    fun aBubbleFloats_andItsDodgeStreaksOnlyWithoutReducedMotion() {
        val g = Game.stage("1-4")
        playTo(g) { it.ride == RideKind.BUBBLE && it.dashTicks == 0 && it.dashCooldown == 0 && !it.rideLanding }
        g.step(Input.NONE)
        renderer.onTick(g)
        save(g, "bubble")
        assertTrue(renderer.rides.bubbleDrawn)
        assertFalse(renderer.rides.streakDrawn)
        assertVehicle(g, "the bubble")
        // A dodge.
        g.step(Input.JUMP)
        renderer.onTick(g)
        assertTrue(GameEvent.DODGE in g.events)
        g.step(Input.JUMP)
        renderer.onTick(g)
        assertTrue(g.dashTicks > 0)
        renderer.draw(canvas, g, demo = false)
        assertTrue("a streak behind it", renderer.rides.streakDrawn)
        save(g, "bubble-dodge")
        renderer.reducedMotion = true
        renderer.draw(canvas, g, demo = false)
        assertTrue(renderer.rides.bubbleDrawn)
        assertFalse("no streak with reduced motion", renderer.rides.streakDrawn)
        renderer.reducedMotion = false
        assertNoAllocations(g, "the dodging bubble")
    }

    /** A snowboard ride (world 3, so in the snow) off a high bank, for air to flip in. */
    private fun boardGame(): Game {
        val rows = listOf(
            ".".repeat(200), ".".repeat(200), ".".repeat(200),
            (".....3" + ".".repeat(144) + "0").padEnd(200, '.'),
            "#".repeat(40) + ".".repeat(160), "#".repeat(40) + ".".repeat(160),
            "#".repeat(200), "#".repeat(200),
        )
        val content = Content.parse("=== t\n" + rows.joinToString("\n") + "\n", "=== 3-9 Snow test\nt\n")
        return Game.stage("3-9", content).also { it.step(Input.JUMP); it.step(Input.NONE) }
    }

    @Test
    fun aSnowboardSpinsThroughAFlip_andHoldsATrickPoseWithReducedMotion() {
        val g = boardGame()
        var n = 0
        while (g.player.x <= 37 * Config.TILE) { g.step(Input.NONE); check(n++ < 2000) }
        assertEquals(RideKind.BOARD, g.ride)
        assertVehicle(g, "the board on the ground", 800, 300)
        repeat(20) { g.step(Input.JUMP); renderer.onTick(g) }
        g.step(Input.NONE)
        g.step(Input.JUMP)
        assertTrue(GameEvent.FLIP in g.events)
        while (g.flipTicks < Config.FLIP_TICKS / 3) g.step(Input.NONE)
        save(g, "board-flip")
        assertTrue("the board: ${renderer.rides.drawn}", "board" in renderer.rides.drawn)
        assertVehicle(g, "the board mid-flip", 800, 300)
        // Spinning, the bird and his board are turned a third of the way round; with reduced motion
        // they hold the trick pose instead, so the frames differ round the bird.
        val spin = draw(g)
        renderer.reducedMotion = true
        val still = draw(g)
        save(g, "board-flip-reduced")
        renderer.reducedMotion = false
        var differ = 0
        for (i in spin.indices) if (spin[i] != still[i] && near(g, i % 1920, i / 1920)) differ++
        assertTrue("the spin and the still pose differ ($differ)", differ > 500)
        assertNoAllocations(g, "the flipping board")
        // Landed, the trick pays and says so.
        val before = g.coinsCollected
        while (!g.player.onGround) { g.step(Input.NONE); renderer.onTick(g) }
        assertTrue(g.coinsCollected > before)
        assertEquals(g.coinsCollected - before, renderer.trickShown)
    }

    @Test
    fun aMineCartRollsOnItsRails() {
        val g = Game.stage("4-3")
        playTo(g) { it.ride == RideKind.CART && it.player.onGround && it.tileAt(Level.col(it.player.centerX), Level.row(it.player.y - 0.01f)) == Tile.RAIL }
        save(g, "cart")
        assertTrue("the cart and its rails: ${renderer.rides.drawn}", renderer.rides.drawn.containsAll(listOf("cart", "rail")))
        assertVehicle(g, "the cart")
        assertNoAllocations(g, "the cart")
    }

    @Test
    fun aMineCartOverLava() {
        val g = Game.stage("5-4")
        playTo(g, limit = 60 * 200) { gg ->
            val col = Level.col(gg.player.centerX)
            gg.ride == RideKind.CART && gg.player.onGround && gg.tileAt(col, 1) == Tile.RAIL && gg.tileAt(col, 0) == Tile.LAVA
        }
        save(g, "cart-lava")
        assertTrue(renderer.rides.drawn.containsAll(listOf("cart", "rail")))
        assertTrue("lava under the rails", renderer.volcano.lavaGlowDrawn)
        assertVehicle(g, "the cart over lava")
        assertNoAllocations(g, "the cart over lava")
    }

    /** How strongly the vehicle shows in [g]'s frame: the summed colour change it makes round the bird. */
    private fun vehicleStrength(g: Game): Long {
        renderer.drawRide = true
        val on = draw(g)
        renderer.drawRide = false
        val off = draw(g)
        renderer.drawRide = true
        var sum = 0L
        for (i in on.indices) {
            if (on[i] == off[i] || !near(g, i % 1920, i / 1920)) continue
            sum += Math.abs(Color.red(on[i]) - Color.red(off[i])) + Math.abs(Color.green(on[i]) - Color.green(off[i])) + Math.abs(Color.blue(on[i]) - Color.blue(off[i]))
        }
        return sum
    }

    @Test
    fun aRideFadesWithTheBirdWhileHeCantBeHit() {
        // Issue #70: a player who can't be hit is drawn steadily faded, never blinking, and his ride
        // fades with him (the cart, the glider's wing and struts, the bubble), not only the bird.
        // The game can't be put in that state from outside, so the test sets it on the same frame.
        val invincible = Game::class.java.getDeclaredField("invincibleTicks").apply { isAccessible = true }
        for ((stage, kind) in listOf("1-3" to RideKind.GLIDER, "1-4" to RideKind.BUBBLE)) {
            val g = Game.stage(stage)
            playTo(g) { it.ride == kind && !it.rideLanding }
            val plain = vehicleStrength(g)
            invincible.setInt(g, 60)
            val faded = vehicleStrength(g)
            invincible.setInt(g, 0)
            assertTrue("the $kind is drawn ($plain)", plain > 0)
            val ratio = faded.toFloat() / plain
            assertTrue("the $kind fades with the bird (${"%.2f".format(ratio)} of plain)", ratio in 0.15f..0.75f)
        }
    }
}
