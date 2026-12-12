package com.jaypetez.byrdman

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The menus on a device, driven with real taps and stages played with real gestures: title, map,
 * every Training stage, results, saved stars, pause.
 */
@RunWith(AndroidJUnit4::class)
class MenuE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView

    @Before
    fun freshProgress() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.getSharedPreferences("byrdman", 0).edit().clear()
            // The tutorial has its own test (TutorialE2ETest): here 0-1 plays without prompts.
            .putString("settings", "v=1;tutorialDone=1").commit()
        // No grown-up check wait left over from another class (it outlives a relaunch, #235).
        context.getSharedPreferences(MainActivity.GATE_PREFS, 0).edit().clear().commit()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
    }

    private companion object {
        /** Five minutes of game time: far longer than any stage takes. */
        const val MAX_STAGE_TICKS = 5 * 60 * 60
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
        tapAt((b.left + b.right) / 2, (b.top + b.bottom) / 2, "'$id'")
    }

    /** A real tap at ([vx], [vy]) in the view. */
    private fun tapAt(vx: Float, vy: Float, id: String = "($vx, $vy)") {
        val loc = IntArray(2).also { view.getLocationOnScreen(it) }
        val x = loc[0] + vx
        val y = loc[1] + vy
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val before = view.touchEvents
        val down = SystemClock.uptimeMillis()
        for ((action, t) in listOf(MotionEvent.ACTION_DOWN to down, MotionEvent.ACTION_UP to down + 50)) {
            val e = MotionEvent.obtain(down, t, action, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            assertTrue("injected the tap on $id", automation.injectInputEvent(e, true))
            e.recycle()
        }
        waitFor("the tap on $id to reach the view", 2_000) { view.touchEvents >= before + 2 }
    }

    /** Types the grown-up check's answer on its keypad, then OK (#109, #180). */
    private fun answerGate() {
        val q = (screen() as Screen.ParentGate).question
        for (ch in q.answer.toString()) tap("gate:$ch")
        tap("gate:ok")
    }

    /** Waits until progress is written to the preferences file on disk (not just the in-memory cache). */
    private fun waitForSavedToDisk(vararg stageIds: String) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = java.io.File(context.dataDir, "shared_prefs/byrdman.xml")
        waitFor("${stageIds.toList()} saved to ${file.name}", 5_000) {
            storedText(file)?.let { text -> stageIds.all { "$it=" in text } } == true
        }
    }

    /** From the title: opens the map and walks back to the Training world (it opens on the furthest open world). */
    private fun openTraining() {
        tap("play")
        waitFor("world map", 3_000) { screen() is Screen.WorldMap }
        while ((screen() as Screen.WorldMap).world != 0) {
            val world = (screen() as Screen.WorldMap).world
            tap("prevWorld")
            waitFor("previous world", 3_000) { (screen() as? Screen.WorldMap)?.world != world }
        }
    }

    /** Plays the stage that is on with real finger gestures until its results show. */
    private fun playWithGestures(stageId: String, driver: GestureDriver = GestureDriver(view)): Int {
        val ticks = driver.play(MAX_STAGE_TICKS) { screen() is Screen.Results }
        val shown = screen()
        assertTrue("$stageId: no results after $ticks ticks (screen=$shown, ${view.withGame { it.phase }})", shown is Screen.Results)
        assertTrue("$stageId: some jumps were real presses: ${driver.counts}", driver.counts.getValue("press") > 0)
        assertEquals("$stageId: every tick the game got exactly the input asked for", 0, driver.mismatches)
        val result = (shown as Screen.Results).result
        assertEquals(stageId, result.stageId)
        assertEquals("$stageId: no deaths", 0, result.deaths)
        assertTrue("$stageId: stars ${result.stars}", result.stars >= 1)
        return result.stars
    }

    @Test
    fun titleToEveryTrainingStageWithRealGestures_andTheStarsAreSaved() {
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        openTraining()
        val training = view.withMenu { m -> m!!.stagesIn(0).map { it.id } }
        assertTrue("training stages: $training", training.size >= 3)

        val earned = mutableMapOf<String, Int>()
        for (id in training) {
            assertTrue("$id is open", view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == "stage:$id" }.enabled })
            tap("stage:$id")
            waitFor("$id on", 3_000) { screen() == Screen.Playing(id) }
            earned[id] = playWithGestures(id)
            tap("continue")
            waitFor("back on the map", 3_000) { screen() is Screen.WorldMap }
        }

        // The stars reached the file on disk; close and reopen the app: they are still there.
        waitForSavedToDisk(*earned.keys.toTypedArray())
        scenario.close()
        launch()
        for ((id, stars) in earned) assertEquals("$id stars after reopening", stars, view.withMenu { it!!.progress.starsFor(id) })
    }

    @Test
    fun worldOneAndItsBossWithRealGestures_thenEndlessOpens() {
        launch()
        assertTrue("Endless starts locked", !view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == "endless" }.enabled })
        tap("play")
        waitFor("world 1 map", 3_000) { (screen() as? Screen.WorldMap)?.world == 1 }
        val stages = view.withMenu { m -> m!!.stagesIn(1).map { it.id } }
        assertEquals("four stages and a boss", 5, stages.size)
        val received = mutableMapOf("slide" to 0, "throw" to 0)
        for (id in stages) {
            tap("stage:$id")
            waitFor("$id on", 3_000) { screen() == Screen.Playing(id) }
            val driver = GestureDriver(view)
            val stars = playWithGestures(id, driver)
            for ((k, v) in driver.received) received.merge(k, v, Int::plus)
            assertEquals(stars, view.withMenu { it!!.progress.starsFor(id) })
            tap("continue")
            waitFor("back on the map", 3_000) { screen() is Screen.WorldMap }
        }
        assertTrue("the crow is beaten", view.withGame { it.bossesDefeated } >= 1)
        assertTrue("swipes down reached the game as slides: $received", received.getValue("slide") > 0)
        assertTrue("swipes right reached the game as throws: $received", received.getValue("throw") > 0)
        waitForSavedToDisk(*stages.toTypedArray())

        tap("back")
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertTrue("Endless opens after World 1", view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == "endless" }.enabled })
        tap("endless")
        waitFor("endless on", 3_000) { screen() == Screen.Playing(null) }
        val driver = GestureDriver(view)
        driver.play(60 * 20) { false }
        val seed = view.withGame { it.seed }
        assertEquals("Endless seed $seed: every input arrived as asked", 0, driver.mismatches)
        assertEquals("Endless seed $seed: still running after 20 s", Phase.RUNNING, view.withGame { it.phase })
    }

    @Test
    fun settingsAreSavedAndResetErasesProgress() {
        ApplicationProvider.getApplicationContext<android.content.Context>().getSharedPreferences("byrdman", 0).edit()
            .putString("progress", "v=1;endless=40;0-1=3").putInt("best", 40).commit()
        launch()
        assertEquals(3, view.withMenu { it!!.progress.starsFor("0-1") })
        tap("settings")
        waitFor("settings", 3_000) { screen() is Screen.Settings }
        tap("tab:controls")
        waitFor("controls tab", 3_000) { (screen() as Screen.Settings).tab == "controls" }
        tap("set:leftHanded")
        waitFor("left-handed on", 3_000) { view.withMenu { it!!.settings.leftHanded } }

        tap("tab:data")
        waitFor("data tab", 3_000) { (screen() as Screen.Settings).tab == "data" }
        tap("set:reset")
        waitFor("asks a grown-up first", 3_000) { screen() is Screen.ParentGate }
        assertEquals("not erased yet", 3, view.withMenu { it!!.progress.starsFor("0-1") })
        answerGate()
        waitFor("erased", 3_000) { view.withMenu { it!!.progress.totalStars() } == 0 }
        tap("back")
        waitFor("title", 3_000) { screen() == Screen.Title }

        // Both reach the file on disk, and survive closing the app.
        val file = java.io.File(ApplicationProvider.getApplicationContext<android.content.Context>().dataDir, "shared_prefs/byrdman.xml")
        waitFor("saved to disk", 5_000) { storedText(file)?.let { "leftHanded=1" in it && "0-1=" !in it && "name=\"best\"" !in it } == true }
        // The erase re-armed the tutorial (#201), and that is saved too (review, PR #243).
        waitFor("tutorial re-armed on disk", 5_000) { storedText(file)?.contains("tutorialDone=0") == true }
        scenario.close()
        launch()
        assertTrue("left-handed kept", view.withMenu { it!!.settings.leftHanded })
        assertEquals("stars gone", 0, view.withMenu { it!!.progress.totalStars() })
        assertEquals("Endless best gone", 0, view.withMenu { it!!.progress.endlessBest })
    }

    @Test
    fun resetFromThePauseMenuOfAnEndlessRunSticks() {
        // World 1 done (Endless open) and an Endless best of 40.
        ApplicationProvider.getApplicationContext<android.content.Context>().getSharedPreferences("byrdman", 0).edit()
            .putString("progress", "v=8;endless=40;endless.pu=40;1-1=1;1-2=1;1-3=1;1-4=1;1-5=1").putInt("best", 40).commit()
        launch()
        tap("endless")
        waitFor("endless on", 3_000) { screen() == Screen.Playing(null) }
        assertEquals("the run knows the old best", 40, view.withGame { it.best })
        tap("pause")
        waitFor("paused", 2_000) { (screen() as? Screen.Playing)?.paused == true }
        tap("settings")
        waitFor("settings", 3_000) { screen() is Screen.Settings }
        tap("tab:data")
        waitFor("data tab", 3_000) { (screen() as Screen.Settings).tab == "data" }
        tap("set:reset")
        waitFor("asks a grown-up first", 3_000) { screen() is Screen.ParentGate }
        answerGate()
        waitFor("erased", 3_000) { view.withMenu { it!!.progress.endlessBest } == 0 }
        assertEquals("the run forgot the old best", 0, view.withGame { it.best })
        tap("back")
        waitFor("pause menu", 3_000) { (screen() as? Screen.Playing)?.paused == true }
        tap("quit")
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertTrue("quitting didn't bring 40 back", view.withMenu { it!!.progress.endlessBest } < 40)

        // Leaving the app saves the old Endless game's best; it must not be 40 either.
        scenario.close()
        launch()
        assertTrue("still erased after reopening", view.withMenu { it!!.progress.endlessBest } < 40)
    }

    @Test
    fun pauseHidesTheStartCardUnderIt_183() {
        launch()
        openTraining()
        tap("stage:0-1")
        waitFor("start card drawn", 3_000) { view.withGame { it.phase == Phase.READY } && view.bannerDrawn }
        tap("pause")
        waitFor("paused", 2_000) { (screen() as? Screen.Playing)?.paused == true }
        waitFor("no start card under the pause menu", 2_000) { !view.bannerDrawn }
        assertEquals("still waiting to start", Phase.READY, view.withGame { it.phase })
        tap("quit")
        waitFor("map", 2_000) { screen() is Screen.WorldMap }
    }

    @Test
    fun pauseOnAnEndlessGameOverHasNoBannerAndNoResume_183() {
        // World 1 done: Endless is open.
        ApplicationProvider.getApplicationContext<android.content.Context>().getSharedPreferences("byrdman", 0).edit()
            .putString("progress", "v=8;1-1=1;1-2=1;1-3=1;1-4=1;1-5=1").commit()
        launch()
        tap("endless")
        waitFor("endless waits for a tap", 3_000) { screen() == Screen.Playing(null) && view.withGame { it.phase == Phase.READY } }
        tapAt(view.width / 2f, view.height * 0.6f)
        waitFor("run started", 3_000) { view.withGame { it.phase != Phase.READY } }
        waitFor("run over with no input", 60_000) { view.withGame { it.phase == Phase.GAME_OVER } }
        waitFor("GAME OVER drawn", 2_000) { view.bannerDrawn }
        tap("pause")
        waitFor("paused", 2_000) { (screen() as? Screen.Playing)?.paused == true }
        // The view tells the menu the run is over: no RESUME on a finished run.
        val ids = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).map { it.id } }
        assertTrue("no RESUME on GAME OVER: $ids", "resume" !in ids)
        assertTrue("RESTART and QUIT stay: $ids", "restart" in ids && "quit" in ids)
        waitFor("no GAME OVER under the pause menu", 2_000) { !view.bannerDrawn }
        tap("quit")
        waitFor("title", 3_000) { screen() == Screen.Title }
    }

    @Test
    fun pauseStopsTheGameAndResumeCarriesOn() {
        launch()
        openTraining()
        tap("stage:0-1")
        view.autopilotEnabled = true
        waitFor("running", 5_000) { view.withGame { it.phase == Phase.RUNNING && it.tick > 30 } }
        tap("pause")
        waitFor("paused", 2_000) { (screen() as? Screen.Playing)?.paused == true }
        val t = view.withGame { it.tick }
        Thread.sleep(600)
        assertEquals("no ticks while paused", t, view.withGame { it.tick })
        tap("resume")
        // After the resume countdown (#165).
        waitFor("ticking again", 4_000) { view.withGame { it.tick } > t + 10 }
        tap("pause")
        waitFor("paused", 2_000) { (screen() as? Screen.Playing)?.paused == true }
        tap("resume")
        waitFor("unpaused", 2_000) { (screen() as? Screen.Playing)?.paused == false }

        // Leaving the app pauses the stage; coming back shows the pause menu.
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        scenario.onActivity { view = it.gameView }
        waitFor("paused after leaving", 3_000) { (screen() as? Screen.Playing)?.paused == true }
        tap("quit")
        waitFor("map", 2_000) { screen() is Screen.WorldMap }
    }
}
