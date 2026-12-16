package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.GameKey
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.ui.GhostDir
import com.jaypetez.byrdman.ui.GhostKeeper
import com.jaypetez.byrdman.ui.GhostStore
import com.jaypetez.byrdman.ui.JobQueue
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Settings
import com.jaypetez.byrdman.ui.answerGate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The iOS app's best-run ghosts (#110), as GhostE2ETest checks Android's: saved at the finish, run beside the next try. */
class GameHostGhostTest {
    private class MemDir : GhostDir {
        val files = LinkedHashMap<String, String>()
        override fun size(key: String) = files[key]?.length?.toLong()
        override fun read(key: String) = files[key]
        override fun write(key: String, text: String): Boolean {
            files.remove(key)
            files[key] = text
            return true
        }
        override fun delete(key: String) { files.remove(key) }
        override fun saved() = files.keys.mapIndexed { i, k -> k to i.toLong() }
        override fun clear() = files.clear()
    }

    private val dir = MemDir()

    /** Jobs for the host's thread, run by [deliver]. */
    private val arrived = ArrayList<() -> Unit>()

    private fun deliver() {
        while (arrived.isNotEmpty()) arrived.removeAt(0)()
    }

    /** A new launch on the same ghost files. */
    private fun host(settings: Settings = Settings(tutorialDone = true)) =
        GameHost(JvmImages, Menu(Content.default, Progress(), settings)).also {
            it.layout(2556, 1179, 3f)
            it.ghosts = HostGhosts(GhostKeeper(GhostStore(dir), JobQueue { job -> job() }), onHost = JobQueue { job -> arrived.add(job) })
        }

    /** [n] ticks played on the keyboard, pressing what the autopilot would: to the host it is a person's run. */
    private fun play(h: GameHost, bot: Autopilot, n: Int) {
        for (tick in 0 until n) {
            if (h.game.phase == Phase.FINISHED) return
            val want = bot.decide(h.game)
            if (want.jumpHeld != h.game.lastHeld) h.keyboardKey(GameKey.SPACE, down = want.jumpHeld)
            for ((on, key) in listOf(want.slide to GameKey.DOWN, want.throwSeed to GameKey.RIGHT)) if (on) {
                h.keyboardKey(key, down = true)
                h.keyboardKey(key, down = false)
            }
            h.step(1)
        }
    }

    private fun finish(h: GameHost, bot: Autopilot = Autopilot()) {
        play(h, bot, 60 * 60 * 5)
        assertEquals(Phase.FINISHED, h.game.phase, "the stage was finished")
    }

    /** The player's state as a ghost can have it: a replay doesn't look for the stage's golden feather, so it has no tier of it. */
    private fun state(h: GameHost) = h.game.fingerprint().replace(Regex(" feathers=\\S+"), "")

    private fun drawnWithGhost(h: GameHost): Boolean {
        h.draw()
        return h.renderer.ghostDrawn
    }

    @Test
    fun aBestRunsGhostIsSavedAndRunsBesideTheNextTryOnAFreshLaunch() {
        val first = host()
        first.startStage("1-1")
        deliver()
        assertNull(first.ghosts!!.running, "no ghost before the first finish")
        finish(first)
        assertEquals(setOf("1-1"), dir.files.keys)
        assertEquals(1, first.ghosts!!.saved)

        val h = host()
        h.startStage("1-1")
        deliver()
        val ghost = assertNotNull(h.ghosts!!.running, "the saved ghost joins the run")
        val bot = Autopilot()
        play(h, bot, 400)
        assertTrue(drawnWithGhost(h), "it is drawn")
        // The same inputs on the same stage: in lockstep the ghost is exactly where the player is.
        assertEquals(state(h), ghost.game.fingerprint())
        finish(h, bot)
        assertNull(h.ghosts!!.running, "gone at the finish")
        assertEquals(0, h.ghosts!!.saved, "a run that only ties keeps the older ghost")
    }

    @Test
    fun aGhostThatArrivesLateCatchesUpAndOneForAnOlderRunIsDropped() {
        host().also { it.startStage("1-1"); finish(it) }
        val h = host()
        h.startStage("1-1")
        play(h, Autopilot(), 60)
        assertNull(h.ghosts!!.running, "still loading")
        deliver()
        assertEquals(state(h), assertNotNull(h.ghosts!!.running).game.fingerprint(), "caught up to the player")

        h.startStage("1-1") // its ghost is on the way...
        h.startStage("1-2") // ...when another stage is started
        deliver()
        assertNull(h.ghosts!!.running, "1-1's ghost has no place on 1-2")
    }

    @Test
    fun theAutopilotsRunIsNotKept() {
        val h = host()
        h.autopilotEnabled = true
        h.startStage("1-1")
        var ticks = 0
        while (h.game.phase != Phase.FINISHED && ticks++ < 60 * 60 * 5) h.step(1)
        assertEquals(Phase.FINISHED, h.game.phase, "the stage was finished")
        assertEquals(emptySet(), dir.files.keys)
    }

    @Test
    fun withGhostOffNoneIsShownButABestRunIsStillKept() {
        host().also { it.startStage("1-1"); finish(it) }
        val h = host()
        h.startStage("1-1")
        deliver()
        assertNotNull(h.ghosts!!.running)
        h.applySettings(h.menu.settings.copy(ghost = false))
        assertNull(h.ghosts!!.running, "gone at once")
        assertFalse(drawnWithGhost(h))

        dir.files.clear()
        val off = host(Settings(tutorialDone = true, ghost = false))
        off.startStage("1-1")
        deliver()
        finish(off)
        assertEquals(setOf("1-1"), dir.files.keys)
    }

    @Test
    fun erasingTheProgressErasesTheGhostsAndTheRunOnHoldLeavesNone() {
        host().also { it.startStage("1-1"); finish(it) }
        val h = host()
        h.startStage("1-1")
        deliver()
        play(h, Autopilot(), 100)
        for (id in listOf("pause", "settings", "tab:data", "set:reset")) h.pressId(id)
        assertEquals(setOf("1-1"), dir.files.keys, "not before the grown-up check")
        h.menu.answerGate()
        h.pressId("back")
        assertEquals(emptySet(), dir.files.keys)
        assertNull(h.ghosts!!.running)
        h.menu.playForTest("1-1") // plays on, past the menus
        h.keyboardKey(GameKey.SPACE, down = false)
        finish(h)
        assertEquals(emptySet(), dir.files.keys, "the run on hold when it was erased")
    }
}
