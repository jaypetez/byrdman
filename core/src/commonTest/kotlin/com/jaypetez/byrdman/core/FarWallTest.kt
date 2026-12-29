package com.jaypetez.byrdman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Walls far along an endless run. From x = 2^18 = 262144 a Float moves in steps of 1/32, so taking
 * 0.01 off the bird's right edge changes nothing: pressed against a wall, he must still be beside it.
 */
class FarWallTest {
    /** The start, [flats] flat pieces, a spring at the foot of a six-tile wall, then flat ground: a Zen game, running. */
    private fun springWall(flats: Int): Game {
        val c = Content.default
        val chunks = listOf(c.chunk("start")) + List(flats) { c.chunk("flat") } + c.chunk("spring_wall") + List(8) { c.chunk("flat") }
        return Game.custom(Level.of(chunks), zen = true).also { it.step(Input.JUMP) }
    }

    private fun wallX(g: Game) = g.level.chunkStarts.single { it.second == "spring_wall" }.first + 8 * Config.TILE

    /** With no input at all, the spring alone must carry him over the wall. */
    private fun springCarriesHimOver(flats: Int, wallAt: Float) {
        val g = springWall(flats)
        val wall = wallX(g)
        assertEquals(wallAt, wall)
        val past = wall + 4 * Config.TILE
        var sprung = false
        while (g.player.x < past) {
            g.step(Input.NONE)
            if (GameEvent.SPRING in g.events) sprung = true
            assertTrue(GameEvent.DIED !in g.events, "died ${g.deathCause} at x=${g.player.x} y=${g.player.y}, wall at $wall, sprung=$sprung")
            assertTrue(g.steps < 200_000, "never got past the wall at $wall")
        }
        assertTrue(sprung, "the spring threw him")
        assertEquals(0, g.deaths)
    }

    @Test
    fun `a spring carries him over a wall near the start`() = springCarriesHimOver(5, 1332f)

    @Test
    fun `a spring carries him over the last wall before 2 to the 18`() = springCarriesHimOver(1453, 261972f)

    @Test
    fun `a spring carries him over the first wall past 2 to the 18`() = springCarriesHimOver(1454, 262152f)

    @Test
    fun `a spring carries him over a wall well past 2 to the 18`() = springCarriesHimOver(1500, 270432f)

    @Test
    fun `touching a column's edge is not being in it at any distance`() {
        for (c in listOf(1, 10, 1000, 14563, 14564, 14565, 15024, 29127, 29128, 100_000, 400_000)) {
            val edge = c * Config.TILE
            assertEquals(c - 1, Level.lastCol(edge), "at $edge")
            assertEquals(c, Level.lastCol(edge + 1f), "a pixel into it, at $edge")
        }
    }
}
