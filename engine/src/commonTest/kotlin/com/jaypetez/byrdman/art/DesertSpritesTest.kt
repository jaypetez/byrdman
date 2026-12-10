package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

class DesertSpritesTest {
    private fun opaqueRows(rows: List<String>) = rows.indices.filter { r -> rows[r].any { it != '.' } }

    /** The share of [tile]'s opaque pixels in `tiles.png` that are green (like the cactus), 0..1. */

    @Test
    fun `every desert sprite is a clean rectangle in its palette standing on its bottom row`() {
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
