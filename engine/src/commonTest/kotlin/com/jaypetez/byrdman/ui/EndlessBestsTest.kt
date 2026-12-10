package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.PowerUps
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNull
import kotlin.test.Test

/**
 * Issue #82: MainActivity writes an Endless game's best to the old `best` key (onRunEnded and
 * onPause), and the next launch folds that key into the classic best. Only a classic run (no
 * power-ups) may do that; every Endless run from the menus has power-ups on.
 */
class EndlessBestsTest {
    /** Plays [g] until he hits something (the first tap starts the run). */
    private fun playOut(g: Game): Game {
        g.step(Input.JUMP)
        var t = 0
        while (g.phase != Phase.GAME_OVER && t++ < 20_000) g.step(Input.NONE)
        return g
    }

    @Test
    fun `a power-up Endless run never changes the classic best across a relaunch`() {
        val progress = Progress()
        var keyBest = 0 // prefs "best" (MainActivity.KEY_BEST)
        fun saveBest(score: Int) { if (score > keyBest) keyBest = score } // MainActivity.saveBest

        // GameView.newGame(null) with menus: upgrades.powerUps() is always on; best = endlessPowerBest.
        val g = playOut(Game.endless(42, powerUps = progress.upgrades.powerUps()).also { it.best = progress.endlessPowerBest })
        check(g.mode == Mode.ENDLESS && g.powerUps.on && g.best > 0)
        progress.recordEndless(g.best) // GameView.tickGame, on game over
        EndlessBests.classicScore(g)?.let(::saveBest) // MainActivity.onRunEnded
        EndlessBests.classicScore(g, g.recordScore)?.let(::saveBest) // MainActivity.onPause

        // Next launch: MainActivity.onCreate
        val relaunched = Progress.decode(progress.encode())
        relaunched.keepClassicBest(keyBest)

        assertEquals("the power-up best", g.best, relaunched.endlessPowerBest)
        assertEquals("the classic best (no power-ups) is untouched", 0, relaunched.endlessBest)
    }

    @Test
    fun `a run without power-ups - straight in from adb - still keeps the classic best`() {
        val g = playOut(Game.endless(42, powerUps = PowerUps.NONE))
        check(g.best > 0)
        assertEquals(g.best, EndlessBests.classicScore(g))
        assertNull("Zen has no score", EndlessBests.classicScore(Game.zen(42)))
        assertNull("a stage is no Endless run", EndlessBests.classicScore(Game.stage("1-1")))
    }

    @Test
    fun `a record set mid-run survives the app being killed while paused`() {
        val progress = Progress()
        val g = Game.endless(42, powerUps = progress.upgrades.powerUps()).also { it.best = progress.endlessPowerBest }
        g.step(Input.JUMP)
        var t = 0
        while (g.score < 50 && t++ < 20_000) g.step(Input.NONE)
        check(g.phase == Phase.RUNNING && g.recordScore > 0)
        // MainActivity.onPause: bank it, then save the progress (onProgress); the process dies.
        assertNull("a power-up run writes nothing to the classic key", EndlessBests.onPause(progress, g))
        val relaunched = Progress.decode(progress.encode())
        assertEquals("the mid-run record was saved", g.recordScore, relaunched.endlessPowerBest)
        assertEquals(0, relaunched.endlessBest)
        // Without menus (adb): the classic key keeps it, as before.
        val classic = Game.endless(42).also { it.step(Input.JUMP); repeat(200) { _ -> it.step(Input.NONE) } }
        assertEquals(classic.recordScore, EndlessBests.onPause(null, classic))
    }

    @Test
    fun `a save already damaged by power-up runs gets its classic best back to what was classic`() {
        // The old build: one power-up run of 1200, the old key took it, and launch folded it in.
        val damaged = Progress.decode("v=11;endless=1200;endless.pu=1200")
        assertEquals("the old key is no longer trusted", 0, EndlessBests.repairClassic(damaged, keyBest = 1200))
        assertEquals("the power-up score left the classic best", 0, damaged.endlessBest)
        assertEquals(1200, damaged.endlessPowerBest)
        // Not yet folded in (the save was written before the launch that would have): the same.
        val notFolded = Progress.decode("v=11;endless=300;endless.pu=1200")
        assertEquals(0, EndlessBests.repairClassic(notFolded, keyBest = 1200))
        assertEquals("a real classic best stays", 300, notFolded.endlessBest)
        // A real classic best above every power-up run is never touched.
        val genuine = Progress.decode("v=11;endless=2000;endless.pu=1200")
        assertEquals(2000, EndlessBests.repairClassic(genuine, keyBest = 2000))
        assertEquals(2000, genuine.endlessBest)
        // A player from before power-ups who hasn't played a power-up run: nothing to repair.
        val old = Progress.decode("v=7;endless=900")
        assertEquals(900, EndlessBests.repairClassic(old, keyBest = 900))
        assertEquals(900, old.endlessBest)
    }

    @Test
    fun `the title never shows Endless best 0 next to a classic best`() {
        val upgrader = Progress(endlessBest = 1200)
        assertEquals("0 stars  •  Classic Endless best 1200" to null, EndlessBests.titleLines(upgrader))
        upgrader.recordEndless(300)
        assertEquals("0 stars  •  Endless best 300" to "Classic best 1200", EndlessBests.titleLines(upgrader))
        assertEquals("0 stars  •  Endless best 0" to null, EndlessBests.titleLines(Progress()))
    }
}
