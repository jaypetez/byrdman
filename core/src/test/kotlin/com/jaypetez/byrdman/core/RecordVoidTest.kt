package com.jaypetez.byrdman.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** #290: progress reset with an Endless run on screen voids that run's record. */
class RecordVoidTest {
    /** An Endless run played to its game over (the bot never jumps): it scores, then dies. */
    private fun over(g: Game): Game {
        g.step(Input.JUMP)
        var t = 0
        while (g.phase != Phase.GAME_OVER && t++ < 20_000) g.step(Input.NONE)
        check(g.phase == Phase.GAME_OVER && g.score > 0)
        return g
    }

    @Test
    fun `a finished run whose record is voided saves nothing`() {
        val g = over(Game.endless(42).also { it.best = 10 })
        assertTrue(g.recordScore > 0)
        g.voidRecord()
        assertEquals(0, g.best)
        assertEquals(0, g.recordScore, "the run's score doesn't come back as its best")
        assertEquals(0, g.copy().recordScore, "a copy keeps the void")
    }

    @Test
    fun `a live run voided mid-run sets no best when it dies`() {
        val g = Game.endless(42)
        g.step(Input.JUMP)
        repeat(30) { g.step(Input.NONE) }
        check(g.phase == Phase.RUNNING && g.score > 0)
        g.voidRecord()
        over(g)
        assertEquals(0, g.best, "a death doesn't raise a voided run's best")
        assertEquals(0, g.recordScore)
    }

    @Test
    fun `the void ends with its run - a restart after the game over can set a best`() {
        val g = Game.endless(42)
        g.step(Input.JUMP)
        repeat(30) { g.step(Input.NONE) }
        g.voidRecord()
        over(g)
        assertEquals(0, g.best)
        // Tap to run again on the game-over screen: an Endless game over restarts in place.
        repeat(Config.RESTART_DELAY_TICKS) { g.step(Input.NONE) }
        g.step(Input.JUMP)
        check(g.phase == Phase.RUNNING && g.runIndex == 1)
        over(g)
        assertTrue(g.score > 0)
        assertEquals(g.score, g.best, "the next run on the same game sets a best again")
        assertEquals(g.score, g.recordScore)
        assertEquals(g.score, g.copy().recordScore, "a copy of the later run isn't void")
    }

    @Test
    fun `a run not voided keeps its record`() {
        val g = over(Game.endless(42))
        assertEquals(g.score, g.best)
        assertEquals(g.score, g.recordScore)
    }
}
