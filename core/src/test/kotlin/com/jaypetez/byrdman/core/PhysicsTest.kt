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

/** Movement and terrain, on hand-made levels so every situation is exact. */
class PhysicsTest {

    @Test
    fun `game waits for the first press and that press does not jump`() {
        val g = flat()
        g.run(100)
        assertEquals(Phase.READY, g.phase)
        val x0 = g.player.x
        g.step(Input.JUMP)
        assertEquals(Phase.RUNNING, g.phase)
        assertEquals(listOf(GameEvent.STARTED), g.events)
        g.step(Input.JUMP) // still held: not a new press
        assertTrue(g.player.onGround)
        assertTrue(g.player.x > x0)
    }

    @Test
    fun `player stands on the ground and runs at the stage speed`() {
        val g = flat().started()
        val x0 = g.player.x
        g.run(60)
        assertTrue(g.player.onGround)
        assertEquals(GROUND_TOP, g.player.y)
        assertEquals(60 * Config.RUN_SPEED, g.player.x - x0, 0.01f)
    }

    private fun peak(holdTicks: Int): Float {
        val g = flat().started()
        var peak = 0f
        repeat(90) { t ->
            g.step(Input(jumpHeld = t < holdTicks))
            peak = maxOf(peak, g.player.y - GROUND_TOP)
        }
        assertTrue(g.player.onGround, "landed")
        return peak
    }

    @Test
    fun `holding jumps higher than tapping`() {
        val tap = peak(1)
        val held = peak(60)
        assertTrue(held in 70f..90f, "held jump rises 4-5 tiles: $held")
        assertTrue(tap < held / 3, "tap $tap vs held $held")
    }

    @Test
    fun `one double jump per air time, refreshed on landing`() {
        val g = flat().started()
        g.step(Input.JUMP)
        assertEquals(listOf(GameEvent.JUMP), g.events)
        g.run(5)
        g.step(Input.JUMP)
        assertEquals(listOf(GameEvent.DOUBLE_JUMP), g.events)
        g.step(Input.NONE)
        g.step(Input.JUMP)
        assertTrue(g.events.isEmpty(), "third press does nothing: ${g.events}")
        g.until { player.onGround }
        assertTrue(GameEvent.LANDED in g.events)
        g.step(Input.JUMP)
        assertEquals(listOf(GameEvent.JUMP), g.events)
    }

    @Test
    fun `double jump reaches higher than a single jump`() {
        val g = flat().started()
        var peak = 0f
        repeat(100) { t ->
            g.step(Input(jumpHeld = t < 20 || t in 24..50))
            peak = maxOf(peak, g.player.y - GROUND_TOP)
        }
        assertTrue(peak > 120f, "double jump peak $peak")
    }

    /** Runs off a ledge at column 6 into a long pit and returns the game on its first airborne tick. */
    private fun offTheLedge(): Game {
        val w = 300
        val ground = "######" + ".".repeat(w - 6)
        val g = Game.fromRows(ground, ground).started()
        g.until { !player.onGround }
        return g
    }

    @Test
    fun `coyote time - a press just after leaving the ledge is still a ground jump`() {
        val g = offTheLedge()
        g.run(Config.COYOTE_TICKS - 2)
        g.step(Input.JUMP)
        assertEquals(listOf(GameEvent.JUMP), g.events)
        assertFalse(g.player.airJumpUsed, "the double jump is still available")
    }

    @Test
    fun `after coyote time the press is the double jump`() {
        val g = offTheLedge()
        g.run(Config.COYOTE_TICKS + 1)
        g.step(Input.JUMP)
        assertEquals(listOf(GameEvent.DOUBLE_JUMP), g.events)
    }

    @Test
    fun `no air jump once below the bottom of the level`() {
        val g = offTheLedge()
        g.until { player.y < 0f }
        g.step(Input.JUMP)
        assertTrue(g.events.isEmpty(), "${g.events}")
    }

    @Test
    fun `jump buffer - pressing just before landing jumps on touchdown`() {
        val g = flat().started()
        g.step(Input.JUMP)
        g.run(3)
        g.step(Input.JUMP) // use up the double jump
        g.step(Input.NONE)
        g.until { player.vy < 0 && player.y < GROUND_TOP + 12f }
        g.step(Input.JUMP)
        assertTrue(g.events.isEmpty(), "nothing happens in the air: ${g.events}")
        var jumped = false
        repeat(Config.BUFFER_TICKS) {
            g.step(Input.JUMP)
            if (GameEvent.JUMP in g.events) jumped = true
        }
        assertTrue(jumped, "buffered press jumps on landing")
    }

    @Test
    fun `a wall stops the runner until they jump over it`() {
        val g = flat(100, ".........#", ".........#").started()
        g.until { player.blocked }
        val x = g.player.x
        assertEquals(9 * Config.TILE - Config.PLAYER_W, x, 0.01f)
        g.run(30)
        assertEquals(x, g.player.x, 0.01f)
        g.run(20, Input.JUMP)
        g.run(30)
        assertTrue(g.player.x > 10 * Config.TILE, "got over the 2-tile wall")
    }

    @Test
    fun `steps up are climbed by jumping, steps down are walked off`() {
        val g = flat(100, "..........######", ".......#########").started()
        g.until { player.blocked }
        g.run(25, Input.JUMP)
        g.until { player.onGround && player.x > 11 * Config.TILE }
        assertEquals(GROUND_TOP + 2 * Config.TILE, g.player.y, "standing on the upper step")
        g.until { player.x > 17 * Config.TILE && player.onGround }
        assertEquals(GROUND_TOP, g.player.y, "walked off back to the ground")
    }

    @Test
    fun `one-way platforms are jumped through from below and stood on from above`() {
        val g = flat(100, "...........=====", "................", "................").started()
        g.until { player.x > 9 * Config.TILE }
        g.run(30, Input.JUMP)
        g.until { player.onGround }
        assertEquals(GROUND_TOP + 3 * Config.TILE, g.player.y, "landed on the platform")
        g.until { player.x > 17 * Config.TILE && player.onGround }
        assertEquals(GROUND_TOP, g.player.y)
    }

    @Test
    fun `a solid ceiling stops a jump`() {
        val g = flat(100, "....############", "................", "................", "................").started()
        g.until { player.x > 5 * Config.TILE }
        var top = 0f
        repeat(40) {
            g.step(Input.JUMP)
            top = maxOf(top, g.player.y + Config.PLAYER_H)
        }
        // Three empty rows between the ground and the ceiling: the head stops 3 tiles up.
        assertEquals(GROUND_TOP + 3 * Config.TILE, top, 0.01f)
    }

    @Test
    fun `falling into a pit is a death that respawns at the start`() {
        val ground = "######" + ".".repeat(200)
        val g = Game.fromRows(ground, ground).started()
        g.until { phase != Phase.RUNNING }
        assertEquals(Phase.RESPAWNING, g.phase)
        assertEquals(DeathCause.FELL, g.deathCause)
        g.until { phase == Phase.RUNNING }
        assertEquals(1, g.deaths)
        assertEquals(GROUND_TOP, g.player.y)
        assertTrue(g.player.x < 3 * Config.TILE)
    }
}
