package com.jaypetez.byrdman

import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.testing.assertEquals
import kotlin.test.Test

class TouchInputTest {
    private val t = TouchInput(slop = 40f, holdDelayMs = 60)
    private var last = false

    /** Polls like the game does, tracking what it saw as held. */
    private fun poll(now: Long): Input = t.poll(now, last).also { last = it.jumpHeld }

    @Test
    fun `a quick tap holds for exactly one tick`() {
        t.onDown(100f, 100f, 0)
        t.onUp()
        assertEquals(Input.JUMP, poll(10))
        assertEquals(Input.NONE, poll(26))
    }

    @Test
    fun `a still finger becomes a held jump after the delay and stays held`() {
        t.onDown(100f, 100f, 0)
        assertEquals(Input.NONE, poll(16))
        assertEquals(Input.NONE, poll(32))
        assertEquals(Input.JUMP, poll(64))
        assertEquals(Input.JUMP, poll(500))
        t.onUp()
        assertEquals(Input.NONE, poll(516))
    }

    @Test
    fun `heldAtPoll says whether that poll's input was a held finger`() {
        t.onDown(100f, 100f, 0)
        t.onUp()
        assertEquals(Input.JUMP, poll(10))
        assertEquals("a quick tap is never held", false, t.heldAtPoll)
        t.onDown(100f, 100f, 100)
        poll(120)
        assertEquals("not yet a hold", false, t.heldAtPoll)
        assertEquals(Input.JUMP, poll(170))
        assertEquals(true, t.heldAtPoll)
        // The finger lifts right after the poll: what that poll saw stays put.
        t.onUp()
        assertEquals("the lift after the poll doesn't change what it saw", true, t.heldAtPoll)
        poll(186)
        assertEquals(false, t.heldAtPoll)
        t.onDown(100f, 100f, 300)
        t.onMove(100f, 160f, 320)
        poll(400)
        assertEquals("a swipe is not a hold", false, t.heldAtPoll)
    }

    @Test
    fun `swipe down slides and does not jump`() {
        t.onDown(100f, 100f, 0)
        t.onMove(102f, 150f, 30)
        assertEquals(Input.SLIDE, poll(33))
        t.onUp()
        assertEquals(Input.NONE, poll(50))
        assertEquals(Input.NONE, poll(66))
    }

    @Test
    fun `swipe right throws and does not jump`() {
        t.onDown(100f, 100f, 0)
        t.onMove(150f, 95f, 30)
        assertEquals(Input.THROW, poll(33))
        t.onMove(250f, 95f, 40) // still moving: no second throw
        t.onUp()
        assertEquals(Input.NONE, poll(50))
    }

    @Test
    fun `swipe down while holding a jump lets go and fast-falls`() {
        t.onDown(100f, 100f, 0)
        assertEquals(Input.JUMP, poll(70))
        t.onMove(100f, 170f, 200)
        assertEquals(Input(jumpHeld = false, slide = true), poll(216))
        assertEquals(Input.NONE, poll(232))
    }

    @Test
    fun `a slow swipe down slides and does not hop`() {
        t.onDown(100f, 100f, 0)
        t.onMove(100f, 110f, 70) // still within the slop after the hold delay: a jump press
        t.onMove(100f, 175f, 90) // then the swipe
        assertEquals(Input.SLIDE, poll(100))
        t.onUp()
        assertEquals(Input.NONE, poll(116))
    }

    @Test
    fun `switching to the other finger is not a swipe`() {
        t.onDown(300f, 500f, 0)
        assertEquals(Input.JUMP, poll(70))
        t.onSecondDown(2)
        assertEquals(Input.NONE, poll(86))
        assertEquals(Input.JUMP, poll(102)) // the double jump
        t.onSwitchFinger(2, 1800f, 500f) // the first finger lifts; follow the second
        t.onMove(1805f, 503f, 120)
        assertEquals(Input.JUMP, poll(134))
    }

    @Test
    fun `reset lets go of a held finger so nothing stays held after a pause`() {
        t.onDown(100f, 100f, 0)
        assertEquals(Input.JUMP, poll(70))
        t.reset() // play stopped while the finger was down
        assertEquals(Input.NONE, poll(86))
        t.onUp() // the lift arrives later: still nothing held
        assertEquals(Input.NONE, poll(102))
        assertEquals(Input.NONE, poll(118))
    }

    @Test
    fun `small wobbles are not swipes`() {
        t.onDown(100f, 100f, 0)
        t.onMove(120f, 120f, 30)
        assertEquals(Input.NONE, poll(33))
        assertEquals(Input.JUMP, poll(70))
    }

    @Test
    fun `lift and re-touch within one tick still gives a released tick`() {
        t.onDown(100f, 100f, 0)
        assertEquals(Input.JUMP, poll(70))
        t.onUp()
        t.onDown(100f, 100f, 75)
        t.onUp()
        assertEquals(Input.NONE, poll(86))
        assertEquals(Input.JUMP, poll(102))
    }

    @Test
    fun `a second finger is a new press`() {
        t.onDown(100f, 100f, 0)
        assertEquals(Input.JUMP, poll(70))
        t.onSecondDown(2)
        assertEquals(Input.NONE, poll(86))
        assertEquals(Input.JUMP, poll(102))
    }

    @Test
    fun `left-handed - a swipe left throws and a swipe right does nothing`() {
        val m = TouchInput(slop = 40f, holdDelayMs = 60).apply { mirrored = true }
        m.onDown(500f, 300f, 0)
        m.onMove(440f, 302f, 20)
        m.onUp()
        assertEquals(Input(jumpHeld = false, slide = false, throwSeed = true), m.poll(30, lastHeld = false))

        m.onDown(500f, 300f, 100)
        m.onMove(560f, 302f, 110)
        assertEquals("no throw", false, m.poll(115, lastHeld = false).throwSeed)
    }

    @Test
    fun `a higher sensitivity makes a shorter move a swipe`() {
        val m = TouchInput(slop = 40f, holdDelayMs = 60)
        m.onDown(0f, 0f, 0)
        m.onMove(0f, 30f, 10)
        m.onUp()
        assertEquals("30 px is a tap at slop 40", false, m.poll(20, lastHeld = false).slide)
        m.poll(21, lastHeld = true)
        m.slop = 26f
        m.onDown(0f, 0f, 100)
        m.onMove(0f, 30f, 110)
        m.onUp()
        assertEquals("30 px is a swipe at slop 26", true, m.poll(120, lastHeld = false).slide)
    }
}
