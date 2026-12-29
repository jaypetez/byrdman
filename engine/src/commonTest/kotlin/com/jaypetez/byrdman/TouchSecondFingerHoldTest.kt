package com.jaypetez.byrdman

import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.testing.assertEquals
import kotlin.test.Test

/** A second finger held down is a held jump, also while a finger that already swiped rests on the glass. */
class TouchSecondFingerHoldTest {
    private val t = TouchInput(slop = 40f, holdDelayMs = 60)
    private var last = false

    private fun poll(now: Long): Input = t.poll(now, last).also { last = it.jumpHeld }

    /** The next [n] polls' held flags, a tick apart from [from]. */
    private fun held(from: Long, n: Int) = List(n) { poll(from + 16L * it).jumpHeld }

    @Test
    fun `control - a second finger beside a still finger stays held`() {
        t.onDown(100f, 100f, 0)
        assertEquals(Input.JUMP, poll(70))
        t.onSecondDown(2)
        assertEquals(listOf(false, true, true, true), held(86, 4))
    }

    @Test
    fun `a second finger held after a throw swipe stays held`() {
        t.onDown(100f, 100f, 0)
        t.onMove(200f, 100f, 20)
        assertEquals(Input.THROW, poll(32))
        t.onSecondDown(2)
        assertEquals(listOf(true, true, true, true), held(48, 4))
    }

    @Test
    fun `a second finger held after a slide swipe stays held`() {
        t.onDown(100f, 100f, 0)
        t.onMove(100f, 200f, 20)
        assertEquals(Input.SLIDE, poll(32))
        t.onSecondDown(2)
        assertEquals(listOf(true, true, true, true), held(48, 4))
    }

    @Test
    fun `the second finger stays held when the swiped finger lifts`() {
        t.onDown(100f, 100f, 0)
        t.onMove(200f, 100f, 20)
        assertEquals(Input.THROW, poll(32))
        t.onSecondDown(2)
        assertEquals(Input.JUMP, poll(48))
        t.onSwitchFinger(2, 900f, 500f) // as GameView's ACTION_POINTER_UP: the first finger lifts
        t.onMove(900f, 500f, 60)
        assertEquals(listOf(true, true, true), held(64, 3))
    }

    @Test
    fun `the second finger lifting lets go while the swiped finger rests`() {
        t.onDown(100f, 100f, 0)
        t.onMove(200f, 100f, 20)
        assertEquals(Input.THROW, poll(32))
        t.onSecondDown(2)
        assertEquals(listOf(true, true), held(48, 2))
        t.onSecondUp(2)
        assertEquals(listOf(false, false), held(80, 2))
        t.onSecondDown(2) // and again: a fresh press
        assertEquals(listOf(true, true), held(112, 2))
    }

    @Test
    fun `the second finger can swipe once the swiped finger lifts`() {
        t.onDown(100f, 100f, 0)
        t.onMove(200f, 100f, 20)
        assertEquals(Input.THROW, poll(32))
        t.onSecondDown(2)
        assertEquals(Input.JUMP, poll(48))
        t.onSwitchFinger(2, 900f, 500f)
        t.onMove(1000f, 500f, 60)
        assertEquals(Input.THROW, poll(64)) // it lets go of the jump and throws
        assertEquals(Input.NONE, poll(80))
    }

    @Test
    fun `the first finger swiping leaves the second finger's jump held, with no new press`() {
        t.onDown(100f, 100f, 0)
        assertEquals(Input.JUMP, poll(70))
        t.onSecondDown(2)
        assertEquals(listOf(false, true), held(86, 2))
        t.onMove(200f, 100f, 110)
        assertEquals(Input(true, false, true), poll(118))
        assertEquals(listOf(true, true), held(134, 2))
    }

    @Test
    fun `two thumbs down almost together are two presses`() {
        t.onDown(100f, 100f, 0)
        t.onSecondDown(2)
        assertEquals("the second is a press at once, the first after its hold delay", listOf(true, true, true, false, true, true), held(16, 6))
        // The first a quick tap instead, lifting before its delay.
        t.reset()
        last = false
        t.onDown(100f, 100f, 200)
        t.onSecondDown(2)
        assertEquals(true, poll(216).jumpHeld)
        t.onSwitchFinger(2, 900f, 500f)
        assertEquals(listOf(false, true, true), held(232, 3))
    }

    @Test
    fun `a finger that was never a press holds nothing and lets go of nothing`() {
        t.onDown(100f, 100f, 0)
        assertEquals(Input.JUMP, poll(70))
        t.onSecondUp(7) // it was on the pause button
        assertEquals(listOf(true, true), held(86, 2))
    }

    /** Peak rise, ticks in the air and distance run of one jump on flat ground, held as [jump] says each tick. */
    private fun jump(jump: () -> Boolean): Triple<Float, Int, Float> {
        val g = Game.fromRows(".".repeat(400), "#".repeat(400), "#".repeat(400))
        g.step(Input.JUMP)
        g.step(Input.NONE)
        while (!g.player.onGround) g.step(Input.NONE)
        val y0 = g.player.y
        val x0 = g.player.x
        var peak = 0f
        var ticks = 0
        do {
            g.step(Input(jumpHeld = jump()))
            ticks++
            peak = maxOf(peak, g.player.y - y0)
        } while (!g.player.onGround && ticks < 200)
        return Triple(peak, ticks, g.player.x - x0)
    }

    @Test
    fun `a jump held by the second finger after a swipe rises as high as any held jump`() {
        val full = jump { true }
        var n = 0
        val oneTick = jump { n++ == 0 }
        t.onDown(100f, 100f, 0)
        t.onMove(200f, 100f, 20)
        poll(32)
        t.onSecondDown(2)
        var now = 48L
        val second = jump { poll(now).jumpHeld.also { now += 16 } }
        assertEquals("held=$full one-tick=$oneTick", full, second)
    }
}
