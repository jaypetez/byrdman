package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Tile
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** DesertSpritesTest's check against the Kenney tile sheet in the app's assets (a file read, so JVM only). */
class DesertSpritesFilesTest {
    private fun greenShare(tile: Int): Float {
        val sheet = listOf(File("src/main/assets/kenney/tiles.png"), File("androidApp/src/main/assets/kenney/tiles.png"))
            .first { it.isFile }
        val img = javax.imageio.ImageIO.read(sheet)
        val x0 = tile % TileArt.TILE_COLUMNS * 18
        val y0 = tile / TileArt.TILE_COLUMNS * 18
        var opaque = 0
        var green = 0
        for (y in y0 until y0 + 18) for (x in x0 until x0 + 18) {
            val p = img.getRGB(x, y)
            if (p ushr 24 < 128) continue
            opaque++
            val r = p shr 16 and 255
            val g = p shr 8 and 255
            val b = p and 255
            if (g > r + 30 && g > b + 20) green++
        }
        return if (opaque == 0) 0f else green.toFloat() / opaque
        assertTrue(TileArt.desertSprite(Tile.QUICKSAND) && TileArt.desertSprite(Tile.CACTUS))
        for (k in listOf(EntityKind.SCORPION, EntityKind.TUMBLEWEED, EntityKind.VULTURE)) assertTrue("$k", TileArt.desertSprite(k))
    }

    @Test
    fun `the desert theme is its own, with sand on top and no cactus or white tuft as decoration`() {
        val d = TileArt.DESERT
        assertEquals(d, TileArt.forWorld(4))
        assertEquals(listOf(60, 61, 62, 63), listOf(d.topSingle, d.topLeft, d.topMiddle, d.topRight))
        assertEquals(listOf(12, 13), d.bgFar.toList())
        // A decoration that looks like a hazard (the sheet's cactus, 127) or a bone (the tuft, 144) would mislead.
        assertFalse(127 in d.decor.toList())
        assertFalse(144 in d.decor.toList())
        // Nothing the desert draws on its ground may be mostly cactus green (the sprouts 124/125 were).
        for (col in 0 until 500) {
            val tile = TileArt.decor(d, col)
            if (tile >= 0) assertTrue("decor tile $tile at column $col is mostly green", greenShare(tile) < 0.2f)
        }
        for (tile in d.decor) assertTrue("decor tile $tile is mostly green", greenShare(tile) < 0.2f)
        // The check itself sees the sprouts and the sheet's cactus as green.
        for (tile in listOf(124, 125, 127)) assertTrue("tile $tile reads green", greenShare(tile) >= 0.2f)
    }
}
