package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Tile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DesertSpritesTest {
    private fun opaqueRows(rows: List<String>) = rows.indices.filter { r -> rows[r].any { it != '.' } }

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

    /** The share of [tile]'s opaque pixels in `tiles.png` that are green (like the cactus), 0..1. */
    private fun greenShare(tile: Int): Float {
        val sheet = listOf(File("src/main/assets/kenney/tiles.png"), File("app/src/main/assets/kenney/tiles.png"), File("android-game/app/src/main/assets/kenney/tiles.png"))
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
    fun `every desert sprite is a clean rectangle in its palette, standing on its bottom row`() {
        for ((name, rows) in DesertSprites.ALL) {
            val px = DesertSprites.pixels(rows) // fails on a ragged row or an unknown colour
            assertEquals(name, rows[0].length * rows.size, px.size)
            assertTrue("$name touches its bottom row", rows.last().any { it != '.' })
            assertTrue("$name has an outline", rows.any { 'K' in it } || name == "quicksand")
        }
    }

    @Test
    fun `the art matches the hit boxes`() {
        val t = Config.TILE.toInt()
        // Tiles are a tile square; a lone cactus is drawn as tall as it hurts, a stacked one fills its tile.
        for (name in listOf("quicksand", "cactusTop", "cactusTrunk")) {
            val rows = DesertSprites.ALL.getValue(name)
            assertEquals(name, t, rows.size)
            assertEquals(name, t, rows[0].length)
        }
        assertEquals(Config.CACTUS_HEIGHT.toInt(), opaqueRows(DesertSprites.CACTUS_TOP).size)
        assertEquals(t, opaqueRows(DesertSprites.CACTUS_TRUNK).size)
        // The tumbleweed is exactly its box; the scorpion's body about its box (a little longer with claws and tail).
        assertEquals(Config.TUMBLE_SIZE.toInt(), DesertSprites.TUMBLEWEED.size)
        assertEquals(Config.TUMBLE_SIZE.toInt(), DesertSprites.TUMBLEWEED[0].length)
        assertEquals(Config.SCORPION_H.toInt(), DesertSprites.SCORPION_1.size)
        // Animation frames line up.
        assertEquals(DesertSprites.SCORPION_1.size, DesertSprites.SCORPION_2.size)
        assertEquals(DesertSprites.SCORPION_1[0].length, DesertSprites.SCORPION_2[0].length)
        assertEquals(DesertSprites.VULTURE_1.size, DesertSprites.VULTURE_2.size)
        assertEquals(DesertSprites.VULTURE_1[0].length, DesertSprites.VULTURE_2[0].length)
        // The vulture has its bald head and its pale ruff in both frames.
        for (f in listOf(DesertSprites.VULTURE_1, DesertSprites.VULTURE_2)) assertTrue(f.any { 'P' in it } && f.any { 'R' in it })
    }
}
