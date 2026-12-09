package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.NightSprites
import com.jaypetez.byrdman.art.TileArt
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Entity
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
import kotlin.math.abs

/**
 * World 7 drawn for real: slate-and-brick roofs, lamplit darkness that still shows where to land,
 * neon signs drifting without a flicker, pigeons and their tell, chimney smoke's wisps and puff, the
 * giant bat and its sonic rings, reduced motion, the HUD, and no garbage per frame. Frames are saved
 * as PNGs (app files dir, `frames/night-*.png`).
 */
@RunWith(AndroidJUnit4::class)
class NightRenderTest {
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
        File(outDir, "night-$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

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

    // The camera, as the renderer places it (snapped to whole screen pixels).
    private fun camX(g: Game) = kotlin.math.floor((g.player.x - Config.PLAYER_SCREEN_X) * scale) / scale
    private fun screenX(g: Game, x: Float) = ((x - camX(g)) * scale).toInt()
    private fun screenY(y: Float) = (1080 - y * scale).toInt()

    private fun lum(c: Int) = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000f

    /** The mean brightness of the screen area over world box ([x0], [y0])-([x1], [y1]). */
    private fun meanLum(g: Game, frame: Bitmap, x0: Float, y0: Float, x1: Float, y1: Float): Float {
        var sum = 0f
        var n = 0
        for (y in screenY(y1) until screenY(y0) step 2) for (x in screenX(g, x0) until screenX(g, x1) step 2) {
            if (x !in 0 until 1920 || y !in 0 until 1080) continue
            sum += lum(frame.getPixel(x, y))
            n++
        }
        return if (n == 0) 0f else sum / n
    }

    /** A night test stage (world 7, so drawn in the night city's theme) from level [rows], top first, started. */
    private fun nightGame(look: String = "night none", vararg rows: String): Game {
        val content = Content.parse("=== t\n" + rows.joinToString("\n") + "\n", "=== 7-9 Night test\nlook: $look\nt\n")
        return Game.stage("7-9", content).also { it.step(Input.JUMP); it.step(Input.NONE) }
    }

    /** The tick the bird's front edge (starting a run in a test stage) reaches world x [x], with no input. */
    private fun tickAt(x: Float) = ((x - (2 * t + (t - Config.PLAYER_W) / 2 + Config.PLAYER_W)) / Config.RUN_SPEED).toInt()

    /**
     * The first column in [cols] where a [kind] written on [row] passes [ok] (given it and its
     * column): its beat comes from where it is, so the column picks when it does what.
     */
    private fun pickColumn(kind: EntityKind, row: Int, cols: IntRange, ok: (Entity, Int) -> Boolean): Int =
        cols.first { c -> ok(com.jaypetez.byrdman.core.Entity(0, kind, c * t, row * t), c) }

    @Test
    fun aNightStageIsSlateRoofsOverBrick() {
        val g = Game.stage("7-1")
        playTo(g) { it.player.onGround && it.tick > 120 && it.tileAt(Level.col(it.player.x), 2) == Tile.EMPTY }
        renderer.reset()
        val frame = draw(g)
        save(frame, "7-1-stage")
        assertEquals(TileArt.NIGHT, renderer.theme)
        assertEquals(StageLook(TimeOfDay.SUNSET, Weather.NONE), renderer.look)
        assertTrue("roofs: ${renderer.night.drawn}", renderer.night.drawn.any { it.startsWith("roof") } && renderer.night.drawn.any { it.startsWith("brick") })
        // Under the bird: a pale ledge on top, darker brick below it, so the edge you land on reads.
        val gx = ((Config.PLAYER_SCREEN_X + 6f) * scale).toInt()
        val ledge = lum(frame.getPixel(gx, screenY(2 * t - 2f)))
        val brick = meanLum(g, frame, g.player.x - 30f, 4f, g.player.x + 30f, t - 2f)
        assertTrue("a pale ledge ($ledge) over darker brick ($brick)", ledge > brick + 30)
        // Nothing warm and bright (a lamp's light) on the plain roofs on screen.
        var warm = 0
        var looked = 0
        for (x in 0 until 1920 step 3) {
            val col = Level.col(camX(g) + x / scale)
            if ((col - 1..col + 1).any { g.tileAt(it, 1) != Tile.SOLID || g.tileAt(it, 0) != Tile.SOLID }) continue
            for (y in screenY(2 * t) + 4 until 1080 step 3) {
                looked++
                val c = frame.getPixel(x, y)
                if (Color.red(c) >= 200 && Color.green(c) >= 140 && Color.blue(c) < 170) warm++
            }
        }
        assertTrue("plain roof on screen ($looked)", looked > 10_000)
        assertEquals("no lamp-coloured roof pixels", 0, warm)
    }

    @Test
    fun lamplightLightsItsPool_andTheDarkStillShowsSignsGapsAndHazards() {
        // Dark from column 2. A lamp at 24, a gap at 34-41 with a neon sign over it, a chimney
        // with smoke at 50 and a pigeon at 58, all of them far beyond the bird's lantern.
        val w = 90
        val rows = Array(6) { CharArray(w) { '.' } }
        for (c in 0 until w) if (c !in 34..41) { rows[4][c] = '#'; rows[5][c] = '#' }
        rows[3][2] = 'D'
        rows[3][24] = 'i'
        for (c in 36..38) rows[3][c] = 't'
        rows[3][50] = 'm'; rows[2][50] = 'u'
        rows[3][58] = 'p'
        val g = nightGame("night none", *rows.map { String(it) }.toTypedArray())
        // Walk on until the lamp is just ahead of the lantern's reach.
        val lampX = 24 * t + t / 2
        while (g.player.x < lampX - 10.5f * t) g.step(Input.NONE)
        val frame = draw(g)
        save(frame, "lamplight")
        assertTrue(renderer.gimmicks.darkDrawn)
        assertTrue("a lamp lit a pool: ${renderer.gimmicks.lampPools}", renderer.gimmicks.lampPools >= 1)
        assertTrue("the lamp is drawn: ${renderer.night.drawn}", "lamp" in renderer.night.drawn)
        // The roof under the lamp is much brighter than the same roof in the dark between pools.
        val pool = meanLum(g, frame, lampX - 2 * t, 2 * t, lampX + 2 * t, 3 * t)
        val dark = meanLum(g, frame, lampX + 6 * t, 2 * t, lampX + 8 * t, 3 * t)
        assertTrue("the pool ($pool) is lit, the dark beyond it ($dark) is not", pool > dark + 25 && pool > dark * 2)
        // Further on, out of both lights: the neon sign, the gap's lips, the chimney and the smoke glow through.
        val far = Game.stage("7-9", Content.parse("=== t\n" + rows.joinToString("\n") { String(it) } + "\n", "=== 7-9 Night test\nlook: night none\nt\n"))
        far.step(Input.JUMP); far.step(Input.NONE)
        while (far.player.x < 20 * t) far.step(Input.NONE)
        val sign = far.level.entities.single { it.kind == EntityKind.NEON }
        val dim = draw(far)
        save(dim, "dark-far")
        val signX = Motion.platformX(sign, far.tick)
        val signTop = Motion.platformY(sign, far.tick) + Config.PLATFORM_THICKNESS
        val signLum = meanLum(far, dim, signX, signTop - 2f, signX + sign.width, signTop)
        val pitLum = meanLum(far, dim, 34 * t, 4f, 35 * t, 2 * t - 4f)
        assertTrue("the sign glows in the dark ($signLum vs the pit's $pitLum)", signLum > pitLum + 20)
        val lip = meanLum(far, dim, 33 * t, 2 * t - 3f, 34 * t, 2 * t)
        assertTrue("the gap's near lip shows ($lip vs $pitLum)", lip > pitLum + 6)
    }

    @Test
    fun the7_3DarkStretchIsLamplitOnItsAlleyBackdrop_itsRoofEdgesShowing() {
        // The real stage, in the middle of its first dark stretch, at a rooftop gap.
        val g = Game.stage("7-3")
        playTo(g, limit = 60 * 150) { gg ->
            // Well inside it (the dark fades in over its first few tiles).
            gg.level.darkAt(gg.player.x) && gg.level.darkAt(gg.player.x - 5 * t) && gg.player.onGround &&
                (6 until 14).any { c -> gg.tileAt(Level.col(gg.player.x) + c, 1) == Tile.EMPTY && gg.tileAt(Level.col(gg.player.x) + c - 1, 1) == Tile.SOLID }
        }
        renderer.reset()
        val frame = draw(g)
        save(frame, "7-3-lamplit-dark")
        assertEquals("alleys", renderer.backdrop)
        assertEquals(StageLook(TimeOfDay.MIDNIGHT, Weather.FOG), renderer.look)
        assertTrue(renderer.gimmicks.darkDrawn)
        assertTrue("lamps light pools: ${renderer.gimmicks.lampPools}", renderer.gimmicks.lampPools >= 2)
        // The gap ahead: its near lip is clearly brighter than the drop beside it.
        val lipCol = (6 until 14).map { Level.col(g.player.x) + it }.first { g.tileAt(it, 1) == Tile.EMPTY && g.tileAt(it - 1, 1) == Tile.SOLID } - 1
        val lip = meanLum(g, frame, lipCol * t + 6f, 2 * t - 4f, lipCol * t + t, 2 * t)
        val pit = meanLum(g, frame, (lipCol + 1) * t + 2f, 4f, (lipCol + 2) * t - 2f, 2 * t - 6f)
        assertTrue("the lip ($lip) reads against the drop ($pit)", lip > pit + 15)
    }

    @Test
    fun aNeonSignDriftsRoundItsOval_andGlowsWithoutAFlicker() {
        val rows = arrayOf(".".repeat(60), ".".repeat(20) + "ttt" + ".".repeat(37), "#".repeat(60), "#".repeat(60))
        val g = nightGame("night none", *rows)
        val sign = g.level.entities.single { it.kind == EntityKind.NEON }
        repeat(30) { g.step(Input.NONE) }
        val a = draw(g)
        save(a, "neon")
        assertTrue(renderer.night.neonDrawn)
        // The sign is where its box is: its bright top edge on the platform's top.
        val x0 = Motion.platformX(sign, g.tick)
        val top = Motion.platformY(sign, g.tick) + Config.PLATFORM_THICKNESS
        assertTrue("its top edge is bright", lum(a.getPixel(screenX(g, x0 + sign.width / 2), screenY(top - 0.5f))) > 200)
        // A second later it has moved, along and up or down, smoothly.
        val glows = ArrayList<Int>()
        var lastX = x0
        var lastTop = top
        repeat(60) {
            g.step(Input.NONE)
            draw(g)
            glows += renderer.night.neonGlow
            val nx = Motion.platformX(sign, g.tick)
            val nt = Motion.platformY(sign, g.tick) + Config.PLATFORM_THICKNESS
            assertTrue("moves smoothly", abs(nx - lastX) < 1.5f && abs(nt - lastTop) < 1.5f)
            lastX = nx
            lastTop = nt
        }
        assertTrue("it moved along", abs(lastX - x0) > 4f)
        // No strobe: the glow changes by a step or two a frame at most, and stays bright.
        for (i in 1 until glows.size) assertTrue("glow ${glows[i - 1]} -> ${glows[i]}", abs(glows[i] - glows[i - 1]) <= 2)
        assertTrue(glows.all { it >= 200 })
        // With reduced motion it holds one glow.
        renderer.reducedMotion = true
        try {
            val still = (0 until 30).map { g.step(Input.NONE); draw(g); renderer.night.neonGlow }
            assertEquals(1, still.toSet().size)
        } finally {
            renderer.reducedMotion = false
        }
    }

    @Test
    fun aPigeonStrutsFlapsAsItsTellThenFlies() {
        // A pigeon whose beat, while it is on screen and the bird still short of it, goes from
        // strutting through its flapping tell into the air.
        val col = pickColumn(EntityKind.PIGEON, 2, 34..80) { e, c ->
            val from = tickAt((c - 19) * t)
            val to = tickAt((c - 3) * t)
            val states = (from until to).map { k -> Motion.pigeonLift(e, k) to Motion.pigeonFlapping(e, k) }
            val strut = states.indexOfFirst { it.first == 0f && !it.second }
            val flap = states.indexOfFirst { it.second }
            val fly = states.indexOfLast { it.first == Config.PIGEON_RISE }
            strut >= 0 && flap > strut && fly > flap
        }
        val rows = arrayOf(".".repeat(col + 20), ".".repeat(col) + "p" + ".".repeat(19), "#".repeat(col + 20), "#".repeat(col + 20))
        val g = nightGame("dusk none", *rows)
        val e = g.level.entities.single { it.kind == EntityKind.PIGEON }
        fun until(cond: () -> Boolean) {
            var n = 0
            while (!cond()) { g.step(Input.NONE); check(n++ < 600) }
            check(g.player.x + Config.PLAYER_W < e.x - 2 * t) { "the bird is still short of the pigeon" }
        }
        until { g.player.x > (col - 19) * t && Motion.pigeonLift(e, g.tick) == 0f && !Motion.pigeonFlapping(e, g.tick) }
        draw(g)
        assertTrue("struts: ${renderer.night.drawn}", renderer.night.drawn.any { it == "pigeon1" || it == "pigeon2" })
        until { Motion.pigeonFlapping(e, g.tick) && (g.tick / 4) % 2 == 0 }
        val tell = draw(g)
        save(tell, "pigeon-tell")
        assertTrue("wings up before take-off: ${renderer.night.drawn}", "pigeonFlap" in renderer.night.drawn)
        until { Motion.pigeonLift(e, g.tick) == Config.PIGEON_RISE }
        val up = draw(g)
        save(up, "pigeon-flying")
        assertTrue("flies: ${renderer.night.drawn}", renderer.night.drawn.any { it.startsWith("pigeonFly") })
        // Drawn where its box is: its grey body in the air, nothing left on the roof.
        val grey = setOf(NightSprites.PALETTE.getValue('G'), NightSprites.PALETTE.getValue('g'))
        fun greyIn(x0: Float, y0: Float, x1: Float, y1: Float): Int {
            var n = 0
            for (y in screenY(y1) until screenY(y0)) for (x in screenX(g, x0) until screenX(g, x1)) if (up.getPixel(x, y) in grey) n++
            return n
        }
        val px = Motion.pigeonX(e, g.tick)
        assertTrue("in the air", greyIn(px - 4f, e.y + Config.PIGEON_RISE - 2f, px + 16f, e.y + Config.PIGEON_RISE + 14f) > 60)
        assertEquals("not on the roof", 0, greyIn(px - 4f, e.y, px + 16f, e.y + 12f))
    }

    @Test
    fun chimneySmokeWispsAsItsTellThenPuffsExactlyWhereItHurts() {
        // A chimney whose smoke goes quiet, wisps and puffs while it is on screen and the bird short of it.
        val col = pickColumn(EntityKind.SMOKE, 3, 34..90) { e, c ->
            val states = (tickAt((c - 19) * t) until tickAt((c - 3) * t)).map { k -> Motion.smokeState(e, k) }
            val q = states.indexOf(Motion.Spout.QUIET)
            val w = states.withIndex().indexOfFirst { (i, st) -> i > q && st == Motion.Spout.SPUTTER }
            q >= 0 && w > q && states.withIndex().any { (i, st) -> i > w + Config.SMOKE_WARN_TICKS && st == Motion.Spout.FLAME }
        }
        val rows = arrayOf(".".repeat(col + 20), ".".repeat(col) + "u" + ".".repeat(19), ".".repeat(col) + "m" + ".".repeat(19), "#".repeat(col + 20), "#".repeat(col + 20))
        val g = nightGame("dusk none", *rows)
        while (g.player.x < (col - 19) * t) g.step(Input.NONE)
        val e = g.level.entities.single { it.kind == EntityKind.SMOKE }
        fun until(state: Motion.Spout) {
            var n = 0
            while (Motion.smokeState(e, g.tick) != state) { g.step(Input.NONE); check(n++ < 400) }
            check(g.player.x + Config.PLAYER_W < e.x - 2 * t) { "the bird is still short of the chimney" }
        }
        fun soot(frame: Bitmap, from: Float, to: Float): Int {
            var n = 0
            for (y in screenY(e.y + to) until screenY(e.y + from)) for (x in screenX(g, Motion.smokeX(e)) until screenX(g, Motion.smokeX(e) + Config.SMOKE_W)) {
                val c = frame.getPixel(x, y)
                if (lum(c) < 95 && abs(Color.red(c) - Color.blue(c)) < 30) n++
            }
            return n
        }
        until(Motion.Spout.QUIET)
        val quiet = draw(g)
        assertFalse(renderer.night.wispsDrawn || renderer.night.puffDrawn)
        assertTrue("the chimney is drawn: ${renderer.night.drawn}", "chimneyTop" in renderer.night.drawn)
        val quietSoot = soot(quiet, 4f, Config.SMOKE_HEIGHT - 4f)
        until(Motion.Spout.SPUTTER)
        repeat(Config.SMOKE_WARN_TICKS / 2) { g.step(Input.NONE) }
        val wisps = draw(g)
        save(wisps, "smoke-wisps")
        assertTrue(renderer.night.wispsDrawn)
        assertFalse(renderer.night.puffDrawn)
        until(Motion.Spout.FLAME)
        val puff = draw(g)
        save(puff, "smoke-puff")
        assertTrue(renderer.night.puffDrawn)
        // The soot fills its column up to its height: much more dark smoke there than before.
        val puffSoot = soot(puff, 4f, Config.SMOKE_HEIGHT - 4f)
        assertTrue("soot fills the column ($puffSoot vs $quietSoot quiet)", puffSoot > quietSoot + (Config.SMOKE_HEIGHT - 8f) * Config.SMOKE_W * scale * scale / 3)
        assertEquals("nothing above the puff", soot(quiet, Config.SMOKE_HEIGHT + 6f, Config.SMOKE_HEIGHT + 30f), soot(puff, Config.SMOKE_HEIGHT + 6f, Config.SMOKE_HEIGHT + 30f))
    }

    @Test
    fun theGiantBatAndItsSonicRings() {
        val g = Game.stage("7-5")
        playTo(g, limit = 60 * 200) { it.boss != null && !it.bossFlashing && it.enemyShots.any { s -> s.kind == EntityKind.BAT && s.x > it.player.x + 30f } }
        val frame = draw(g)
        save(frame, "7-5-bat")
        assertEquals(EntityKind.BAT, g.boss!!.kind)
        assertEquals(StageLook(TimeOfDay.NIGHT, Weather.RAIN), renderer.look)
        assertFalse("the arena is lit", renderer.gimmicks.darkDrawn)
        assertTrue("the bat is drawn: ${renderer.night.drawn}", renderer.night.drawn.any { it.startsWith("bat") })
        assertTrue(renderer.night.ringDrawn)
        // The bat in its own purples where it flies; the ring a pale violet round its box.
        val b = g.bossBox(g.boss!!)
        val purple = setOf('D', 'd', 'V', 'v').map { NightSprites.PALETTE.getValue(it) }.toSet()
        var own = 0
        for (y in screenY(b.top + 6f) until screenY(b.y - 6f)) for (x in screenX(g, b.x - 15f) until screenX(g, b.right + 15f)) if (frame.getPixel(x, y) in purple) own++
        assertTrue("the bat ($own)", own > 400)
        val s = g.enemyShots.first { it.kind == EntityKind.BAT && it.x > g.player.x + 30f }
        var violet = 0
        for (y in screenY(s.y + s.size) until screenY(s.y)) for (x in screenX(g, s.x) until screenX(g, s.x + s.size)) {
            val c = frame.getPixel(x, y)
            if (Color.blue(c) > 200 && Color.red(c) > 150 && Color.green(c) < Color.blue(c) - 30) violet++
        }
        assertTrue("the ring is violet ($violet)", violet > 30)
        save(frame, "7-5-ring")
    }

    @Test
    fun theNightCityHoldsStillWithReducedMotion() {
        // A sign, a smoking chimney and a pigeon on screen: with reduced motion two frames a tick
        // apart differ only where the bird and the moving things really moved (the backdrop, the
        // rain and the signs' glow hold still).
        val rows = arrayOf(".".repeat(60), ".".repeat(30) + "u" + ".".repeat(29), ".".repeat(20) + "ttt" + ".".repeat(7) + "m" + ".".repeat(29), "#".repeat(60), "#".repeat(60))
        val g = nightGame("night rain", *rows)
        renderer.reducedMotion = true
        try {
            repeat(20) { g.step(Input.NONE) }
            val a = draw(g)
            val glowA = renderer.night.neonGlow
            g.step(Input.NONE)
            val b = draw(g)
            assertEquals(glowA, renderer.night.neonGlow)
            // The sky (above the play field) doesn't move at all.
            var moved = 0
            for (x in 0 until 1920 step 4) for (y in 20 until 200 step 10) if (a.getPixel(x, y) != b.getPixel(x, y)) moved++
            assertTrue("the sky holds still ($moved)", moved < 5)
        } finally {
            renderer.reducedMotion = false
        }
    }

    @Test
    fun theHudStaysReadableOnEveryNightStage() {
        // As on every world: over every night sky the seed and coin counts' white digits have a dark rim.
        val pad = 6f
        val icon = 12f
        val rim = maxOf(2, (9f * scale * 0.16f).toInt()) + 1
        fun channel(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        fun contrast(a: Int, b: Int): Double {
            fun l(c: Int) = 0.2126 * channel(Color.red(c)) + 0.7152 * channel(Color.green(c)) + 0.0722 * channel(Color.blue(c))
            return (maxOf(l(a), l(b)) + 0.05) / (minOf(l(a), l(b)) + 0.05)
        }
        for (id in (1..5).map { "7-$it" }) {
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
    fun theNightCityAllocatesNothingPerFrame() {
        // In the dark: roofs, a chimney and its puff, a lamp's pool, a neon sign and a pigeon in one
        // frame, against the same level with plain roof and a coin in place of each: drawing the
        // night city must cost no more per frame.
        // Lamp, sign, chimney and pigeon all on screen when the bird is at column 24, its smoke puffing then.
        val drawAt = tickAt(24 * t)
        val chimney = pickColumn(EntityKind.SMOKE, 3, 38..48) { e, _ -> Motion.smokeState(e, drawAt) == Motion.Spout.FLAME }
        fun row(vararg at: Pair<Int, Char>) = String(CharArray(chimney + 20) { c -> at.firstOrNull { it.first == c }?.second ?: '.' })
        val rows = arrayOf(
            row(),
            row(chimney to 'u'),
            row(2 to 'D', 28 to 'i', 31 to 't', 32 to 't', 33 to 't', chimney to 'm', chimney + 4 to 'p'),
            "#".repeat(chimney + 20),
            "#".repeat(chimney + 20),
        )
        val night = nightGame("night none", *rows)
        val plain = nightGame("night none", *rows.map { it.replace('t', 'o').replace('p', 'o').replace('u', 'o').replace('i', 'o').replace('m', '#') }.toTypedArray())
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // Counted on this (the drawing) thread only, so other threads can't add to it (issue #65).
        fun perFrame(g: Game): Long = Allocations.perFrame { renderer.draw(canvas, g, demo = false) }
        // Put the smoke in its puff, the bird in the dark.
        while (night.tick < drawAt) night.step(Input.NONE)
        while (plain.tick < drawAt) plain.step(Input.NONE)
        assertTrue(night.level.darkAt(night.player.x) && night.player.x + Config.PLAYER_W < chimney * t)
        renderer.draw(canvas, night, demo = false)
        assertTrue("the night is drawn: ${renderer.night.drawn}", renderer.night.drawn.containsAll(listOf("lamp", "chimneyTop", "roofMiddle")) && renderer.night.puffDrawn && renderer.night.neonDrawn)
        assertTrue(renderer.night.drawn.any { it.startsWith("pigeon") })
        assertTrue(renderer.gimmicks.darkDrawn && renderer.gimmicks.lampPools >= 1)
        val a = perFrame(night)
        val b = perFrame(plain)
        assertTrue("the night city allocates ${a - b} more bytes a frame ($a vs $b)", kotlin.math.abs(a - b) < 16)
    }
}
