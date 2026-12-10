package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.GROUND_TOP
import com.jaypetez.byrdman.core.TestLevels.flat
import com.jaypetez.byrdman.core.TestLevels.run
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Hearts, invincibility, checkpoints, respawning, the finish flag and stars. */
class HealthAndStageTest {

    @Test
    fun `spikes cost a heart, then invincibility lets you pass`() {
        val g = flat(100, "........^^^^^^").started()
        g.until { GameEvent.HURT in events }
        assertEquals(2, g.hearts)
        assertEquals(1, g.heartsLost)
        assertTrue(g.invincibleTicks > 0)
        g.until { player.x > 15 * Config.TILE }
        assertEquals(2, g.hearts, "no second hit while invincible")
        assertEquals(Phase.RUNNING, g.phase)
    }

    @Test
    fun `ceiling spikes hurt when you jump into them`() {
        val g = flat(100, "......vvvvvv", "............", "............").started()
        g.until { player.x > 6 * Config.TILE }
        g.run(20, Input.JUMP)
        assertEquals(1, g.heartsLost)
    }

    @Test
    fun `losing every heart respawns at the last checkpoint with full hearts`() {
        // Checkpoint at column 5, then spike rows far enough apart to outlast invincibility.
        val row = ".....K" + (".".repeat(40) + "^").repeat(4)
        val g = flat(row.length + 40, row).started()
        g.until { GameEvent.CHECKPOINT in events }
        assertEquals(5 * Config.TILE + (Config.TILE - Config.PLAYER_W) / 2f, g.checkpointX)
        g.until(3000) { GameEvent.DIED in events }
        assertEquals(Phase.RESPAWNING, g.phase)
        assertEquals(DeathCause.HEARTS, g.deathCause)
        assertEquals(3, g.heartsLost)
        g.until { phase == Phase.RUNNING }
        assertTrue(GameEvent.RESPAWNED in g.events)
        assertEquals(Config.MAX_HEARTS, g.hearts)
        assertEquals(1, g.deaths)
        assertEquals(g.checkpointX, g.player.x)
        assertEquals(GROUND_TOP, g.player.y)
        assertTrue(g.invincibleTicks > 0)
        assertNull(g.deathCause)
    }

    @Test
    fun `the finish flag ends the stage with a result`() {
        val g = flat(60, "..o.......F").started()
        g.until { phase == Phase.FINISHED }
        val r = assertNotNull(g.result)
        assertEquals(1, r.coins)
        assertEquals(0, r.totalBigCoins)
        assertEquals(2, r.stars, "finished + flawless; no big coins in this stage to collect")
        assertEquals(listOf(GameEvent.FINISHED), g.events)
        val x = g.player.x
        g.run(30, Input.JUMP)
        assertEquals(x, g.player.x, "nothing moves after the finish")
    }

    @Test
    fun `three stars - finish, every big coin, no hearts lost`() {
        val clean = flat(60, "..C..C..C...F").started()
        clean.until { phase == Phase.FINISHED }
        assertEquals(3, clean.result!!.stars)

        val missedCoin = flat(60, "........C.....", "..............", "..............", "..............",
            "..C..C.......F").started()
        missedCoin.until { phase == Phase.FINISHED }
        assertEquals(2, missedCoin.result!!.bigCoins)
        assertEquals(2, missedCoin.result!!.stars)

        val hurt = flat(60, "..C..C..C.^...F").started()
        hurt.until { phase == Phase.FINISHED }
        assertEquals(1, hurt.result!!.heartsLost)
        assertEquals(2, hurt.result!!.stars)
    }

    @Test
    fun `pinned against a wall for 3 seconds - Endless ends, a stage respawns`() {
        val wall = ".........##\n".repeat(6)
        val content = Content.parse(
            "=== start\n$wall###########\n###########\n=== flat tags=endless\n.....\n#####\n#####\n", "",
        )
        val endless = Game.endless(1, content).started()
        endless.until { player.blocked }
        endless.run(Config.STUCK_TICKS - 2)
        assertEquals(Phase.RUNNING, endless.phase)
        endless.until(5) { phase == Phase.GAME_OVER }
        assertEquals(DeathCause.STUCK, endless.deathCause)

        val stage = flat(100, ".........##", ".........##").started()
        stage.until { player.blocked }
        stage.run(Config.STUCK_TICKS - 2)
        assertEquals(Phase.RUNNING, stage.phase)
        stage.until(5) { phase == Phase.RESPAWNING }
        assertEquals(DeathCause.STUCK, stage.deathCause)
        stage.until { phase == Phase.RUNNING }
        stage.until { player.blocked }
        stage.run(25, Input.JUMP)
        stage.until { player.x > 12 * Config.TILE }
    }

    @Test
    fun `no seeds at a breakable wall is not a softlock - the respawn tops seeds up`() {
        // The wall is far enough away that seeds thrown at the start can't reach it.
        val wall = Array(12) { ".".repeat(60) + "B" }
        val g = flat(100, *wall).started()
        repeat(Config.START_SEEDS) {
            g.step(Input.THROW)
            g.run(Config.SEED_COOLDOWN_TICKS)
        }
        assertEquals(0, g.seeds)
        g.until { player.blocked }
        g.until(Config.STUCK_TICKS + 5) { phase == Phase.RESPAWNING }
        g.until { phase == Phase.RUNNING }
        assertEquals(Config.START_SEEDS, g.seeds)
        g.until { player.x > 52 * Config.TILE }
        g.step(Input.THROW)
        g.until { player.x > 62 * Config.TILE }
        assertEquals(Phase.RUNNING, g.phase)
    }

    @Test
    fun `a spike bounce is not a ledge - no coyote ground jump from it`() {
        val g = flat(100, "........^").started()
        g.until { GameEvent.HURT in events }
        g.step(Input.JUMP)
        assertEquals(listOf(GameEvent.DOUBLE_JUMP), g.events, "the press is the air jump, not a ground jump")
    }

    @Test
    fun `endless - dying ends the run and a tap after a moment starts the next`() {
        val g = Game.endless(42).started()
        g.until(6000) { phase == Phase.GAME_OVER }
        val first = g.score
        assertEquals(first, g.best)
        g.step(Input.NONE)
        g.step(Input.JUMP) // too soon
        assertEquals(Phase.GAME_OVER, g.phase)
        g.run(Config.RESTART_DELAY_TICKS)
        g.step(Input.JUMP)
        assertEquals(Phase.RUNNING, g.phase)
        assertEquals(1, g.runIndex)
        assertEquals(0, g.score)
        assertEquals(first, g.best)
    }
}
