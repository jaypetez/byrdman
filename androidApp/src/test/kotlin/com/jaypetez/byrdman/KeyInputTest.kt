package com.jaypetez.byrdman

import android.view.KeyEvent
import com.jaypetez.byrdman.core.Input
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Keyboard and gamepad keys reach the same latches as touches (#171). */
class KeyInputTest {
    private val t = TouchInput(slop = 40f, holdDelayMs = 60)
    private var last = false

    /** Polls like the game does, tracking what it saw as held. */
    private fun poll(now: Long): Input = t.poll(now, last).also { last = it.jumpHeld }

    @Test
    fun `the keys map to jump, slide, throw and pause`() {
        for (k in listOf(KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_BUTTON_A)) {
            assertEquals("key $k", KeyRouter.Action.JUMP, GameKeys.actionFor(k))
        }
        for (k in listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_BUTTON_B)) {
            assertEquals("key $k", KeyRouter.Action.SLIDE, GameKeys.actionFor(k))
        }
        for (k in listOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_BUTTON_X)) {
            assertEquals("key $k", KeyRouter.Action.THROW, GameKeys.actionFor(k))
        }
        assertEquals(KeyRouter.Action.PAUSE, GameKeys.actionFor(KeyEvent.KEYCODE_BUTTON_START))
        assertEquals("Esc is back", KeyRouter.Action.BACK, GameKeys.actionFor(KeyEvent.KEYCODE_ESCAPE))
        // The back key stays the system's (#134), and the menus' keys are untouched.
        assertNull(GameKeys.actionFor(KeyEvent.KEYCODE_BACK))
        assertNull(GameKeys.actionFor(KeyEvent.KEYCODE_VOLUME_UP))
    }

    @Test
    fun `a jump key held is a held jump until it lifts`() {
        t.onJumpKeyDown()
        assertEquals(Input.JUMP, poll(16))
        t.onJumpKeyDown() // auto-repeat: still the same press
        assertEquals(Input.JUMP, poll(32))
        assertEquals("held keys count as held for the tutorial", true, t.heldAtPoll)
        t.onJumpKeyUp()
        assertEquals(Input.NONE, poll(48))
    }

    @Test
    fun `a key pressed and lifted between two ticks still jumps for one tick`() {
        t.onJumpKeyDown()
        t.onJumpKeyUp()
        assertEquals(Input.JUMP, poll(16))
        assertEquals(Input.NONE, poll(32))
    }

    @Test
    fun `pressing again after a release is a new press edge`() {
        t.onJumpKeyDown()
        assertEquals(Input.JUMP, poll(16))
        t.onJumpKeyUp()
        t.onJumpKeyDown()
        assertEquals("a released tick first", Input.NONE, poll(32))
        assertEquals(Input.JUMP, poll(48))
    }

    @Test
    fun `slide and throw keys are one swipe each, and keep a held jump`() {
        t.onJumpKeyDown()
        assertEquals(Input.JUMP, poll(16))
        t.onSlideKey()
        assertEquals(Input(jumpHeld = true, slide = true, throwSeed = false), poll(32))
        t.onThrowKey()
        assertEquals(Input(jumpHeld = true, slide = false, throwSeed = true), poll(48))
        assertEquals(Input.JUMP, poll(64))
    }

    @Test
    fun `reset lets go of a held key`() {
        t.onJumpKeyDown()
        assertEquals(Input.JUMP, poll(16))
        t.reset()
        assertEquals(Input.NONE, poll(32))
        // The key lifting later (on the pause menu) changes nothing.
        t.onJumpKeyUp()
        assertEquals(Input.NONE, poll(48))
    }

    /** A finger put down at [time] and held still past the hold delay: a held jump. */
    private fun fingerHolds(time: Long) {
        t.onDown(100f, 100f, time)
        assertEquals(Input.JUMP, poll(time + 60))
    }

    @Test
    fun `a jump key going down while a finger holds is a new press edge`() {
        fingerHolds(0)
        t.onJumpKeyDown()
        assertEquals("a released tick first, like a second finger", Input.NONE, poll(76))
        assertEquals(Input.JUMP, poll(92))
    }

    @Test
    fun `the jump key lifting while a finger holds keeps the jump held`() {
        fingerHolds(0)
        t.onJumpKeyDown()
        assertEquals(Input.NONE, poll(76))
        assertEquals(Input.JUMP, poll(92))
        t.onJumpKeyUp()
        assertEquals("the finger still holds it", Input.JUMP, poll(108))
        assertEquals(Input.JUMP, poll(124))
        t.onUp()
        assertEquals(Input.NONE, poll(140))
    }

    @Test
    fun `a cancelled touch while a jump key is down keeps the jump held`() {
        t.onJumpKeyDown()
        assertEquals(Input.JUMP, poll(16))
        t.onDown(100f, 100f, 20)
        t.onCancel()
        assertEquals(Input.JUMP, poll(32))
        assertEquals(Input.JUMP, poll(48))
    }

    @Test
    fun `a swipe while a jump key is down slides and keeps the jump held`() {
        t.onJumpKeyDown()
        assertEquals(Input.JUMP, poll(16))
        t.onDown(100f, 100f, 20)
        t.onMove(100f, 200f, 30)
        t.onUp()
        assertEquals(Input(jumpHeld = true, slide = true, throwSeed = false), poll(32))
        assertEquals(Input.JUMP, poll(48))
    }

    @Test
    fun `swiping off a held finger jump while a jump key is down lets go of the finger, not the key`() {
        fingerHolds(0)
        t.onJumpKeyDown()
        assertEquals(Input.NONE, poll(76))
        assertEquals(Input.JUMP, poll(92))
        t.onMove(100f, 200f, 100)
        // No released tick: the key still holds the jump, so there is no new press (no double jump).
        assertEquals(Input(jumpHeld = true, slide = true, throwSeed = false), poll(108))
        assertEquals(Input.JUMP, poll(124))
    }

    @Test
    fun `a finger lifting while a jump key is down keeps the jump held`() {
        t.onJumpKeyDown()
        assertEquals(Input.JUMP, poll(16))
        t.onDown(100f, 100f, 20)
        t.onUp()
        assertEquals(Input.JUMP, poll(32))
        assertEquals(Input.JUMP, poll(48))
    }
}
