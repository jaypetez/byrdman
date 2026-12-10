package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * #282 (BH-1204-1): RESET PROGRESS from the pause menu of a run brought back after process death
 * (GameView.resumeHeldRun) must void that run, like any other run on screen.
 */
class ResumedRunResetTest {
    /** The resume point a 1-1 run past its first checkpoint leaves in the save (what process death keeps). */
    private fun keptPoint() = run {
        val g = Game.stage("1-1")
        val first = g.level.entities.filter { it.kind == EntityKind.CHECKPOINT }.minByOrNull { it.x }!!
        val bot = Autopilot()
        var n = 0
        while (!(g.player.x > first.x + 48f && g.coinsCollected > 0)) {
            g.step(bot.decide(g)); check(n++ < 20_000)
        }
        assertEquals(Phase.RUNNING, g.phase)
        g.resumePoint()!!
    }

    @Test
    fun `reset progress on a resumed run's pause menu voids it and its finish credits nothing`() {
        val point = keptPoint()
        // Fresh process: a new Progress/Menu (the goals follow no run yet), the run comes back paused.
        val p = Progress().also { it.resume = point }
        val m = Menu(Content.default, p)
        val g = Game.resume(point)!!
        assertTrue(m.resumeHeldRun(g))
        assertEquals(Screen.Playing("1-1", paused = true), m.screen)
        // SETTINGS -> RESET PROGRESS (the erase the grown-up check runs).
        p.clear()
        assertTrue("the resumed run is void after reset", p.goals.isVoid(g))
        assertNull("Home does not keep the pre-reset run", ResumeRules.keep(g, inRun = true, demo = false, void = p.goals.isVoid(g), tutorialFirstRun = false))
        // RESUME -> finish: the view ticks Goals.record each step, then Menu.finishedRun.
        val bot = Autopilot()
        var n = 0
        while (g.phase != Phase.FINISHED && g.phase != Phase.GAME_OVER) {
            g.step(bot.decide(g)); p.goals.record(g.events, g, p); check(n++ < 20_000)
        }
        m.finishedRun(g)
        assertEquals("no stars into the erased save", 0, p.starsFor("1-1"))
        assertEquals("no coins into the erased save", 0, p.goals.wallet)
    }
}
