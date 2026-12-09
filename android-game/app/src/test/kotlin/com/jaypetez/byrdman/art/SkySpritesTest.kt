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

class SkySpritesTest {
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

    private fun spritePixels(rows: List<String>) = SkySprites.pixels(rows).filter { it ushr 24 != 0 }

    /** Electric: lightning's bright yellow, or its white-hot pale yellow (as `BackdropArtTest` measures it). */
    private fun electric(c: Int): Boolean {
        val r = c shr 16 and 255
        val g = c shr 8 and 255
        val b = c and 255
        return r >= 220 && g >= 200 && (b <= 120 || g >= 240 && b <= 210 && r - b >= 40)
    }

    private fun lum(c: Int) = 0.2126f * (c shr 16 and 255) + 0.7152f * (c shr 8 and 255) + 0.0722f * (c and 255)

    @Test
    fun `the sky theme is its own castle stone with a white crest, and nothing grows on it`() {
        val s = TileArt.SKY
        assertEquals(s, TileArt.forWorld(6))
        assertEquals(listOf(100, 101, 102, 103), listOf(s.topSingle, s.topLeft, s.topMiddle, s.topRight))
        assertArrayEquals(TileArt.STONE, s.ground, 0f)
        // No decoration: anything puffy or upright on the ground could pass for a bouncy or a storm cloud.
        assertEquals(0, s.decor.size)
        assertTrue((0 until 1000).all { TileArt.decor(s, it) == -1 })
        // The stone is cool grey (blue at least as strong as red), and its crest a near-white.
        val ground = (listOf(s.topSingle, s.topLeft, s.topMiddle, s.topRight) + s.fill.toList()).flatMap(::tilePixels).map { TileArt.applyMatrix(TileArt.STONE, it) }
        assertTrue(ground.size > 1000)
        assertTrue(ground.all { (it and 255) >= (it shr 16 and 255) })
        assertEquals("ground pixels that look electric", 0, ground.count(::electric))
        assertTrue(lum(TileArt.applyMatrix(TileArt.STONE, 0xFFFFFFFF.toInt())) > 240)
    }

    @Test
    fun `only lightning is electric, and a bouncy cloud does not look like a storm cloud`() {
        // The measure sees lightning: the crackle is nearly all electric.
        val outline = SkySprites.PALETTE.getValue('K')
        for (name in listOf("crackle1", "crackle2")) {
            val px = spritePixels(SkySprites.ALL.getValue(name)).filter { it != outline }
            assertTrue("$name is electric", px.count(::electric) > px.size * 0.75f)
        }
        // Safe things never are.
        for (name in listOf("cloud", "rampartTop", "rampartWall", "rampartSlit", "stormCloud", "gust")) {
            assertEquals("$name has electric pixels", 0, spritePixels(SkySprites.ALL.getValue(name)).count(::electric))
        }
        // A bouncy cloud is bright candy pink; the storm cloud lightning comes out of is dark grey.
        fun body(name: String) = spritePixels(SkySprites.ALL.getValue(name)).filter { it != outline }.map(::lum).average()
        assertTrue("bouncy ${body("cloud")} vs storm ${body("stormCloud")}", body("cloud") > body("stormCloud") * 1.6)
        val pink = SkySprites.PALETTE.getValue('C')
        val slate = SkySprites.PALETTE.getValue('G')
        assertTrue("pink, not grey", (pink shr 16 and 255) - (pink shr 8 and 255) >= 50 && kotlin.math.abs((slate shr 16 and 255) - (slate and 255)) < 30)
        // The bouncy cloud carries a spring coil (pink) the storm cloud never has.
        assertTrue(SkySprites.CLOUD.any { 'p' in it } && SkySprites.STORM_CLOUD.none { 'p' in it })
    }

