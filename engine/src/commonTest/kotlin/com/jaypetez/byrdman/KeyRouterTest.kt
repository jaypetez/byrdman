package com.jaypetez.byrdman

import com.jaypetez.byrdman.KeyRouter.Where
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** Where each key goes, and when the game takes it (#171), without a view: the same on Android and iOS (#37). */
class KeyRouterTest {
    private val touch = TouchInput(slop = 40f, holdDelayMs = 60)
    private var where = Where.PLAYING
    private var backs = 0
    private var last = false

    private val router = KeyRouter(touch, host = object : KeyRouter.Host {
        override fun where() = where
        override fun wantsBack() = where != Where.MENUS || onSettings
        override fun back() {
            backs++
        }
    })

    /** On the menus: the title (no back) or Settings (back goes to the title). */
    private var onSettings = false

    private fun poll(now: Long): Input = touch.poll(now, last).also { last = it.jumpHeld }

    private fun press(code: GameKey, repeat: Int = 0) = router.key(code, down = true, repeatCount = repeat)
    private fun lift(code: GameKey) = router.key(code, down = false)

    @Test
    fun `Esc on the title is left to the system, down and up`() {
        where = Where.MENUS
        assertFalse(press(GameKey.ESCAPE))
        assertFalse(lift(GameKey.ESCAPE))
        assertEquals(0, backs)
    }

    @Test
    fun `Esc on a menu is back once, and its repeats and its up are taken too`() {
        where = Where.MENUS
        onSettings = true
        assertTrue(press(GameKey.ESCAPE))
        assertTrue("a held Esc repeats", press(GameKey.ESCAPE, repeat = 1))
        assertEquals("one back for one press", 1, backs)
        assertTrue("its up is the game's too", lift(GameKey.ESCAPE))
        // An up whose down the game didn't take (pressed before the app had focus) is left alone.
        assertFalse(lift(GameKey.ESCAPE))
    }

    @Test
    fun `Start pauses a run once per press and is left alone on the menus`() {
        where = Where.MENUS
        onSettings = true
        assertFalse("off a run", press(GameKey.PAD_MENU))
        assertEquals(0, backs)
        where = Where.PLAYING
        assertTrue(press(GameKey.PAD_MENU))
        assertTrue(press(GameKey.PAD_MENU, repeat = 1))
        assertTrue(lift(GameKey.PAD_MENU))
        assertEquals("pauses once", 1, backs)
        where = Where.PAUSED
        assertTrue(press(GameKey.PAD_MENU))
        assertEquals("and unpauses", 2, backs)
    }

    @Test
    fun `gamepad B and the play keys off a run are left to the system`() {
        for (w in listOf(Where.MENUS, Where.PAUSED)) {
            where = w
            assertFalse("B on $w falls back to back", press(GameKey.PAD_B))
            assertFalse(lift(GameKey.PAD_B))
            assertFalse("A on $w", press(GameKey.PAD_A))
            assertFalse("Space on $w", press(GameKey.SPACE))
        }
        assertEquals("nothing reached the game", Input.NONE, poll(16))
    }

    @Test
    fun `on a run the keys are the game's and auto-repeat adds nothing`() {
        assertTrue(press(GameKey.PAD_B))
        assertTrue(press(GameKey.PAD_B, repeat = 1))
        assertTrue(lift(GameKey.PAD_B))
        assertEquals(Input(jumpHeld = false, slide = true, throwSeed = false), poll(16))
        assertEquals("one slide for a held B", Input.NONE, poll(32))
    }

    @Test
    fun `a jump key lifting off a run still lets go`() {
        assertTrue(press(GameKey.SPACE))
        assertEquals(Input.JUMP, poll(16))
        where = Where.MENUS
        assertFalse(lift(GameKey.SPACE))
        assertEquals(Input.NONE, poll(32))
    }

    @Test
    fun `during the resume countdown the play keys are taken, so B can't pause again`() {
        where = Where.COUNTDOWN
        assertTrue("B is eaten, not back", press(GameKey.PAD_B))
        assertTrue(lift(GameKey.PAD_B))
        assertTrue(press(GameKey.PAD_X))
        assertEquals(0, backs)
        assertEquals("and does nothing to the game", Input.NONE, poll(16))
    }

    @Test
    fun `a jump key put down during the countdown and still down when it ends is a fresh press`() {
        where = Where.COUNTDOWN
        assertTrue(press(GameKey.SPACE))
        assertEquals("the countdown takes no input", Input.NONE, poll(16))
        where = Where.PLAYING
        touch.onCountdownEnded()
        assertEquals(Input.JUMP, poll(32))
        assertEquals("held while it stays down", Input.JUMP, poll(48))
        lift(GameKey.SPACE)
        assertEquals(Input.NONE, poll(64))
    }

    @Test
    fun `a jump key lifted before the countdown ends does nothing`() {
        where = Where.COUNTDOWN
        press(GameKey.SPACE)
        lift(GameKey.SPACE)
        where = Where.PLAYING
        touch.onCountdownEnded()
        assertEquals(Input.NONE, poll(16))
    }

    @Test
    fun `pausing forgets a jump key waiting on the countdown`() {
        where = Where.COUNTDOWN
        press(GameKey.SPACE)
        touch.reset() // paused again (resetTouch)
        where = Where.PLAYING
        touch.onCountdownEnded()
        assertEquals(Input.NONE, poll(16))
    }
}
