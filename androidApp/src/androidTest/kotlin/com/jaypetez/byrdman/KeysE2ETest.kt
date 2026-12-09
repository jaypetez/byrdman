package com.jaypetez.byrdman

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A keyboard or gamepad plays a run (#171): jump, slide, throw and pause, through the activity
 * like a real key. Gameplay keys only: the menus stay touch-only, and Esc and gamepad B off a run
 * fall back to the system's back.
 */
@RunWith(AndroidJUnit4::class)
class KeysE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    @Before
    fun endlessOpen() {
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
        waitFor("title", 3_000) { screen() == Screen.Title }
    }

    private fun screen() = view.withMenu { it!!.screen }
    private fun paused() = (screen() as? Screen.Playing)?.paused == true
    private fun running() = view.withMenu { it!!.running }

    private fun waitFor(what: String, ms: Long, cond: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (cond()) return
            Thread.sleep(20)
        }
        throw AssertionError("timed out waiting for $what (screen=${screen()})")
    }

    private fun tap(id: String) {
        val b = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == id } }
        val x = (b.left + b.right) / 2
        val y = (b.top + b.bottom) / 2
        val down = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            instrumentation.runOnMainSync { view.dispatchTouchEvent(e) }
            e.recycle()
        }
    }

    /** One key event from [source] (a keyboard or a gamepad), sent through the window like a real one. */
    private fun key(action: Int, code: Int, source: Int = InputDevice.SOURCE_KEYBOARD) {
        val now = SystemClock.uptimeMillis()
        instrumentation.sendKeySync(KeyEvent(now, now, action, code, 0, 0, -1, 0, 0, source))
    }

    private fun press(code: Int, source: Int = InputDevice.SOURCE_KEYBOARD) {
        key(KeyEvent.ACTION_DOWN, code, source)
        key(KeyEvent.ACTION_UP, code, source)
    }

    private fun startEndless() {
        tap("endless")
        waitFor("endless on", 3_000) { screen() == Screen.Playing(null) && running() }
        view.manualTicks = true
        view.step(2)
    }

    @Test
    fun aKeyboardJumpsSlidesThrowsAndPauses() {
        launch()
        startEndless()

        // Space held is a held jump; lifted, it lets go.
        key(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SPACE)
        view.step(1)
        assertTrue("Space down jumps", view.lastInput.jumpHeld)
        view.step(3)
        assertTrue("Space held stays held", view.lastInput.jumpHeld)
        key(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SPACE)
        view.step(1)
        assertFalse("Space up lets go", view.lastInput.jumpHeld)

        press(KeyEvent.KEYCODE_DPAD_DOWN)
        view.step(1)
        assertTrue("Down slides", view.lastInput.slide)
        press(KeyEvent.KEYCODE_DPAD_RIGHT)
        view.step(1)
        assertTrue("Right throws", view.lastInput.throwSeed)
        view.step(1)
        assertEquals("one key, one action", com.jaypetez.byrdman.core.Input.NONE, view.lastInput)

        // Esc is back (#134's rule): on a run it pauses.
        press(KeyEvent.KEYCODE_ESCAPE)
        waitFor("paused by Esc", 3_000) { paused() }
        // Keys on the pause menu do nothing to the game (the menus stay touch-only).
        val taken = view.inputsTaken
        press(KeyEvent.KEYCODE_SPACE)
        view.step(3)
        assertEquals("no game input while paused", taken, view.inputsTaken)
        assertTrue("still paused", paused())
        // Esc again unpauses, with the resume countdown, as back does.
        press(KeyEvent.KEYCODE_ESCAPE)
        waitFor("unpaused by Esc", 3_000) { screen() == Screen.Playing(null) }
        assertFalse("the countdown runs first", running())
    }

    @Test
    fun keysOffARunAreLeftToTheMenusAndTheSystem() {
        launch()
        tap("settings")
        waitFor("settings", 3_000) { screen() is Screen.Settings }
        // Jump, slide and throw keys do nothing on a menu (touch-only menus).
        press(KeyEvent.KEYCODE_SPACE)
        press(KeyEvent.KEYCODE_BUTTON_A, InputDevice.SOURCE_GAMEPAD)
        press(KeyEvent.KEYCODE_BUTTON_START, InputDevice.SOURCE_GAMEPAD)
        Thread.sleep(200)
        assertTrue("still on settings", screen() is Screen.Settings)
        // Gamepad B off a run is not the game's: it is left to the system, which falls back to back.
        var bDown = true
        var bUp = true
        instrumentation.runOnMainSync {
            bDown = view.gameKey(KeyEvent.KEYCODE_BUTTON_B, down = true)
            bUp = view.gameKey(KeyEvent.KEYCODE_BUTTON_B, down = false)
        }
        assertFalse("B down off a run is not eaten", bDown)
        assertFalse("B up off a run is not eaten", bUp)
        assertTrue("and does nothing itself", screen() is Screen.Settings)
        // Esc goes back, as the back key does.
        press(KeyEvent.KEYCODE_ESCAPE)
        waitFor("back to the title", 3_000) { screen() == Screen.Title }
    }

    @Test
    fun aGamepadsAJumpsBSlidesXThrowsAndStartPauses() {
        launch()
        startEndless()
        val pad = InputDevice.SOURCE_GAMEPAD

        press(KeyEvent.KEYCODE_BUTTON_A, pad)
        view.step(1)
        assertTrue("A jumps", view.lastInput.jumpHeld)
        view.step(1)
        press(KeyEvent.KEYCODE_BUTTON_B, pad)
        view.step(1)
        assertTrue("B slides", view.lastInput.slide)
        assertTrue("B on a run is not back", running())
        press(KeyEvent.KEYCODE_BUTTON_X, pad)
        view.step(1)
        assertTrue("X throws", view.lastInput.throwSeed)

        press(KeyEvent.KEYCODE_BUTTON_START, pad)
        waitFor("paused by Start", 2_000) { paused() }
        press(KeyEvent.KEYCODE_BUTTON_START, pad)
        waitFor("Start unpauses", 2_000) { screen() == Screen.Playing(null) && !paused() }
        assertFalse("with the resume countdown (#165)", running())
        view.step(80)
        assertTrue("the countdown ran out", running())
    }
}