    @Test
    fun `a bouncy cloud's candy pink is like nothing in the sky's scenery, by day or by night, and its coil shows`() {
        val pink = SkySprites.PALETTE.getValue('C')
        fun dist(a: Int, b: Int): Double {
            val dr = (a shr 16 and 255) - (b shr 16 and 255)
            val dg = (a shr 8 and 255) - (b shr 8 and 255)
            val db = (a and 255) - (b and 255)
            return Math.sqrt((dr * dr + dg * dg + db * db).toDouble())
        }
        // Saturated: well off grey, unlike the white and grey clouds of the backdrops.
        assertTrue("saturated", (pink shr 16 and 255) - (pink shr 8 and 255) >= 50)
        val sets = com.jaypetez.byrdman.core.Content.default.stages.filter { it.id.startsWith("6-") }.map { BackdropArt.of(it.backdrop) }
        var compared = 0
        for (set in sets) for (time in listOf(com.jaypetez.byrdman.core.TimeOfDay.NOON, com.jaypetez.byrdman.core.TimeOfDay.NIGHT)) {
            for (b in BackdropArt.bake(set, time)) for (p in b.pixels.distinct()) {
                if (p == 0) continue
                compared++
                assertTrue("${set.name} $time: scenery ${Integer.toHexString(p)} is too like the cloud's pink", dist(p, pink) >= 60.0)
            }
        }
        assertTrue(compared > 100)
        // The coil is dark against the pink, and there is plenty of it.
        val coil = SkySprites.PALETTE.getValue('p')
        assertTrue(lum(coil) < lum(pink) * 0.5f)
        assertTrue(SkySprites.CLOUD.sumOf { r -> r.count { it == 'p' } } >= 10)
    }

    @Test
    fun `every sky sprite is a clean rectangle in its palette, standing on its bottom row`() {
        for ((name, rows) in SkySprites.ALL) {
            val px = SkySprites.pixels(rows) // fails on a ragged row or an unknown colour
            assertEquals(name, rows[0].length * rows.size, px.size)
            assertTrue("$name touches its bottom row", rows.last().any { it != '.' })
        }
        assertTrue(TileArt.skySprite(Tile.CLOUD) && TileArt.skySprite(Tile.RAMPART))
        for (k in listOf(EntityKind.LIGHTNING, EntityKind.STORM_EAGLE)) assertTrue("$k", TileArt.skySprite(k))
        assertFalse(TileArt.skySprite(Tile.SOLID))
        assertFalse(TileArt.skySprite(EntityKind.PHOENIX))
    }

    @Test
    fun `the art matches the hit boxes`() {
        val t = Config.TILE.toInt()
        // A cloud fills its tile's width; ramparts are whole tiles, crenellated only on top.
        assertEquals(t, SkySprites.CLOUD[0].length)
        for (rows in listOf(SkySprites.RAMPART_TOP, SkySprites.RAMPART_WALL, SkySprites.RAMPART_SLIT)) {
            assertEquals(t, rows.size)
            assertEquals(t, rows[0].length)
            assertTrue("solid: no see-through pixel", rows.all { r -> '.' !in r })
        }
        assertTrue(SkySprites.RAMPART_TOP[0].contains('d') && SkySprites.RAMPART_WALL[0].none { it == 'd' })
        // The crackle is as wide as the strike and its height is where it hurts.
        val crackle = SkySprites.CRACKLE_1
        assertEquals(Config.STRIKE_W.toInt(), crackle[0].length)
        assertEquals(Config.STRIKE_CHARGE_H, Config.STRIKE_W * crackle.size / crackle[0].length, 0.01f)
        // The storm cloud sits over its cell, a little wider than it.
        assertTrue(SkySprites.STORM_CLOUD[0].length in t..t + 6)
        // The gust is long and flat: a streak at head height, not a ball.
        assertTrue(SkySprites.GUST[0].length >= 2 * SkySprites.GUST.size)
        // Animation frames line up.
        for ((a, b) in listOf(SkySprites.EAGLE_1 to SkySprites.EAGLE_2, SkySprites.CRACKLE_1 to SkySprites.CRACKLE_2)) {
            assertEquals(a.size, b.size)
            assertEquals(a[0].length, b[0].length)
        }
        // The crackle's two frames are equally bright: swapping them never flashes.
        fun bright(rows: List<String>) = spritePixels(rows).map(::lum).sum()
        assertEquals(bright(SkySprites.CRACKLE_1), bright(SkySprites.CRACKLE_2), bright(SkySprites.CRACKLE_1) * 0.05f)
        // The World 6 boss, drawn at twice its pixels, is bigger than its box; its head and yellow crest show.
        assertTrue(SkySprites.EAGLE_1[0].length * 2 > Config.BOSS_W && SkySprites.EAGLE_1.size * 2 > Config.BOSS_H)
        for (f in listOf(SkySprites.EAGLE_1, SkySprites.EAGLE_2)) assertTrue(f.any { 'W' in it } && f.any { 'Y' in it })
        // A hawk's storm-grey head, not a bald eagle's white one (#207): no channel near white.
        val head = SkySprites.PALETTE.getValue('W')
        assertTrue("head %08x".format(head), listOf(head shr 16 and 255, head shr 8 and 255, head and 255).all { it < 0xD0 })
    }
}
