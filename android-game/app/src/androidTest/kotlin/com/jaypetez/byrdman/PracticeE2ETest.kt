package com.jaypetez.byrdman

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Practice mode on a device, with real taps and gestures: PRACTICE under a cleared stage on the
 * map, a start at its first checkpoint, a flag dropped from the pause menu, a death that goes
 * straight back to the flag, RETRY, and quitting with the progress exactly as it was.
 */
@RunWith(AndroidJUnit4::class)
class PracticeE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val outDir get() = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
    }

    private fun seed(progress: String, settings: String) {
        context.getSharedPreferences("byrdman", 0).edit().clear()
            .putString("progress", progress)
            .putString("settings", settings)
            .commit()
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
    }

    private fun screen() = view.withMenu { it!!.screen }
    private fun <T> progress(block: (Progress) -> T): T = view.withMenu { block(it!!.progress) }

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

    private fun buttonIds() = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).map { it.id } }

    /** Draws what is on screen now into a PNG in the app's `frames/` folder (a SurfaceView can't be screenshotted). */
    private fun saveFrame(name: String) {
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.drawFrame(Canvas(bmp))
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
    }

    private fun openWorld(world: Int) {
        tap("play")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        while ((screen() as Screen.WorldMap).world != world) {
            val now = (screen() as Screen.WorldMap).world
            tap(if (now > world) "prevWorld" else "nextWorld")
            waitFor("world change", 3_000) { (screen() as? Screen.WorldMap)?.world != now }
        }
    }

    @Test
    fun practiceFromTheMap_flagDeathRetry_andNothingIsRecorded() {
        seed("v=4;endless=0;0-1=3;0-2=1;1-1=1", "v=2;tutorialDone=1;ghost=1")
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        // The clock never moves the game in this test: only the driver's ticks do.
        view.manualTicks = true
        val saved = progress { it.encode() }

        // World 1: PRACTICE under the cleared stage only, not the open-but-uncleared one.
        openWorld(1)
        val w1 = buttonIds()
        assertTrue("PRACTICE under the cleared stage: $w1", "practice:1-1" in w1)
        assertFalse("not under an uncleared one: $w1", "practice:1-2" in w1)
        tap("back")
        waitFor("title", 3_000) { screen() == Screen.Title }
        // Training: every open stage, once the tutorial is done.
        openWorld(0)
        val ids = buttonIds()
        assertTrue("PRACTICE under Training's stages: $ids", "practice:0-1" in ids && "practice:0-2" in ids && "practice:0-3" in ids)
        // 0-1's IRON button sits above PRACTICE, and its target time is on the card, beside the clock (#153).
        view.withMenu { m ->
            val all = m!!.buttons(view.width.toFloat(), view.height.toFloat())
            val iron = all.single { it.id == "iron:0-1" }
            val practice = all.single { it.id == "practice:0-1" }
            assertTrue("PRACTICE (${practice.top}) below IRON (${iron.bottom})", practice.top > iron.bottom)
        }
        waitFor("0-1's target time drawn on its card", 3_000) {
            view.cardTarget("0-1") == com.jaypetez.byrdman.core.TargetTimes.format(com.jaypetez.byrdman.core.TargetTimes.ticksFor("0-1", powerUps = true)) // a normal run's target (#291)
        }
        saveFrame("practice_map")

        tap("practice:0-2")
        waitFor("the start screen", 3_000) { screen() == Screen.PracticeStart("0-2") }
        assertTrue(buttonIds().containsAll(listOf("pstart:0", "pstart:1", "pstart:2")))
        tap("pstart:1")
        val playing = Screen.Playing("0-2", practice = true, start = 1)
        waitFor("practice on", 3_000) { screen() == playing }
        val startX = view.withGame { g ->
            assertTrue(g.practice)
            assertEquals("waiting at the first checkpoint", Phase.READY, g.phase)
            assertEquals(g.checkpointX, g.player.x)
            assertTrue("past the stage's start", g.player.x > 10 * com.jaypetez.byrdman.core.Config.TILE)
            g.player.x
        }
        assertEquals(listOf("pause", "retry", "badge"), buttonIds())
        assertNull("no ghost in practice", view.withGhost { it })
        val startPrint = view.withGame { it.fingerprint() }

        // Run on a little with the autopilot, then (on the ground) drop a flag from the pause menu.
        val driver = GestureDriver(view)
        driver.play(150) { false }
        driver.play(300) { view.withGame { it.player.onGround } }
        assertEquals(Phase.RUNNING, view.withGame { it.phase })
        val retriesBefore = view.withPractice { it!!.retries }
        tap("pause")
        waitFor("paused", 3_000) { (screen() as? Screen.Playing)?.paused == true }
        assertTrue(buttonIds().containsAll(listOf("resume", "retry", "flag", "quit")))
        tap("flag")
        waitFor("playing again", 3_000) { screen() == playing }
        val flagPrint = view.withGame { it.fingerprint() }
        val flagX = view.withGame { it.player.x }
        assertTrue(flagX > startX)
        assertTrue("the flag is down", view.withPractice { it!!.flagged && it.pointX == flagX })
        assertEquals("Flag set", view.practiceNote)
        // The badge, the note and the flag are drawn.
        driver.play(2) { false }
        saveFrame("practice_hud")
        assertTrue(view.withGame { it.practice })

        // A tap on the PRACTICE badge is no jump: the next tick takes no input.
        tap("badge")
        view.step(1)
        assertFalse("the badge tap didn't jump", view.lastInput.jumpHeld)
        assertEquals(playing, screen())

        // Now a clumsy player who never jumps: he dies, and is straight back at the flag (no respawn wait).
        val ticks = driver.play(60 * 60, { Input.NONE }) { view.withPractice { it!!.retries } > retriesBefore }
        assertTrue("he died and came back within $ticks ticks", view.withPractice { it!!.retries } > retriesBefore)
        view.withGame { g ->
            assertEquals("back exactly at the flag", flagPrint, g.fingerprint())
            assertEquals(Phase.RUNNING, g.phase)
            assertEquals(0, g.deaths)
        }

        // RETRY beside pause does the same, any time.
        driver.play(40) { false }
        tap("retry")
        assertEquals(flagPrint, view.withGame { it.fingerprint() })

        // BACK TO START forgets the flag: back at the chosen checkpoint, waiting.
        tap("pause")
        waitFor("paused", 3_000) { (screen() as? Screen.Playing)?.paused == true }
        tap("toStart")
        waitFor("playing again", 3_000) { screen() == playing }
        assertEquals(startPrint, view.withGame { it.fingerprint() })
        assertFalse(view.withPractice { it!!.flagged })

        // Leave: nothing was recorded, in memory or on disk.
        tap("pause")
        waitFor("paused", 3_000) { (screen() as? Screen.Playing)?.paused == true }
        tap("quit")
        waitFor("map", 3_000) { screen() == Screen.WorldMap(0) }
        assertEquals("progress unchanged", saved, progress { it.encode() })
        assertEquals("no ghost saved", 0, view.ghostsSaved)
        scenario.close()
        launch()
        assertEquals("unchanged after a relaunch too", saved, progress { it.encode() })
    }

    @Test
    fun practisingTheTutorialStageShowsNoPrompts() {
        // 0-1 cleared, but the tutorial set to run again (replayed from Settings).
        seed("v=4;endless=0;0-1=1", "v=2;tutorialDone=0")
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        view.manualTicks = true
        openWorld(0)
        tap("practice:0-1")
        waitFor("the start screen", 3_000) { screen() is Screen.PracticeStart }
        tap("pstart:0")
        waitFor("practice on", 3_000) { (screen() as? Screen.Playing)?.practice == true }
        GestureDriver(view).play(400) { false }
        assertNull("no tutorial prompt", view.tutorialPrompt)
        assertTrue("none shown", view.tutorialShown.isEmpty())
        assertTrue("and it played", view.withGame { it.tick > 100 })
        assertFalse("practice doesn't mark the tutorial done", view.withMenu { it!!.settings.tutorialDone })
    }
}
