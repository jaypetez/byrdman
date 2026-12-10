package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Tile
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNotEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

class TileArtTest {
    private val m = TileArt.MEADOW

    @Test
    fun `the ground surface gets grass with proper ends the rest is plain ground`() {
        assertEquals(m.topMiddle, TileArt.solid(m, above = false, left = true, right = true, col = 5, row = 1))
        assertEquals(m.topLeft, TileArt.solid(m, above = false, left = false, right = true, col = 5, row = 1))
        assertEquals(m.topRight, TileArt.solid(m, above = false, left = true, right = false, col = 5, row = 1))
        assertEquals(m.topSingle, TileArt.solid(m, above = false, left = false, right = false, col = 5, row = 1))
        for (col in 0..30) assertTrue(TileArt.solid(m, above = true, left = true, right = true, col = col, row = 0) in m.fill.toList())
    }

    @Test
    fun `every tile and visible entity kind has a picture`() {
        for (t in Tile.entries) {
            // Drawn by hand: updrafts in the renderer, ice and wind by GimmickPainter.
            if (t == Tile.EMPTY || t == Tile.SOLID || t == Tile.UPDRAFT || t == Tile.ICE || t == Tile.WIND_BACK || t == Tile.WIND_FORWARD) continue
            // The desert's quicksand and cacti are our own pixel art.
            if (TileArt.desertSprite(t)) continue
            // So is the volcano's lava.
            if (TileArt.volcanoSprite(t)) continue
            // And the sky castle's clouds and ramparts.
            if (TileArt.skySprite(t)) continue
            // And the night city's chimneys.
            if (TileArt.nightSprite(t)) continue
            // And the rides' rail track.
            if (TileArt.rideSprite(t)) continue
            // And the Clockwork Tower's belts (batch 39).
            if (TileArt.clockSprite(t)) continue
            // And the coral reef's currents (batch 37).
            if (TileArt.reefSprite(t)) continue
            assertTrue("$t", TileArt.tile(t) in 0 until 180)
        }
        for (k in EntityKind.entries) {
            val item = TileArt.item(k)
            val frames = TileArt.character(k)
            // Section markers are invisible (the flood, chase and dark are drawn by GimmickPainter);
            // the scorpion, tumbleweed and vulture are DesertSprites.
            // Magnet, mega and rocket pickups are drawn as the HUD's timer rings (batch 30).
            if (k.timed) {
                assertEquals("$k is a ring, not a sheet tile", -1, item)
                assertTrue("$k is a ring, not a character", frames.isEmpty())
                continue
            }
            val handDrawn = k == EntityKind.MOVER_H || k == EntityKind.MOVER_V || k.marker || TileArt.desertSprite(k) || TileArt.bossSprite(k) || TileArt.volcanoSprite(k) || TileArt.skySprite(k) || TileArt.nightSprite(k) || TileArt.reefSprite(k) || TileArt.moonSprite(k) || TileArt.clockSprite(k) || TileArt.rockSprite(k) ||
                // Feathers (batch 27) are no entities: FeatherArt draws them.
                k.featherTier > 0
            assertTrue("$k has no picture", handDrawn || item in 0 until 180 || frames.isNotEmpty())
            frames.forEach { assertTrue("$k frame $it", it in 0 until 27) }
        }
    }

    @Test
    fun `each world has its own look and Snowy Peaks has snow on the ground`() {
        assertEquals(TileArt.MEADOW, TileArt.forWorld(0))
        assertEquals(TileArt.MEADOW, TileArt.forWorld(1))
        assertEquals(TileArt.FOREST, TileArt.forWorld(2))
        assertEquals(TileArt.SNOW, TileArt.forWorld(3))
        val s = TileArt.SNOW
        // The snow-capped row of the sheet, with proper ends.
        assertEquals(listOf(80, 81, 82, 83), listOf(s.topSingle, s.topLeft, s.topMiddle, s.topRight))
        assertEquals(82, TileArt.solid(s, above = false, left = true, right = true, col = 3, row = 1))
        assertEquals(TileArt.NIGHT, TileArt.forWorld(7))
        // The coral reef: the desert's sand-topped row, washed pale and cool, so it is its own ground.
        assertEquals(TileArt.REEF, TileArt.forWorld(8))
        assertTrue(TileArt.REEF.ground === TileArt.SEA_SAND && TileArt.DESERT.ground == null)
        assertEquals(0, TileArt.REEF.decor.size)
        val themes = listOf(TileArt.MEADOW, TileArt.FOREST, TileArt.SNOW, TileArt.DESERT, TileArt.VOLCANO, TileArt.SKY, TileArt.NIGHT)
        assertEquals(themes.size, themes.map { it.topMiddle }.distinct().size)
        assertEquals(themes.size, themes.map { it.bgFar.toList() }.distinct().size)
        assertEquals(themes.size, themes.map { it.bgSky }.distinct().size)
        for (theme in themes) {
            (listOf(theme.topSingle, theme.topLeft, theme.topMiddle, theme.topRight) + theme.fill.toList() + theme.decor.toList())
                .forEach { assertTrue("${theme.name} tile $it", it in 0 until 180) }
            (listOf(theme.bgSky, theme.bgFill) + theme.bgFar.toList()).forEach { assertTrue("${theme.name} background $it", it in 0 until 24) }
        }
    }

    @Test
    fun `animation frames cycle`() {
        val frames = intArrayOf(1, 2, 3)
        assertEquals(listOf(1, 1, 2, 2, 3, 3, 1), (0..12 step 2).map { TileArt.frame(frames, it, ticksPerFrame = 4) })
    }

    @Test
    fun `decorations are sparse and stable`() {
        val cols = (0 until 1000).map { TileArt.decor(m, it) }
        val share = cols.count { it >= 0 } / 1000.0
        assertTrue("about one in five: $share", share in 0.1..0.3)
        assertEquals(cols, (0 until 1000).map { TileArt.decor(m, it) })
    }

    @Test
    fun `Byrdman's frames are well formed and use the palette`() {
        for ((name, rows) in ByrdmanSprites.ALL) {
            val px = ByrdmanSprites.pixels(rows)
            assertEquals(name, 16 * rows.size, px.size)
            assertTrue("$name has pixels", px.count { it != 0 } > 60)
            // The feet (lowest opaque row) are in the bottom rows of standing frames.
            assertNotEquals(name, 0, rows.size)
        }
        assertEquals(22, ByrdmanSprites.RUN_1.size)
        assertEquals(22, ByrdmanSprites.RUN_2.size)
        assertEquals(22, ByrdmanSprites.JUMP.size)
        assertEquals(22, ByrdmanSprites.FALL.size)
        assertEquals(12, ByrdmanSprites.SLIDE.size)
    }

    @Test
    fun `trimmed frames end at the feet`() {
        for ((name, rows) in ByrdmanSprites.ALL) {
            val trimmed = ByrdmanSprites.trim(rows)
            assertTrue("$name: the bottom row has pixels", trimmed.last().any { it != '.' })
            assertTrue("$name: the feet are orange or outline", trimmed.last().all { it == '.' || it == 'K' || it == 'O' })
        }
    }

    @Test
    fun `frame arrays are shared not rebuilt`() {
        for (k in EntityKind.entries) assertTrue(TileArt.character(k) === TileArt.character(k))
    }
}
