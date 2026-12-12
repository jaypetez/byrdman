package com.jaypetez.byrdman

import com.jaypetez.byrdman.KeyRouter.Where
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.testing.assertEquals
import kotlin.test.Test

/**
 * Jump is bound to several keys; a held jump lasts until the last of them lifts (#68), not until
 * any one does. Keys are the shared [GameKey]s (#37).
 */
class KeyRouterJumpHoldTest {
    private val touch = TouchInput(slop = 40f, holdDelayMs = 60)
    private var where = Where.PLAYING
    private var last = false

    private val router = KeyRouter(touch, host = object : KeyRouter.Host {
        override fun where() = where
        override fun wantsBack() = where != Where.MENUS
        override fun back() = Unit
    })

    private fun poll(now: Long): Input = touch.poll(now, last).also { last = it.jumpHeld }

    private fun press(code: GameKey, repeat: Int = 0) = router.key(code, down = true, repeatCount = repeat)
    private fun lift(code: GameKey) = router.key(code, down = false)

    @Test
    fun `a held jump stays held while another jump key taps and lets go when the last lifts`() {
        press(PAD_A)
        assertEquals(Input.JUMP, poll(16))
        press(UP) // the stick nudged up and back to centre
        lift(UP)
        assertEquals("pad A is still down", Input.JUMP, poll(32))
        assertEquals(Input.JUMP, poll(48))
        lift(PAD_A)
        assertEquals("the last jump key lifted", Input.NONE, poll(64))
    }

    @Test
    fun `either key can lift first`() {
        press(SPACE)
        assertEquals(Input.JUMP, poll(16))
        press(PAD_A) // the jump is already held by a key: no new press, no released tick
        assertEquals(Input.JUMP, poll(32))
        assertEquals(Input.JUMP, poll(48))
        lift(SPACE)
        assertEquals(Input.JUMP, poll(64))
        lift(PAD_A)
        assertEquals(Input.NONE, poll(80))
    }

    @Test
    fun `auto-repeat and a doubled up don't miscount`() {
        press(PAD_A)
        press(PAD_A, repeat = 1)
        press(PAD_A, repeat = 2)
        assertEquals(Input.JUMP, poll(16)) // the press is seen, so later ticks show only the hold
        press(SPACE)
        assertEquals(Input.JUMP, poll(32))
        lift(SPACE)
        lift(SPACE) // an up the game already saw
        assertEquals("pad A is still down", Input.JUMP, poll(48))
        assertEquals(Input.JUMP, poll(64))
        lift(PAD_A)
        assertEquals(Input.NONE, poll(80))
    }

    @Test
    fun `a key held through a pause is forgotten so it can't keep a later jump held`() {
        press(PAD_A)
        assertEquals(Input.JUMP, poll(16))
        touch.reset() // paused and back (resetTouch)
        assertEquals(Input.NONE, poll(32))
        press(SPACE)
        assertEquals(Input.JUMP, poll(48))
        lift(PAD_A) // still down from before the pause: not the jump that is held now
        assertEquals(Input.JUMP, poll(64))
        lift(SPACE)
        assertEquals(Input.NONE, poll(80))
    }

    @Test
    fun `a key held through a pause doesn't count as down so a later jump's key lets go`() {
        press(PAD_A)
        assertEquals(Input.JUMP, poll(16))
        touch.reset() // paused and back (resetTouch); pad A stays down
        assertEquals(Input.NONE, poll(32))
        press(SPACE)
        assertEquals(Input.JUMP, poll(48))
        lift(SPACE)
        assertEquals("the jump that pad A started was forgotten by the pause", Input.NONE, poll(64))
    }

    @Test
    fun `a lone jump key lifting still lets go after a reset or off a run`() {
        press(SPACE)
        assertEquals(Input.JUMP, poll(16))
        touch.reset()
        assertEquals(Input.NONE, poll(32))
        press(SPACE) // pressed again after the reset, then lifted: a quick tap
        lift(SPACE)
        lift(UP) // an up with no down at all (pressed before the app had focus)
        assertEquals(Input.JUMP, poll(48))
        assertEquals(Input.NONE, poll(64))
        press(PAD_A)
        assertEquals(Input.JUMP, poll(80))
        where = Where.MENUS
        lift(PAD_A) // lifted off a run: still let go
        assertEquals(Input.NONE, poll(96))
    }

    @Test
    fun `a second jump key put down during the countdown keeps the first waiting`() {
        where = Where.COUNTDOWN
        press(PAD_A)
        press(UP)
        lift(UP)
        where = Where.PLAYING
        touch.onCountdownEnded()
        assertEquals("pad A, still down, is the press", Input.JUMP, poll(16))
        lift(PAD_A)
        assertEquals(Input.NONE, poll(32))
    }

    @Test
    fun `two platform keys that are one GameKey are told apart by their id`() {
        // Android's Enter (66) and numpad Enter (160) are both GameKey.ENTER.
        router.key(GameKey.ENTER, down = true, id = 66)
        assertEquals(Input.JUMP, poll(16))
        router.key(GameKey.ENTER, down = true, id = 160)
        router.key(GameKey.ENTER, down = false, id = 160)
        assertEquals("main Enter is still down", Input.JUMP, poll(32))
        router.key(GameKey.ENTER, down = false, id = 66)
        assertEquals(Input.NONE, poll(48))
    }

    private companion object {
        val PAD_A = GameKey.PAD_A
        val SPACE = GameKey.SPACE
        val UP = GameKey.UP
        val PAD_B = GameKey.PAD_B
    }
}
