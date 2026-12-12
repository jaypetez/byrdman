package com.jaypetez.byrdman

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Daily
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.ui.DailyOutcome
import com.jaypetez.byrdman.ui.DailyRecord
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Stat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.datetime.LocalDate

/**
 * The daily challenge on a device, on a date the test sets: DAILY is opened from the title with
 * a real tap, the run is played to its finish with real finger gestures, the reward is banked
 * once, a replay the same day pays nothing more, and after closing and reopening the app the
 * day's best and the streak are still there (read from the preferences file on disk too).
 */
@RunWith(AndroidJUnit4::class)
class DailyE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val prefsFile get() = java.io.File(context.dataDir, "shared_prefs/byrdman.xml")
    private val date = LocalDate(2026, 11, 26)
    private val day = date.toEpochDays()

    @Before
    fun setUp() {
        MainActivity.clock = { date }
        // A version-3 save (before the daily): 0-1 done, the tutorial seen, an empty wallet.
        context.getSharedPreferences("byrdman", 0).edit().clear()
            .putString("progress", "v=3;endless=0;0-1=1;wallet=0")
            .putString("settings", "v=2;tutorialDone=1")
            .commit()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
        MainActivity.clock = null
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
    }

    private fun screen() = view.withMenu { it!!.screen }
    private fun wallet() = view.withMenu { it!!.progress.goals.wallet }
    private fun earned() = view.withMenu { it!!.progress.goals[Stat.COINS_EARNED] }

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
        assertTrue("'$id' can be tapped", b.enabled)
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

    /** Plays the daily that is on with real finger gestures to its finish; returns its outcome. */
    private fun playDaily(): DailyOutcome {
        waitFor("daily on", 3_000) { screen() == Screen.Playing(Daily.STAGE_ID) }
        assertEquals(Mode.DAILY, view.withGame { it.mode })
        assertEquals("today's course", DailyRecord.seedFor(date), view.withGame { it.seed })
        val driver = GestureDriver(view)
        val ticks = driver.play(60 * 60 * 4) { screen() is Screen.Results }
        val shown = screen()
        assertTrue("no results after $ticks ticks (screen=$shown, ${view.withGame { it.phase }})", shown is Screen.Results)
        assertTrue("some jumps were real presses: ${driver.counts}", driver.counts.getValue("press") > 0)
        assertEquals("every tick the game got exactly the input asked for", 0, driver.mismatches)
        val r = shown as Screen.Results
        assertEquals(Daily.STAGE_ID, r.result.stageId)
        return r.daily!!
    }

    private fun savedDaily(): String =
        storedText(prefsFile)?.let { Regex("d\\.last=[^;\"<]*;d\\.streak=[^;\"<]*;d\\.top=[^;\"<]*;d\\.bday=[^;\"<]*;d\\.best=[0-9-]*").find(it)?.value } ?: ""

    @Test
    fun dailyFromTheTitleWithRealGestures_paysOnce_andKeepsBestAndStreakAfterARelaunch() {
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertEquals(0, wallet())

        tap("daily")
        val first = playDaily()
        assertEquals(date, first.date)
        assertEquals("first finish of the day pays 50", 50, first.reward)
        assertEquals(1, first.streak)
        assertTrue("a best is set", first.newBest && first.best == first.score && first.score > 0)
        // Everything in the wallet was earned: run coins, the reward, any missions; and the reward is in it.
        assertEquals(earned(), wallet().toLong())
        val banked = view.withMenu { it!!.progress.goals.lastRun.banked }
        assertTrue("the run's coins banked ($banked)", banked > 0)
        assertTrue(view.withMenu { m -> m!!.progress.goals.lastRun.completed.any { "Daily reward (+50)" in it } })
        assertTrue("wallet ${wallet()} holds run coins + reward", wallet() >= banked + 50)
        val expected = "d.last=$day;d.streak=1;d.top=1;d.bday=$day;d.best=${first.score}"
        waitFor("daily saved to ${prefsFile.name}", 5_000) { prefsFile.exists() && savedDaily() == expected }

        // The same day again: same course, no second reward.
        val walletBefore = wallet()
        tap("again")
        val second = playDaily()
        assertEquals(0, second.reward)
        assertEquals(1, second.streak)
        assertFalse(view.withMenu { m -> m!!.progress.goals.lastRun.completed.any { "Daily reward" in it } })
        val secondBanked = view.withMenu { it!!.progress.goals.lastRun.banked }
        val missions = view.withMenu { m -> m!!.progress.goals.lastRun.completed.filter { it.startsWith("Mission") || it.startsWith("Achievement") } }
        if (missions.isEmpty()) assertEquals("only the run's coins this time", walletBefore + secondBanked, wallet())
        val best = maxOf(first.score, second.score)
        assertEquals(best, second.best)
        waitFor("best saved", 5_000) { savedDaily() == "d.last=$day;d.streak=1;d.top=1;d.bday=$day;d.best=$best" }

        tap("continue")
        waitFor("title", 3_000) { screen() == Screen.Title }
        val walletAfter = wallet()

        // Closed and reopened: the best, streak and paid day are still there.
        scenario.close()
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        view.withMenu { m ->
            val d = m!!.progress.daily
            assertEquals(best, d.bestOn(day))
            assertEquals(1, d.streakOn(day))
            assertTrue(d.claimed(day))
            assertEquals(0, d.rewardOn(day))
            assertEquals("tomorrow pays 60", 60, d.rewardOn(day + 1))
        }
        assertEquals(walletAfter, wallet())
    }
}
