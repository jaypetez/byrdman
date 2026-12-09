package com.jaypetez.byrdman

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Two fingers on the glass (#211): a second finger presses PAUSE while the first holds a jump, and
 * menu buttons answer a tap while another finger rests on the screen. Kids hold the phone with a
 * thumb on it.
 */
@RunWith(AndroidJUnit4::class)
class MultiTouchE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView

    @Before
    fun endlessOpen() {
        // World 1 done (Endless open), the tutorial done.
        ApplicationProvider.getApplicationContext<android.content.Context>().getSharedPreferences("byrdman", 0).edit().clear()
            .putString("settings", "v=1;tutorialDone=1")
            .putString("progress", "v=8;1-1=1;1-2=1;1-3=1;1-4=1;1-5=1").commit()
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

    private fun screen() = view.withMenu { it!!.screen }

    private fun waitFor(what: String, ms: Long, cond: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (cond()) return
            Thread.sleep(20)
        }
        throw AssertionError("timed out waiting for $what (screen=${screen()})")
    }

    /** The middle of menu button [id], in the view's own pixels. */
    private fun centre(id: String): Pair<Float, Float> {
        val b = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == id } }
        return (b.left + b.right) / 2 to (b.top + b.bottom) / 2
    }

    /** A point on no button of the screen showing (where a resting thumb sits). */
    private fun emptySpot(): Pair<Float, Float> {
        val all = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()) }
        val w = view.width.toFloat()
        val h = view.height.toFloat()
        val candidates = listOf(0.05f to 0.5f, 0.05f to 0.95f, 0.95f to 0.95f, 0.5f to 0.97f, 0.3f to 0.6f)
        return candidates.map { (fx, fy) -> fx * w to fy * h }.first { p -> all.none { p in it } }
    }

    /** One touch event with [points] down (pointer ids 0, 1, ...), delivered to the view like the screen would. */
    private fun send(downTime: Long, action: Int, points: List<Pair<Float, Float>>) {
        val props = Array(points.size) { i ->
            MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER }
        }
        val coords = Array(points.size) { i ->
            MotionEvent.PointerCoords().apply { x = points[i].first; y = points[i].second; pressure = 1f; size = 1f }
        }
        val e = MotionEvent.obtain(
            downTime, SystemClock.uptimeMillis(), action, points.size, props, coords,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0,
        )
        InstrumentationRegistry.getInstrumentation().runOnMainSync { view.dispatchTouchEvent(e) }
        e.recycle()
    }

    /** Finger 0 rests at [rest]; finger 1 taps [at]; then finger 0 lifts. */
    private fun tapWithAThumbResting(rest: Pair<Float, Float>, at: Pair<Float, Float>) {
        val down = SystemClock.uptimeMillis()
        val second = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        send(down, MotionEvent.ACTION_DOWN, listOf(rest))
        Thread.sleep(100)
        send(down, MotionEvent.ACTION_POINTER_DOWN or second, listOf(rest, at))
        Thread.sleep(50)
        send(down, MotionEvent.ACTION_POINTER_UP or second, listOf(rest, at))
        Thread.sleep(100)
        send(down, MotionEvent.ACTION_UP, listOf(rest))
    }

    @Test
    fun aSecondFingerPausesAndATapAnswersWithAThumbResting() {
        launch()
        val (x, y) = centre("endless")
        val down = SystemClock.uptimeMillis()
        send(down, MotionEvent.ACTION_DOWN, listOf(x to y))
        send(down, MotionEvent.ACTION_UP, listOf(x to y))
        waitFor("endless on", 3_000) { screen() == Screen.Playing(null) }

        // (a) One finger holds in the play area, another presses PAUSE: the run pauses.
        val play = view.width * 0.7f to view.height * 0.6f
        tapWithAThumbResting(play, centre("pause"))
        waitFor("paused by the second finger", 2_000) { (screen() as? Screen.Playing)?.paused == true }

        // (b) On the pause menu, a thumb rests on empty space and another finger taps RESUME.
        tapWithAThumbResting(emptySpot(), centre("resume"))
        waitFor("resumed with a thumb resting", 2_000) { (screen() as? Screen.Playing)?.paused == false }

        // And on a menu screen: the same with SETTINGS from the pause menu, then its BACK.
        tapWithAThumbResting(play, centre("pause"))
        waitFor("paused again", 2_000) { (screen() as? Screen.Playing)?.paused == true }
        tapWithAThumbResting(emptySpot(), centre("settings"))
        waitFor("settings", 2_000) { screen() is Screen.Settings }
        tapWithAThumbResting(emptySpot(), centre("back"))
        waitFor("back on the pause menu", 2_000) { (screen() as? Screen.Playing)?.paused == true }
        assertTrue(screen() is Screen.Playing)
        assertEquals(null, (screen() as Screen.Playing).stageId)
    }
}
