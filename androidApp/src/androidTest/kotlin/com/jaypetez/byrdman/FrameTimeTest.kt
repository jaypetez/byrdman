package com.jaypetez.byrdman

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Phase
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Frame time on the busiest stage (#30): the Clockwork Tower's 10-4 (belts, gears, pendulums, bells, critters and pistons at once), played by the autopilot on
 * the real SurfaceView, its loop measured as the game counts it ([GameView.loopNanos],
 * [GameView.hitchNanos]) over a few seconds, and one frame recorded and replayed onto a bitmap timed
 * on its own. The numbers go to the instrumentation's status and the log (tag `FrameTime`), for
 * comparing a renderer change before and after; the test only checks the loop kept running.
 */
@RunWith(AndroidJUnit4::class)
class FrameTimeTest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
    }

    private fun waitFor(what: String, ms: Long, cond: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (cond()) return
            Thread.sleep(20)
        }
        throw AssertionError("timed out waiting for $what")
    }

    @Test
    fun theBusiestStageKeepsItsFrameTime() {
        // A measurement, not a check: an emulator's timing says nothing alone. Run it before and after on byrdman_render.
        assumeTrue("run with -e frametime 1", InstrumentationRegistry.getArguments().getString("frametime") == "1")
        ApplicationProvider.getApplicationContext<android.content.Context>().getSharedPreferences("byrdman", 0).edit()
            .clear().putString("settings", "v=1").commit()
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_STAGE, STAGE)
            .putExtra(MainActivity.EXTRA_AUTOPILOT, true)
        scenario = ActivityScenario.launch(intent)
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
        waitFor("running", 10_000) { view.withGame { it.phase == Phase.RUNNING && it.tick > 30 } }
        Thread.sleep(1_000) // past the start's first frames
        val (s0, l0, h0) = view.withGame { Triple(it.steps, view.loopNanos, view.hitchNanos) }
        val wall0 = SystemClock.uptimeMillis()
        Thread.sleep(MEASURE_MS)
        val (s1, l1, h1) = view.withGame { Triple(it.steps, view.loopNanos, view.hitchNanos) }
        val wall = SystemClock.uptimeMillis() - wall0
        val loopMs = (l1 - l0) / 1e6
        val hitchMs = (h1 - h0) / 1e6
        // One frame recorded and replayed onto a bitmap, timed alone (the renderer's own cost).
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        repeat(30) { view.drawFrame(canvas) }
        val t0 = System.nanoTime()
        repeat(DRAWS) { view.drawFrame(canvas) }
        val drawUs = (System.nanoTime() - t0) / 1e3 / DRAWS
        val line = "stage $STAGE ${view.width}x${view.height}: wall ${wall} ms, loop ${"%.1f".format(loopMs)} ms, hitch ${"%.1f".format(hitchMs)} ms " +
            "(${"%.2f".format(100 * hitchMs / loopMs)} %), ticks ${s1 - s0}, drawFrame on a bitmap ${"%.0f".format(drawUs)} us"
        Log.i("FrameTime", line)
        InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply { putString("FrameTime", line) })
        assertTrue("the loop ran: $line", loopMs > 0 && s1 > s0)
    }

    companion object {
        const val STAGE = "10-4"
        const val MEASURE_MS = 8_000L
        const val DRAWS = 200
    }
}
