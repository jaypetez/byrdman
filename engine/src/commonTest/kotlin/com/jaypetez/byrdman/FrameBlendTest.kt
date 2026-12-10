package com.jaypetez.byrdman

import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** Drawing between ticks (#170): a slowed game or a fast screen moves on every frame. */
class FrameBlendTest {
    @Test
    fun `the fraction is the banked time over a tick`() {
        val c = FrameClock()
        val tick = FrameClock.tickNanos(60, 70)
        assertEquals("70% stretches a tick to 1/0.7 of 1/60 s", 23_809_523L, tick)
        c.add(30_000_000L)
        assertTrue(c.takeTick(tick))
        assertFalse(c.takeTick(tick))
        assertEquals(30_000_000L - tick, c.acc)
        assertEquals((30_000_000L - tick).toFloat() / tick, c.fraction(tick), 1e-6f)
        c.clear()
        assertEquals(0f, c.fraction(tick), 0f)
    }

    @Test
    fun `a hitch banks at most a quarter second`() {
        val c = FrameClock()
        c.add(5_000_000_000L)
        assertEquals(FrameClock.MAX_STEP_NANOS, c.acc)
    }

    @Test
    fun `the blended x lies between the last two ticks`() {
        val b = TickBlend()
        b.push(100f, 20f)
        b.push(102.4f, 21f)
        assertTrue(b.matches(102.4f, 21f))
        for (f in listOf(0.1f, 0.5f, 0.9f)) {
            val x = b.x(f)
            assertTrue("f=$f: $x is between the ticks", x > 100f && x < 102.4f)
        }
        assertEquals(100f + 2.4f * 0.25f, b.x(0.25f), 1e-4f)
        assertEquals(20.5f, b.y(0.5f), 1e-4f)
        assertEquals(102.4f, b.x(1f), 0f)
    }

    @Test
    fun `a jump cut is not blended and a game moved elsewhere doesn't match`() {
        val b = TickBlend()
        b.push(100f, 20f)
        b.push(900f, 20f) // a respawn or a new run
        assertEquals(900f, b.x(0.5f), 0f)
        assertFalse("a position this blend never saw", b.matches(50f, 20f))
        b.reset()
        assertFalse(b.matches(900f, 20f))
    }

    @Test
    fun `the loop draws between ticks only while the game steps and the clock runs it`() {
        val c = FrameClock()
        val tick = FrameClock.tickNanos(60, 100)
        c.add(tick / 2)
        assertEquals(0.5f, c.drawFraction(manualTicks = false, steppedLastTick = true, tickNanos = tick), 1e-3f)
        assertEquals("paused, a menu or a prompt", 1f, c.drawFraction(manualTicks = false, steppedLastTick = false, tickNanos = tick), 0f)
        assertEquals("tests stepping by hand", 1f, c.drawFraction(manualTicks = true, steppedLastTick = true, tickNanos = tick), 0f)
    }

    @Test
    fun `a respawn near where he fell is a cut not a slide back`() {
        val b = TickBlend()
        b.push(300f, 20f)
        b.push(302f, 20f)
        // Back at a checkpoint 30 units behind: closer than SNAP, but a respawn.
        b.push(272f, 20f, listOf(com.jaypetez.byrdman.core.GameEvent.RESPAWNED))
        assertEquals(272f, b.x(0.5f), 0f)
        b.push(274f, 20f)
        assertEquals("the ticks after blend again", 273f, b.x(0.5f), 1e-4f)
        // A new run's start, the same.
        b.push(250f, 20f, listOf(com.jaypetez.byrdman.core.GameEvent.STARTED))
        assertEquals(250f, b.x(0.5f), 0f)
    }

    /**
     * Plays the loop's arithmetic for [frames] display frames at [hz] and [speed]% with the bird
     * running at [Config.RUN_SPEED]-like 2.4 units a tick, and returns the x drawn on each frame.
     */
    private fun drawnXs(hz: Int, speed: Int, blendOn: Boolean, frames: Int = 240): List<Float> {
        val clock = FrameClock()
        val blend = TickBlend()
        val tick = FrameClock.tickNanos(60, speed)
        val frame = 1_000_000_000L / hz
        var x = 0f
        blend.push(x, 0f)
        val out = ArrayList<Float>()
        repeat(frames) {
            clock.add(frame)
            while (clock.takeTick(tick)) {
                x += 2.4f
                blend.push(x, 0f)
            }
            out += if (blendOn && blend.matches(x, 0f)) blend.x(clock.fraction(tick)) else x
        }
        return out
    }

    @Test
    fun `without the blend a slowed game repeats frames - the bug`() {
        val xs = drawnXs(60, 70, blendOn = false)
        val repeats = xs.zipWithNext().count { (a, b) -> a == b }
        assertTrue("about 3 frames in 10 repeat at 70%: $repeats of ${xs.size}", repeats > xs.size / 5)
    }

    @Test
    fun `with the blend no frame repeats at 70 85 or 100 percent on 60 90 or 120 Hz`() {
        for (hz in listOf(60, 90, 120)) for (speed in listOf(70, 85, 100)) {
            val xs = drawnXs(hz, speed, blendOn = true).drop(2)
            val steps = xs.zipWithNext { a, b -> b - a }
            assertTrue("$hz Hz at $speed%: every frame moves on (min step ${steps.min()})", steps.all { it > 0f })
            // And evenly: a frame's move is never more than double another's (no lurch after a stall).
            val even = 2.4f * speed / 100f * 60f / hz
            assertTrue("$hz Hz at $speed%: steps near $even (${steps.min()}..${steps.max()})", steps.all { it > even * 0.5f && it < even * 1.5f })
        }
    }
}
