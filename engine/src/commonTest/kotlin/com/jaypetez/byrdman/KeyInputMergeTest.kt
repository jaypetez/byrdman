package com.jaypetez.byrdman

import com.jaypetez.byrdman.KeyRouter.Where
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/**
 * Keys from several devices merged into single presses, a stick as keys, and B falling back to back
 * (#37): what Android's system does for its keys, done for iOS in shared code.
 */
class KeyInputMergeTest {
    private val touch = TouchInput(slop = 40f, holdDelayMs = 60)
    private var where = Where.PLAYING
    private var routerBacks = 0
    private var fallbackBacks = 0
    private var last = false

    private val router = KeyRouter(touch, host = object : KeyRouter.Host {
        override fun where() = where
        override fun wantsBack() = true
        override fun back() {
            routerBacks++
        }
    })

    private val keys = KeyInput(router) {
        fallbackBacks++
        true
    }

    private fun poll(now: Long): Input = touch.poll(now, last).also { last = it.jumpHeld }

    private val keyboard = 0
    private val pad = 1
    private val stick = 2

    @Test
    fun `one key held by two sources is one press let go when both let go`() {
        assertTrue(keys.key(GameKey.UP, keyboard, down = true))
        assertEquals(Input.JUMP, poll(16))
        assertTrue(keys.key(GameKey.UP, pad, down = true))
        assertTrue(keys.key(GameKey.UP, keyboard, down = false))
        assertEquals("the pad still holds the jump", Input.JUMP, poll(32))
        assertTrue(keys.isDown(GameKey.UP))
        keys.key(GameKey.UP, pad, down = false)
        assertEquals(Input.NONE, poll(48))
        assertFalse(keys.isDown(GameKey.UP))
    }

    @Test
    fun `one key reported twice by the same source is still one press and its second release does nothing`() {
        // GCKeyboard and UIKit's presses both report a key, as one source.
        keys.key(GameKey.DOWN, keyboard, down = true)
        assertFalse("already down", keys.key(GameKey.DOWN, keyboard, down = true))
        assertEquals(Input(jumpHeld = false, slide = true, throwSeed = false), poll(16))
        assertEquals("one slide", Input.NONE, poll(32))
        keys.key(GameKey.DOWN, keyboard, down = false)
        assertFalse("nothing holds it", keys.key(GameKey.DOWN, keyboard, down = false))
    }

    @Test
    fun `a stick past half way is a key and lets go only once well back`() {
        keys.stick(stick, 0f, 0.45f)
        assertEquals("not far enough", Input.NONE, poll(16))
        keys.stick(stick, 0f, 0.6f)
        assertEquals(Input.JUMP, poll(32))
        keys.stick(stick, 0f, 0.4f)
        assertEquals("between the two: still held", Input.JUMP, poll(48))
        keys.stick(stick, 0f, 0.2f)
        assertEquals(Input.NONE, poll(64))
        keys.stick(stick, 0f, -0.9f)
        assertEquals("down is a slide", Input(jumpHeld = false, slide = true, throwSeed = false), poll(80))
        keys.stick(stick, 0.9f, 0f)
        assertEquals("let go of down; right is a throw", Input(jumpHeld = false, slide = false, throwSeed = true), poll(96))
        assertFalse(keys.isDown(GameKey.DOWN))
        assertTrue(keys.isDown(GameKey.RIGHT))
        keys.stick(stick, -1f, 0f)
        assertFalse("left is no key", keys.isDown(GameKey.RIGHT))
    }

    @Test
    fun `B the game doesn't take is back once per press`() {
        where = Where.MENUS
        assertTrue(keys.key(GameKey.PAD_B, pad, down = true))
        assertFalse(keys.key(GameKey.PAD_B, pad, down = false))
        assertEquals(1, fallbackBacks)
        where = Where.PAUSED
        keys.key(GameKey.PAD_B, pad, down = true)
        keys.key(GameKey.PAD_B, pad, down = false)
        assertEquals("on the pause menu B unpauses, as Android's back", 2, fallbackBacks)
        where = Where.PLAYING
        keys.key(GameKey.PAD_B, pad, down = true)
        assertEquals("on a run B is a slide, not back", 2, fallbackBacks)
        assertEquals(Input(jumpHeld = false, slide = true, throwSeed = false), poll(16))
        where = Where.COUNTDOWN
        keys.key(GameKey.PAD_B, pad, down = false)
        keys.key(GameKey.PAD_B, pad, down = true)
        assertEquals("the countdown eats it", 2, fallbackBacks)
        // Other unused keys (A on a menu) aren't back.
        where = Where.MENUS
        assertFalse(keys.key(GameKey.PAD_A, pad, down = true))
        assertEquals(2, fallbackBacks)
        assertEquals("the router's own back was never used", 0, routerBacks)
    }

    @Test
    fun `menu pauses and Esc is back through the shared router`() {
        keys.key(GameKey.PAD_MENU, pad, down = true)
        assertEquals(1, routerBacks)
        keys.key(GameKey.ESCAPE, keyboard, down = true)
        assertEquals(2, routerBacks)
    }

    @Test
    fun `a disconnected controller lets go of its keys and its stick`() {
        keys.key(GameKey.PAD_A, pad, down = true)
        keys.stick(stick, 0f, 1f)
        keys.key(GameKey.UP, keyboard, down = true)
        assertEquals(Input.JUMP, poll(16))
        keys.releaseSource(stick)
        assertTrue("the keyboard's Up still holds Up", keys.isDown(GameKey.UP))
        keys.releaseSource(pad)
        assertFalse(keys.isDown(GameKey.PAD_A))
        // The keyboard's Up is a jump key still down, so the jump holds (#68) until it lets go too.
        assertEquals(Input.JUMP, poll(32))
        keys.key(GameKey.UP, keyboard, down = false)
        assertFalse(keys.isDown(GameKey.UP))
        assertEquals(Input.NONE, poll(48))
        // Reconnected: the stick pushed again is a fresh press.
        keys.stick(stick, 0f, 1f)
        assertTrue(keys.isDown(GameKey.UP))
    }

    @Test
    fun `after releaseAll a key still held is pressed fresh and its late release is ignored`() {
        keys.key(GameKey.SPACE, keyboard, down = true)
        assertEquals(Input.JUMP, poll(16))
        // The app lost focus: the game let go (a pause) and so does the merge, sending nothing.
        touch.reset()
        keys.releaseAll()
        assertFalse(keys.isDown(GameKey.SPACE))
        assertFalse("its release arrives late: nothing holds it", keys.key(GameKey.SPACE, keyboard, down = false))
        assertTrue(keys.key(GameKey.SPACE, keyboard, down = true))
        assertTrue(keys.isDown(GameKey.SPACE))
    }

    @Test
    fun `sources out of range are refused`() {
        for (bad in listOf(-1, KeyInput.MAX_SOURCES)) {
            var threw = false
            try {
                keys.key(GameKey.SPACE, bad, down = true)
            } catch (e: IllegalArgumentException) {
                threw = true
            }
            assertTrue("source $bad", threw)
        }
    }
}
