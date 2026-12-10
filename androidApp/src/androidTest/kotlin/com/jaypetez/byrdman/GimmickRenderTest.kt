package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The stage gimmicks drawn for real: darkness with the bird's lantern, wind streaks, the flood's
 * water and the chasing wall. Each is checked against the same level without its gimmick, so
 * only what the gimmick draws differs. Frames go to the app's files dir, `frames/gimmick-*.png`.
 */
@RunWith(AndroidJUnit4::class)
class GimmickRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val outDir = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }
    private val w = 1920
    private val h = 1080
    private val scale = h / (Config.VIEW_ROWS * Config.TILE)

    private fun frame(g: Game, name: String? = null): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false)
        if (name != null) File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    private fun lum(c: Int) = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000f

    /** Mean luminance over a screen rectangle. */
    private fun meanLum(b: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Float {
        var sum = 0f
        var n = 0
        for (y in y0 until y1 step 2) for (x in x0 until x1 step 2) { sum += lum(b.getPixel(x, y)); n++ }
        return sum / n
    }

    /** Both games started and run [ticks] with no input. */
    private fun pair(withRows: Array<String>, withoutRows: Array<String>, ticks: Int): Pair<Game, Game> {
        val a = Game.fromRows(*withRows)
        val b = Game.fromRows(*withoutRows)
        for (g in listOf(a, b)) {
            g.step(Input.JUMP)
            repeat(ticks + 1) { g.step(Input.NONE) }
        }
        assertTrue("both runs are in the same place", a.player.x == b.player.x && a.player.y == b.player.y)
        return a to b
    }

    private fun screenX(g: Game, x: Float): Int {
        val camX = kotlin.math.floor((g.player.x - Config.PLAYER_SCREEN_X) * scale) / scale
        return ((x - camX) * scale).toInt()
    }

    private fun screenY(y: Float) = (h - y * scale).toInt()

    @Test
    fun darknessHidesTheFarAwayButNotTheBirdOrANearbySpike() {
        val t = Config.TILE
        // Spikes 18 tiles in (near the bird when it is drawn) and 26 tiles in (far, beyond the lantern).
        val row2 = ".".repeat(2) + "D" + ".".repeat(15) + "^" + ".".repeat(7) + "^" + ".".repeat(73)
        val plain = row2.replace('D', '.')
        val ground = "#".repeat(100)
        val (dark, lit) = pair(arrayOf(row2, ground, ground), arrayOf(plain, ground, ground), 90)
        val p = dark.player
        assertTrue("the bird is short of the near spike (${p.x})", p.x + Config.PLAYER_W < 18 * t && p.x > 12 * t)
        val d = frame(dark, "gimmick-dark-test")
        assertTrue(renderer.gimmicks.darkDrawn)
        val l = frame(lit)
        assertTrue(!renderer.gimmicks.darkDrawn)

        // Far from the bird (right of the screen, under the HUD) it is dark; lit, it is not.
        val farDark = meanLum(d, 1300, 250, 1800, 700)
        val farLit = meanLum(l, 1300, 250, 1800, 700)
        assertTrue("far away is dark ($farDark vs lit $farLit)", farDark < 30f && farDark < farLit * 0.3f)

        // The bird and a spike near it look as they do in the light.
        val bx = screenX(dark, p.x)
        val birdDark = meanLum(d, bx - 4, screenY(p.y + Config.PLAYER_H), bx + 52, screenY(p.y))
        val birdLit = meanLum(l, bx - 4, screenY(p.y + Config.PLAYER_H), bx + 52, screenY(p.y))
        assertTrue("the bird is readable ($birdDark vs $birdLit)", birdDark > birdLit * 0.85f)
        val sx = screenX(dark, 18 * t)
        val spikeDark = meanLum(d, sx + 8, screenY(36f + 10f), sx + 64, screenY(36f))
        val spikeLit = meanLum(l, sx + 8, screenY(36f + 10f), sx + 64, screenY(36f))
        assertTrue("the near spike is readable ($spikeDark vs $spikeLit)", spikeDark > spikeLit * 0.75f)

        // The far spike glows faintly: brighter than the dark beside it, but darker than in the light.
        val fx = screenX(dark, 26 * t)
        val farSpike = meanLum(d, fx + 16, screenY(36f + 8f), fx + 56, screenY(36f))
        val beside = meanLum(d, fx + 16 + 4 * 72, screenY(36f + 8f), fx + 56 + 4 * 72, screenY(36f))
        assertTrue("the far spike shows faintly ($farSpike vs dark $beside)", farSpike > beside + 8f)
    }

    @Test
    fun darknessDoesNotFlickerWithReducedMotion() {
        val row2 = "..D" + ".".repeat(97)
        val g = Game.fromRows(row2, "#".repeat(100), "#".repeat(100))
        g.step(Input.JUMP)
        repeat(40) { g.step(Input.NONE) }
        // How wide the lit circle is, along a row of open sky over the bird, over a few ticks.
        fun widths(still: Boolean): List<Int> {
            renderer.reducedMotion = still
            return (0 until 8).map {
                g.step(Input.NONE)
                val b = frame(g)
                val y = screenY(g.player.y + 60f)
                (0 until w).count { x -> lum(b.getPixel(x, y)) > 30f }
            }
        }
        try {
            val moving = widths(false)
            assertTrue("the lantern flickers normally: $moving", moving.max() - moving.min() > 8)
            val still = widths(true)
            assertTrue("with reduced motion it holds still: $still", still.max() - still.min() <= 4)
        } finally {
            renderer.reducedMotion = false
        }
    }

    @Test
    fun windStreaksShow() {
        val wind = ".".repeat(5) + "}".repeat(60) + ".".repeat(35)
        val calm = ".".repeat(100)
        val ground = "#".repeat(100)
        val windRows = arrayOf(wind, wind, wind, wind, ground, ground)
        val calmRows = arrayOf(calm, calm, calm, calm, ground, ground)
        // At the start, before anyone moves, the only difference is the wind.
        val a = Game.fromRows(*windRows)
        val b = Game.fromRows(*calmRows)
        val with = frame(a, "gimmick-wind-test")
        assertTrue(renderer.gimmicks.windDrawn)
        val without = frame(b)
        var changed = 0
        var paler = 0
        for (y in 0 until h step 2) for (x in 0 until w step 2) {
            val p = with.getPixel(x, y)
            val q = without.getPixel(x, y)
            if (p == q) continue
            changed++
            if (lum(p) > lum(q)) paler++
        }
        assertTrue("wind streaks drawn ($changed pixels)", changed > 2000)
        assertTrue("the streaks are pale ($paler of $changed)", paler > changed * 9 / 10)
    }

    @Test
    fun floodWaterIsDrawnUpToItsLevel() {
        // A pit (columns 18 to 31) ahead of the bird: the flood shows in it, behind the ground (#231).
        val flood = "...%" + ".".repeat(95) + "!"
        val dry = ".".repeat(100)
        val ground = "#".repeat(18) + ".".repeat(14) + "#".repeat(68)
        val (wet, plain) = pair(arrayOf(flood, ground, ground), arrayOf(dry, ground, ground), 100)
        assertTrue("the flood runs (top ${wet.floodTop})", wet.floodTop in 20f..36f)
        val a = frame(wet, "gimmick-flood-test")
        assertTrue(renderer.gimmicks.floodDrawn)
        val b = frame(plain)
        val top = screenY(wet.floodTop)
        var bluer = 0
        var n = 0
        var groundChanged = 0
        var groundN = 0
        for (y in top + 6 until h step 3) for (x in 0 until w step 6) {
            val col = com.jaypetez.byrdman.core.Level.col(wet.player.x - Config.PLAYER_SCREEN_X + x / scale)
            val p = a.getPixel(x, y)
            val q = b.getPixel(x, y)
            if (col in 19..30) {
                // Under the water line, in the pit: bluer.
                n++
                if (Color.blue(p) - Color.red(p) > Color.blue(q) - Color.red(q) + 20) bluer++
            } else if (col !in 17..32) {
                // The solid ground stands in front of the water: unchanged.
                groundN++
                if (p != q) groundChanged++
            }
        }
        assertTrue("pit on screen ($n)", n > 200)
        assertTrue("under water in the pit is blue ($bluer of $n)", bluer > n * 8 / 10)
        assertTrue("the ground in front of the water is untouched ($groundChanged of $groundN)", groundChanged < groundN / 50)
        var above = 0
        for (y in 0 until top - 12 step 4) for (x in 0 until w step 4) if (a.getPixel(x, y) != b.getPixel(x, y)) above++
        assertTrue("nothing above the water changed ($above)", above < 50)
    }

    @Test
    fun aChasingWallClosesInFromTheLeft() {
        val wall = ".".repeat(40) + "#" + ".".repeat(59)
        val ground = "#".repeat(100)
        val chased = ".".repeat(10) + "&" + ".".repeat(29) + "#" + ".".repeat(59)
        val (g, plain) = pair(arrayOf(wall, wall, wall, wall, chased, ground, ground), arrayOf(wall, wall, wall, wall, wall, ground, ground), 0)
        // Run both until the wall is on screen, pinned against the wall: same place, same ticks.
        var ticks = 0
        while ((!g.chasing || g.chaseX < g.player.x - 60f) && ticks++ < 600) {
            g.step(Input.NONE)
            plain.step(Input.NONE)
        }
        assertTrue("the chase is close (${g.player.x - g.chaseX})", g.chasing && g.player.x - g.chaseX in 0f..60f)
        val a = frame(g, "gimmick-chase-test")
        assertTrue(renderer.gimmicks.chaseDrawn)
        val b = frame(plain)
        val front = screenX(g, g.chaseX)
        assertTrue("the front is on screen ($front)", front in 1 until w / 2)
        var changed = 0
        var n = 0
        for (y in 0 until h step 4) for (x in 0 until front - 40 step 4) { n++; if (a.getPixel(x, y) != b.getPixel(x, y)) changed++ }
        assertTrue("the wall covers what is behind its front ($changed of $n)", changed > n * 8 / 10)
        // Nothing of the wall (its tumbling balls included) shows past the front, the line that kills.
        val below = (GimmickPainter.HUD_PLATE_H * scale).toInt() + 8
        var past = 0
        for (y in below until h step 2) for (x in front + 2 until w step 2) if (a.getPixel(x, y) != b.getPixel(x, y)) past++
        assertEquals("wall pixels past the lethal line", 0, past)
    }

    private fun channel(v: Int): Double {
        val s = v / 255.0
        return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
    }

    private fun wcag(c: Int) = 0.2126 * channel(Color.red(c)) + 0.7152 * channel(Color.green(c)) + 0.0722 * channel(Color.blue(c))

    private fun contrast(a: Int, b: Int): Double {
        val la = wcag(a)
        val lb = wcag(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun theHudStaysReadableWithASnowWallRightBehindTheBird() {
        // A snowy (world 3) test stage: a chase, then a wall that pins the bird so the avalanche
        // comes right up behind it and covers the HUD's corner.
        val t = 60
        fun rows(vararg r: String) = r.joinToString("\n")
        val pin = ".".repeat(40) + "#" + ".".repeat(t - 41)
        val chunks = "=== start\n" + rows(".".repeat(16), "#".repeat(16), "#".repeat(16)) +
            "\n=== pinned\n" + rows(pin, pin, pin, pin, pin, ".".repeat(5) + "&" + ".".repeat(34) + "#" + ".".repeat(t - 41), "#".repeat(t), "#".repeat(t)) +
            "\n=== finish\n" + rows(".".repeat(10), "...F......", "#".repeat(10), "#".repeat(10)) + "\n"
        val content = com.jaypetez.byrdman.core.Content.parse(chunks, "=== 3-9 Snow test\nstart pinned finish\n")
        val g = Game.stage("3-9", content)
        g.step(Input.JUMP)
        var ticks = 0
        while ((!g.chasing || g.player.x - g.chaseX > 12f) && ticks++ < 800) g.step(Input.NONE)
        assertTrue("the wall is right behind (${g.player.x - g.chaseX})", g.chasing && g.player.x - g.chaseX <= 12f)
        val b = frame(g, "gimmick-hud-chase-test")
        assertTrue(renderer.gimmicks.chaseDrawn && renderer.gimmicks.hudPlateDrawn)
        assertTrue("the wall covers the HUD corner", screenX(g, g.chaseX) > (GimmickPainter.HUD_PLATE_W * scale).toInt())
        // The seed and coin counts: white digits on whatever is behind them (the commonest colour
        // in each count's box) must have a contrast of at least 4.5.
        val pad = 6f
        val icon = 12f
        for (rowTop in listOf(pad + icon + 3f, pad + 2 * (icon + 3f))) {
            val counts = HashMap<Int, Int>()
            val x0 = ((pad + icon + 3f) * scale).toInt()
            for (y in (rowTop * scale).toInt() until ((rowTop + icon) * scale).toInt()) {
                for (x in x0 until x0 + (14 * scale).toInt()) counts.merge(b.getPixel(x, y), 1, Int::plus)
            }
            val bg = counts.maxBy { it.value }.key
            val ratio = contrast(Color.WHITE, bg)
            assertTrue("HUD count at y=$rowTop: contrast ${"%.1f".format(ratio)} with its backdrop", ratio >= 4.5)
        }
    }

    /**
     * The same wall on a 2400x1080 phone at 420 dpi, where the HUD is drawn at
     * [com.jaypetez.byrdman.ui.HudLayout.minUnit] a unit (#195), as GameView sets it.
     */
    @Test
    fun theHudStaysReadableWithASnowWallRightBehindTheBirdAtAPhonesHudSize() {
        val t = 60
        fun rows(vararg r: String) = r.joinToString("\n")
        val pin = ".".repeat(40) + "#" + ".".repeat(t - 41)
        val chunks = "=== start\n" + rows(".".repeat(16), "#".repeat(16), "#".repeat(16)) +
            "\n=== pinned\n" + rows(pin, pin, pin, pin, pin, ".".repeat(5) + "&" + ".".repeat(34) + "#" + ".".repeat(t - 41), "#".repeat(t), "#".repeat(t)) +
            "\n=== finish\n" + rows(".".repeat(10), "...F......", "#".repeat(10), "#".repeat(10)) + "\n"
        val content = com.jaypetez.byrdman.core.Content.parse(chunks, "=== 3-9 Snow test\nstart pinned finish\n")
        val g = Game.stage("3-9", content)
        g.step(Input.JUMP)
        var ticks = 0
        while ((!g.chasing || g.player.x - g.chaseX > 12f) && ticks++ < 800) g.step(Input.NONE)
        assertTrue("the wall is right behind (${g.player.x - g.chaseX})", g.chasing && g.player.x - g.chaseX <= 12f)
        val phoneW = 2400
        val unit = com.jaypetez.byrdman.ui.HudLayout.unit(h.toFloat(), com.jaypetez.byrdman.ui.HudLayout.minUnit(2.625f))
        assertTrue("the phone's HUD is larger than the world's scale ($unit > $scale)", unit > scale)
        renderer.hudMinUnit = com.jaypetez.byrdman.ui.HudLayout.minUnit(2.625f)
        val b = Bitmap.createBitmap(phoneW, h, Bitmap.Config.ARGB_8888)
        try {
            renderer.draw(Canvas(b), g, demo = false)
        } finally {
            renderer.hudMinUnit = 0f
        }
        File(outDir, "gimmick-hud-chase-phone-test.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(renderer.gimmicks.chaseDrawn && renderer.gimmicks.hudPlateDrawn)
        val pad = 6f
        val icon = 12f
        assertTrue("the wall covers the HUD corner", screenX(g, g.chaseX) > ((pad + icon + 3f + 14f) * unit).toInt())
        // The seed and coin counts, where the HUD draws them at this size: white digits on whatever
        // is behind them (the commonest colour in each count's box) must have a contrast of at least 4.5.
        for (rowTop in listOf(pad + icon + 3f, pad + 2 * (icon + 3f))) {
            val counts = HashMap<Int, Int>()
            val x0 = ((pad + icon + 3f) * unit).toInt()
            for (y in (rowTop * unit).toInt() until ((rowTop + icon) * unit).toInt()) {
                for (x in x0 until x0 + (14 * unit).toInt()) counts.merge(b.getPixel(x, y), 1, Int::plus)
            }
            val bg = counts.maxBy { it.value }.key
            val ratio = contrast(Color.WHITE, bg)
            assertTrue(
                "HUD count at y=$rowTop (${(rowTop * unit).toInt()} px; the plate ends at ${(GimmickPainter.HUD_PLATE_H * unit).toInt()} px): " +
                    "contrast ${"%.1f".format(ratio)} with its backdrop rgb(${Color.red(bg)},${Color.green(bg)},${Color.blue(bg)})",
                ratio >= 4.5,
            )
        }
    }

    /** A dark level with a sliding platform over a pit far beyond the lantern. */
    private fun darkPlatformLevel(): Array<String> {
        val ground = "#".repeat(17) + ".".repeat(10) + "#".repeat(73)
        return arrayOf(
            "..D" + ".".repeat(97),
            ".".repeat(19) + "MMM" + ".".repeat(78),
            ".".repeat(100),
            ".".repeat(100),
            ground, ground,
        )
    }

    @Test
    fun aMovingPlatformBeyondTheLanternStillShows() {
        val rows = darkPlatformLevel()
        val g = Game.fromRows(*rows)
        g.step(Input.JUMP)
        repeat(40) { g.step(Input.NONE) }
        val e = g.level.entities.first { it.kind == com.jaypetez.byrdman.core.EntityKind.MOVER_H }
        val px = com.jaypetez.byrdman.core.Motion.platformX(e, g.tick)
        assertTrue("the platform is beyond the lantern", px - g.player.centerX > GimmickPainter.LANTERN_OUTER + 2 * Config.TILE)
        val d = frame(g, "gimmick-dark-platform-test")
        assertTrue(renderer.gimmicks.darkDrawn)
        val py = com.jaypetez.byrdman.core.Motion.platformY(e, g.tick)
        val x0 = screenX(g, px)
        val on = meanLum(d, x0 + 8, screenY(py + Config.PLATFORM_THICKNESS), x0 + (e.width * scale).toInt() - 8, screenY(py))
        // The same height, a platform's width further on, over the open pit's dark.
        val off = meanLum(d, x0 + 8 + (e.width * scale).toInt() + 40, screenY(py + Config.PLATFORM_THICKNESS), x0 + 2 * (e.width * scale).toInt() + 32, screenY(py))
        assertTrue("the platform glows through the dark ($on vs $off beside it)", on > off + 10f)
    }

    @Test
    fun theDarkAllocatesNothingPerFrame() {
        // Spikes, a flyer, a saw, a mace, a crusher and a platform in the dark. (A crumbling tile is
        // left out: the core boxes its key to look up how far it has crumbled.)
        val g = Game.fromRows(
            "..D" + ".".repeat(97),
            ".".repeat(40) + "Q" + ".".repeat(59),
            ".".repeat(30) + "b" + ".".repeat(14) + "TT" + ".".repeat(53),
            ".".repeat(100),
            ".".repeat(24) + "MMM" + ".".repeat(9) + "X" + ".".repeat(63),
            ".".repeat(20) + "^" + ".".repeat(79),
            "#".repeat(100),
            "#".repeat(100),
        )
        g.step(Input.JUMP)
        repeat(20) { g.step(Input.NONE) }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        renderer.draw(canvas, g, demo = false) // sets the camera
        assertTrue(renderer.gimmicks.darkDrawn)
        val painter = renderer.gimmicks
        // Counted on this (the drawing) thread only, so other threads can't add to it (issue #65).
        val perFrame = Allocations.perFrame(frames = 400) { renderer.onAndroid(canvas) { c -> painter.overlay(c, g, true, false) } }
        assertTrue("the dark allocates $perFrame bytes a frame", perFrame < 64)
    }

    /** Plays [g] with the autopilot until [cond] holds (failing after [limit]), then [after] more ticks. */
    private fun playUntil(g: Game, limit: Int, after: Int, cond: (Game) -> Boolean) {
        val bot = Autopilot()
        var t = 0
        while (!cond(g)) {
            assertTrue("${g.stageId}: never got there", t++ < limit)
            g.step(bot.decide(g))
            renderer.onTick(g)
        }
        repeat(after) {
            g.step(bot.decide(g))
            renderer.onTick(g)
        }
    }

    @Test
    fun framesOfTheGimmickStages() {
        val wind = Game.stage("1-3")
        playUntil(wind, 60 * 30, 20) { it.player.drift != 0f }
        frame(wind, "gimmick-1-3-wind")
        assertTrue(renderer.gimmicks.windDrawn)

        renderer.reset()
        val dark = Game.stage("2-4")
        playUntil(dark, 60 * 30, 200) { it.level.darkAt(it.player.x) }
        frame(dark, "gimmick-2-4-dark")
        assertTrue(renderer.gimmicks.darkDrawn)

        renderer.reset()
        val flood = Game.stage("2-3")
        playUntil(flood, 60 * 60, 0) { it.floodTop > 60f }
        frame(flood, "gimmick-2-3-flood")
        assertTrue(renderer.gimmicks.floodDrawn)

        renderer.reset()
        val chase = Game.stage("3-3")
        // Close enough to see (the screen shows 90 units behind the bird): late in the second avalanche.
        playUntil(chase, 60 * 120, 0) { it.chasing && it.player.x - it.chaseX < 60f }
        frame(chase, "gimmick-3-3-chase")
        assertTrue(renderer.gimmicks.chaseDrawn)
    }
}
