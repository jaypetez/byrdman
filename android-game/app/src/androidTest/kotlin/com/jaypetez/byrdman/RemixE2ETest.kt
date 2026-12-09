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
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Remix
import com.jaypetez.byrdman.ui.Ghost
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Remix on a device: with World 1 finished, REMIX on the title opens the remix screen; a new
 * 5-piece course is played to its flag with real finger gestures (left-handed, reduced motion);
 * the best is recorded and saved, its ghost is written, and RACE BEST plays the same course
 * again with the ghost alongside. Frames go to the app's external files (`frames/remix-*.png`).
 */
@RunWith(AndroidJUnit4::class)
class RemixE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val ghostDir get() = File(context.filesDir, MainActivity.GHOST_DIR)
    private val outDir get() = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }

    @Before
    fun setUp() {
        ghostDir.deleteRecursively()
        // World 1 finished (so worlds 1 and 2 are open), the tutorial seen; left-handed, reduced motion.
        val stars = (1..5).joinToString(";") { "1-$it=1" }
        context.getSharedPreferences("byrdman", 0).edit().clear()
            .putString("progress", "v=5;endless=0;0-1=1;$stars;wallet=0")
            .putString("settings", "v=2;tutorialDone=1;leftHanded=1;reducedMotion=1")
            .commit()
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

    private fun frame(name: String) {
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.drawFrame(Canvas(bmp))
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun aFivePieceRemixIsPlayedToTheFlag_itsBestAndGhostAreSaved_andRaceBestRunsItAgain() {
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
        waitFor("title", 3_000) { screen() == Screen.Title }
        tap("remix")
        assertEquals(Screen.RemixMenu(5), screen())
        frame("remix-menu")
        tap("remixNew")
        val course = (screen() as Screen.Playing).remix
        assertNotNull(course)
        course!!
        assertEquals(5, course.pieces)
        assertEquals(listOf(1, 2), course.worlds)
        assertEquals(course, view.withGame { it.course })
        assertEquals(Mode.REMIX, view.withGame { it.mode })

        val driver = GestureDriver(view).apply { leftHanded = true }
        driver.play(400) { false }
        frame("remix-run")
        val ticks = driver.play(60 * 60 * 3) { screen() is Screen.Results }
        assertTrue("finished (after $ticks more ticks): ${screen()}", screen() is Screen.Results)
        val outcome = (screen() as Screen.Results).remix
        assertNotNull(outcome)
        assertTrue("a first finish is a best", outcome!!.newBest)
        frame("remix-results")

        // The best is in the progress and on disk, with its course.
        val best = view.withMenu { it!!.progress.remix.best(5) }
        assertNotNull(best)
        assertEquals(course, best!!.course)
        val saved = Progress.decode(context.getSharedPreferences("byrdman", 0).getString("progress", null))
        assertEquals(best, saved.remix.best(5))
        // Its ghost, written on the ghost thread.
        waitFor("the ghost saved", 5_000) { view.ghostsSaved == 1 }
        val ghost = Ghost.decode(File(ghostDir, "remix-5.txt").readText())
        assertNotNull(ghost)
        assertEquals(course, ghost!!.replay.course)

        // RACE BEST: the same course, with the ghost alongside.
        tap("continue")
        assertEquals(Screen.RemixMenu(5), screen())
        tap("remixBest")
        assertEquals(Screen.Playing(Remix.STAGE_ID, remix = course), screen())
        waitFor("the ghost loaded", 5_000) { view.withGhost { it } != null }
        // A new course of the same length has no ghost.
        tap("pause")
        tap("quit")
        tap("remixNew")
        val other = (screen() as Screen.Playing).remix!!
        Thread.sleep(1_000)
        if (other != course) assertEquals(null, view.withGhost { it })
    }
}
