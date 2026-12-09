package com.jaypetez.byrdman

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Level
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.Tile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.floor
import kotlin.math.round

/**
 * Quicksand drawn between ticks (#170): the sand drawn again over the sunk bird's feet is the
 * tiles he stands in, so it has to land exactly on them at any fraction, not move with the bird.
 */
@RunWith(AndroidJUnit4::class)
class QuicksandBlendRenderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = GameRenderer(context.assets)
    private val scale = 1080f / (Config.VIEW_ROWS * Config.TILE)

    /** Steps [g] one tick and tells the renderer, as the view does. */
    private fun tick(g: Game, input: Input = Input.NONE) {
        g.step(input)
        renderer.onTick(g)
    }

    /** A long quicksand bed (DesertRenderTest's), waded with no input until he is well sunk in. */
    private fun wading(): Game {
        val g = Game.custom(Level.fromRows(".".repeat(200), "####" + "s".repeat(150) + "#".repeat(46), "#".repeat(200)))
        tick(g, Input.JUMP)
        var n = 0
        while (g.player.sink < 60 && n++ < 400) tick(g)
        assertEquals(Phase.RUNNING, g.phase)
        assertTrue("wading, sunk in (sink ${g.player.sink})", g.player.onGround && g.player.sink >= 60)
        return g
    }

    private fun frame(g: Game, fraction: Float): Bitmap {
        val bmp = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bmp), g, demo = false, fraction = fraction)
        return bmp
    }

    /**
     * What the sand drawn again over the sunk bird's feet changes in a frame drawn at [fraction]:
     * that frame against the same one with sink 0 (nothing drawn again), the bird's own sprite off
     * in both. The sand is the very tile it covers, so drawn in place it changes no pixel. Returns
     * null when it changes none, or a line saying where it did. [beforeX], [beforeY]: where he was
     * the tick before.
     */
    private fun sandOffItsTiles(g: Game, fraction: Float, beforeX: Float, beforeY: Float): String? {
        val p = g.player
        val sink = p.sink
        renderer.drawPlayer = false
        val with: Bitmap
        val without: Bitmap
        try {
            with = frame(g, fraction)
            p.sink = 0
            without = frame(g, fraction)
        } finally {
            p.sink = sink
            renderer.drawPlayer = true
        }
        var n = 0
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = -1; var b = -1
        for (y in 0 until 1080) for (x in 0 until 1920) if (with.getPixel(x, y) != without.getPixel(x, y)) {
            n++
            l = minOf(l, x); r = maxOf(r, x); t = minOf(t, y); b = maxOf(b, y)
        }
        if (n == 0) return null
        // Where the renderer moved the bird (GameRenderer.draw's bdx, bdy), in screen pixels.
        val bdx = round((renderer.drawnPlayerX - p.x) * scale).toInt()
        val bdy = round((p.y - (beforeY + (p.y - beforeY) * fraction)) * scale).toInt()
        // The tiles drawn again (drawPlayer's loop), on screen where drawTiles put them.
        val tile = (Config.TILE * scale).toInt()
        val cam = floor((renderer.drawnPlayerX - Config.PLAYER_SCREEN_X) * scale).toInt()
        val row = Level.row(p.y - 0.01f)
        val left = (Level.col(p.x) - 1) * tile - cam
        val right = (Level.col(p.x + Config.PLAYER_W) + 2) * tile - cam
        val top = 1080 - (row + 1) * tile
        // Is what was drawn over them those same tiles, moved by (bdx, bdy)?
        var moved = true
        for (y in top until top + tile) for (x in left until right) {
            val sx = x + bdx
            val sy = y + bdy
            if (sx in 0 until 1920 && sy in 0 until 1080 && with.getPixel(sx, sy) != without.getPixel(x, y)) moved = false
        }
        return "$n pixels changed, x $l..$r y $t..$b; its tiles are x $left..${right - 1} y $top..${top + tile - 1}; " +
            "the bird was moved ($bdx, $bdy) px (x $beforeX -> ${p.x}, y $beforeY -> ${p.y}); " +
            "the sand drawn over is those tiles moved ($bdx, $bdy) px: $moved"
    }

    @Test
    fun theSandOverHisFeetStaysOnItsTilesBetweenTicks() {
        val g = wading()
        val beforeX = g.player.x
        val beforeY = g.player.y
        tick(g)
        val p = g.player
        assertTrue("he wades on ($beforeX -> ${p.x}), sunk in (sink ${p.sink})", p.x > beforeX && p.onGround && p.sink > 0)
        for (col in Level.col(p.x) - 1..Level.col(p.x + Config.PLAYER_W) + 1) assertEquals(Tile.QUICKSAND, g.tileAt(col, Level.row(p.y - 0.01f)))
        // A whole tick: the sand over his feet is on its tiles (the check itself holds).
        assertEquals("at fraction 1", null, sandOffItsTiles(g, 1f, beforeX, beforeY))
        // Half way between the two ticks: still on its tiles.
        assertEquals("at fraction 0.5", null, sandOffItsTiles(g, 0.5f, beforeX, beforeY))
    }

    @Test
    fun theSandOverHisFeetStaysOnItsTilesOnTheTickHeLands() {
        val g = wading()
        // A hop out of the sand and back into it.
        tick(g, Input.JUMP)
        var n = 0
        while (g.player.onGround && n++ < 10) tick(g)
        assertTrue("he hopped", !g.player.onGround)
        var beforeX = g.player.x
        var beforeY = g.player.y
        n = 0
        while (!g.player.onGround && n++ < 300) {
            beforeX = g.player.x
            beforeY = g.player.y
            tick(g)
        }
        val p = g.player
        assertEquals(Phase.RUNNING, g.phase)
        assertTrue("he landed in the sand this tick (y $beforeY -> ${p.y}, sink ${p.sink})", p.onGround && p.sink > 0 && beforeY > p.y)
        for (col in Level.col(p.x) - 1..Level.col(p.x + Config.PLAYER_W) + 1) assertEquals(Tile.QUICKSAND, g.tileAt(col, Level.row(p.y - 0.01f)))
        assertEquals("at fraction 1", null, sandOffItsTiles(g, 1f, beforeX, beforeY))
        assertEquals("at fraction 0.5", null, sandOffItsTiles(g, 0.5f, beforeX, beforeY))
    }
}
