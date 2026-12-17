package com.jaypetez.byrdman

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The real app on a device: real touch events go through the screen into the game loop,
 * and the test reads the game's state to check what happened.
 */
@RunWith(AndroidJUnit4::class)
class GameplayE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView

    @Before
    fun clearBest() {
        ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSharedPreferences("byrdman", 0).edit().clear().commit()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
    }

    private fun launch(seed: Long = 42, stage: String? = null, autopilot: Boolean = false) {
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_SEED, seed)
            .putExtra(MainActivity.EXTRA_AUTOPILOT, autopilot)
        if (stage != null) intent.putExtra(MainActivity.EXTRA_STAGE, stage)
        scenario = ActivityScenario.launch(intent)
        scenario.onActivity { view = it.gameView }
        waitFor("surface ready", 10_000) { view.isShown && view.width > 0 }
    }

    /** Swaps in a hand-made level (top row first) so nothing else can interfere. */
    private fun useLevel(vararg rows: String) = view.setGame(Game.fromRows(*rows))

    private fun flatRows(width: Int = 2000, vararg above: String) =
        (above.map { it.padEnd(width, '.') } + "#".repeat(width) + "#".repeat(width)).toTypedArray()

    private fun phase() = view.withGame { it.phase }

    private fun waitFor(what: String, timeoutMs: Long, condition: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            if (condition()) return
            Thread.sleep(20)
        }
        throw AssertionError("Timed out after ${timeoutMs}ms waiting for: $what (phase=${phase()})")
    }

    private fun inject(downTime: Long, action: Int, x: Float, y: Float) {
        val e = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
        e.source = InputDevice.SOURCE_TOUCHSCREEN
        injectTouch(e, view)
        e.recycle()
    }

    private fun center(): Pair<Float, Float> {
        val loc = IntArray(2).also { view.getLocationOnScreen(it) }
        return loc[0] + view.width / 2f to loc[1] + view.height / 2f
    }

    /** A real finger: down, hold for [holdMs], up, in the middle of the game view. */
    private fun touch(holdMs: Long = 100) {
        val (x, y) = center()
        val down = SystemClock.uptimeMillis()
        inject(down, MotionEvent.ACTION_DOWN, x, y)
        Thread.sleep(holdMs)
        inject(down, MotionEvent.ACTION_UP, x, y)
    }

    private val swipeDistance get() = view.height / 4f

    // ---- lockstep (issue #53): the clock no longer moves the game, only [tickUntil] and
    // view.step do, and each touch has been handled before the next tick. A loaded emulator can
    // stretch the wall clock between two touch events, but never puts a tick between them.

    /** Injects one touch event and waits until the view has handled it. */
    private fun send(downTime: Long, eventTime: Long, action: Int, x: Float, y: Float) {
        val before = view.touchEvents
        val e = MotionEvent.obtain(downTime, eventTime, action, x, y, 0)
        e.source = InputDevice.SOURCE_TOUCHSCREEN
        injectTouch(e, view) { view.touchEvents > before }
        e.recycle()
        waitFor("the view to handle a touch", 2_000) { view.touchEvents > before }
    }

    /** A finger down in the middle of the view. Returns its down time. */
    private fun fingerDown(): Long {
        val (x, y) = center()
        val down = SystemClock.uptimeMillis()
        send(down, down, MotionEvent.ACTION_DOWN, x, y)
        return down
    }

    private fun fingerUp(down: Long) {
        val (x, y) = center()
        send(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y)
    }

    /**
     * A swipe of [dx], [dy] pixels in 5 moves, all stamped with the down time: by the events' own
     * clock the finger never stayed put long enough to become a held jump, however slowly they arrive.
     */
    private fun lockstepSwipe(dx: Float, dy: Float) {
        val (x, y) = center()
        val down = SystemClock.uptimeMillis()
        send(down, down, MotionEvent.ACTION_DOWN, x, y)
        for (i in 1..5) send(down, down, MotionEvent.ACTION_MOVE, x + dx * i / 5, y + dy * i / 5)
        send(down, down, MotionEvent.ACTION_UP, x + dx, y + dy)
    }

    /** Ticks the game one tick at a time until [cond] holds, failing after [max] ticks. */
    private fun tickUntil(what: String, max: Int, cond: (Game) -> Boolean) {
        var n = 0
        while (!view.withGame(cond)) {
            if (n++ >= max) throw AssertionError("not $what after $max ticks (phase=${phase()})")
            view.step()
        }
    }

    /** Switches to lockstep and starts the run with a tap. */
    private fun startInLockstep() {
        view.manualTicks = true
        assertEquals("waits for a tap", Phase.READY, phase())
        fingerUp(fingerDown())
        tickUntil("running", 5) { it.phase == Phase.RUNNING }
    }

    @Test
    fun tapStarts_idleRunDies_tapRestarts() {
        launch()
        Thread.sleep(500)
        assertEquals("waits for a tap", Phase.READY, phase())

        touch()
        waitFor("run to start", 3_000) { phase() == Phase.RUNNING }
        waitFor("run to end with no input", 60_000) { phase() == Phase.GAME_OVER }
        val (score, best) = view.withGame { it.score to it.best }
        assertTrue("scored for distance: $score", score > 0)
        assertEquals(score, best)

        Thread.sleep(Config.RESTART_DELAY_TICKS * 1000L / Config.TICKS_PER_SECOND + 300)
        touch()
        waitFor("second run to start", 3_000) { phase() == Phase.RUNNING }
        assertEquals(1, view.withGame { it.runIndex })
    }

    /**
     * #119: a test that takes over the clock waits for the frame being played to finish its ticks, so none of them
     * is counted as the test's own. [GameView.withGame] holds the lock a frame's ticks are played under.
     */
    @Test
    fun takingOverTheClockWaitsForTheFrameBeingPlayed() {
        launch()
        val taken = java.util.concurrent.CountDownLatch(1)
        val test = Thread {
            view.manualTicks = true
            taken.countDown()
        }
        val during = view.withGame {
            test.start()
            taken.await(500, java.util.concurrent.TimeUnit.MILLISECONDS)
        }
        assertTrue("taken over once the frame is done", taken.await(5, java.util.concurrent.TimeUnit.SECONDS))
        assertTrue("the clock was taken over in the middle of a frame", !during)
        val ticks = view.inputsTaken
        Thread.sleep(300)
        assertEquals("no clock tick after that", ticks, view.inputsTaken)
    }

    @Test
    fun holdingJumpsHigherThanTapping() {
        launch()
        useLevel(*flatRows())
        startInLockstep()

        /** The highest the bird gets after a tap ([holdTicks] 0) or a press held [holdTicks] ticks. */
        fun peakAfter(holdTicks: Int): Float {
            tickUntil("on the ground", 120) { it.player.onGround }
            val ground = view.withGame { it.player.y }
            val down = fingerDown()
            // A tap lifts before any tick; a hold stays put past the hold delay first (waiting
            // longer only makes it more surely a hold).
            if (holdTicks == 0) fingerUp(down) else SystemClock.sleep(TouchInput.DEFAULT_HOLD_DELAY_MS + 10)
            var peak = 0f
            repeat(80) { t ->
                if (holdTicks > 0 && t == holdTicks) fingerUp(down)
                view.step()
                peak = maxOf(peak, view.withGame { it.player.y } - ground)
            }
            return peak
        }

        val tap = peakAfter(0)
        val hold = peakAfter(30)
        assertEquals("still running on flat ground", Phase.RUNNING, phase())
        assertTrue("tap peak $tap", tap > 2f)
        assertTrue("hold peak $hold should be well above tap peak $tap", hold > tap * 2)
    }

    @Test
    fun leftHandedSwipeLeftThrows() {
        ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSharedPreferences("byrdman", 0).edit().putString("settings", "v=1;leftHanded=1").commit()
        launch()
        useLevel(*flatRows())
        startInLockstep()
        tickUntil("on the ground", 120) { it.player.onGround }
        lockstepSwipe(swipeDistance, 0f)
        view.step(20)
        assertEquals("a swipe right no longer throws", Config.START_SEEDS, view.withGame { it.seeds })
        lockstepSwipe(-swipeDistance, 0f)
        tickUntil("a seed thrown by swiping left", 5) { it.seeds == Config.START_SEEDS - 1 }
    }

    @Test
    fun swipeRightThrowsAndSwipeDownSlides() {
        launch()
        useLevel(*flatRows())
        startInLockstep()
        tickUntil("on the ground", 120) { it.player.onGround }

        lockstepSwipe(swipeDistance, 0f)
        tickUntil("a seed thrown", 5) { it.seeds == Config.START_SEEDS - 1 }
        repeat(30) {
            assertTrue("the swipe did not jump", view.withGame { it.player.onGround })
            view.step()
        }

        lockstepSwipe(0f, swipeDistance)
        tickUntil("sliding", 5) { it.player.sliding }
    }

    @Test
    fun autopilotFinishesTheTrainingStage() {
        launch(stage = "0-1", autopilot = true)
        waitFor("stage finished", 90_000) { phase() == Phase.FINISHED }
        val result = view.withGame { it.result }!!
        assertTrue("stars ${result.stars}", result.stars >= 2)
        assertEquals(0, result.deaths)
    }

    @Test
    fun autopilotFinishesTheObstacleCourse() {
        launch(stage = "0-2", autopilot = true)
        waitFor("stage finished", 90_000) { phase() == Phase.FINISHED }
        val result = view.withGame { it.result }!!
        assertEquals(0, result.deaths)
        assertEquals(0, result.heartsLost)
    }

    @Test
    fun autopilotFinishesCritters() {
        launch(stage = "0-3", autopilot = true)
        waitFor("stage finished", 90_000) { phase() == Phase.FINISHED }
        val result = view.withGame { it.result }!!
        assertEquals(0, result.deaths)
    }

    @Test
    fun autopilotPlaysEndless() {
        launch(seed = 7, autopilot = true)
        waitFor("autopilot to start the run", 3_000) { phase() == Phase.RUNNING }
        Thread.sleep(20_000)
        val (phase, coins) = view.withGame { it.phase to it.coinsCollected }
        assertEquals("autopilot survives 20 s on device", Phase.RUNNING, phase)
        assertTrue("coins $coins", coins > 0)

        // Hand control back to a player who does nothing: the run ends.
        view.autopilotEnabled = false
        waitFor("run to end without input", 60_000) { phase() == Phase.GAME_OVER }
    }
}
