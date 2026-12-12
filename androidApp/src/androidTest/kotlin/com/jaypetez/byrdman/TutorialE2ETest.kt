package com.jaypetez.byrdman

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.ui.Move
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The guided Training 0-1 on a device, the way a new player meets it: fresh install, PLAY, the
 * map on Training, 0-1, and every prompt answered with real gestures (after a wrong one that
 * must change nothing). Then the tutorial is saved as done, can be replayed from Settings, and
 * skipped.
 */
@RunWith(AndroidJUnit4::class)
class TutorialE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val prefsFile get() = File(context.dataDir, "shared_prefs/byrdman.xml")

    private val everyStop = listOf(Move.TAP, Move.TAP, Move.DOUBLE_JUMP, Move.HOLD, Move.THROW, Move.SLIDE)

    @Before
    fun freshInstall() {
        context.getSharedPreferences("byrdman", 0).edit().clear().commit()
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

    private fun skipShown() = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).any { it.id == "skip" } }

    private fun waitForOnDisk(text: String) =
        waitFor("'$text' saved to ${prefsFile.name}", 5_000) { storedText(prefsFile)?.contains(text) == true }

    /** Plays the tutorial stage with real gestures until its results show, answering every prompt. */
    private fun playTutorial(driver: GestureDriver) {
        val ticks = driver.play(5 * 60 * 60) { screen() is Screen.Results }
        val shown = screen()
        assertTrue("0-1: no results after $ticks ticks (screen=$shown)", shown is Screen.Results)
        assertEquals("every prompt showed, in order", everyStop, driver.prompts)
        assertEquals("the view agrees", everyStop, view.tutorialShown)
        assertEquals("while waiting nothing moved, wrong gestures were ignored: ${driver.promptProblems}", emptyList<String>(), driver.promptProblems)
        assertEquals("every tick the game got exactly the input asked for", 0, driver.mismatches)
        assertEquals("the skip button showed only with a prompt", 0, driver.skipWithoutPrompt)
        assertTrue("the game waited on the prompts", view.tutorialWaitTicks >= everyStop.size * 5)
        val r = (shown as Screen.Results).result
        assertEquals("0-1", r.stageId)
        assertEquals("no deaths", 0, r.deaths)
        assertEquals("no hearts lost", 0, r.heartsLost)
    }

    @Test
    fun aNewPlayerIsGuidedThrough01WithRealGestures_thenItIsDoneAndCanBeReplayedAndSkipped() {
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        tap("play")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        assertEquals("a new player's map opens on Training", Screen.WorldMap(0), screen())
        tap("stage:0-1")
        waitFor("0-1 on", 3_000) { screen() == Screen.Playing("0-1") }
        assertFalse("no skip button before the first prompt", skipShown())

        playTutorial(GestureDriver(view))
        assertTrue("done in the settings", view.withMenu { it!!.settings.tutorialDone })
        waitForOnDisk("tutorialDone=1")

        // Done: playing 0-1 again has no prompts.
        tap("again")
        waitFor("0-1 again", 3_000) { screen() == Screen.Playing("0-1") }
        assertNull(view.tutorialNext)
        assertFalse("no skip button", view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).any { it.id == "skip" } })
        tap("pause")
        waitFor("paused", 2_000) { (screen() as? Screen.Playing)?.paused == true }
        tap("quit")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        tap("back")
        waitFor("title", 3_000) { screen() == Screen.Title }

        // Replay it from Settings > data.
        tap("settings")
        waitFor("settings", 3_000) { screen() is Screen.Settings }
        tap("tab:data")
        waitFor("data tab", 3_000) { (screen() as Screen.Settings).tab == "data" }
        tap("set:replayTutorial")
        waitFor("tutorial on again", 3_000) { !view.withMenu { it!!.settings.tutorialDone } }
        assertEquals(
            "it says when it runs",
            com.jaypetez.byrdman.ui.Menu.TUTORIAL_ON,
            view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == "set:replayTutorial" }.label },
        )
        waitForOnDisk("tutorialDone=0")
        tap("back")
        waitFor("title", 3_000) { screen() == Screen.Title }
        tap("play")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        while ((screen() as Screen.WorldMap).world != 0) {
            val world = (screen() as Screen.WorldMap).world
            tap("prevWorld")
            waitFor("previous world", 3_000) { (screen() as? Screen.WorldMap)?.world != world }
        }
        tap("stage:0-1")
        waitFor("0-1 on", 3_000) { screen() == Screen.Playing("0-1") }
        val driver = GestureDriver(view)
        driver.play(60 * 60) { view.tutorialPrompt != null }
        assertEquals("the first prompt is back", Move.TAP, view.tutorialPrompt)
        assertTrue("skip shows with the prompt", skipShown())
        val skip = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == "skip" } }
        // The top 15% of the safe area (#135): the status bar's inset counts, hidden or not.
        val safe = view.safe
        assertTrue("skip is up top, out of the jump area: $skip", skip.bottom < safe.top + safe.height(view.height.toFloat()) * 0.15f)

        // Skip: the prompt goes, the game runs on by itself, and it is saved as done.
        val t = view.withGame { it.tick }
        tap("skip")
        waitFor("skipped", 3_000) { view.tutorialPrompt == null && view.tutorialNext == null }
        assertTrue(view.withMenu { it!!.settings.tutorialDone })
        assertFalse("no skip button after", view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).any { it.id == "skip" } })
        waitFor("the game runs again", 3_000) { view.withGame { it.tick } > t + 5 }
        waitForOnDisk("tutorialDone=1")
    }

    /** Demo mode (the autopilot) never runs the tutorial: no prompts, no skip button, and it isn't marked done. */
    @Test
    fun demoModeHasNoTutorialAndNoSkip() {
        launch()
        tap("play")
        waitFor("map", 3_000) { screen() == Screen.WorldMap(0) }
        // Autopilot on from the start of one run, then switched on mid-run in the next.
        for (fromStart in listOf(true, false)) {
            if (fromStart) view.autopilotEnabled = true
            tap("stage:0-1")
            waitFor("0-1 on", 3_000) { screen() == Screen.Playing("0-1") }
            view.autopilotEnabled = true
            val end = SystemClock.uptimeMillis() + 90_000
            while (screen() !is Screen.Results) {
                assertTrue("0-1 finished by the autopilot in time", SystemClock.uptimeMillis() < end)
                assertNull("no prompt in demo mode", view.tutorialPrompt)
                assertFalse("no skip button in demo mode", skipShown())
                Thread.sleep(20)
            }
            assertFalse("a demo run doesn't complete the tutorial", view.withMenu { it!!.settings.tutorialDone })
            view.autopilotEnabled = false
            tap("continue")
            waitFor("map", 3_000) { screen() is Screen.WorldMap }
        }
        // A real read of the file (freshInstall wrote it): one that missed it mid-rewrite proves nothing (#71).
        var saved: String? = null
        waitFor("${prefsFile.name} read", 5_000) { storedText(prefsFile)?.also { saved = it } != null }
        assertFalse("not saved as done either: $saved", "tutorialDone=1" in saved!!)
    }

    @Test
    fun leftHandedThrowPromptTakesASwipeLeft() {
        context.getSharedPreferences("byrdman", 0).edit().putString("settings", "v=2;leftHanded=1;tutorialDone=0").commit()
        launch()
        tap("play")
        waitFor("map", 3_000) { screen() == Screen.WorldMap(0) }
        tap("stage:0-1")
        waitFor("0-1 on", 3_000) { screen() == Screen.Playing("0-1") }
        val driver = GestureDriver(view).apply { leftHanded = true }
        playTutorial(driver)
        waitForOnDisk("tutorialDone=1")
    }
}
