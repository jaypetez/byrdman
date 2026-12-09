package com.jaypetez.byrdman

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Words
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * #246 on a device: a stage run kept in the save (as the app keeps it when it goes to the
 * background) comes back on a cold start, on its pause menu, waiting at its checkpoint with its
 * coins; the start card says so; going to the background keeps it again; quitting clears it.
 * (Killing the process itself is checked by hand with `adb shell am kill`; see the PR.)
 */
@RunWith(AndroidJUnit4::class)
class ResumeE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val prefs get() = ApplicationProvider.getApplicationContext<android.content.Context>().getSharedPreferences("byrdman", 0)

    /** A 1-1 run past its first checkpoint with some coins, as the menus build it (power-ups at their shop levels). */
    private val kept: Game by lazy {
        val g = Game.stage("1-1", powerUps = Progress().upgrades.powerUps())
        val first = g.level.entities.filter { it.kind == EntityKind.CHECKPOINT }.minBy { it.x }
        val bot = Autopilot()
        while (!(g.player.x > first.x + 3 * com.jaypetez.byrdman.core.Config.TILE && g.coinsCollected > 0)) g.step(bot.decide(g))
        check(g.phase == Phase.RUNNING)
        g
    }

    @Before
    fun savedRunOnHold() {
        val p = Progress().also { it.resume = kept.resumePoint() }
        prefs.edit().clear()
            .putString("settings", "v=3;quietOnSilent=0;tutorialDone=1")
            .putString("progress", p.encode())
            .commit()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
    }

    private fun screen() = view.withMenu { it!!.screen }

    private fun waitFor(what: String, ms: Long, cond: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (cond()) return
            Thread.sleep(25)
        }
        throw AssertionError("timed out waiting for $what (screen=${screen()})")
    }

    private fun tap(id: String) {
        val b = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == id } }
        val loc = IntArray(2).also { view.getLocationOnScreen(it) }
        val x = loc[0] + (b.left + b.right) / 2
        val y = loc[1] + (b.top + b.bottom) / 2
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val down = SystemClock.uptimeMillis()
        for ((action, t) in listOf(MotionEvent.ACTION_DOWN to down, MotionEvent.ACTION_UP to down + 50)) {
            val e = MotionEvent.obtain(down, t, action, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            assertTrue("injected the tap on '$id'", automation.injectInputEvent(e, true))
            e.recycle()
        }
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
    }

    private fun savedResume() = Progress.decode(prefs.getString("progress", null)).resume

    @Test
    fun aKeptRunComesBackAtItsCheckpoint_isKeptAgainInTheBackground_andQuittingClearsIt() {
        launch()
        assertEquals("on the stage's pause menu", Screen.Playing("1-1", paused = true), screen())
        assertNull("used up as it comes back", savedResume())
        view.withGame { g ->
            assertTrue(g.resumed)
            assertEquals(Phase.READY, g.phase)
            assertEquals(kept.checkpointX, g.checkpointX)
            assertEquals(kept.coinsCollected, g.coinsCollected)
        }

        // RESUME: the countdown, then the start card at the checkpoint says why the bird is there.
        tap("resume")
        waitFor("the start card's note", 8_000) { view.readyNoteDrawn == Words.RESUMED_START }

        // To the background again before the first tap: kept again, the same run.
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        val again = savedResume()
        assertNotNull("kept again in the background", again)
        assertEquals(kept.resumePoint()!!.start, again!!.start)
        assertEquals(kept.coinsCollected, again.coins)
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        scenario.onActivity { view = it.gameView }

        // Quitting the run from its pause menu clears it, and a pause on the menus keeps nothing.
        if ((screen() as? Screen.Playing)?.paused != true) tap("pause")
        waitFor("paused", 3_000) { (screen() as? Screen.Playing)?.paused == true }
        assertNotNull("still kept before quitting", savedResume())
        tap("quit")
        waitFor("left the stage", 3_000) { screen() !is Screen.Playing }
        // Cleared and saved by the quit itself, before any trip to the background.
        waitFor("cleared on quitting", 3_000) { savedResume() == null }
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        assertNull("nothing kept after quitting", savedResume())
    }
}
