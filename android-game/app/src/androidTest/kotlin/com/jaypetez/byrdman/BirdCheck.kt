package com.jaypetez.byrdman

import android.graphics.Bitmap
import com.jaypetez.byrdman.art.ByrdmanSprites
import com.jaypetez.byrdman.art.Cosmetics
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlin.math.floor

/**
 * Checks a drawn frame for Byrdman in a skin and hat, pixel by pixel, in the bird's own area.
 *
 * Where each art pixel should be is worked out here from the game state and the plain frame (not
 * from the renderer or `dress()`): the bird is 16 art pixels wide, centred on his hitbox, feet on
 * the ground; the hat's bottom row sits on the row above his eyes with its column
 * [Cosmetics.CENTER] over the middle of his head's top row. Every body pixel the hat doesn't cover
 * must show the skin's colour, and every hat pixel the hat's colour, at exactly that spot.
 */
object BirdCheck {
    /** The frame the renderer picks for [g] (the same rules as its drawSprite). */
    fun frameOf(g: Game): String {
        val p = g.player
        return when {
            p.sliding -> "slide"
            !p.onGround && p.vy > 0f -> "jump"
            !p.onGround -> "fall"
            g.phase == Phase.RUNNING && (g.tick / 6) % 2 == 1 -> "run2"
            else -> "run1"
        }
    }

    /**
     * Where [hatId] should be on a frame [height] pixels tall for the player of [g], in screen
     * pixels (left, top, right, bottom): over the middle of the head, from the hat's top row down to
     * its band on the row above the eyes. Empty for no hat.
     */
    fun hatBox(g: Game, height: Int, hatId: String): android.graphics.RectF {
        val hat = Cosmetics.hat(hatId)!!
        if (hat.none) return android.graphics.RectF()
        val rows = ByrdmanSprites.trim(ByrdmanSprites.ALL.getValue(frameOf(g)))
        val scale = height / (Config.VIEW_ROWS * Config.TILE)
        val p = g.player
        val camX = floor((p.x - Config.PLAYER_SCREEN_X) * scale) / scale
        val left = (p.centerX - rows[0].length / 2f - camX) * scale
        val feet = height - p.y * scale
        val headTop = rows.indexOfFirst { r -> r.any { it != '.' } }
        val centre = (rows[headTop].indexOfFirst { it != '.' } + rows[headTop].indexOfLast { it != '.' }) / 2
        val band = rows.indexOfFirst { 'W' in it } - 1
        val hatTop = band - (hat.rows.size - 1)
        val x0 = centre - Cosmetics.CENTER
        return android.graphics.RectF(
            left + x0 * scale, feet - (rows.size - hatTop) * scale,
            left + (x0 + hat.width) * scale, feet - (rows.size - band - 1) * scale,
        )
    }

    /** Asserts [bmp] (a whole game frame) shows the player of [g] in [skinId] and [hatId]. Returns the hat pixels checked. */
    fun assertWorn(bmp: Bitmap, g: Game, skinId: String, hatId: String, what: String): Int {
        val skin = Cosmetics.skin(skinId)!!
        val hat = Cosmetics.hat(hatId)!!
        val palette = ByrdmanSprites.palette(skin, hat)
        val rows = ByrdmanSprites.trim(ByrdmanSprites.ALL.getValue(frameOf(g)))
        val scale = bmp.height / (Config.VIEW_ROWS * Config.TILE)
        val p = g.player
        val camX = floor((p.x - Config.PLAYER_SCREEN_X) * scale) / scale
        val left = (p.centerX - rows[0].length / 2f - camX) * scale
        val feet = bmp.height - p.y * scale

        // The head and the hat's spot, from the plain frame.
        val headTop = rows.indexOfFirst { r -> r.any { it != '.' } }
        val centre = (rows[headTop].indexOfFirst { it != '.' } + rows[headTop].indexOfLast { it != '.' }) / 2
        val band = rows.indexOfFirst { 'W' in it } - 1
        val hatTop = band - (hat.rows.size - 1)
        if (!hat.none) assertTrue("$what: the hat reaches above the head", hatTop < headTop)

        fun hatAt(col: Int, row: Int): Char {
            val i = row - hatTop
            val j = col - (centre - Cosmetics.CENTER)
            return if (!hat.none && i in hat.rows.indices && j in 0 until hat.width) hat.rows[i][j] else '.'
        }

        fun colourAt(col: Int, row: Int): Int {
            val x = (left + (col + 0.5f) * scale).toInt()
            val y = (feet - (rows.size - row - 0.5f) * scale).toInt()
            assertTrue("$what: art pixel ($col,$row) on screen at ($x,$y)", x in 0 until bmp.width && y in 0 until bmp.height)
            return bmp.getPixel(x, y)
        }

        var hatPixels = 0
        for (row in minOf(hatTop, 0) until rows.size) for (col in -4 until rows[0].length + 4) {
            val h = hatAt(col, row)
            val body = if (row >= 0 && col in rows[0].indices) rows[row][col] else '.'
            val ch = if (h != '.') h else body
            if (ch == '.') continue
            val want = palette.getValue(ch)
            val got = colourAt(col, row)
            assertEquals(
                "$what: ${if (h != '.') "hat" else "body"} pixel '$ch' at art ($col,$row): want ${Integer.toHexString(want)} got ${Integer.toHexString(got)}",
                want, got,
            )
            if (h != '.') hatPixels++
        }
        if (!hat.none) assertTrue("$what: hat pixels checked ($hatPixels)", hatPixels > 20)
        return hatPixels
    }
}
