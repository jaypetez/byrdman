package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * Launch 08 (lifecycle and saves), the parts that are pure Kotlin: the resume countdown (#165), the
 * EXTRA HEARTS note from a paused run (#192), a paused Endless run's coins banked once (#163) and
 * the grown-up check's lockout kept across the app being closed (#235). The device side is in
 * LifecycleE2ETest.
 */
class LifecycleRulesTest {
    private val w = 1920f
    private val h = 1080f

    @Test
    fun `RESUME holds the run through a 3-2-1 countdown - 165`() {
        val m = Menu(Content.default, Progress())
        m.press("stage:1-1")
        assertTrue("a new run starts at once", m.running)
        m.press("pause")
        assertFalse(m.running)
        m.press("resume")
        assertEquals(Screen.Playing("1-1"), m.screen)
        assertFalse("held still just after RESUME", m.running)
        assertEquals(3, m.resumeCountdown)
        m.tick(Menu.RESUME_STEP_TICKS)
        assertEquals(2, m.resumeCountdown)
        m.tick(Menu.RESUME_STEP_TICKS)
        assertEquals(1, m.resumeCountdown)
        m.tick(Menu.RESUME_STEP_TICKS - 1)
        assertFalse("still held on the last tick of 1", m.running)
        m.tick(1)
        assertEquals(0, m.resumeCountdown)
        assertTrue("on again after the countdown", m.running)
    }

    @Test
    fun `back from the pause menu counts down too and pausing during it stops it - 165`() {
        val m = Menu(Content.default, Progress())
        m.press("stage:1-1")
        m.back()
        assertTrue((m.screen as Screen.Playing).paused)
        m.back()
        assertFalse("back unpauses into the countdown", m.running)
        assertEquals(Menu.RESUME_TICKS, m.resumeTicks)
        m.tick(10)
        // Paused again part way (the app went to the background): no countdown is left running.
        m.press("pause")
        assertEquals(0, m.resumeTicks)
        m.press("resume")
        assertEquals("a fresh countdown each time", Menu.RESUME_TICKS, m.resumeTicks)
        // Quitting while it counts leaves nothing behind for the next run.
        m.press("pause")
        m.press("quit")
        m.press("stage:1-1")
        assertTrue(m.running)
    }

    @Test
    fun `a new run a restart and a retry from the map need no countdown - 165`() {
        val m = Menu(Content.default, Progress())
        m.press("stage:1-1")
        m.press("pause")
        m.press("restart")
        assertTrue("RESTART starts a fresh run at once", m.running)
    }

    private fun heartsLabel(m: Menu) = m.buttons(w, h).single { it.id == "set:extraHearts" }.label!!

    @Test
    fun `EXTRA HEARTS says NEXT RUN in Settings opened from a paused run and only there - 192`() {
        val m = Menu(Content.default, Progress(), Settings(tutorialDone = true))
        m.press("settings")
        m.press("tab:assist")
        m.press("set:extraHearts")
        assertEquals("from the title the run to come gets them", "EXTRA HEARTS: +1", heartsLabel(m))
        m.press("back")
        m.press("stage:1-1")
        m.press("pause")
        m.press("settings")
        m.press("tab:assist")
        assertEquals("EXTRA HEARTS: +1${Menu.NEXT_RUN}", heartsLabel(m))
        m.press("set:extraHearts")
        assertEquals("EXTRA HEARTS: +2${Menu.NEXT_RUN}", heartsLabel(m))
    }

    @Test
    fun `a paused Endless run banks its coins so far once and its end pays only the rest - 163`() {
        val goals = Goals()
        val p = Progress()
        val g = Game.endless(9)
        val bot = Autopilot()
        var ticks = 0
        while (g.coinsCollected < 2 && ticks < 60 * 60) {
            g.step(bot.decide(g))
            goals.record(g.events, g, p)
            ticks++
        }
        assertEquals(Phase.RUNNING, g.phase)
        val sofar = Goals.runCoins(g.coinsCollected, g.bigCoinsCollected)
        assertTrue(sofar > 0)
        // The app goes to the background: the coins so far reach the wallet (and so the save).
        assertTrue(goals.bankSoFar(g))
        assertEquals(sofar, goals.wallet)
        assertFalse("a second pause with no new coins pays nothing", goals.bankSoFar(g))
        assertEquals(sofar, goals.wallet)
        // Back in the game: more coins for 10 s, then no input until the run ends.
        val until = ticks + 600
        while (g.phase != Phase.GAME_OVER && ticks < 60 * 60 * 10) {
            g.step(if (ticks > until) com.jaypetez.byrdman.core.Input.NONE else bot.decide(g))
            goals.record(g.events, g, p)
            ticks++
        }
        assertEquals(Phase.GAME_OVER, g.phase)
        val total = Goals.runCoins(g.coinsCollected, g.bigCoinsCollected)
        assertEquals("the run is paid in full, once", total, goals.wallet)
        assertEquals("the results count every coin of the run", total, goals.lastRun.banked)
        assertFalse(goals.bankSoFar(g))
        assertFalse(goals.leftRun(g))
        assertEquals(total, goals.wallet)
    }

    @Test
    fun `quitting a paused Endless run after banking pays the rest only - 163`() {
        val goals = Goals()
        val p = Progress()
        val g = Game.endless(9)
        val bot = Autopilot()
        var ticks = 0
        while (g.coinsCollected < 2 && ticks < 60 * 60) {
            g.step(bot.decide(g))
            goals.record(g.events, g, p)
            ticks++
        }
        goals.bankSoFar(g)
        while (g.coinsCollected < 4 && g.phase == Phase.RUNNING && ticks < 60 * 120) {
            g.step(bot.decide(g))
            goals.record(g.events, g, p)
            ticks++
        }
        assertTrue(goals.leftRun(g))
        assertEquals(Goals.runCoins(g.coinsCollected, g.bigCoinsCollected), goals.wallet)
    }

    @Test
    fun `a run restarted in place after banking part way is paid in full - 163`() {
        val goals = Goals()
        val p = Progress()
        val g = Game.endless(9)
        val bot = Autopilot()
        var ticks = 0
        fun play(until: () -> Boolean, input: () -> com.jaypetez.byrdman.core.Input) {
            while (!until() && ticks < 60 * 60 * 10) {
                g.step(input())
                goals.record(g.events, g, p)
                ticks++
            }
        }
        // The first run banks part way, then ends (its death pays the rest).
        play({ g.coinsCollected >= 2 }) { bot.decide(g) }
        assertTrue(goals.bankSoFar(g))
        play({ g.phase == Phase.GAME_OVER }) { com.jaypetez.byrdman.core.Input.NONE }
        assertEquals(Phase.GAME_OVER, g.phase)
        val firstRun = Goals.runCoins(g.coinsCollected, g.bigCoinsCollected)
        assertEquals(firstRun, goals.wallet)
        // A tap on the game-over screen starts the next run in the same Game (runIndex + 1).
        play({ g.phase == Phase.RUNNING }) { if (ticks % 2 == 0) com.jaypetez.byrdman.core.Input.JUMP else com.jaypetez.byrdman.core.Input.NONE }
        assertEquals(Phase.RUNNING, g.phase)
        assertEquals(1, g.runIndex)
        bot.reset()
        // The new run is its own: it banks part way and its end pays the rest.
        play({ g.coinsCollected >= 2 }) { bot.decide(g) }
        assertTrue("the new run banks part way", goals.bankSoFar(g))
        play({ g.phase == Phase.GAME_OVER }) { com.jaypetez.byrdman.core.Input.NONE }
        assertEquals(Phase.GAME_OVER, g.phase)
        val secondRun = Goals.runCoins(g.coinsCollected, g.bigCoinsCollected)
        assertTrue(secondRun > 0)
        assertEquals("both runs paid in full", firstRun + secondRun, goals.wallet)
    }

    @Test
    fun `a stage Zen and a run void after a reset bank nothing part way - 163`() {
        val goals = Goals()
        val p = Progress()
        val stage = Game.stage("1-1")
        val bot = Autopilot()
        var n = 0
        while (stage.coinsCollected < 1 && n++ < 60 * 60) {
            stage.step(bot.decide(stage))
            goals.record(stage.events, stage, p)
        }
        assertTrue(stage.coinsCollected > 0)
        assertFalse(goals.bankSoFar(stage))
        val zen = Game.zen(5)
        n = 0
        while (zen.coinsCollected < 1 && n++ < 60 * 60) {
            zen.step(bot.decide(zen))
            goals.record(zen.events, zen, p)
        }
        assertFalse(goals.bankSoFar(zen))
        val endless = Game.endless(9)
        n = 0
        while (endless.coinsCollected < 1 && n++ < 60 * 60) {
            endless.step(bot.decide(endless))
            goals.record(endless.events, endless, p)
        }
        goals.clear()
        assertFalse("void after a reset", goals.bankSoFar(endless))
        assertEquals(0, goals.wallet)
    }

    /** A menu on the paywall, with the grown-up check's changes kept in [kept] the way the activity keeps them. */
    private class Kept {
        var misses = 0
        var wakeAt = 0L
    }

    private fun menuKeeping(kept: Kept, now: () -> Long): Menu {
        val m = Menu(Content.default, Progress())
        m.setFullFlight(false, Entitlement.NONE, "$4.99")
        m.restoreGate(kept.misses, GateClock.ticksLeft(kept.wakeAt, now()))
        m.onGateChanged = { misses, waitTicks ->
            kept.misses = misses
            kept.wakeAt = GateClock.wakeAt(waitTicks, now())
        }
        return m
    }

    /** The locked 3-2 card: it opens the grown-up check (#32). */
    private fun Menu.ask() {
        press("back")
        press("stage:3-2")
        assertTrue(screen is Screen.ParentGate)
    }

    @Test
    fun `closing and reopening the app keeps the grown-up check's wait - 235`() {
        val kept = Kept()
        var now = 1_000_000L
        val m = menuKeeping(kept) { now }
        repeat(ParentGate.MISSES_BEFORE_WAIT) {
            m.ask()
            m.answerGate(right = false)
        }
        assertTrue(m.gateWaiting)
        assertEquals(ParentGate.MISSES_BEFORE_WAIT, kept.misses)
        assertEquals(now + 30_000L, kept.wakeAt)

        // Closed and reopened 10 s later: 20 s of wait left.
        now += 10_000L
        val again = menuKeeping(kept) { now }
        assertTrue("the wait outlives a relaunch", again.gateWaiting)
        assertEquals(20L * 60, again.gateWaitTicksLeft)
        again.ask()
        assertTrue(again.buttons(w, h).filter { it.id.startsWith("gate:") }.none { it.enabled })
        again.tick(20 * 60 - 1)
        assertTrue(again.gateWaiting)
        again.tick(1)
        assertFalse(again.gateWaiting)
        assertEquals("the wait's end is kept too", 0, kept.misses)
        assertEquals(0L, kept.wakeAt)
    }

    @Test
    fun `a wait that runs out while the app is closed is over and misses short of a wait still count - 235`() {
        val kept = Kept()
        var now = 5_000L
        val m = menuKeeping(kept) { now }
        repeat(ParentGate.MISSES_BEFORE_WAIT) {
            m.ask()
            m.answerGate(right = false)
        }
        now += 31_000L
        val later = menuKeeping(kept) { now }
        assertFalse(later.gateWaiting)
        assertEquals(0, later.gateMisses)

        // Two misses, then the app is closed: one more after reopening makes it wait.
        val k2 = Kept()
        val a = menuKeeping(k2) { now }
        repeat(ParentGate.MISSES_BEFORE_WAIT - 1) {
            a.ask()
            a.answerGate(right = false)
        }
        assertFalse(a.gateWaiting)
        val b = menuKeeping(k2) { now }
        assertEquals(ParentGate.MISSES_BEFORE_WAIT - 1, b.gateMisses)
        b.ask()
        b.answerGate(right = false)
        assertTrue("the third miss after a relaunch waits", b.gateWaiting)
        // A right answer after the wait forgets the misses, and that is kept.
        b.tick(ParentGate.WAIT_TICKS)
        b.ask()
        b.answerGate()
        assertEquals(0, k2.misses)
    }

    @Test
    fun `the kept wake-up time - rounding and a restart of the phone - 235`() {
        assertEquals(0L, GateClock.wakeAt(0, 100))
        assertEquals(100L + 1000L, GateClock.wakeAt(60, 100))
        assertEquals("a part of a ms rounds up", 100L + 17L, GateClock.wakeAt(1, 100))
        assertEquals(0L, GateClock.ticksLeft(0, 100))
        assertEquals(0L, GateClock.ticksLeft(100, 100))
        assertEquals(60L, GateClock.ticksLeft(1100, 100))
        assertEquals("never more than a full wait (time since boot restarts with the phone)", ParentGate.WAIT_TICKS.toLong(), GateClock.ticksLeft(9_000_000, 100))
        // A restored wait is never longer than a full one either.
        val m = Menu(Content.default, Progress())
        m.restoreGate(ParentGate.MISSES_BEFORE_WAIT, 1_000_000L)
        assertEquals(ParentGate.WAIT_TICKS.toLong(), m.gateWaitTicksLeft)
        // Nonsense from the file is ignored.
        val n = Menu(Content.default, Progress())
        n.restoreGate(-4, 0)
        assertEquals(0, n.gateMisses)
        assertFalse(n.gateWaiting)
    }

    @Test
    fun `an Endless run with nothing banked on a pause still pays all its coins at its end - 163`() {
        // Guard for the incremental bank: an untouched run still pays all of its coins at its end.
        val goals = Goals()
        val p = Progress()
        val g = Game.endless(3)
        var first = true
        while (GameEvent.DIED !in g.events) {
            g.step(if (first) com.jaypetez.byrdman.core.Input.JUMP else com.jaypetez.byrdman.core.Input.NONE)
            first = false
            goals.record(g.events, g, p)
        }
        assertEquals(Goals.runCoins(g.coinsCollected, g.bigCoinsCollected), goals.wallet)
    }
}
