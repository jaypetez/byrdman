package com.jaypetez.byrdman

import android.view.KeyEvent
import com.jaypetez.byrdman.KeyRouter.Where
import com.jaypetez.byrdman.core.Input
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where each key goes, and when the game takes it (#171), without a view. */
class KeyRouterTest {
    private val touch = TouchInput(slop = 40f, holdDelayMs = 60)
    private var where = Where.PLAYING
    private var backs = 0
    private var last = false

    private val router = KeyRouter(touch, actionFor = GameKeys::actionFor, host = object : KeyRouter.Host {
        override fun where() = where
        override fun wantsBack() = where != Where.MENUS || onSettings
        override fun back() {
            backs++
        }
    })

    /** On the menus: the title (no back) or Settings (back goes to the title). */
    private var onSettings = false

    private fun poll(now: Long): Input = touch.poll(now, last).also { last = it.jumpHeld }

    private fun press(code: Int, repeat: Int = 0) = router.key(code, down = true, repeatCount = repeat)
    private fun lift(code: Int) = router.key(code, down = false)

    @Test
    fun `Esc on the title is left to the system, down and up`() {
        where = Where.MENUS
        assertFalse(press(KeyEvent.KEYCODE_ESCAPE))
        assertFalse(lift(KeyEvent.KEYCODE_ESCAPE))
        assertEquals(0, backs)
    }

    @Test
    fun `Esc on a menu is back once, and its repeats and its up are taken too`() {
        where = Where.MENUS
        onSettings = true
        assertTrue(press(KeyEvent.KEYCODE_ESCAPE))
        assertTrue("a held Esc repeats", press(KeyEvent.KEYCODE_ESCAPE, repeat = 1))
        assertEquals("one back for one press", 1, backs)
        assertTrue("its up is the game's too", lift(KeyEvent.KEYCODE_ESCAPE))
        // An up whose down the game didn't take (pressed before the app had focus) is left alone.
        assertFalse(lift(KeyEvent.KEYCODE_ESCAPE))
    }

    @Test
    fun `Start pauses a run once per press and is left alone on the menus`() {
        where = Where.MENUS
        onSettings = true
        assertFalse("off a run", press(KeyEvent.KEYCODE_BUTTON_START))
        assertEquals(0, backs)
        where = Where.PLAYING
        assertTrue(press(KeyEvent.KEYCODE_BUTTON_START))
        assertTrue(press(KeyEvent.KEYCODE_BUTTON_START, repeat = 1))
        assertTrue(lift(KeyEvent.KEYCODE_BUTTON_START))
        assertEquals("pauses once", 1, backs)
        where = Where.PAUSED
        assertTrue(press(KeyEvent.KEYCODE_BUTTON_START))
        assertEquals("and unpauses", 2, backs)
    }

    @Test
    fun `gamepad B and the play keys off a run are left to the system`() {
        for (w in listOf(Where.MENUS, Where.PAUSED)) {
            where = w
            assertFalse("B on $w falls back to back", press(KeyEvent.KEYCODE_BUTTON_B))
            assertFalse(lift(KeyEvent.KEYCODE_BUTTON_B))
            assertFalse("A on $w", press(KeyEvent.KEYCODE_BUTTON_A))
            assertFalse("Space on $w", press(KeyEvent.KEYCODE_SPACE))
        }
        assertEquals("nothing reached the game", Input.NONE, poll(16))
    }

    @Test
    fun `on a run the keys are the game's and auto-repeat adds nothing`() {
        assertTrue(press(KeyEvent.KEYCODE_BUTTON_B))
        assertTrue(press(KeyEvent.KEYCODE_BUTTON_B, repeat = 1))
        assertTrue(lift(KeyEvent.KEYCODE_BUTTON_B))
        assertEquals(Input(jumpHeld = false, slide = true, throwSeed = false), poll(16))
        assertEquals("one slide for a held B", Input.NONE, poll(32))
    }

    @Test
    fun `a jump key lifting off a run still lets go`() {
        assertTrue(press(KeyEvent.KEYCODE_SPACE))
        assertEquals(Input.JUMP, poll(16))
        where = Where.MENUS
        assertFalse(lift(KeyEvent.KEYCODE_SPACE))
        assertEquals(Input.NONE, poll(32))
    }

    @Test
    fun `during the resume countdown the play keys are taken, so B can't pause again`() {
        where = Where.COUNTDOWN
        assertTrue("B is eaten, not back", press(KeyEvent.KEYCODE_BUTTON_B))
        assertTrue(lift(KeyEvent.KEYCODE_BUTTON_B))
        assertTrue(press(KeyEvent.KEYCODE_BUTTON_X))
        assertEquals(0, backs)
        assertEquals("and does nothing to the game", Input.NONE, poll(16))
    }

    @Test
    fun `a jump key put down during the countdown and still down when it ends is a fresh press`() {
        where = Where.COUNTDOWN
        assertTrue(press(KeyEvent.KEYCODE_SPACE))
        assertEquals("the countdown takes no input", Input.NONE, poll(16))
        where = Where.PLAYING
        touch.onCountdownEnded()
        assertEquals(Input.JUMP, poll(32))
        assertEquals("held while it stays down", Input.JUMP, poll(48))
        lift(KeyEvent.KEYCODE_SPACE)
        assertEquals(Input.NONE, poll(64))
    }

    @Test
    fun `a jump key lifted before the countdown ends does nothing`() {
        where = Where.COUNTDOWN
        press(KeyEvent.KEYCODE_SPACE)
        lift(KeyEvent.KEYCODE_SPACE)
        where = Where.PLAYING
        touch.onCountdownEnded()
        assertEquals(Input.NONE, poll(16))
    }

    @Test
    fun `pausing forgets a jump key waiting on the countdown`() {
        where = Where.COUNTDOWN
        press(KeyEvent.KEYCODE_SPACE)
        touch.reset() // paused again (resetTouch)
        where = Where.PLAYING
        touch.onCountdownEnded()
        assertEquals(Input.NONE, poll(16))
    }
}
