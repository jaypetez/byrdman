package com.jaypetez.byrdman

import android.content.Intent
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Feel and assist settings on a device: game speed, extra hearts, vibration. */
@RunWith(AndroidJUnit4::class)
class FeelE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
    }

    /** Straight into stage [stage] (no menus), with [settings] saved first. */
    private fun launch(settings: String, stage: String = "0-1", autopilot: Boolean = true) {
        ApplicationProvider.getApplicationContext<android.content.Context>().getSharedPreferences("byrdman", 0).edit()
            .clear().putString("settings", settings).commit()
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_STAGE, stage)
            .putExtra(MainActivity.EXTRA_AUTOPILOT, autopilot)
        scenario = ActivityScenario.launch(intent)
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
        // Without the autopilot the stage waits for a tap.
        if (autopilot) waitFor("running", 10_000) { view.withGame { it.phase == Phase.RUNNING && it.tick > 30 } }
    }

    private fun waitFor(what: String, ms: Long, cond: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (cond()) return
            Thread.sleep(20)
        }
        throw AssertionError("timed out waiting for $what")
    }

    /**
     * Game ticks per second of the time the game loop counts, measured over [ms] of it.
     *
     * Not per second of wall time: on a loaded host the emulator stalls, and a gap of more than
     * [FrameClock.MAX_STEP_NANOS] between frames is dropped on purpose (after a hitch the game doesn't
     * fast-forward). Wall time then over-counts, and the old wall-clock floor failed on a busy PC
     * (main too). The loop's own time minus those hitches ([GameView.loopNanos],
     * [GameView.hitchNanos]) is what the clock turns into ticks, so this rate is exact whatever the
     * load, and a game that really runs slow (a tick too long, ticks skipped, time banked short)
     * still shows it. A loop that hitches nearly all the time never gathers [ms] and fails too.
     */
    private fun ticksPerSecond(ms: Long = 3_000): Double {
        fun counted() = view.withGame { view.loopNanos - view.hitchNanos }
        // Steps and counted time read together, under the game's lock (the loop ticks and counts under it).
        val (t0, c0) = view.withGame { it.steps to view.loopNanos - view.hitchNanos }
        val start = SystemClock.uptimeMillis()
        val wanted = ms * 1_000_000L
        while (counted() - c0 < wanted) {
            check(SystemClock.uptimeMillis() - start < 8 * ms) {
                "the game loop counted only ${(counted() - c0) / 1_000_000} ms of ${8 * ms} ms: it hitched nearly all the time"
            }
            Thread.sleep(50)
        }
        val (t1, c1) = view.withGame { it.steps to view.loopNanos - view.hitchNanos }
        return (t1 - t0) * 1e9 / (c1 - c0)
    }

    @Test
    fun gameSpeedSlowsTheClockAndMarksTheRunAssisted() {
        launch("v=1;gameSpeed=70")
        val slow = ticksPerSecond()
        assertTrue("about 42 ticks a second at 70% (was $slow)", slow in 36.0..47.0)
        assertTrue("the run counts as assisted", view.withGame { it.assist.slowed })
        scenario.close()

        launch("v=1")
        val full = ticksPerSecond()
        assertTrue("about 60 ticks a second at 100% (was $full)", full in 52.0..64.0)
        assertTrue(!view.withGame { it.assist.any })
    }

    @Test
    fun turningSpeedDownMidRunMarksTheRun() {
        launch("v=1")
        assertTrue("starts unassisted", !view.withGame { it.assist.any })
        // The clock stops, so only step() ticks: no race with the game thread.
        view.manualTicks = true
        // What Settings > Assist > Game speed does mid-stage. The setting alone doesn't mark the
        // run (#217): a tap there while paused could be undone before any tick.
        view.applySettings(com.jaypetez.byrdman.ui.Settings(gameSpeed = 70))
        assertFalse("the setting alone doesn't mark it", view.withGame { it.assist.slowed })
        view.step()
        assertTrue("a tick run slowed makes it assisted", view.withGame { it.assist.slowed })
        view.applySettings(com.jaypetez.byrdman.ui.Settings(gameSpeed = 100))
        view.step()
        assertTrue("speeding back up doesn't undo it", view.withGame { it.assist.slowed })
    }

    @Test
    fun extraHeartsStartFullAndShowInTheHud() {
        launch("v=1;extraHearts=2", autopilot = false)
        assertEquals(Config.MAX_HEARTS + 2, view.withGame { it.hearts })
        assertEquals(Config.MAX_HEARTS + 2, view.withGame { it.maxHearts })
    }

    @Test
    fun vibrationFollowsItsSetting() {
        fun buzzesWhenHurt(settings: String): Int {
            launch(settings, autopilot = false)
            // A row of spikes: running into them hurts.
            view.autopilotEnabled = false
            // A row of spikes ahead, the run already started: running on hurts.
            val g = Game.fromRows(".".repeat(400), ".".repeat(30) + "^".repeat(5) + ".".repeat(365), "#".repeat(400), "#".repeat(400))
            g.step(com.jaypetez.byrdman.core.Input.JUMP)
            g.step(com.jaypetez.byrdman.core.Input.NONE)
            view.manualTicks = true
            view.setGame(g)
            val haptics = view.haptics!!
            val before = haptics.requested
            repeat(400) { view.step() }
            assertTrue("the spikes hurt", view.withGame { it.heartsLost } > 0)
            view.manualTicks = false
            return haptics.requested - before
        }
        assertTrue("a hit buzzes", buzzesWhenHurt("v=1;haptics=1") > 0)
        scenario.close()
        assertEquals("no buzz with vibration off", 0, buzzesWhenHurt("v=1;haptics=0"))
    }
}
