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
import com.jaypetez.byrdman.ui.Ghost
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Ghosts on a device: Training 0-2 is opened from the menus and played to its finish with real
 * finger gestures, which saves its ghost to a file. Played again, the ghost runs alongside in
 * lockstep, matches a fresh replay of the saved file tick for tick and is drawn; with the
 * GHOST setting off it is not drawn. Reset progress deletes the file.
 */
@RunWith(AndroidJUnit4::class)
class GhostE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val ghostDir get() = File(context.filesDir, MainActivity.GHOST_DIR)
    private val stage = "0-2"

    @Before
    fun setUp() {
        ghostDir.deleteRecursively()
        // 0-1 done, the tutorial seen: 0-2 is open.
        context.getSharedPreferences("byrdman", 0).edit().clear()
            .putString("progress", "v=4;endless=0;0-1=1;wallet=0")
            .putString("settings", "v=2;tutorialDone=1")
            .commit()
        // No grown-up check wait left over from another class (it outlives a relaunch, #235).
        context.getSharedPreferences(MainActivity.GATE_PREFS, 0).edit().clear().commit()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
        ghostDir.deleteRecursively()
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

    /** Types the grown-up check's answer on its keypad, then OK (#109, #180). */
    private fun answerGate() {
        val q = (screen() as Screen.ParentGate).question
        for (ch in q.answer.toString()) tap("gate:$ch")
        tap("gate:ok")
    }

    /** Draws the frame on screen now into a bitmap; returns whether a ghost was in it. */
    private fun drawnWithGhost(): Boolean {
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.drawFrame(Canvas(bmp))
        return view.ghostDrawn
    }

    @Test
    fun finishingSavesAGhost_replayingShowsItInSync_andTheSettingHidesIt() {
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
        waitFor("title", 3_000) { screen() == Screen.Title }
        tap("play")
        while ((screen() as Screen.WorldMap).world > 0) tap("prevWorld")
        tap("stage:$stage")
        waitFor("stage on", 3_000) { screen() == Screen.Playing(stage) }
        assertNull("no ghost before the first finish", view.withGhost { it })

        // First run, real gestures, to the finish: its ghost is written to disk.
        val first = GestureDriver(view).play(60 * 60 * 4) { screen() is Screen.Results }
        assertTrue("finished in $first ticks", screen() is Screen.Results)
        // Written on the ghost thread, not the game thread.
        waitFor("the ghost saved", 5_000) { view.ghostsSaved == 1 }
        val file = File(ghostDir, "$stage.txt")
        assertTrue("ghost file on disk", file.isFile)
        val saved = Ghost.decode(file.readText())
        assertNotNull("the ghost file reads back", saved)
        saved!!
        assertEquals(stage, saved.replay.stageId)

        // Again: the ghost runs alongside, tick for tick with a fresh replay of the file.
        tap("again")
        waitFor("stage on again", 3_000) { screen() == Screen.Playing(stage) }
        // Loaded (and checked by replaying it) in the background, then attached in step.
        waitFor("the ghost loaded", 5_000) { view.withGhost { it } != null }
        val driver = GestureDriver(view)
        driver.play(240) { false }
        // Read together under the game's lock: the clock runs again between driver calls.
        val (index, ghostPrint, lag) = view.withGhost { g -> Triple(g!!.index, g.game.fingerprint(), g.lag) }
        val gap = { view.withGhost { g -> view.withGame { it.steps } - g!!.index } }
        val ref = saved.replay.start()
        repeat(index) { ref.step(Input.fromCode(saved.replay.inputs[it])) }
        assertEquals("the ghost is exactly where the saved run was", ref.fingerprint(), ghostPrint)
        // Lockstep: one ghost input per player tick since both started.
        assertTrue("the ghost started with the player", lag != Long.MIN_VALUE)
        assertEquals(lag, gap())
        assertTrue("a ghost is drawn", drawnWithGhost())

        driver.play(30) { false }
        assertEquals("still in lockstep after 30 more ticks", lag, gap())

        // GHOST: OFF stops and hides it at once, and a new run loads none.
        view.withMenu { m -> m!!.updateSettings { it.copy(ghost = false) }; view.applySettings(m.settings) }
        assertNull(view.withGhost { it })
        assertFalse("no ghost drawn with the setting off", drawnWithGhost())
        tap("pause")
        tap("restart")
        waitFor("restarted", 3_000) { screen() == Screen.Playing(stage) }
        Thread.sleep(1_000)
        assertNull("no ghost built with the setting off", view.withGhost { it })
        assertFalse(drawnWithGhost())
        // ON again: the next run has it.
        view.withMenu { m -> m!!.updateSettings { it.copy(ghost = true) }; view.applySettings(m.settings) }
        tap("pause")
        tap("restart")
        waitFor("the ghost loaded again", 5_000) { view.withGhost { it } != null }
        assertTrue(drawnWithGhost())

        // Reset progress erases the ghost.
        view.withMenu { it!!.cancelConfirms() }
        tap("pause")
        val ids = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).map { it.id } }
        assertTrue("settings from pause: $ids", "settings" in ids)
        tap("settings")
        tap("tab:data")
        tap("set:reset")
        waitFor("asks a grown-up first", 3_000) { screen() is Screen.ParentGate }
        answerGate()
        waitFor("ghost file gone", 3_000) { !file.exists() }
        assertNull(view.withGhost { it })
    }
}
