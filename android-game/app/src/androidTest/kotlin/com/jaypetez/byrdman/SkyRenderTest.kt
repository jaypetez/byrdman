package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.SkySprites
import com.jaypetez.byrdman.art.TileArt
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Level
import com.jaypetez.byrdman.core.Motion
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageLook
import com.jaypetez.byrdman.core.Tile
import com.jaypetez.byrdman.core.TimeOfDay
import com.jaypetez.byrdman.core.Weather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * World 6 drawn for real: the castle stone theme over pits of open sky, bouncy clouds, lightning's
 * steady warning and bolt (never a strobe), the storm eagle and its strikes, reduced motion, and
 * no allocation per frame. Frames are saved as PNGs (app files dir, `frames/sky-*.png`).
 */
@RunWith(AndroidJUnit4::class)
class SkyRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }
    private val scale = 1080f / (Config.VIEW_ROWS * Config.TILE)
    private val t = Config.TILE

    private fun draw(g: Game): Bitmap {
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        return bmp
    }

    private fun save(bmp: Bitmap, name: String) =
        File(outDir, "sky-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** Plays [g] with the autopilot until [cond] holds (fails after [limit] ticks). */
    private fun playTo(g: Game, limit: Int = 60 * 120, cond: (Game) -> Boolean) {
        val bot = Autopilot()
        var n = 0
        while (!cond(g)) {
            check(n++ < limit && g.phase != Phase.FINISHED) { "never got there in ${g.stageId} (tick ${g.tick})" }
            g.step(bot.decide(g))
            renderer.onTick(g)
        }
    }

    private fun screenX(g: Game, x: Float) = ((x - g.player.x + Config.PLAYER_SCREEN_X) * scale).toInt()
    private fun screenY(y: Float) = (1080 - y * scale).toInt()

    private fun lum(c: Int) = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000f

    /** Lightning's colours, as `SkySpritesTest` measures them. */
    private fun electric(c: Int) = Color.red(c) >= 220 && Color.green(c) >= 200 &&
        (Color.blue(c) <= 120 || Color.green(c) >= 240 && Color.blue(c) <= 210 && Color.red(c) - Color.blue(c) >= 40)

    @Test
    fun aSkyStageIsCastleStoneWithBouncyCloudsOverPitsOfSky() {
        val g = Game.stage("6-1")
        playTo(g) { it.player.onGround && it.tick > 120 }
        renderer.reset()
        val first = draw(g)
        save(first, "6-1-stage")
        assertEquals(TileArt.SKY, renderer.theme)
        assertEquals(StageLook(TimeOfDay.NOON, Weather.WISPS), renderer.look)
        // The ground under the bird is cool castle stone (not grass), its crest paler still.
        val gx = ((Config.PLAYER_SCREEN_X + 6f) * scale).toInt()
        val stone = first.getPixel(gx, screenY(t / 2))
        assertTrue("castle stone: ${Integer.toHexString(stone)}", Color.blue(stone) >= Color.red(stone) && Color.green(stone) < Color.blue(stone) + 20 && lum(stone) > 90)
        assertTrue("a pale crest", lum(first.getPixel(gx, screenY(t * 2 - 3f))) > lum(stone) + 30)
        // A bouncy cloud on screen: drawn from the cloud art, in its own candy pink, where it is.
        playTo(g) { gg -> (6 until 16).any { c -> gg.tileAt(Level.col(gg.player.x) + c, 1) == Tile.CLOUD } }
        val cloud = draw(g)
        save(cloud, "6-1-bouncy-cloud")
        assertTrue("a cloud drawn: ${renderer.skyCastle.drawn}", "cloud" in renderer.skyCastle.drawn)
        val col = (6 until 16).map { Level.col(g.player.x) + it }.first { g.tileAt(it, 1) == Tile.CLOUD }
        val body = SkySprites.PALETTE.getValue('C')
        var own = 0
        for (y in screenY(2 * t) until screenY(2 * t - 9f)) for (x in screenX(g, col * t) until screenX(g, col * t + t)) {
            val p = cloud.getPixel(x, y)
            if (Color.red(p) >= Color.green(p) + 50 && Color.blue(p) >= Color.green(p) + 30) own++
        }
        assertTrue("the cloud's candy-pink body ($own px; palette ${Integer.toHexString(body)})", own > 150)
    }

    @Test
    fun aBouncyCloudStandsOutFromTheSkyAtNoonAndAtNight() {
        // On screen in 6-1 (noon) and 6-5 (night): the cloud's own pixels, on average, are far from
        // the scenery just above it, in colour; and its deep magenta coil shows.
        for ((id, name) in listOf("6-1" to "6-1-bouncy-cloud-noon", "6-5" to "6-5-bouncy-cloud-night")) {
            renderer.reset()
            val g = Game.stage(id)
            playTo(g) { gg -> (8 until 14).any { c -> gg.tileAt(Level.col(gg.player.x) + c, 1) == Tile.CLOUD } }
            val f = draw(g)
            save(f, name)
            val col = (8 until 14).map { Level.col(g.player.x) + it }.first { g.tileAt(it, 1) == Tile.CLOUD }
            fun mean(x0: Int, x1: Int, y0: Int, y1: Int): IntArray {
                val s = IntArray(3)
                var n = 0
                for (y in y0 until y1) for (x in x0 until x1) {
                    val c = f.getPixel(x, y)
                    s[0] += Color.red(c); s[1] += Color.green(c); s[2] += Color.blue(c); n++
                }
                return intArrayOf(s[0] / n, s[1] / n, s[2] / n)
            }
            // The cloud's body (inside its outline), and the scenery two to four tiles above it.
            val x0 = screenX(g, col * t + 3f)
            val x1 = screenX(g, col * t + t - 3f)
            val body = mean(x0, x1, screenY(2 * t - 2f), screenY(2 * t - 8f))
            val sky = mean(x0, x1, screenY(6 * t), screenY(4 * t))
            val d = Math.sqrt(((body[0] - sky[0]) * (body[0] - sky[0]) + (body[1] - sky[1]) * (body[1] - sky[1]) + (body[2] - sky[2]) * (body[2] - sky[2])).toDouble())
            assertTrue("$id: the cloud ${body.toList()} against the sky ${sky.toList()}: $d apart", d >= 60.0)
            var coil = 0
            for (y in screenY(2 * t) until screenY(2 * t - 11f)) for (x in screenX(g, col * t) until screenX(g, col * t + t)) {
                if (f.getPixel(x, y) == SkySprites.PALETTE.getValue('p')) coil++
            }
            assertTrue("$id: its coil shows ($coil)", coil > 60)
        }
    }

    @Test
    fun lightningGlowsSteadilyAsAWarningThenStrikes_neverStrobing() {
        // A cloud over column 16 of flat stone, and a bird who stands still (run speed 0), so the
        // cloud stays on screen for a whole beat of it, from the start of a quiet spell.
        val rows = arrayOf(".".repeat(16) + "z" + ".".repeat(43), "#".repeat(60), "#".repeat(60))
        val probe = Level.fromRows(*rows).entities.single { it.kind == EntityKind.LIGHTNING }
        val game = Game.custom(Level.fromRows(*rows), speed = 0f, startTick = Math.floorMod(-Motion.lightningBeat(probe, 0) - 1, Config.LIGHTNING_PERIOD))
        game.step(Input.JUMP)
        game.step(Input.NONE)
        val le = game.level.entities.single { it.kind == EntityKind.LIGHTNING }
        val quiet = Config.LIGHTNING_PERIOD - Config.LIGHTNING_WARN_TICKS - Config.LIGHTNING_STRIKE_TICKS
        var n = 0
        while (Motion.lightningBeat(le, game.tick) != 0) { game.step(Input.NONE); check(n++ < 400) }
        assertTrue("the cloud is on screen", screenX(game, le.x + t) < 1900)
        // A whole beat, frame by frame: the brightness of the bolt's column and of the whole screen.
        val cx = { screenX(game, Motion.lightningBoltX(le) + Config.LIGHTNING_W / 2) }
        val column = ArrayList<Float>()
        val whole = ArrayList<Float>()
        val states = ArrayList<Motion.Lightning>()
        var warnFrame: Bitmap? = null
        var strikeFrame: Bitmap? = null
        repeat(Config.LIGHTNING_PERIOD) {
            val f = draw(game)
            val state = Motion.lightningState(le, game.tick)
            states += state
            var sum = 0f
            var k = 0
            val x0 = cx()
            for (y in screenY(le.y + Config.LIGHTNING_HEIGHT - 4f) until screenY(le.y + 2f) step 3) for (dx in -8..8 step 2) { sum += lum(f.getPixel(x0 + dx, y)); k++ }
            column += sum / k
            var all = 0f
            for (y in 0 until 1080 step 24) for (x in 0 until 1920 step 24) all += lum(f.getPixel(x, y))
            whole += all / ((1080 / 24) * (1920 / 24))
            if (state == Motion.Lightning.WARN && Motion.lightningBeat(le, game.tick) == quiet + Config.LIGHTNING_WARN_TICKS / 2) { warnFrame = f; assertTrue(renderer.skyCastle.warnDrawn) }
            if (state == Motion.Lightning.STRIKE && strikeFrame == null) { strikeFrame = f; assertTrue(renderer.skyCastle.boltDrawn) }
            if (state == Motion.Lightning.QUIET) assertFalse(renderer.skyCastle.warnDrawn || renderer.skyCastle.boltDrawn)
            game.step(Input.NONE)
        }
        assertEquals("the bird stood still, short of the bolt", Phase.RUNNING, game.phase)
        assertEquals(0, game.heartsLost)
        save(warnFrame!!, "lightning-warning")
        save(strikeFrame!!, "lightning-strike")
        assertTrue(Motion.Lightning.WARN in states && Motion.Lightning.STRIKE in states)
        // The bolt is lightning's colour, right where it hurts; nothing electric shows while it only warns.
        var bolt = 0
        var early = 0
        val x0 = cx()
        for (y in screenY(le.y + Config.LIGHTNING_HEIGHT - 4f) until screenY(le.y + 4f) step 2) for (dx in -6..6) {
            if (electric(strikeFrame!!.getPixel(x0 + dx, y))) bolt++
            if (electric(warnFrame!!.getPixel(x0 + dx, y))) early++
        }
        assertTrue("the bolt is drawn electric ($bolt)", bolt > 150)
        assertEquals("no bolt while it warns", 0, early)
        // No strobe: within the warning the column only brightens (a steady fade-in), the bolt holds
        // one brightness, and over the whole beat the column's brightness turns round at most twice.
        val warn = column.indices.filter { states[it] == Motion.Lightning.WARN }
        for (i in 1 until warn.size) assertTrue("the warning never dims (${column[warn[i - 1]]} to ${column[warn[i]]})", column[warn[i]] >= column[warn[i - 1]] - 1f)
        val strike = column.indices.filter { states[it] == Motion.Lightning.STRIKE }
        assertTrue("the bolt holds steady: ${strike.map { column[it] }}", strike.maxOf { column[it] } - strike.minOf { column[it] } < 3f)
        var turns = 0
        var dir = 0
        for (i in 1 until column.size) {
            val d = column[i] - column[i - 1]
            val now = if (d > 2f) 1 else if (d < -2f) -1 else 0
            if (now != 0 && dir != 0 && now != dir) turns++
            if (now != 0) dir = now
        }
        assertTrue("no flashing: the column turned $turns times in a beat", turns <= 2)
        // Nothing lights up the whole screen.
        val jump = (1 until whole.size).maxOf { kotlin.math.abs(whole[it] - whole[it - 1]) }
        assertTrue("the whole screen never jumps in brightness ($jump)", jump < 2.5f)
    }

    @Test
    fun theStormEagleMarksItsSpotsThenStrikesThem() {
        val p = Game.stage("6-5")
        playTo(p, limit = 60 * 200) { it.boss != null && !it.bossFlashing && it.enemyShots.count { s -> s.strike && Motion.strikePhase(s) == Motion.Strike.WARN && s.x < it.player.x + 360f } >= 2 }
        val marked = draw(p)
        save(marked, "6-5-eagle-marks")
        assertEquals(EntityKind.STORM_EAGLE, p.boss!!.kind)
        assertTrue("the eagle is drawn: ${renderer.skyCastle.drawn}", renderer.skyCastle.drawn.any { it.startsWith("eagle") })
        assertTrue(renderer.skyCastle.markDrawn)
        // The eagle in its own colours where it flies: its white head and dark storm-blue body.
        val b = p.bossBox(p.boss!!)
        var blue = 0
        var white = 0
        for (y in screenY(b.top + 6f) until screenY(b.y - 6f)) for (x in screenX(p, b.x - 12f) until screenX(p, b.right + 12f)) {
            val c = marked.getPixel(x, y)
            if (c == SkySprites.PALETTE.getValue('B')) blue++
            if (c == SkySprites.PALETTE.getValue('W')) white++
        }
        assertTrue("storm blue ($blue) and white ($white)", blue > 200 && white > 50)
        // Then a bolt comes down on a marked spot, and leaves it crackling.
        playTo(p, limit = 400) { it.enemyShots.any { s -> s.strike && Motion.strikePhase(s) == Motion.Strike.BOLT } }
        val bolt = draw(p)
        save(bolt, "6-5-eagle-strike")
        assertTrue(renderer.skyCastle.strikeBoltDrawn)
        val s = p.enemyShots.first { it.strike && Motion.strikePhase(it) == Motion.Strike.BOLT }
        var lit = 0
        for (y in screenY(s.y + 60f) until screenY(s.y + 4f) step 2) for (dx in -6..6) if (electric(bolt.getPixel(screenX(p, s.x + s.size / 2) + dx, y))) lit++
        assertTrue("the strike's bolt ($lit)", lit > 100)
        playTo(p, limit = 400) { it.enemyShots.any { s2 -> s2.strike && Motion.strikePhase(s2) == Motion.Strike.CHARGED } }
        draw(p)
        assertTrue("a crackle: ${renderer.skyCastle.drawn}", renderer.skyCastle.drawn.any { it.startsWith("crackle") })
    }

    @Test
    fun reducedMotionHoldsTheWarningAndTheWispsStill() {
        renderer.reducedMotion = true
        try {
            // The warning holds one even glow: two frames ten ticks apart in it look the same at the
            // cloud (the bird stands still, run speed 0, so the camera does too).
            val rows = arrayOf(".".repeat(16) + "z" + ".".repeat(43), "#".repeat(60), "#".repeat(60))
            val g = Game.custom(Level.fromRows(*rows), speed = 0f).also { it.step(Input.JUMP); it.step(Input.NONE) }
            val e = g.level.entities.single { it.kind == EntityKind.LIGHTNING }
            var n = 0
            while (Motion.lightningState(e, g.tick) != Motion.Lightning.WARN) { g.step(Input.NONE); check(n++ < 400) }
            val a = draw(g)
            val ax = screenX(g, Motion.lightningBoltX(e))
            repeat(10) { g.step(Input.NONE) }
            assertEquals(Motion.Lightning.WARN, Motion.lightningState(e, g.tick))
            val b = draw(g)
            val bx = screenX(g, Motion.lightningBoltX(e))
            var differ = 0
            for (y in screenY(e.y + Config.LIGHTNING_HEIGHT) until screenY(e.y + 2f) step 2) for (dx in -4..(Config.LIGHTNING_W * scale).toInt() + 4) {
                if (a.getPixel(ax + dx, y) != b.getPixel(bx + dx, y)) differ++
            }
            assertTrue("the warning holds still ($differ)", differ < 10)
            // The wisps in the sky stand still too.
            val s = Game.stage("6-2")
            playTo(s) { it.tick > 200 }
            val f1 = draw(s)
            assertEquals(Weather.WISPS, renderer.look.weather)
            s.step(Input.NONE)
            val f2 = draw(s)
            var moved = 0
            for (x in 0 until 1920 step 4) for (y in 30 until 260 step 20) if (f1.getPixel(x, y) != f2.getPixel(x, y)) moved++
            assertTrue("the wisps hold still ($moved)", moved < 5)
        } finally {
            renderer.reducedMotion = false
        }
    }

    @Test
    fun theSkyAllocatesNothingPerFrame() {
        // A bouncy cloud, ramparts (top, wall and slit) and a striking lightning cloud in one
        // frame, against the same level with plain ground and a coin for each: no more per frame.
        val rows = arrayOf(
            ".".repeat(60), ".".repeat(60), ".".repeat(60),
            ".".repeat(16) + "nnnnnn" + ".".repeat(38),
            ".".repeat(16) + "nnnnnn" + ".".repeat(38),
            "......z.........nnnnnn" + ".".repeat(38),
            "########jj##" + "#".repeat(48),
            "########..##" + "#".repeat(48),
        )
        val still = { r: Array<String> -> Game.custom(Level.fromRows(*r), speed = 0f).also { it.step(Input.JUMP); it.step(Input.NONE) } }
        val sky = still(rows)
        val plain = still(rows.map { it.replace('z', 'o').replace('n', '#').replace('j', '#') }.toTypedArray())
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // Counted on this thread only (see [Allocations]), so other threads can't add to a run.
        fun perFrame(g: Game): Long = Allocations.perFrame { renderer.draw(canvas, g, demo = false) }
        val cloud = sky.level.entities.single { it.kind == EntityKind.LIGHTNING }
        var n = 0
        while (Motion.lightningState(cloud, sky.tick) != Motion.Lightning.STRIKE && n++ < 400) sky.step(Input.NONE)
        renderer.draw(canvas, sky, demo = false)
        assertTrue("the sky is drawn: ${renderer.skyCastle.drawn}", renderer.skyCastle.drawn.containsAll(listOf("cloud", "rampartTop", "rampartWall", "rampartSlit", "stormCloud")) && renderer.skyCastle.boltDrawn)
        val a = perFrame(sky)
        val b = perFrame(plain)
        assertTrue("the sky allocates ${a - b} more bytes a frame ($a vs $b)", kotlin.math.abs(a - b) < 16)
    }

    @Test
    fun theCrackleSwapsItsFramesAt3HzAtMost() {
        // Issue #70: the strike's crackle, as SkyPainter really draws it, swaps its two frames at
        // most 3 full cycles a second (it used to swap every 8 ticks: 3.75 Hz).
        val p = Game.stage("6-5")
        playTo(p, limit = 60 * 200) { it.enemyShots.any { s -> s.strike && Motion.strikePhase(s) == Motion.Strike.CHARGED } }
        val frames = FlickerCheck.record(renderer, p, 90) { renderer.skyCastle.drawn.firstOrNull { it.startsWith("crackle") } }
        FlickerCheck.assertAtMost3Hz("the crackle", frames)
    }
}
