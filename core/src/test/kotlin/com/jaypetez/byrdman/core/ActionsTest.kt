package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.GROUND_TOP
import com.jaypetez.byrdman.core.TestLevels.flat
import com.jaypetez.byrdman.core.TestLevels.run
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Slide, fast-fall, throw, pickups. */
class ActionsTest {
    /** A wall with a one-tile slot at the bottom: too low to stand in, high enough to slide. */
    private val lowCeiling = arrayOf(
        "..........#####", "..........#####", "..........#####", "..........#####", "...............",
    )

    @Test
    fun `slide shrinks the player and ends after a while`() {
        val g = flat().started()
        g.step(Input.SLIDE)
        assertEquals(listOf(GameEvent.SLIDE), g.events)
        assertTrue(g.player.sliding)
        assertEquals(Config.SLIDE_H, g.player.height)
        g.run(Config.SLIDE_TICKS)
        assertFalse(g.player.sliding)
    }

    @Test
    fun `standing up runs into a low ceiling`() {
        val g = flat(100, *lowCeiling).started()
        g.until { player.blocked }
        assertTrue(g.player.x < 10 * Config.TILE)
    }

    @Test
    fun `sliding passes under a low ceiling and stays down until there is headroom`() {
        val g = flat(100, *lowCeiling).started()
        g.until { player.x > 7 * Config.TILE }
        g.step(Input.SLIDE)
        var minSlideTicksUnder = Int.MAX_VALUE
        g.until(400) {
            if (player.x in 10 * Config.TILE..14 * Config.TILE) {
                assertTrue(player.sliding, "still sliding under the ceiling at x=${player.x}")
                minSlideTicksUnder = minOf(minSlideTicksUnder, player.slideTicks)
            }
            player.x > 18 * Config.TILE
        }
        assertEquals(0, minSlideTicksUnder, "the slide timer ran out under the ceiling")
        assertFalse(g.player.sliding, "stood up once out")
        assertFalse(g.player.blocked)
    }

    @Test
    fun `no jumping out of a slide while under a ceiling`() {
        val g = flat(100, *lowCeiling).started()
        g.until { player.x > 8 * Config.TILE }
        g.step(Input.SLIDE)
        g.until { player.x > 11 * Config.TILE }
        g.step(Input.JUMP)
        assertTrue(GameEvent.JUMP !in g.events)
        assertEquals(GROUND_TOP, g.player.y)
    }

    @Test
    fun `slide in the air is a fast-fall`() {
        val g = flat().started()
        g.run(20, Input.JUMP)
        g.step(Input.NONE)
        assertTrue(g.player.y > GROUND_TOP + 30f)
        g.step(Input.SLIDE)
        assertEquals(-Config.MAX_FALL_SPEED, g.player.vy, 0.5f)
        assertFalse(g.player.sliding)
    }

    @Test
    fun `a thrown seed crumbles a breakable wall`() {
        val wall = Array(6) { "...............B" }
        val g = flat(100, *wall).started()
        g.until { player.x > 6 * Config.TILE }
        g.step(Input.THROW)
        assertEquals(listOf(GameEvent.THROW), g.events)
        assertEquals(Config.START_SEEDS - 1, g.seeds)
        g.until { GameEvent.BREAK in events }
        val spot = g.spots.single { it.event == GameEvent.BREAK }
        assertEquals(15.5f * Config.TILE, spot.x, 0.01f, "the effect is at the wall, not near the player")
        for (r in 2 until 8) assertEquals(Tile.EMPTY, g.tileAt(15, r), "row $r crumbled")
        g.until { player.x > 17 * Config.TILE }
        assertFalse(g.player.blocked)
    }

    @Test
    fun `a seed stops at solid ground and runs out of range`() {
        val g = flat(100, "..........#").started()
        g.step(Input.THROW)
        g.until(30) { seedsInFlight.isEmpty() }
        assertEquals(Tile.SOLID, g.tileAt(10, 2))

        val open = flat().started()
        open.step(Input.THROW)
        val startX = open.seedsInFlight.single().x
        var lastX = startX
        open.until(200) {
            seedsInFlight.firstOrNull()?.let { lastX = it.x }
            seedsInFlight.isEmpty()
        }
        assertTrue(lastX - startX in Config.SEED_RANGE - 20f..Config.SEED_RANGE + 1f, "range ${lastX - startX}")
    }

    @Test
    fun `throwing has a cooldown and needs seeds`() {
        val g = flat().started()
        g.step(Input.THROW)
        g.step(Input.THROW)
        assertTrue(GameEvent.THROW !in g.events, "cooldown")
        var thrown = 1
        repeat(200) {
            g.step(Input.THROW)
            if (GameEvent.THROW in g.events) thrown++
        }
        assertEquals(Config.START_SEEDS, thrown)
        assertEquals(0, g.seeds)
    }

    @Test
    fun `pickups - coins, big coins and seed pouches`() {
        val g = flat(100, "....oCa.....").started()
        g.until { player.x > 9 * Config.TILE }
        assertEquals(1, g.coinsCollected)
        assertEquals(1, g.bigCoinsCollected)
        assertEquals(Config.START_SEEDS + Config.SEED_PICKUP, g.seeds)
        assertEquals(Config.COIN_VALUE + Config.BIG_COIN_VALUE, g.score)
        assertTrue(g.level.entities.all { g.isTaken(it) })
    }

    @Test
    fun `seed pouches never take you past the most`() {
        val g = flat(100, "....aaaa....").started()
        g.until { player.x > 9 * Config.TILE }
        assertEquals(Config.MAX_SEEDS, g.seeds)
    }
}
