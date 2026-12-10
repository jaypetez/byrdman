package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.BackdropArt
import com.jaypetez.byrdman.art.ByrdmanSprites
import com.jaypetez.byrdman.art.Cosmetics
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Level
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageLook
import com.jaypetez.byrdman.core.TimeOfDay
import com.jaypetez.byrdman.core.Weather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Every stage drawn in front of its own backdrop set: stages of one world look different behind
 * the play field, the bird stays clear in front of every set, and the layers scroll at their own
 * speeds (and stand still with reduced motion). Frames are saved (`frames/backdrop-*.png`).
 */
@RunWith(AndroidJUnit4::class)
class BackdropRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }
    private val content = Content.default

    private fun frame(g: Game, name: String? = null): Bitmap {
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        if (name != null) File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    private fun lum(c: Int) = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000

    private fun dist(a: Int, b: Int): Float {
        val dr = (Color.red(a) - Color.red(b)).toFloat()
        val dg = (Color.green(a) - Color.green(b)).toFloat()
        val db = (Color.blue(a) - Color.blue(b)).toFloat()
        return sqrt(dr * dr + dg * dg + db * db)
    }

    /** Plays [id] with the autopilot for about [ticks], then on to a moment the bird is plainly drawn. */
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
        renderer.reset()
        return g
    }

    /** The backdrop band: from just under the top of the screen to just above the ground, every 4th pixel. */
    private fun band(b: Bitmap): IntArray {
        val out = ArrayList<Int>()
        for (y in 120 until 840 step 4) for (x in 0 until 1920 step 4) out += b.getPixel(x, y)
        return out.toIntArray()
    }

    @Test
    fun stagesOfAWorldHaveTheirOwnBackdrops() {
        for ((world, stages) in content.stages.groupBy { it.id.substringBefore('-') }) {
            val bands = stages.map { s ->
                // The stage itself, playing: drawn in front of its own set (saved to look at).
                renderer.reset()
                frame(playing(s.id, 240), "backdrop-${s.id}-${s.backdrop}")
                assertEquals("${s.id} is drawn in front of its own set", s.backdrop, renderer.backdrop)
                assertEquals(s.backdrop, renderer.backdrops.lastSet)
                // That set and time behind a bare flat run, so only the backdrop differs between stages.
                val drawn = renderer.backdrop
                try {
                    val g = flat(drawn, s.look)
                    running(g)
                    s.id to band(frame(g))
                } finally {
                    renderer.lookOverride = null
                    renderer.backdropOverride = null
                }
            }
            for (i in bands.indices) for (j in i + 1 until bands.size) {
                val (a, pa) = bands[i]
                val (b, pb) = bands[j]
                val differ = pa.indices.count { dist(pa[it], pb[it]) > 24f }
                assertTrue("world $world: $a and $b look different behind the play field ($differ of ${pa.size})", differ > pa.size / 3)
            }
        }
    }

    @Test
    fun theSameStageNeedsNoRebuildAndTheBandIsTheSetsOwn() {
        renderer.reset()
        val g = Game.stage("1-2")
        frame(g)
        val builds = renderer.backdrops.builds
        g.step(Input(true))
        repeat(30) {
            g.step(Input(false))
            frame(g)
        }
        assertEquals(Phase.RUNNING, g.phase)
        assertEquals("no rebuilding while one stage plays", builds, renderer.backdrops.builds)
        // The same frame in front of another set differs in the band: the band is the backdrop.
        val own = band(frame(g))
        try {
            renderer.backdropOverride = "ice_cavern"
            val other = band(frame(g))
            assertTrue(own.indices.count { own[it] != other[it] } > own.size / 2)
        } finally {
            renderer.backdropOverride = null
        }
    }

    @Test
    fun theBirdStaysClearInFrontOfEveryBackdrop() {
        val birdColours = ByrdmanSprites.palette(Cosmetics.DEFAULT_SKIN, Cosmetics.NO_HAT).values.toSet()
        for (s in content.stages) {
            renderer.reset()
            // In a lit part of the stage (the dark parts of 2-4 have their own lantern checks), and
            // not sunk in quicksand (the sand is drawn over his feet then; DesertRenderTest checks that).
            var ticks = 360
            var g = playing(s.id, ticks)
            var with = frame(g)
            while (renderer.gimmicks.darkDrawn || g.player.sink > 0) {
                ticks += 120
                renderer.reset()
                g = playing(s.id, ticks)
                with = frame(g)
            }
            BirdCheck.assertWorn(with, g, Cosmetics.DEFAULT_SKIN.id, Cosmetics.NO_HAT.id, "${s.id} ${s.backdrop}")
            renderer.drawPlayer = false
            val without = frame(g)
            renderer.drawPlayer = true
            // Only the bird's own area.
            val scale = 1080f / (Config.VIEW_ROWS * Config.TILE)
            val x0 = ((Config.PLAYER_SCREEN_X - 16) * scale).toInt().coerceAtLeast(0)
            val x1 = ((Config.PLAYER_SCREEN_X + 32) * scale).toInt()
            var body = 0
            var total = 0f
            for (y in 0 until 1080) for (x in x0 until x1) {
                val a = with.getPixel(x, y)
                val b = without.getPixel(x, y)
                if (a == b || a !in birdColours) continue
                body++
                total += dist(a, b)
            }
            assertTrue("${s.id}: the bird is drawn ($body)", body > 500)
            val contrast = total / body
            assertTrue("${s.id} ${s.backdrop} ${s.look.time}: the bird stands out (mean distance $contrast)", contrast > 90f)
        }
    }

    @Test
    fun deepwoodIsDarkenedInTheDarkAndReadableInTheLight() {
        // 2-4 is dark only in parts (lights_out ... dawn, nightfall ...): its backdrop shows in the
        // lit parts and the darkness, drawn over everything but the HUD, hides it in the dark ones.
        renderer.reset()
        val g = Game.stage("2-4")
        val bot = Autopilot()
        var dark: Bitmap? = null
        var lit: Bitmap? = null
        var n = 0
        var darkFor = 0
        while ((dark == null || lit == null) && g.phase != Phase.FINISHED) {
            g.step(bot.decide(g))
            renderer.onTick(g)
            n++
            check(n < 20000) { "2-4 never showed both a dark and a lit part" }
            if (n % 15 != 0 || g.phase != Phase.RUNNING) continue
            renderer.reset()
            val b = frame(g)
            // Deep in a dark part (past the few tiles where it eases in), and well into a lit one.
            if (renderer.gimmicks.darkDrawn) {
                darkFor += 15
                if (dark == null && darkFor >= 150) dark = b.also { save(it, "backdrop-2-4-deepwood-dark") }
            } else {
                darkFor = 0
                if (n > 120 && lit == null) lit = b.also { save(it, "backdrop-2-4-deepwood-lit") }
            }
        }
        assertEquals("deepwood", renderer.backdrop)
        // Far from the lantern, high in the backdrop band.
        fun mean(b: Bitmap): Float {
            var sum = 0L
            var k = 0
            for (y in 160 until 560 step 4) for (x in 1300 until 1900 step 4) {
                val p = b.getPixel(x, y)
                sum += (Color.red(p) * 299 + Color.green(p) * 587 + Color.blue(p) * 114) / 1000
                k++
            }
            return sum.toFloat() / k
        }
        val l = mean(lit!!)
        val d = mean(dark!!)
        assertTrue("the lit deepwood is visible (mean $l)", l > 50f)
        assertTrue("the darkness covers the backdrop (dark $d, lit $l)", d < l * 0.5f)
    }

    @Test
    fun aWarmedBackdropIsReadyForTheFirstFrame() {
        // A stage, Endless and the daily, each on a renderer that hasn't built anything yet.
        for (g in listOf(Game.stage("3-4"), Game.endless(77), Game.daily(com.jaypetez.byrdman.core.Daily.seed(20261201)))) {
            val fresh = GameRenderer(context.assets)
            fresh.warm(g, 1080)
            assertEquals("warming built it", 1, fresh.backdrops.builds)
            fresh.draw(Canvas(Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)), g, demo = false)
            assertEquals("the first frame after warming builds nothing", 1, fresh.backdrops.builds)
            fresh.warm(g, 1080)
            assertEquals("warming again is a no-op", 1, fresh.backdrops.builds)
        }
    }

    @Test
    fun evictedSetsFreeTheirBitmaps() {
        val r = BackdropRenderer()
        val a = r.prepared("lakeside", 1080, TimeOfDay.NOON)
        val b = r.prepared("ruins", 1080, TimeOfDay.NOON)
        assertTrue(a.layers.none { it.isRecycled })
        r.prepared("ruins", 1080, TimeOfDay.NIGHT)
        assertTrue("the least recent set is freed", a.layers.all { it.isRecycled })
        assertTrue("the others are kept", b.layers.none { it.isRecycled })
        // Asking again builds it afresh, with live bitmaps.
        assertTrue(r.prepared("lakeside", 1080, TimeOfDay.NOON).layers.none { it.isRecycled })
        assertTrue("then the next least recent goes", b.layers.all { it.isRecycled })
    }

    @Test
    fun pitsReadAsDropsNotGround() {
        // A stage in each world (and the deep wood, in a lit part): wherever a pit is on screen,
        // the inside of the pit below the ground's top is clearly not the ground's top colour.
        val scale = 1080f / (Config.VIEW_ROWS * Config.TILE)
        val t = Config.TILE
        for (id in listOf("0-1", "1-2", "2-1", "2-4", "3-1", "3-3", "4-3", "4-5", "5-1", "5-2", "6-1", "6-4", "7-2", "7-5")) {
            renderer.reset()
            val g = Game.stage(id)
            val bot = Autopilot()
            var checked = 0
            var n = 0
            while (checked < 3 && g.phase != Phase.FINISHED) {
                g.step(bot.decide(g))
                renderer.onTick(g)
                n++
                check(n < 20000) { "$id: no pit seen" }
                if (n % 20 != 0 || g.phase != Phase.RUNNING) continue
                val camX = kotlin.math.floor((g.player.x - Config.PLAYER_SCREEN_X) * scale) / scale
                val first = (camX / t).toInt() + 1
                // A pit two columns wide or more (open at rows 0-2) next to plain ground with grass on top.
                val pit = (first until first + 24).firstOrNull { c ->
                    (0..2).all { r -> g.tileAt(c, r) == com.jaypetez.byrdman.core.Tile.EMPTY && g.tileAt(c + 1, r) == com.jaypetez.byrdman.core.Tile.EMPTY }
                } ?: continue
                val ground = (first until first + 24).firstOrNull { c ->
                    g.tileAt(c, 1) == com.jaypetez.byrdman.core.Tile.SOLID && g.tileAt(c, 2) == com.jaypetez.byrdman.core.Tile.EMPTY &&
                        g.tileAt(c - 1, 1) == com.jaypetez.byrdman.core.Tile.SOLID && g.tileAt(c + 1, 1) == com.jaypetez.byrdman.core.Tile.SOLID
                } ?: continue
                renderer.reset()
                val b = frame(g)
                if (renderer.gimmicks.darkDrawn) continue
                fun sx(c: Int, f: Float) = ((c * t + f * t - camX) * scale).toInt()
                val groundTop = (1080 - 2 * t * scale).toInt()
                // The ground's top colour: the middle of its top tile's grass or snow, a few pixels down.
                val top = b.getPixel(sx(ground, 0.5f), groundTop + (2 * scale).toInt())
                // Inside the pit: below the ground's top, away from its edges.
                var near = 0
                var looked = 0
                for (y in groundTop + 8 until 1076 step 8) for (x in sx(pit, 0.5f) until sx(pit + 1, 0.5f) step 6) {
                    if (x !in 0 until 1920) continue
                    looked++
                    val p = b.getPixel(x, y)
                    // Clearly different, and darker: a drop, not more ground.
                    if (dist(p, top) < 100f || lum(p) > lum(top) - 50) near++
                }
                if (looked < 20) continue
                if (checked == 0) save(b, "backdrop-pit-$id-${renderer.backdrop}")
                assertTrue("$id ${renderer.backdrop}: pit pixels like the ground's top ${Integer.toHexString(top)} ($near of $looked)", near <= looked / 10)
                checked++
            }
            assertTrue("$id: pits checked ($checked)", checked >= 1)
        }
    }

    private fun save(b: Bitmap, name: String) =
        File(outDir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    /** A plain flat level in a clear noon in front of [set]: nothing but the backdrop above the ground. */
    private fun flat(set: String, look: StageLook = StageLook(TimeOfDay.NOON, Weather.NONE)): Game {
        // Weather off: only the scenery is compared.
        renderer.lookOverride = StageLook(look.time, Weather.NONE)
        renderer.backdropOverride = set
        renderer.reset()
        return Game.custom(Level.of(listOf("start", "flat", "flat", "flat", "flat", "flat", "flat", "flat").map(content::chunk)))
    }

    /** Starts [g] (a tap) and runs it on a little, past the start screen. */
    private fun running(g: Game) {
        g.step(Input(true))
        repeat(40) { g.step(Input(false)); renderer.onTick(g) }
        check(g.phase == Phase.RUNNING)
        renderer.reset()
    }

    /** How far (screen pixels, 0..maxShift) rows [y0, y1) moved left from [a] to [b]: the shift that best lines them up. */
    private fun shift(a: Bitmap, b: Bitmap, y0: Int, y1: Int, maxShift: Int): Int {
        // Leave out the bird's columns.
        val bird = ((Config.PLAYER_SCREEN_X - 20) * 4).toInt()..((Config.PLAYER_SCREEN_X + 36) * 4).toInt()
        val rowsA = (y0 until y1 step 3).map { y -> IntArray(1920).also { a.getPixels(it, 0, 1920, 0, y, 1920, 1) } }
        val rowsB = (y0 until y1 step 3).map { y -> IntArray(1920).also { b.getPixels(it, 0, 1920, 0, y, 1920, 1) } }
        var best = -1
        var bestMiss = Int.MAX_VALUE
        for (s in 0..maxShift) {
            var miss = 0
            for (r in rowsA.indices) for (x in 0 until 1920 - maxShift step 2) {
                if (x in bird || x + s in bird) continue
                if (rowsA[r][x + s] != rowsB[r][x]) miss++
            }
            if (miss < bestMiss) { bestMiss = miss; best = s }
        }
        return best
    }

    @Test
    fun layersScrollAtTheirOwnSpeedsAndStandStillWithReducedMotion() {
        val set = BackdropArt.of("rolling_hills")
        try {
            val g = flat("rolling_hills")
            running(g)
            val a = frame(g, "backdrop-parallax-a")
            val camA = renderer.backdrops.lastOffsets.copyOf()
            repeat(60) { g.step(Input(false)); renderer.onTick(g) }
            renderer.reset()
            val b = frame(g, "backdrop-parallax-b")
            val camB = renderer.backdrops.lastOffsets.copyOf()
            // Each layer's strip moved by its own share of the camera: far ones less, near ones more.
            val moved = set.layers.indices.map { Math.floorMod(camB[it] - camA[it], renderer.backdrops.prepared("rolling_hills", 1080, TimeOfDay.NOON).stripPx) }
            val ground = set.layers.indices.filter { !set.layers[it].kind.overlay }
            for (k in 1 until ground.size) assertTrue("layer ${ground[k]} moves more than ${ground[k - 1]}: $moved", moved[ground[k]] > moved[ground[k - 1]])
            // And on screen: the far range (art rows 72-104) and the trees (art rows 130-170) moved
            // by their own amounts, not together.
            val far = shift(a, b, 72 * 4, 104 * 4, 400)
            val trees = shift(a, b, 130 * 4, 170 * 4, 400)
            val farLayer = set.layers.indexOfFirst { it.kind == BackdropArt.Kind.PEAKS }
            val treeLayer = set.layers.indexOfFirst { it.kind == BackdropArt.Kind.TREES }
            assertTrue("far range moved $far, its strip ${moved[farLayer]}", abs(far - moved[farLayer]) <= 3)
            assertTrue("trees moved $trees, their strip ${moved[treeLayer]}", abs(trees - moved[treeLayer]) <= 3)
            assertTrue("the trees move faster than the far range ($trees vs $far)", trees > far + 40)

            // Reduced motion: the backdrop doesn't move at all.
            renderer.reducedMotion = true
            val c = frame(g)
            repeat(60) { g.step(Input(false)); renderer.onTick(g) }
            renderer.reset()
            val d = frame(g)
            assertTrue(renderer.backdrops.lastOffsets.all { it == 0 })
            val bird = ((Config.PLAYER_SCREEN_X - 20) * 4).toInt()..((Config.PLAYER_SCREEN_X + 36) * 4).toInt()
            var changed = 0
            // Below the HUD (its time and distance change), above the coins and the ground.
            for (y in 200 until 780 step 2) for (x in 0 until 1920 step 2) {
                if (x in bird) continue
                if (c.getPixel(x, y) != d.getPixel(x, y)) changed++
            }
            assertEquals("reduced motion: the backdrop stands still", 0, changed)
        } finally {
            renderer.reducedMotion = false
            renderer.lookOverride = null
            renderer.backdropOverride = null
        }
    }
}
