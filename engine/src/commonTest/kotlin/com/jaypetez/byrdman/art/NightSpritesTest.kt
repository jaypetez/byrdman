package com.jaypetez.byrdman.art

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Tile
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

class NightSpritesTest {
    private fun opaque(rows: List<String>) = NightSprites.pixels(rows).filter { it ushr 24 != 0 }
    private fun r(c: Int) = c shr 16 and 255
    private fun g(c: Int) = c shr 8 and 255
    private fun b(c: Int) = c and 255
    private fun lum(c: Int) = 0.2126f * r(c) + 0.7152f * g(c) + 0.0722f * b(c)

    /** Fire- or lamp-coloured: bright and warm. */
    private fun warmBright(c: Int) = r(c) >= 200 && g(c) >= 140 && b(c) < 170

    @Test
    fun `the night theme is its own rooftops and nothing is drawn growing on them`() {
        val n = TileArt.NIGHT
        assertEquals(n, TileArt.forWorld(7))
        assertEquals(0, n.decor.size)
        assertTrue((0 until 1000).all { TileArt.decor(n, it) == -1 })
        assertTrue(TileArt.nightSprite(Tile.CHIMNEY))
        assertFalse(TileArt.nightSprite(Tile.SOLID))
        for (k in listOf(EntityKind.LAMP, EntityKind.NEON, EntityKind.PIGEON, EntityKind.SMOKE, EntityKind.BAT)) assertTrue("$k", TileArt.nightSprite(k))
    }

    @Test
    fun `every night sprite is a clean rectangle in its palette with an outline`() {
        for ((name, rows) in NightSprites.ALL) {
            val px = NightSprites.pixels(rows) // fails on a ragged row or an unknown colour
            assertEquals(name, rows[0].length * rows.size, px.size)
            assertTrue("$name has an outline", rows.any { 'K' in it } || name.startsWith("brick"))
        }
        // Things that stand on the roof touch its bottom row.
        for (name in listOf("lamp", "pigeon1", "pigeon2", "pigeonFlap", "chimneyTop", "chimney")) {
            assertTrue(name, NightSprites.ALL.getValue(name).last().any { it != '.' })
        }
    }

    @Test
    fun `the roofs are cool and dark with a pale ledge to land on and no part of them reads as a lamp or a fire`() {
        val t = Config.TILE.toInt()
        for (name in listOf("roofSingle", "roofLeft", "roofMiddle", "roofRight", "brick1", "brick2", "chimneyTop", "chimney")) {
            val rows = NightSprites.ALL.getValue(name)
            assertEquals(name, t, rows.size)
            assertEquals(name, t, rows[0].length)
            assertEquals("$name has nothing warm and bright", 0, opaque(rows).count(::warmBright))
        }
        // The ledge on top is clearly paler than the brick below it, so the edge you land on reads.
        val ledge = NightSprites.PALETTE.getValue('S')
        val brick = opaque(NightSprites.BRICK_1).map(::lum).average()
        assertTrue("ledge ${lum(ledge)} vs brick $brick", lum(ledge) > brick * 1.6)
        // An outlined end where a roof stops at a drop; none in the middle of a run.
        assertTrue(NightSprites.ROOF_LEFT.all { it.first() == 'K' })
        assertTrue(NightSprites.ROOF_RIGHT.all { it.last() == 'K' })
        assertFalse(NightSprites.ROOF_MIDDLE.drop(5).any { it.first() == 'K' || it.last() == 'K' })
    }

    @Test
    fun `the art matches the hit boxes and the frames line up`() {
        // A pigeon on the roof is about its box (12 x 12); in the air a little wider for its wings.
        assertTrue(NightSprites.PIGEON_1[0].length in Config.PIGEON_W.toInt()..Config.PIGEON_W.toInt() + 4)
        assertEquals(Config.PIGEON_H.toInt(), NightSprites.PIGEON_1.size)
        assertTrue(NightSprites.PIGEON_FLY_1[0].length in Config.PIGEON_W.toInt()..Config.PIGEON_W.toInt() + 6)
        // The flapping tell is the roof pigeon with its wings up: the same size, other pixels.
        assertEquals(NightSprites.PIGEON_1.size, NightSprites.PIGEON_FLAP.size)
        assertTrue(NightSprites.PIGEON_1 != NightSprites.PIGEON_FLAP)
        for ((a, b) in listOf(
            NightSprites.PIGEON_1 to NightSprites.PIGEON_2, NightSprites.PIGEON_FLY_1 to NightSprites.PIGEON_FLY_2,
            NightSprites.BAT_1 to NightSprites.BAT_2,
        )) {
            assertEquals(a.size, b.size)
            assertEquals(a[0].length, b[0].length)
        }
        // The bat as drawn is as tall as its box, and its wings reach at most 8 units past each side
        // of it: touching a wing that big hurts, as a seed hitting it should. Red eyes and fangs show.
        val drawnW = NightSprites.BAT_1[0].length * NightSprites.BAT_SCALE
        assertTrue("drawn $drawnW wide for a ${Config.BOSS_W} box", drawnW >= Config.BOSS_W && drawnW <= Config.BOSS_W + 16)
        assertEquals(Config.BOSS_H.toInt(), NightSprites.BAT_1.size * NightSprites.BAT_SCALE)
        for (f in listOf(NightSprites.BAT_1, NightSprites.BAT_2)) assertTrue(f.any { 'R' in it } && f.any { 'T' in it })
        // A lamp is two tiles tall, thin, its light at the top.
        assertEquals(2 * Config.TILE.toInt(), NightSprites.LAMP.size)
        assertTrue(NightSprites.LAMP[0].length <= 8)
        assertTrue(NightSprites.LAMP.take(5).any { 'Y' in it } && NightSprites.LAMP.drop(5).none { 'Y' in it })
    }

    @Test
    fun `no critter in the night city is drawn in the lamp's light or the neon's colours`() {
        // The lamps' warm light is the only bright warm thing: a pigeon or the bat in it could be
        // missed in a lamp's pool.
        for (name in listOf("pigeon1", "pigeon2", "pigeonFlap", "pigeonFly1", "pigeonFly2", "bat1", "bat2")) {
            val px = opaque(NightSprites.ALL.getValue(name))
            assertTrue("$name: ${px.count(::warmBright)} lamp-coloured pixels", px.count(::warmBright) < px.size / 20)
        }
    }
}
