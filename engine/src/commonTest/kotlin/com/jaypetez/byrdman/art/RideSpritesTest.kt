package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.RideKind
import com.jaypetez.byrdman.core.Tile
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertSame
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.math.pow
import kotlin.test.Test

class RideSpritesTest {
    private val outline = RideSprites.PALETTE.getValue('K')

    private fun lum(c: Int): Double {
        fun ch(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
    }

    private fun contrast(a: Int, b: Int) = (maxOf(lum(a), lum(b)) + 0.05) / (minOf(lum(a), lum(b)) + 0.05)

    @Test
    fun `every ride sprite is a clean outlined rectangle in its palette`() {
        for ((name, rows) in RideSprites.ALL) {
            val px = RideSprites.pixels(rows) // fails on a ragged row or an unknown colour
            assertEquals(name, rows[0].length * rows.size, px.size)
            assertTrue("$name is outlined", rows.first().contains('K') && rows.last().contains('K'))
            assertTrue("$name touches its bottom row", rows.last().any { it != '.' })
        }
        assertTrue(TileArt.rideSprite(Tile.RAIL))
        assertFalse(TileArt.rideSprite(Tile.ONEWAY))
    }

    @Test
    fun `the vehicles fit the bird and the rail is track along the top of its cell`() {
        val t = Config.TILE.toInt()
        // The cart and the board are wider than the bird (so they show either side of him), the wing much wider.
        assertTrue(RideSprites.CART[0].length > Config.PLAYER_W + 6)
        assertTrue(RideSprites.BOARD[0].length > Config.PLAYER_W + 8)
        assertTrue(RideSprites.GLIDER[0].length >= 2 * Config.PLAYER_W + 8)
        // The cart covers his legs and some of his middle, never his head.
        assertTrue(RideSprites.CART.size in 9 until Config.PLAYER_H.toInt() - 6)
        // The rail: as wide as a cell, its top row at the top of the cell (where it is stood on),
        // two rails (rows of steel) on sleepers (wood), and it repeats with no seam.
        val rail = RideSprites.RAIL
        assertEquals(t, rail[0].length)
        assertTrue(rail.size < t)
        assertEquals("two rails", 2, rail.count { r -> r.all { it == 'S' } })
        assertTrue("sleepers", rail.any { 'W' in it })
        for (r in rail) assertTrue("seamless: $r", r[0] == '.' || r[0] == r[t - 1] || r.all { it == r[0] })
    }

    @Test
    fun `every vehicle's own colours stand out from its dark outline`() {
        // The outline is what reads over a bright sky; the vehicle's body must read against the outline.
        for (ch in listOf('R', 'F', 'G', 'C', 'Y', 'S', 'H')) {
            assertTrue("$ch vs outline", contrast(RideSprites.PALETTE.getValue(ch), outline) >= 3.0)
        }
        // The bubble has a dark rim and a light one, so it reads on a pale sky and on a dark one.
        val rim = RideSprites.BUBBLE_RIM or 0xFF000000.toInt()
        val edge = RideSprites.BUBBLE_EDGE or 0xFF000000.toInt()
        assertTrue(contrast(rim, edge) >= 4.5)
        assertTrue("see-through fill", (RideSprites.BUBBLE_FILL ushr 24) in 30..120)
    }

    @Test
    fun `a flip is one full turn and reduced motion shows a still trick pose instead`() {
        assertEquals(0f, RidePose.flipDegrees(0, still = false), 0f)
        assertEquals(-180f, RidePose.flipDegrees(Config.FLIP_TICKS / 2, still = false), 0.01f)
        assertEquals(-360f, RidePose.flipDegrees(Config.FLIP_TICKS, still = false), 0.01f)
        // Nose up first, turning steadily.
        var last = 0f
        for (k in 1..Config.FLIP_TICKS) {
            val d = RidePose.flipDegrees(k, still = false)
            assertTrue(d < last)
            last = d
        }
        for (k in 1..Config.FLIP_TICKS) assertEquals(RidePose.TRICK_POSE, RidePose.flipDegrees(k, still = true), 0f)
        assertEquals(0f, RidePose.flipDegrees(0, still = true), 0f)
        // The board, mid-flip, follows the flip; on the ground it is level; in the air it tilts with the climb.
        assertEquals(-90f, RidePose.degrees(RideKind.BOARD, 3f, false, Config.FLIP_TICKS / 4, still = false), 0.01f)
        assertEquals(RidePose.TRICK_POSE, RidePose.degrees(RideKind.BOARD, 3f, false, 5, still = true), 0f)
        assertEquals(0f, RidePose.degrees(RideKind.BOARD, 0f, true, 0, still = false), 0f)
        assertTrue("nose up rising", RidePose.degrees(RideKind.BOARD, 3f, false, 0, still = false) < 0f)
        assertTrue("nose down falling", RidePose.degrees(RideKind.BOARD, -3f, false, 0, still = false) > 0f)
        assertEquals(RidePose.BOARD_TILT, RidePose.degrees(RideKind.BOARD, -50f, false, 0, still = false), 0f)
        assertEquals(-RidePose.GLIDER_TILT, RidePose.degrees(RideKind.GLIDER, 50f, false, 0, still = false), 0f)
        assertEquals(0f, RidePose.degrees(RideKind.CART, 5f, false, 0, still = false), 0f)
        assertEquals(0f, RidePose.degrees(RideKind.BUBBLE, 5f, false, 0, still = false), 0f)
    }

    @Test
    fun `reduced motion stops the bubble's bob and its dodge streak`() {
        assertTrue((0 until 100).any { RidePose.bob(it, still = false) != 0f })
        assertTrue((0 until 100).all { RidePose.bob(it, still = true) == 0f })
        assertTrue((0 until 100).all { kotlin.math.abs(RidePose.bob(it, still = false)) <= 1.5f })
        assertTrue(RidePose.streak(5, still = false))
        assertFalse(RidePose.streak(5, still = true))
        assertFalse(RidePose.streak(0, still = false))
    }

    @Test
    fun `each ride has its pose and a trick's popup says what it paid`() {
        for (k in RideKind.entries) assertTrue("$k", RidePose.frame(k) in ByrdmanSprites.ALL)
        assertEquals("jump", RidePose.frame(RideKind.GLIDER))
        assertTrue(RidePose.seat(RideKind.CART) > 0f && RidePose.seat(RideKind.BOARD) > 0f)
        assertEquals(Config.FLIP_COINS, RidePose.trickCoins(0, 1))
        assertEquals(3 * Config.FLIP_COINS, RidePose.trickCoins(2, 5))
        assertEquals(0, RidePose.trickCoins(4, 0))
        assertEquals("+6", RidePose.label(6))
        assertSame("made once", RidePose.label(6), RidePose.label(6))
        assertEquals("+500", RidePose.label(500))
    }
}
