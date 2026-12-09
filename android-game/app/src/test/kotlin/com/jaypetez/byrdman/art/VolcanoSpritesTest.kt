package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Tile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VolcanoSpritesTest {
    private val sheet by lazy {
        javax.imageio.ImageIO.read(
            listOf(File("src/main/assets/kenney/tiles.png"), File("app/src/main/assets/kenney/tiles.png"), File("android-game/app/src/main/assets/kenney/tiles.png")).first { it.isFile },
        )
    }

    /** Opaque pixels of sheet tile [tile] (ARGB). */
    private fun tilePixels(tile: Int): List<Int> {
        val x0 = tile % TileArt.TILE_COLUMNS * 18
        val y0 = tile / TileArt.TILE_COLUMNS * 18
        val out = ArrayList<Int>()
        for (y in y0 until y0 + 18) for (x in x0 until x0 + 18) {
            val p = sheet.getRGB(x, y)
            if (p ushr 24 >= 128) out += p or 0xFF000000.toInt()
        }
        return out
    }

    private fun spritePixels(rows: List<String>) = VolcanoSprites.pixels(rows).filter { it ushr 24 != 0 }

    /** Fire-coloured: bright red, orange or yellow (lava, flame), unlike any safe ground. */
    private fun hot(c: Int): Boolean {
        val r = c shr 16 and 255
        val g = c shr 8 and 255
        val b = c and 255
        return r >= 150 && r >= g + 20 && r >= b + 80
    }

    private fun lum(c: Int) = 0.2126f * (c shr 16 and 255) + 0.7152f * (c shr 8 and 255) + 0.0722f * (c and 255)

    @Test
    fun `the volcano theme is its own basalt, and nothing is drawn growing on it`() {
        val v = TileArt.VOLCANO
        assertEquals(v, TileArt.forWorld(5))
        assertEquals(listOf(20, 21, 22, 23), listOf(v.topSingle, v.topLeft, v.topMiddle, v.topRight))
        assertArrayEquals(TileArt.BASALT, v.ground, 0f)
        // No decoration at all: a bright or upright thing on the ground could pass for a spout or a flame.
        assertEquals(0, v.decor.size)
        assertTrue((0 until 1000).all { TileArt.decor(v, it) == -1 })
        // The other worlds' ground is drawn as it is.
        for (t in listOf(TileArt.MEADOW, TileArt.FOREST, TileArt.SNOW, TileArt.DESERT)) assertEquals(null, t.ground)
    }

    @Test
    fun `the basalt ground never reads as fire, and lava stands out from it`() {
        val v = TileArt.VOLCANO
        val ground = (listOf(v.topSingle, v.topLeft, v.topMiddle, v.topRight) + v.fill.toList()).flatMap(::tilePixels).map { TileArt.applyMatrix(TileArt.BASALT, it) }
        assertTrue(ground.size > 1000)
        assertEquals("ground pixels that look like fire", 0, ground.count(::hot))
        // The measure does see fire: almost all of the lava and flame art is hot.
        val outline = VolcanoSprites.PALETTE.getValue('K')
        for (name in listOf("lavaTop1", "lavaTop2", "lavaDeep", "fireball", "burn1", "burn2")) {
            val px = spritePixels(VolcanoSprites.ALL.getValue(name)).filter { it != outline }
            assertTrue("$name is fire", px.count(::hot) > px.size * 0.75f)
        }
        // Lava is more than twice as bright as the basalt it lies in (the ground below its crust).
        val lava = spritePixels(VolcanoSprites.LAVA_TOP_1)
        val lavaLum = lava.map(::lum).average()
        val rock = v.fill.toList().flatMap(::tilePixels).map { TileArt.applyMatrix(TileArt.BASALT, it) }
        val groundLum = rock.map(::lum).average()
        assertTrue("lava $lavaLum vs ground $groundLum", lavaLum > groundLum * 2)
        // The crust on top is pale and the rock below dark, so the ground's surface reads at a glance.
        val crust = TileArt.applyMatrix(TileArt.BASALT, 0xFF36E377.toInt()) // the sheet's grass
        assertTrue("a pale crust (${lum(crust)}) over dark rock ($groundLum)", lum(crust) > groundLum * 2)
        // The crumbling basalt is rock with only thin glowing cracks.
        val slab = spritePixels(VolcanoSprites.BASALT)
        assertTrue(slab.count(::hot) < slab.size * 0.15f)
    }

    @Test
    fun `every volcano sprite is a clean rectangle in its palette, standing on its bottom row`() {
        for ((name, rows) in VolcanoSprites.ALL) {
            val px = VolcanoSprites.pixels(rows) // fails on a ragged row or an unknown colour
            assertEquals(name, rows[0].length * rows.size, px.size)
            assertTrue("$name touches its bottom row", rows.last().any { it != '.' })
            val lava = name.startsWith("lava")
            assertTrue("$name has an outline", rows.any { 'K' in it } || lava)
        }
        assertTrue(TileArt.volcanoSprite(Tile.LAVA))
        for (k in listOf(EntityKind.FIRE_SPOUT, EntityKind.FIRE_BAT, EntityKind.PHOENIX)) assertTrue("$k", TileArt.volcanoSprite(k))
        assertFalse(TileArt.volcanoSprite(Tile.SOLID))
    }

    @Test
    fun `the art matches the hit boxes`() {
        val t = Config.TILE.toInt()
        for (name in listOf("lavaTop1", "lavaTop2", "lavaDeep")) {
            val rows = VolcanoSprites.ALL.getValue(name)
            assertEquals(name, t, rows.size)
            assertEquals(name, t, rows[0].length)
        }
        // The lava's surface is drawn no higher than where it burns you.
        val surface = VolcanoSprites.LAVA_TOP_1.indexOfFirst { r -> r.any { it != '.' } }
        assertTrue("surface $surface rows down", surface in 1..Config.LAVA_SURFACE.toInt())
        // A fireball is its box; burning, as wide as its box.
        assertEquals(Config.FIRE_SIZE.toInt(), VolcanoSprites.FIREBALL.size)
        assertEquals(Config.FIRE_SIZE.toInt(), VolcanoSprites.FIREBALL[0].length)
        assertEquals(Config.FIRE_SIZE.toInt(), VolcanoSprites.BURN_1[0].length)
        // The flat head-height shot is a long, flat streak, unlike the round fireball.
        assertTrue(VolcanoSprites.STREAK[0].length >= 2 * VolcanoSprites.STREAK.size)
        assertEquals(VolcanoSprites.FIREBALL.size, VolcanoSprites.FIREBALL[0].length)
        // The vent fits its cell and sits low (it isn't the hazard: the flame is).
        assertTrue(VolcanoSprites.VENT[0].length in Config.SPOUT_W.toInt()..t)
        assertTrue(VolcanoSprites.VENT.size <= 6)
        // A fire bat is about its box (14 x 10), with wings a little wider.
        assertTrue(VolcanoSprites.FIRE_BAT_1[0].length in Config.FLYER_W.toInt()..Config.FLYER_W.toInt() + 4)
        assertTrue(VolcanoSprites.FIRE_BAT_1.size in Config.FLYER_H.toInt()..Config.FLYER_H.toInt() + 2)
        // Animation frames line up.
        for ((a, b) in listOf(
            VolcanoSprites.LAVA_TOP_1 to VolcanoSprites.LAVA_TOP_2, VolcanoSprites.FIRE_BAT_1 to VolcanoSprites.FIRE_BAT_2,
            VolcanoSprites.PHOENIX_1 to VolcanoSprites.PHOENIX_2, VolcanoSprites.BURN_1 to VolcanoSprites.BURN_2,
        )) {
            assertEquals(a.size, b.size)
            assertEquals(a[0].length, b[0].length)
        }
        // The phoenix, drawn at twice its pixels, is wider and taller than its box; its gold crest and tail show.
        assertTrue(VolcanoSprites.PHOENIX_1[0].length * 2 > Config.BOSS_W && VolcanoSprites.PHOENIX_1.size * 2 > Config.BOSS_H)
        for (f in listOf(VolcanoSprites.PHOENIX_1, VolcanoSprites.PHOENIX_2)) assertTrue(f.any { 'P' in it } && f.any { 'R' in it })
    }
}
