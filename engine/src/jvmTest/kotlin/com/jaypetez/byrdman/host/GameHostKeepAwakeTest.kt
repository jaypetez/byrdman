package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.GameKey
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * When the iOS app keeps the screen on (#98), by Android's rule (#223, MainActivity.keepScreenAwake): from
 * the last touch or key for 5 minutes, then the phone may sleep. The app copies [GameHost.keepAwake] to
 * UIKit after each frame.
 */
class GameHostKeepAwakeTest {
    private var now = 500_000_000_000L // a phone that has been on for a while, not a clock at 0

    private fun host(): GameHost = GameHost(JvmImages, Menu(Content.default, Progress(), Settings(tutorialDone = true))).also {
        it.layout(2556, 1179, 3f)
    }

    /** [seconds] go by, a frame each second. */
    private fun wait(h: GameHost, seconds: Int) = repeat(seconds) {
        now += 1_000_000_000L
        h.frame(now)
    }

    /** A host left alone until its screen may sleep. */
    private fun asleep(): GameHost = host().also { h ->
        wait(h, 1 + FIVE_MINUTES)
        assertFalse(h.keepAwake, "idle for 5 minutes")
    }

    @Test
    fun theScreenStaysOnForFiveIdleMinutesThenMaySleep() {
        assertEquals(FIVE_MINUTES * 1000L, GameHost.KEEP_AWAKE_IDLE_MS)
        val h = host()
        wait(h, 1)
        assertTrue(h.keepAwake, "on from the first frame")
        wait(h, 67)
        assertTrue(h.keepAwake, "on through the credits flight's 67 hands-free seconds")
        wait(h, FIVE_MINUTES - 68)
        assertTrue(h.keepAwake, "on until 5 minutes are up")
        wait(h, 1)
        assertFalse(h.keepAwake, "off at 5 minutes")
        wait(h, 60)
        assertFalse(h.keepAwake, "and it stays off")
    }

    @Test
    fun anyInputKeepsItOnForAnotherFiveMinutes() {
        val inputs = listOf<Pair<String, (GameHost) -> Unit>>(
            "a finger down" to { it.touchDown(1, 5f, 5f, 0) },
            "a finger moving" to { it.touchMove(1, 6f, 5f, 0) },
            "a finger up" to { it.touchUp(1, 5f, 5f) },
            "a key" to { it.keyboardKey(GameKey.SPACE, down = true) },
            "a key let go" to { it.keyboardKey(GameKey.SPACE, down = false) },
            "a pad's button" to { it.controllerKey(0, GameKey.PAD_A, down = true) },
            "a stick pushed up" to { it.controllerStick(0, 0f, 1f) },
            "a stick pushed left" to { it.controllerStick(0, -1f, 0f) },
            "a key the game doesn't use" to { it.noteInput() },
            "the right stick pushed down" to { it.noteStick(0f, -1f) },
            "coming back to the app" to { it.becameActive() },
        )
        for ((what, act) in inputs) {
            val h = asleep()
            act(h)
            wait(h, 1)
            assertTrue(h.keepAwake, "$what turns it back on")
            wait(h, FIVE_MINUTES - 1)
            assertTrue(h.keepAwake, "$what: on for 5 minutes more")
            wait(h, 1)
            assertFalse(h.keepAwake, "$what: then off again")
        }
    }

    @Test
    fun aRestingStickDoesNotKeepItOn() {
        val h = asleep()
        h.controllerStick(0, 0.05f, -0.05f)
        h.noteStick(-0.05f, 0.05f)
        wait(h, 1)
        assertFalse(h.keepAwake, "a worn stick's drift isn't a player")
    }

    @Test
    fun timeAwayFromTheAppDoesNotCount() {
        val h = host()
        wait(h, 10)
        now += 3_600_000_000_000L // an hour in the background: no frames
        h.becameActive()
        wait(h, 1)
        assertTrue(h.keepAwake, "on again from the first frame back")
    }

    private companion object {
        const val FIVE_MINUTES = 5 * 60
    }
}
