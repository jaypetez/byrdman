package com.jaypetez.byrdman

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.ui.Goals
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Stat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Coins, missions and stats on a device: a Training stage played with real gestures from the
 * menu moves the lifetime stats, the missions and the wallet, and all of it is written to the
 * preferences file and is still there after the app is closed and opened again.
 */
@RunWith(AndroidJUnit4::class)
class GoalsE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val prefsFile get() = java.io.File(context.dataDir, "shared_prefs/byrdman.xml")

    @Before
    fun oldSave() {
        // A save from before this batch (version 1, no goal keys): 0-1 done, so 0-2 is open,
        // and the tutorial already seen.
        context.getSharedPreferences("byrdman", 0).edit().clear()
            .putString("progress", "v=1;endless=0;0-1=1")
            .putString("settings", "v=1;tutorialDone=1")
            .commit()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
    }

    private fun screen() = view.withMenu { it!!.screen }
    private fun <T> goals(block: (Goals) -> T): T = view.withMenu { block(it!!.progress.goals) }

    private fun waitFor(what: String, ms: Long, cond: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (cond()) return
            Thread.sleep(25)
        }
        throw AssertionError("timed out waiting for $what (screen=${screen()})")
    }

    /** A real tap on the middle of the menu button [id]. */
    private fun tap(id: String) {
        val b = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == id } }
        val loc = IntArray(2).also { view.getLocationOnScreen(it) }
        val x = loc[0] + (b.left + b.right) / 2
        val y = loc[1] + (b.top + b.bottom) / 2
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val before = view.touchEvents
        val down = SystemClock.uptimeMillis()
        for ((action, t) in listOf(MotionEvent.ACTION_DOWN to down, MotionEvent.ACTION_UP to down + 50)) {
            val e = MotionEvent.obtain(down, t, action, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            assertTrue("injected the tap on '$id'", automation.injectInputEvent(e, true))
            e.recycle()
        }
        waitFor("the tap on '$id' to reach the view", 2_000) { view.touchEvents >= before + 2 }
    }

    @Test
    fun demoModeEarnsNothing() {
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        tap("play")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        while ((screen() as Screen.WorldMap).world != 0) {
            val world = (screen() as Screen.WorldMap).world
            tap("prevWorld")
            waitFor("previous world", 3_000) { (screen() as? Screen.WorldMap)?.world != world }
        }
        // Demo mode from the first tick of the stage: the autopilot plays all of it, one tick at a time.
        view.manualTicks = true
        view.autopilotEnabled = true
        try {
            tap("stage:0-2")
            waitFor("0-2 on", 3_000) { screen() == Screen.Playing("0-2") }
            var ticks = 0
            while (screen() !is Screen.Results && ticks < 5 * 60 * 60) {
                view.step(30)
                ticks += 30
            }
        } finally {
            view.autopilotEnabled = false
            view.manualTicks = false
        }
        assertTrue("the autopilot finished 0-2", screen() is Screen.Results)
        goals { g ->
            assertEquals("no coins", 0, g.wallet)
            for (s in Stat.entries) assertEquals("no ${s.name}", 0L, g[s])
            assertEquals("no badges", 0L, g.achievements)
            assertEquals(listOf(0, 1, 2), g.missions.map { it.seq })
            assertTrue(g.missions.all { it.progress == 0 })
        }
    }

    @Test
    fun aStagePlayedWithRealGesturesMovesStatsCoinsAndMissions_andTheySurviveARelaunch() {
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertEquals("an old save starts with an empty wallet", 0, goals { it.wallet })
        assertEquals("and the stars it had", 1, view.withMenu { it!!.progress.starsFor("0-1") })

        // The Goals screen opens from the title with real taps, and every tab shows.
        tap("goals")
        waitFor("goals", 3_000) { screen() == Screen.Goals("missions") }
        tap("goals:stats")
        waitFor("stats tab", 3_000) { screen() == Screen.Goals("stats") }
        tap("back")
        waitFor("title", 3_000) { screen() == Screen.Title }

        // Play 0-2 from the map with real gestures.
        tap("play")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        while ((screen() as Screen.WorldMap).world != 0) {
            val world = (screen() as Screen.WorldMap).world
            tap("prevWorld")
            waitFor("previous world", 3_000) { (screen() as? Screen.WorldMap)?.world != world }
        }
        tap("stage:0-2")
        waitFor("0-2 on", 3_000) { screen() == Screen.Playing("0-2") }
        val driver = GestureDriver(view)
        val ticks = driver.play(5 * 60 * 60) { screen() is Screen.Results }
        val results = screen()
        assertTrue("no results after $ticks ticks: $results", results is Screen.Results)
        assertEquals(0, driver.mismatches)
        val r = (results as Screen.Results).result

        // Stats, coins and missions moved.
        goals { g ->
            assertEquals(1L, g[Stat.STAGES])
            assertEquals(1L, g[Stat.RUNS])
            assertTrue("jumps counted: ${g[Stat.JUMPS]} (presses ${driver.counts})", g[Stat.JUMPS] > 0)
            assertEquals(r.coins.toLong(), g[Stat.COINS])
            assertTrue("time played", g[Stat.TICKS] >= r.ticks)
            assertTrue("distance", g[Stat.DISTANCE] > 50)
            // The run's coins, and 0-2's clear reward with its first-clear bonus (polish P4).
            assertEquals("the run's coins and clear reward were banked", Goals.runCoins(r.coins, r.bigCoins) + Goals.clearReward(0) + Goals.firstClearBonus(0), g.lastRun.banked)
            assertTrue("wallet ${g.wallet}", g.wallet >= g.lastRun.banked && g.wallet > 0)
            assertEquals(g[Stat.COINS_EARNED], g.wallet.toLong())
            assertTrue("first clear", g.unlocked("first"))
            val moved = g.missions.any { it.progress > 0 } || g.missions.map { it.seq } != listOf(0, 1, 2)
            assertTrue("missions moved: ${g.missions}", moved)
        }
        tap("continue")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }

        // Written to the file on disk, then still there after closing and reopening.
        val saved = goals { it.encode() }
        val wallet = goals { it.wallet }
        waitFor("goals saved to ${prefsFile.name}", 5_000) {
            // SharedPreferences replaces the file as it writes: a read can miss it for a moment, so retry.
            val text = runCatching { prefsFile.readText() }.getOrDefault("")
            "wallet=$wallet;" in text && "s.stages=1;" in text && "v=${com.jaypetez.byrdman.ui.Progress.VERSION};" in text
        }
        scenario.close()
        launch()
        assertEquals("wallet, missions, badges and stats after reopening", saved, goals { it.encode() })
        assertEquals(1, view.withMenu { it!!.progress.starsFor("0-1") })
        assertTrue(view.withMenu { it!!.progress.starsFor("0-2") } >= 1)
    }
}
