package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Level
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.testing.assertEquals
import kotlin.test.Test

/** #283 (BH-1204-2): a run resumed after a process kill (#246) is the same run to the stats, not a new one. */
class ResumeGoalsTest {
    private val row = ".....K" + ".".repeat(54) + "F"
    private fun level() = Level.fromRows(".".repeat(row.length), row, "#".repeat(row.length), "#".repeat(row.length))

    /** Steps [g] through [goals] (one press to start) until the runner is past tile [tiles]. */
    private fun runTo(g: Game, goals: Goals, p: Progress, tiles: Int) {
        var first = true
        var n = 0
        while (g.player.x < tiles * Config.TILE) {
            g.step(if (first) Input.JUMP else Input.NONE)
            first = false
            goals.record(g.events, g, p)
            check(n++ < 20_000) { "never got there" }
        }
    }

    @Test
    fun `ground run before the kill is not counted again after a resume and it is one run`() {
        val p = Progress()
        val goals = p.goals
        val g = Game.custom(level())
        runTo(g, goals, p, 35)
        assertEquals(Phase.RUNNING, g.phase)
        val runsBefore = goals[Stat.RUNS]
        val distBefore = goals[Stat.DISTANCE]
        assertEquals(1L, runsBefore)
        val point = g.resumePoint()!!
        assertEquals(1, point.start)

        // Process killed; the cold start plays it on from checkpoint 1 (tile 5) and runs back to tile 35.
        val r = Game.resumeCustom(level(), point)!!
        runTo(r, goals, p, 35)

        // Tiles 5..35 were already counted before the kill: none of them is new ground.
        assertEquals(
            "distance and runs after the resume",
            "distance=$distBefore m, runs=1",
            "distance=${goals[Stat.DISTANCE]} m, runs=${goals[Stat.RUNS]}",
        )
    }

    @Test
    fun `on a cold start - the save read back the run followed on its pause menu - the resumed run is still one run and new ground still counts`() {
        val p = Progress()
        val g = Game.custom(level())
        runTo(g, p.goals, p, 35)
        // A hand-made level has no stage id the save would keep: under 1-1's (only the text goes through the save).
        p.resume = g.resumePoint()!!.copy(stageId = "1-1")
        // Process death: only the saved line survives.
        val back = Progress.decode(p.encode())
        val distBefore = back.goals[Stat.DISTANCE]
        val r = Game.resumeCustom(level(), back.resume!!)!!
        back.goals.follow(r)
        runTo(r, back.goals, back, 45)
        assertEquals(1L, back.goals[Stat.RUNS])
        val gained = back.goals[Stat.DISTANCE] - distBefore
        assertEquals("only tiles 35..45 are new ground: $gained m", true, gained in 9L..11L)
        // A new run after it is a new run.
        val next = Game.custom(level())
        runTo(next, back.goals, back, 10)
        assertEquals(2L, back.goals[Stat.RUNS])
    }
}
