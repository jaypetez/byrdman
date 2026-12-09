package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.ByrdmanSprites
import com.jaypetez.byrdman.art.Cosmetics
import com.jaypetez.byrdman.art.StageLooks
import android.graphics.BitmapFactory
import com.jaypetez.byrdman.art.TileArt
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Level
import com.jaypetez.byrdman.core.Motion
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageLook
import com.jaypetez.byrdman.core.Tile
import com.jaypetez.byrdman.core.TimeOfDay
import com.jaypetez.byrdman.core.Weather
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Every time of day drawn for real: the sky is the time's own, stages of one world have different
 * skies, and the bird stays exactly his own colours (no tint, no weather over him) and stands
 * out from what is behind him, with a pale rim after dark. Frames are saved (`frames/look-*.png`).
 */
@RunWith(AndroidJUnit4::class)
class LookRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }

    private fun frame(g: Game, name: String? = null): Bitmap {
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        if (name != null) File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    /** Plays [id] with the autopilot for about [ticks], then on to a moment the bird is plainly drawn (running, not blinking). */
    private fun playing(id: String, ticks: Int): Game {
        val g = Game.stage(id)
        val bot = Autopilot()
        var n = 0
        while (n < ticks || g.phase != Phase.RUNNING || g.invincibleTicks > 0 || !g.player.onGround) {
            g.step(bot.decide(g))
            renderer.onTick(g)
            n++
            check(n < ticks + 3000) { "$id: never got a clean frame" }
        }
        // No landing dust or coin sparkles over the bird: those are effects, not the stage's look.
        renderer.reset()
        return g
    }

    private fun lum(c: Int) = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000

    private fun dist(a: Int, b: Int): Float {
        val dr = (Color.red(a) - Color.red(b)).toFloat()
        val dg = (Color.green(a) - Color.green(b)).toFloat()
        val db = (Color.blue(a) - Color.blue(b)).toFloat()
        return sqrt(dr * dr + dg * dg + db * db)
    }

    /** The share of a row of samples near the top that are (close to) [want]. */
    private fun skyShare(b: Bitmap, want: Int): Float {
        var near = 0
        for (k in 0 until 40) if (dist(b.getPixel(24 + k * 47, 6), want) < 30f) near++
        return near / 40f
    }

    @Test
    fun everyTimeOfDayKeepsTheBirdClear() {
        val stages = listOf(
            "0-1" to TimeOfDay.NOON, "1-2" to TimeOfDay.DAWN, "1-3" to TimeOfDay.SUNSET,
            "1-4" to TimeOfDay.DUSK, "1-5" to TimeOfDay.NIGHT, "3-5" to TimeOfDay.NIGHT,
        )
        val tops = HashMap<String, Int>()
        for ((id, time) in stages) {
            renderer.reset()
            val g = playing(id, 420)
            val with = frame(g, "look-$id-${time.name.lowercase()}")
            assertEquals("$id is drawn at its time of day", time, renderer.look.time)
            val skyTop = StageLooks.skyAt(time, 6f / (1080 * 0.3f))
            assertTrue("$id: the top is the ${time.name} sky (${skyShare(with, skyTop)})", skyShare(with, skyTop) > 0.6f)
            tops[id] = with.getPixel(24, 6)

            // The bird is exactly his own colours: no tint, no rain or snow over him.
            BirdCheck.assertWorn(with, g, Cosmetics.DEFAULT_SKIN.id, Cosmetics.NO_HAT.id, "$id ${time.name}")

            // The bird's pixels (and his rim) against what is behind them.
            renderer.drawPlayer = false
            val without = frame(g)
            renderer.drawPlayer = true
            val birdColours = ByrdmanSprites.palette(Cosmetics.DEFAULT_SKIN, Cosmetics.NO_HAT).values.toSet()
            var body = 0
            var total = 0f
            var rim = 0
            var rimLift = 0
            for (y in 0 until 1080) for (x in 0 until 1920) {
                val a = with.getPixel(x, y)
                val b = without.getPixel(x, y)
                if (a == b) continue
                if (a in birdColours) {
                    body++
                    total += dist(a, b)
                } else {
                    // Not one of the bird's colours: his rim, and it must be paler than what's behind.
                    rim++
                    if (lum(a) > lum(b) + 60) rimLift++
                }
            }
            assertTrue("$id: the bird is drawn ($body)", body > 500)
            val contrast = total / body
            assertTrue("$id ${time.name}: the bird stands out from behind him (mean distance $contrast)", contrast > 90f)
            val dark = time.afterDark
            if (dark) {
                assertTrue("$id ${time.name}: a rim after dark ($rim px)", rim > 150)
                assertTrue("$id ${time.name}: the rim is pale ($rimLift of $rim)", rimLift >= rim * 9 / 10)
            } else {
                assertEquals("$id ${time.name}: no rim by day", 0, rim)
            }
        }
        // Stages of one world have different skies.
        val world1 = listOf("1-2", "1-3", "1-4", "1-5").map { tops.getValue(it) }
        for (i in world1.indices) for (j in i + 1 until world1.size) {
            assertTrue("world 1 skies $i and $j differ", dist(world1[i], world1[j]) > 40f)
        }
        assertTrue("noon is brighter than night", Color.blue(tops.getValue("0-1")) > Color.blue(tops.getValue("1-5")) + 100)
    }

    @Test
    fun weatherShowsAndReducedMotionHoldsItStill() {
        // 3-5: a night blizzard. Two ticks apart the flakes move; with reduced motion they don't.
        val g = playing("3-5", 300)
        fun sky(b: Bitmap) = IntArray(1920 * 300).also { b.getPixels(it, 0, 1920, 0, 0, 1920, 300) }
        val a = sky(frame(g, "look-3-5-blizzard"))
        // The snow alone: the same frame drawn without its weather (so the moon and stars don't count).
        val plain = try {
            renderer.showWeather = false
            sky(frame(g))
        } finally {
            renderer.showWeather = true
        }
        val flakes = a.indices.count { a[it] != plain[it] }
        assertTrue("snow shows on the night sky ($flakes px)", flakes > 200)
        // A light overlay: most of the sky is still sky.
        assertTrue("the snow is light ($flakes px of ${a.size})", flakes < a.size / 8)
        val probe = g.copy()
        probe.step(Autopilot().decide(probe))
        probe.step(Autopilot().decide(probe))
        // The sky above the far scenery holds only the gradient, stars, the moon and the weather.
        val b = sky(frame(probe))
        assertTrue("the flakes move", (a.indices).count { a[it] != b[it] } > 100)
        try {
            renderer.reducedMotion = true
            val c = sky(frame(g))
            val d = sky(frame(probe))
            assertTrue("reduced motion: the sky is still", c.contentEquals(d))
        } finally {
            renderer.reducedMotion = false
        }
    }

    private val content = com.jaypetez.byrdman.core.Content.default

    /** A test game on [chunks] (by name), drawn in [look]. */
    private fun custom(look: StageLook, vararg chunks: String): Game {
        renderer.lookOverride = look
        renderer.reset()
        return Game.custom(Level.of(chunks.map(content::chunk)))
    }

    private val scale = 1080f / (Config.VIEW_ROWS * Config.TILE)

    /** The screen x of world x for [g]'s camera (as the renderer works it out). */
    private fun screenX(g: Game, x: Float): Float {
        val camX = floor((g.player.x - Config.PLAYER_SCREEN_X) * scale) / scale
        return (x - camX) * scale
    }

    @Test
    fun theMoonsGlowIsWhole() {
        try {
            val g = custom(StageLook(TimeOfDay.NIGHT, Weather.NONE), "start", "flat", "flat")
            val b = frame(g, "look-moon")
            val sky = StageLooks.sky(TimeOfDay.NIGHT)
            val cx = sky.body.fx * 1920
            val cy = sky.body.fy * 1080
            val r = sky.body.radius * 1080
            // All round the moon, just outside it, the glow lifts the sky: no notch cut into it.
            var dim = 0
            for (k in 0 until 72) {
                val a = k * 2 * Math.PI / 72
                val x = (cx + 1.25f * r * cos(a)).toInt()
                val y = (cy + 1.25f * r * sin(a)).toInt()
                val plain = StageLooks.skyAt(TimeOfDay.NIGHT, y / (1080 * 0.3f))
                if (lum(b.getPixel(x, y)) < lum(plain) + 12) dim++
            }
            assertEquals("glow samples no brighter than the bare sky", 0, dim)
        } finally {
            renderer.lookOverride = null
        }
    }

    @Test
    fun aCrusherAfterDarkIsOneSlabWithNoSeams() {
        try {
            val g = custom(StageLook(TimeOfDay.NIGHT, Weather.NONE), "start", "crusher", "flat")
            val crusher = { g.entitiesToDraw(-1000f, 5000f).first { it.kind == EntityKind.CRUSHER } }
            // Run on until the whole crusher is on screen.
            val bot = Autopilot()
            var steps = 0
            while (screenX(g, Motion.crusherBox(crusher(), g.tick).right) > 1700f) {
                g.step(bot.decide(g))
                check(++steps < 600) { "the crusher never came on screen" }
            }
            val b = frame(g, "look-crusher-night")
            val box = Motion.crusherBox(crusher(), g.tick)
            val t = Config.TILE
            val blocks = ((box.right - box.x + 0.5f) / t).toInt()
            assertTrue("a crusher of several blocks ($blocks)", blocks >= 2)
            val top = Math.round(1080 - (box.y + t) * scale)
            var rims = 0
            var looked = 0
            for (k in 0 until blocks - 1) {
                // Between block k's art and block k+1's (each 24-px cell has 3 empty pixels each side).
                val from = Math.round(screenX(g, box.x + k * t)) + (21 * t / 24 * scale).toInt()
                val to = Math.round(screenX(g, box.x + (k + 1) * t)) + (3 * t / 24 * scale).toInt()
                for (x in from until to) for (y in top + (6 * t / 24 * scale).toInt() until top + (19 * t / 24 * scale).toInt()) {
                    looked++
                    val p = b.getPixel(x, y)
                    if (Color.red(p) > 150 && Color.green(p) > 140 && lum(p) > 150) rims++
                }
            }
            assertTrue("looked between the blocks ($looked)", looked > 50)
            assertEquals("rim-coloured pixels in the seams between blocks", 0, rims)
            // The slab's outer ends still get their rim.
            val left = Math.round(screenX(g, box.x)) + (3 * t / 24 * scale).toInt() - 2
            val mid = top + (12 * t / 24 * scale).toInt()
            assertTrue("rim on the slab's left end", lum(b.getPixel(left, mid)) > 150)
        } finally {
            renderer.lookOverride = null
        }
    }

    @Test
    fun spikesStayPixelExactUnderABlizzard() {
        val sheet = context.assets.open("kenney/tiles.png").use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })!!
        }
        val spike = TileArt.tile(Tile.SPIKE_UP)
        val sx0 = (spike % TileArt.TILE_COLUMNS) * 18
        val sy0 = (spike / TileArt.TILE_COLUMNS) * 18
        try {
            val g = custom(StageLook(TimeOfDay.NIGHT, Weather.BLIZZARD), "start", "spikes3", "flat", "flat", "flat", "flat")
            val bot = Autopilot()
            var frames = 0
            var checked = 0
            var differ = 0
            val t = Config.TILE
            repeat(500) { step ->
                g.step(bot.decide(g))
                if (step % 2 == 1) return@repeat
                val spikes = ArrayList<Pair<Int, Int>>()
                val camCol = floor((g.player.x - Config.PLAYER_SCREEN_X) / t).toInt()
                for (col in camCol - 1..camCol + 28) for (row in 0 until Config.VIEW_ROWS) {
                    if (g.tileAt(col, row) == Tile.SPIKE_UP) spikes += col to row
                }
                if (spikes.isEmpty()) return@repeat
                val with = frame(g)
                renderer.showWeather = false
                val without = frame(g)
                renderer.showWeather = true
                frames++
                for ((col, row) in spikes) {
                    val left = Math.round(screenX(g, col * t))
                    val top = Math.round(1080 - (row * t + t) * scale)
                    for (j in 0 until 18) for (i in 0 until 18) {
                        if (Color.alpha(sheet.getPixel(sx0 + i, sy0 + j)) == 0) continue
                        val x = left + (i * scale + scale / 2).toInt()
                        val y = top + (j * scale + scale / 2).toInt()
                        if (x !in 0 until 1920) continue
                        checked++
                        if (with.getPixel(x, y) != without.getPixel(x, y)) differ++
                    }
                }
            }
            assertTrue("spikes were on screen for a while ($frames frames)", frames >= 40)
            assertTrue("spike pixels checked ($checked)", checked > 2000)
            assertEquals("spike pixels changed by the blizzard", 0, differ)
        } finally {
            renderer.lookOverride = null
            renderer.showWeather = true
        }
    }
}
