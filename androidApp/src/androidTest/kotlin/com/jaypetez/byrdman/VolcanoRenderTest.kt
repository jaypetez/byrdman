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
 * World 5 drawn for real: the basalt theme and its lava, the fire spout's warning sputter and its
 * flame, fire bats, the phoenix and its fireballs, rising lava, embers under reduced motion, and
 * the HUD over all of it. Frames are saved as PNGs (app files dir, `frames/volcano-*.png`).
 */
@RunWith(AndroidJUnit4::class)
class VolcanoRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }
    private val scale = 1080f / (Config.VIEW_ROWS * Config.TILE)

    private fun draw(g: Game): Bitmap {
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        return bmp
    }

    private fun save(bmp: Bitmap, name: String) =
        File(outDir, "volcano-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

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

    /** Fire-coloured (as `VolcanoSpritesTest` measures it). */
    private fun hot(c: Int) = Color.red(c) >= 150 && Color.red(c) >= Color.green(c) + 20 && Color.red(c) >= Color.blue(c) + 80

    private fun lum(c: Int) = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000f

    private fun channel(v: Int): Double {
        val s = v / 255.0
        return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
    }

    private fun contrast(a: Int, b: Int): Double {
        fun l(c: Int) = 0.2126 * channel(Color.red(c)) + 0.7152 * channel(Color.green(c)) + 0.0722 * channel(Color.blue(c))
        return (maxOf(l(a), l(b)) + 0.05) / (minOf(l(a), l(b)) + 0.05)
    }

    @Test
    fun aVolcanoStageIsDarkBasaltWithGlowingLava() {
        val g = Game.stage("5-1")
        playTo(g) { it.player.onGround && it.tick > 120 }
        renderer.reset() // no coin sparkles lying over the ground
        val first = draw(g)
        save(first, "5-1-stage")
        assertEquals(TileArt.VOLCANO, renderer.theme)
        assertEquals(StageLook(TimeOfDay.NOON, Weather.ASH), renderer.look)
        // The ground under the bird is dark rock, not grass or sand, and nothing in it looks like fire.
        // (The rock itself, under its pale crust.)
        val gy = screenY(Config.TILE / 2)
        val gx = ((Config.PLAYER_SCREEN_X + 6f) * scale).toInt()
        assertTrue("dark basalt under the bird: ${Integer.toHexString(first.getPixel(gx, gy))}", lum(first.getPixel(gx, gy)) < 80)
        // Its crust is paler than the rock, so the ground's surface reads.
        assertTrue("a pale crust", lum(first.getPixel(gx, screenY(Config.TILE * 2 - 3f))) > lum(first.getPixel(gx, gy)) + 40)
        // Over the solid ground on screen (a column of rock with rock either side), nothing is fire-coloured.
        var hotGround = 0
        var groundPixels = 0
        for (x in 0 until 1920 step 3) {
            val col = Level.col(g.player.x - Config.PLAYER_SCREEN_X + x / scale)
            if ((col - 1..col + 1).any { g.tileAt(it, 1) != Tile.SOLID || g.tileAt(it, 0) != Tile.SOLID }) continue
            for (y in screenY(Config.TILE * 2) + 4 until 1080 step 3) {
                groundPixels++
                if (hot(first.getPixel(x, y))) hotGround++
            }
        }
        assertTrue("plain ground on screen ($groundPixels)", groundPixels > 10_000)
        // A lava pool on screen: drawn from the lava art, glowing, and hot where it is.
        playTo(g) { gg -> (8 until 18).any { c -> gg.tileAt(Level.col(gg.player.x) + c, 1) == Tile.LAVA } }
        val pool = draw(g)
        save(pool, "5-1-lava")
        assertTrue("lava drawn: ${renderer.volcano.drawn}", renderer.volcano.drawn.any { it.startsWith("lavaTop") })
        assertTrue(renderer.volcano.lavaGlowDrawn)
        val col = (8 until 18).map { Level.col(g.player.x) + it }.first { g.tileAt(it, 1) == Tile.LAVA }
        val lx = screenX(g, col * Config.TILE + Config.TILE / 2)
        val ly = screenY(Config.TILE + Config.TILE / 3)
        assertTrue("the lava is fire-hot: ${Integer.toHexString(pool.getPixel(lx, ly))}", hot(pool.getPixel(lx, ly)))
        assertEquals("no fire colours in the plain ground before it", 0, hotGround)
    }

    /** A volcano test stage (world 5, so drawn in the volcano's theme) from level [rows], top first, started. */
    private fun volcanoGame(vararg rows: String): Game {
        val content = com.jaypetez.byrdman.core.Content.parse("=== t\n" + rows.joinToString("\n") + "\n", "=== 5-9 Volcano test\nt\n")
        return Game.stage("5-9", content).also { it.step(Input.JUMP); it.step(Input.NONE) }
    }

    @Test
    fun aSpoutSputtersAsAWarningBeforeItsFlame() {
        // A spout at column 26, its clock set so that it goes quiet once it is on screen (30 ticks
        // in), then sputters and flames while the bird is still short of it.
        val g = Game.custom(Level.fromRows(".".repeat(26) + "f" + ".".repeat(33), "#".repeat(60), "#".repeat(60)), startTick = 106)
        g.step(Input.JUMP)
        g.step(Input.NONE)
        val e = g.level.entities.single { it.kind == EntityKind.FIRE_SPOUT }
        fun until(state: Motion.Spout) {
            var n = 0
            while (Motion.spoutState(e, g.tick) != state) { g.step(Input.NONE); check(n++ < 400) }
            assertTrue("the spout is on screen", screenX(g, Motion.spoutFlameX(e) + Config.SPOUT_W) < 1900 && g.player.x + Config.PLAYER_W < Motion.spoutFlameX(e))
        }
        // Where the flame's column is on screen when a frame is drawn (the camera follows the bird).
        fun column() = screenX(g, Motion.spoutFlameX(e) + Config.SPOUT_W / 2)
        fun hotInColumn(frame: Bitmap, cx: Int, from: Float, to: Float): Int {
            var n = 0
            for (y in screenY(e.y + to) until screenY(e.y + from)) for (dx in -6..6) if (hot(frame.getPixel(cx + dx, y))) n++
            return n
        }
        val top = Config.SPOUT_HEIGHT
        until(Motion.Spout.QUIET)
        val quiet = draw(g)
        val quietX = column()
        assertFalse(renderer.volcano.sputterDrawn || renderer.volcano.flameDrawn)
        assertTrue("the vent is drawn: ${renderer.volcano.drawn}", "vent" in renderer.volcano.drawn)
        assertEquals("nothing burns while it is quiet", 0, hotInColumn(quiet, quietX, 0f, top))
        until(Motion.Spout.SPUTTER)
        repeat(Config.SPOUT_WARN_TICKS / 2) { g.step(Input.NONE) }
        val sputter = draw(g)
        val sputterX = column()
        save(sputter, "spout-sputter")
        assertTrue(renderer.volcano.sputterDrawn)
        assertFalse(renderer.volcano.flameDrawn)
        // The warning shows at the vent (sparks and a glow) and stays low: no fire up where the flame will be.
        assertTrue("the sputter shows at the vent", hotInColumn(sputter, sputterX, 0f, top / 3) > 4)
        assertEquals("no fire in the top two thirds yet", 0, hotInColumn(sputter, sputterX, top / 3 + 2f, top))
        until(Motion.Spout.FLAME)
        val flame = draw(g)
        val fx = column()
        save(flame, "spout-flame")
        assertTrue(renderer.volcano.flameDrawn)
        // The flame fills its column right up to where it stops hurting, and no higher.
        assertTrue("fire near its top", hot(flame.getPixel(fx, screenY(e.y + top * 0.85f))))
        assertTrue("fire at its foot", hot(flame.getPixel(fx, screenY(e.y + 6f))))
        assertTrue("fire all the way up", hotInColumn(flame, fx, 4f, top - 4f) > (top - 8f) * scale * 8)
        assertEquals("no fire above the flame", 0, hotInColumn(flame, fx, top + 6f, top + 30f))
    }

    @Test
    fun aFireBatAndThePhoenixWithItsFireballs() {
        // A fire bat on its own, in view.
        val g = volcanoGame(".".repeat(30) + "e" + ".".repeat(29), ".".repeat(60), ".".repeat(60), ".".repeat(60), "#".repeat(60), "#".repeat(60))
        repeat(110) { g.step(Input.NONE) }
        assertEquals(0, g.heartsLost)
        val bat = draw(g)
        save(bat, "fire-bat")
        assertTrue("a fire bat is drawn: ${renderer.volcano.drawn}", renderer.volcano.drawn.any { it.startsWith("fireBat") })
        // In its own colours, where it is.
        val e = g.level.entities.single { it.kind == EntityKind.FIRE_BAT }
        val body = setOf(com.jaypetez.byrdman.art.VolcanoSprites.PALETTE.getValue('B'), com.jaypetez.byrdman.art.VolcanoSprites.PALETTE.getValue('W'))
        var own = 0
        for (y in screenY(g.enemyCenterY(e) + 8f) until screenY(g.enemyCenterY(e) - 8f)) for (x in screenX(g, g.enemyCenterX(e) - 10f) until screenX(g, g.enemyCenterX(e) + 10f)) if (bat.getPixel(x, y) in body) own++
        assertTrue("its body and wings ($own)", own > 100)
        // The phoenix in its fight (not blinking from a hit), a fireball burning on the ground ahead.
        val p = Game.stage("5-5")
        playTo(p, limit = 60 * 200) { it.boss != null && !it.bossFlashing && it.enemyShots.any { s -> s.burning && s.x > it.player.x + 40f && s.x < it.player.x + 300f } }
        val frame = draw(p)
        save(frame, "5-5-phoenix")
        assertEquals(EntityKind.PHOENIX, p.boss!!.kind)
        assertTrue("the phoenix is drawn: ${renderer.volcano.drawn}", renderer.volcano.drawn.any { it.startsWith("phoenix") })
        assertTrue("a fireball burns: ${renderer.volcano.drawn}", renderer.volcano.drawn.any { it.startsWith("burn") })
        val s = p.enemyShots.first { it.burning && it.x > p.player.x + 40f }
        assertTrue("the burning fireball is fire", hot(frame.getPixel(screenX(p, s.x + s.size / 2), screenY(s.y + 3f))))
        val b = p.bossBox(p.boss!!)
        var red = 0
        for (y in screenY(b.top) until screenY(b.y)) for (x in screenX(p, b.x) until screenX(p, b.right)) if (Color.red(frame.getPixel(x, y)) > 190 && Color.blue(frame.getPixel(x, y)) < 90) red++
        assertTrue("the phoenix is red and gold where it flies ($red)", red > 200)
    }

    /** The width and height (pixels) of the fire-coloured blob drawn over shot [s]'s box, give or take a few pixels. */
    private fun fireBlob(g: Game, frame: Bitmap, s: com.jaypetez.byrdman.core.EnemyShot): Pair<Int, Int> {
        var minX = Int.MAX_VALUE; var maxX = -1; var minY = Int.MAX_VALUE; var maxY = -1
        for (y in screenY(s.y + s.size + 4f) until screenY(s.y - 4f)) for (x in screenX(g, s.x - 6f) until screenX(g, s.x + s.size + 12f)) {
            if (x !in 0 until 1920 || y !in 0 until 1080 || !hot(frame.getPixel(x, y))) continue
            minX = minOf(minX, x); maxX = maxOf(maxX, x); minY = minOf(minY, y); maxY = maxOf(maxY, y)
        }
        return (maxX - minX + 1) to (maxY - minY + 1)
    }

    @Test
    fun thePhoenixsFlatShotIsAStreak_itsArcingFireballsAreBalls() {
        // The flat shot at head height (slide or jump) and the arcing fireballs (hop where they
        // land) need different answers, so they look different: a long, flat streak and a round ball.
        // A plain arena (no lava in the scenery), each shot measured well clear of the phoenix.
        val rows = Array(15) { r -> if (r >= 13) "#".repeat(300) else if (r == 10) ".".repeat(20) + "N" + ".".repeat(279) else ".".repeat(300) }
        val p = volcanoGame(*rows)
        fun clear(g: Game, s: com.jaypetez.byrdman.core.EnemyShot): Boolean {
            // Clear of the phoenix's drawing (58 x 34 about its box's centre) by more than the measured area.
            val b = g.bossBox(g.boss ?: return false)
            val cx = b.x + b.w / 2
            val cy = b.y + b.h / 2
            val apart = s.x + s.size + 14f < cx - 29f || s.x - 8f > cx + 29f || s.y - 6f > cy + 17f || s.y + s.size + 6f < cy - 17f
            return apart && s.x > g.player.x + 40f && s.x < g.player.x + 380f
        }
        playTo(p, limit = 60 * 60) { g -> g.enemyShots.any { it.kind == EntityKind.PHOENIX && it.falling && clear(g, it) } }
        val arcing = draw(p)
        save(arcing, "phoenix-arcing-fireball")
        assertTrue("an arcing fireball is a ball: ${renderer.volcano.drawn}", "fireball" in renderer.volcano.drawn)
        val ball = fireBlob(p, arcing, p.enemyShots.first { it.kind == EntityKind.PHOENIX && it.falling && clear(p, it) })
        playTo(p, limit = 60 * 60) { g -> g.enemyShots.any { it.kind == EntityKind.PHOENIX && !it.falling && it.vx < 0f && clear(g, it) } }
        val flat = draw(p)
        save(flat, "phoenix-flat-shot")
        assertTrue("the flat shot is a streak: ${renderer.volcano.drawn}", "streak" in renderer.volcano.drawn)
        val streak = fireBlob(p, flat, p.enemyShots.first { it.kind == EntityKind.PHOENIX && !it.falling && it.vx < 0f && clear(p, it) })
        assertTrue("the ball is round: $ball", ball.first <= ball.second * 13 / 10 && ball.second <= ball.first * 13 / 10)
        assertTrue("the streak is long and flat: $streak", streak.first >= streak.second * 17 / 10)
    }

    @Test
    fun risingLavaIsDrawnAsLava() {
        val g = Game.stage("5-1")
        playTo(g) { it.floodTick >= 0 && it.floodTop > 50f }
        val frame = draw(g)
        save(frame, "5-1-rising-lava")
        assertTrue(renderer.gimmicks.floodDrawn && renderer.gimmicks.lavaFloodDrawn)
        // Hot and bright, not water blue, in the open air under the lava's top (it sits behind the ground, #231).
        val camX = g.player.x - Config.PLAYER_SCREEN_X
        var open = 0
        var hotOpen = 0
        for (px in 0 until 1920 step 6) {
            val wx = camX + px / scale
            if (wx < g.floodFrom + 2 * Config.TILE || wx > g.floodTo - 2 * Config.TILE) continue
            for (py in screenY(g.floodTop) + 6 until 1080 step 6) {
                val wy = (1080 - py) / scale
                if (g.tileAt(Level.col(wx), Level.row(wy)) != Tile.EMPTY) continue
                open++
                val c = frame.getPixel(px, py)
                if (Color.red(c) > Color.blue(c) + 80) hotOpen++
            }
        }
        assertTrue("open air under the lava on screen ($open)", open > 30)
        assertTrue("lava in the open ($hotOpen of $open)", hotOpen > open * 8 / 10)
    }

    @Test
    fun embersRiseOverTheScenery_andHoldStillWithReducedMotion() {
        val g = Game.stage("5-2")
        playTo(g) { it.tick > 200 }
        renderer.showWeather = false
        val clear = draw(g)
        renderer.showWeather = true
        val embers = draw(g)
        save(embers, "5-2-embers")
        assertEquals(Weather.EMBERS, renderer.look.weather)
        var sparks = 0
        for (y in 0 until 1080 step 2) for (x in 0 until 1920 step 2) if (clear.getPixel(x, y) != embers.getPixel(x, y) && Color.red(embers.getPixel(x, y)) > Color.blue(embers.getPixel(x, y)) + 60) sparks++
        assertTrue("embers show ($sparks)", sparks > 20)
        renderer.reducedMotion = true
        try {
            val a = draw(g)
            g.step(Input.NONE)
            val b = draw(g)
            // Only the play field moved with the bird: the sky's embers stand still.
            var moved = 0
            for (x in 0 until 1920 step 4) for (y in 40 until 300 step 20) if (a.getPixel(x, y) != b.getPixel(x, y)) moved++
            assertTrue("the embers hold still ($moved)", moved < 5)
        } finally {
            renderer.reducedMotion = false
        }
    }

    @Test
    fun theHudStaysReadableOnEveryVolcanoStage() {
        // The seed and coin counts are white digits with a dark rim: over every volcano sky (glow,
        // smoke, embers and all), above the top of each white digit column there is a pixel with a
        // contrast of at least 4.5 to it.
        val pad = 6f
        val icon = 12f
        val rim = maxOf(2, (9f * scale * 0.16f).toInt()) + 1
        for (id in (1..5).map { "5-$it" }) {
            renderer.reset()
            val g = Game.stage(id)
            playTo(g, limit = 60 * 200) { it.tick > 600 }
            val frame = draw(g)
            save(frame, "$id-hud")
            var columns = 0
            var rimmed = 0
            for (rowTop in listOf(pad + icon + 3f, pad + 2 * (icon + 3f))) {
                val x0 = ((pad + icon + 3f) * scale).toInt()
                for (x in x0 until x0 + (14 * scale).toInt()) {
                    val top = ((rowTop * scale).toInt() until ((rowTop + icon) * scale).toInt()).firstOrNull { y ->
                        val c = frame.getPixel(x, y)
                        Color.red(c) >= 245 && Color.green(c) >= 245 && Color.blue(c) >= 245
                    } ?: continue
                    columns++
                    val darkest = (1..rim).map { frame.getPixel(x, top - it) }.minBy { lum(it) }
                    if (contrast(Color.WHITE, darkest) >= 4.5) rimmed++
                }
            }
            assertTrue("$id: the counts are drawn ($columns columns)", columns >= 6)
            assertTrue("$id: a dark rim over the counts ($rimmed of $columns columns)", rimmed >= columns * 8 / 10)
        }
    }

    @Test
    fun theVolcanoAllocatesNothingPerFrame() {
        // Lava, crumbling basalt (its tiles high on the level, where a boxed key would allocate), a
        // flaming spout and a fire bat in one frame, against the same level with plain ground and a
        // coin in place of each of them: drawing the volcano must cost no more per frame.
        val rows = arrayOf(
            ".".repeat(60),
            ".".repeat(14) + "e" + ".".repeat(45),
            ".".repeat(60), ".".repeat(60),
            "......f" + ".".repeat(53),
            "####" + "lll" + "###" + "~~~~" + "#".repeat(46),
            "####" + "lll" + "###" + "llll" + "#".repeat(46),
        )
        val volcano = volcanoGame(*rows)
        val plain = volcanoGame(*rows.map { it.replace('e', 'o').replace('f', 'o').replace('l', '#').replace('~', '#') }.toTypedArray())
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // Counted on this (the drawing) thread only, so other threads can't add to it (issue #65).
        fun perFrame(g: Game): Long = Allocations.perFrame { renderer.draw(canvas, g, demo = false) }
        // Put the spout in its flame.
        val spout = volcano.level.entities.single { it.kind == EntityKind.FIRE_SPOUT }
        var n = 0
        while (Motion.spoutState(spout, volcano.tick) != Motion.Spout.FLAME && n++ < 400) volcano.step(Input.NONE)
        renderer.draw(canvas, volcano, demo = false)
        assertTrue("the volcano is drawn: ${renderer.volcano.drawn}", renderer.volcano.drawn.containsAll(listOf("lavaTop1", "vent", "basalt")) && renderer.volcano.flameDrawn)
        assertTrue(renderer.volcano.drawn.any { it.startsWith("fireBat") })
        val a = perFrame(volcano)
        val b = perFrame(plain)
        assertTrue("the volcano allocates ${a - b} more bytes a frame ($a vs $b)", kotlin.math.abs(a - b) < 16)
    }

    @Test
    fun aBurningFireballFlickersAt3HzAtMost() {
        // Issue #70: a landed fireball's flames, as VolcanoPainter really draws them, swap their two
        // frames at most 3 full cycles a second (they used to swap every 5 ticks: 6 Hz).
        val p = Game.stage("5-5")
        playTo(p, limit = 60 * 200) { it.enemyShots.any { s -> s.burning && s.x > it.player.x + 40f } }
        val frames = FlickerCheck.record(renderer, p, 80) { renderer.volcano.drawn.firstOrNull { it.startsWith("burn") } }
        FlickerCheck.assertAtMost3Hz("the burning fireball", frames)
    }
}
