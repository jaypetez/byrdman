package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.core.TargetTimes
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * BH-1204b-1: RESET PROGRESS from an Endless game-over screen, then QUIT (or Home). GameView
 * cleared only game.best on takeErased, but Game.recordScore is max(best, score): the run's score
 * came straight back as the Endless best. Now the run's record is voided ([Game.voidRecord]).
 */
class EraseEndlessBestTest {
    private val w = 1920f
    private val h = 1080f

    private fun Menu.tapButton(id: String) {
        val b = buttons(w, h).single { it.id == id }
        assertEquals(id, tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
    }

    private fun worldOneCleared() = Progress().apply {
        for (s in Content.default.stages.filter { Progress.worldOf(it.id) == 1 }) {
            record(StageResult(s.id, TargetTimes.ticksFor(s.id, powerUps = false), 0, 0, 3, 1, 0, 0, false, targetTicks = TargetTimes.ticksFor(s.id, powerUps = false)))
        }
    }

    private fun overRun(progress: Progress): Game {
        val g = Game.endless(42, powerUps = progress.upgrades.powerUps()).also { it.best = progress.endlessPowerBest }
        g.step(Input.JUMP)
        var t = 0
        while (g.phase != Phase.GAME_OVER && t++ < 20_000) g.step(Input.NONE)
        check(g.phase == Phase.GAME_OVER && g.score > 0)
        progress.recordEndless(g.best) // GameView.tickGame on death (GameView.kt:1088)
        return g
    }

    /** The game-over screen: Endless, paused, run over. Then SETTINGS -> Data -> RESET PROGRESS, the check, BACK. */
    private fun eraseFromGameOver(m: Menu, game: Game) {
        // The run died (GameView.kt:368 sets runOver); the game-over menu is the paused run's.
        m.runOver = true
        m.tapButton("pause")
        assertEquals(Screen.Playing(null, paused = true), m.screen)
        m.tapButton("settings")
        m.tapButton("tab:data")
        m.tapButton("set:reset")
        m.answerGate()
        assertTrue(m.takeErased())
        game.voidRecord() // GameView.menuTap on takeErased
        assertEquals("erased", 0, m.progress.endlessPowerBest)
        m.tapButton("back")
        assertEquals(Screen.Playing(null, paused = true), m.screen)
    }

    @Test
    fun `quitting after erasing on the game-over screen keeps the Endless best erased`() {
        val p = worldOneCleared()
        val m = Menu(Content.default, p, Settings(tutorialDone = true))
        m.tapButton("endless")
        val game = overRun(p)
        check(p.endlessPowerBest == game.score)
        eraseFromGameOver(m, game)
        // GameView.menuTap, QUIT from a paused Endless run (GameView.kt:657-658).
        val before = m.screen
        m.tapButton("quit")
        if (before is Screen.Playing && before.endless) m.progress.recordEndless(game.recordScore)
        assertEquals("the erased Endless best stays 0", 0, Progress.decode(p.encode()).endlessPowerBest)
    }

    @Test
    fun `leaving the app after erasing on the game-over screen keeps the Endless best erased`() {
        val p = worldOneCleared()
        val m = Menu(Content.default, p, Settings(tutorialDone = true))
        m.tapButton("endless")
        val game = overRun(p)
        eraseFromGameOver(m, game)
        // MainActivity.onPause: what the app calls on leaving.
        EndlessBests.onLeave(m, game)
        assertEquals("the erased Endless best stays 0", 0, Progress.decode(p.encode()).endlessPowerBest)
    }

    /** An Endless run from the menus, still going, past a best of 3; paused, then Settings over it. */
    private fun liveRunOnSettings(p: Progress, m: Menu): Game {
        p.recordEndless(3)
        m.tapButton("endless")
        val g = Game.endless(42, powerUps = p.upgrades.powerUps()).also { it.best = p.endlessPowerBest }
        g.step(Input.JUMP)
        var t = 0
        while (g.recordScore <= 3 && t++ < 20_000) g.step(Input.NONE)
        check(g.phase == Phase.RUNNING && g.recordScore > 3)
        m.tapButton("pause")
        m.tapButton("settings")
        check(m.screen is Screen.Settings && m.inRun(m.screen))
        return g
    }

    /** #152. */
    @Test
    fun `leaving the app from Settings over a paused Endless run banks its record`() {
        val p = worldOneCleared()
        val m = Menu(Content.default, p, Settings(tutorialDone = true))
        val game = liveRunOnSettings(p, m)
        // MainActivity.onPause and GameHost.savedOnLeave both call this.
        EndlessBests.onLeave(m, game)
        assertEquals("the record set before the pause", game.recordScore, Progress.decode(p.encode()).endlessPowerBest)
    }

    /** #152: an erase there still wins. */
    @Test
    fun `leaving the app from Settings after erasing there keeps the Endless best erased`() {
        val p = worldOneCleared()
        val m = Menu(Content.default, p, Settings(tutorialDone = true))
        val game = liveRunOnSettings(p, m)
        m.tapButton("tab:data")
        m.tapButton("set:reset")
        m.answerGate()
        assertTrue(m.takeErased())
        game.voidRecord() // GameHost.menuTap on takeErased
        check(m.screen is Screen.Settings && m.inRun(m.screen))
        EndlessBests.onLeave(m, game)
        assertEquals("the erased Endless best stays 0", 0, Progress.decode(p.encode()).endlessPowerBest)
    }

    @Test
    fun `leaving the app from the title records nothing into the progress`() {
        val p = worldOneCleared()
        p.recordEndless(3)
        val m = Menu(Content.default, p, Settings(tutorialDone = true))
        val g = Game.endless(42, powerUps = p.upgrades.powerUps()).also { it.best = 3 }
        g.step(Input.JUMP)
        var t = 0
        while (g.recordScore <= 3 && t++ < 20_000) g.step(Input.NONE)
        check(!m.inRun(m.screen))
        EndlessBests.onLeave(m, g)
        assertEquals("a run left behind on a menu isn't banked", 3, Progress.decode(p.encode()).endlessPowerBest)
    }

    @Test
    fun `a classic run's score is not written back to the old key after an erase`() {
        // A power-ups-off Endless run (straight into a game: adb, tests) writes the classic best's
        // old key (MainActivity.saveBest) on Home and when it ends: after the erase, nothing to write.
        val game = Game.endless(42).also { it.best = 60 }
        game.step(Input.JUMP)
        var t = 0
        while (game.phase != Phase.GAME_OVER && t++ < 20_000) game.step(Input.NONE)
        check(game.score > 0)
        game.voidRecord() // GameView.menuTap on takeErased
        assertEquals("Home: the classic score for the old key", 0, EndlessBests.onPause(null, game) ?: 0)
        assertEquals("run ended: the classic score for the old key", 0, EndlessBests.classicScore(game) ?: 0)
    }
}
