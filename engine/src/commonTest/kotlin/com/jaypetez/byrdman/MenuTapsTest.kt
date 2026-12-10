package com.jaypetez.byrdman

import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** Menu taps follow each finger on its own (#211). */
class MenuTapsTest {
    private val t = MenuTaps()

    @Test
    fun `a finger down and up on the same screen is a tap`() {
        t.firstDown(0, "pause")
        assertTrue(t.up(0, "pause"))
        assertFalse("once", t.up(0, "pause"))
    }

    @Test
    fun `a second finger taps while the first rests on the glass`() {
        t.firstDown(0, "pause")
        t.down(1, "pause")
        assertTrue("the second finger's lift is its own tap", t.up(1, "pause"))
        // The resting finger lifts after the tap changed the screen: not a tap.
        assertFalse(t.up(0, "playing"))
    }

    @Test
    fun `a lift on another screen than the finger went down on is no tap`() {
        t.firstDown(0, "results")
        assertFalse(t.up(0, "map"))
        // A finger that went down in the game (nothing recorded) lifting on a menu: no tap.
        assertFalse(t.up(3, "map"))
    }

    @Test
    fun `cancel and a new gesture forget every finger`() {
        t.firstDown(0, "a")
        t.down(1, "a")
        t.clear()
        assertFalse(t.up(1, "a"))
        t.firstDown(0, "a")
        t.down(1, "a")
        t.firstDown(2, "a")
        assertFalse(t.up(1, "a"))
        assertTrue(t.up(2, "a"))
    }

    @Test
    fun `two keypad keys pressed with overlapping fingers both count - review PR issue 243`() {
        val q = com.jaypetez.byrdman.ui.ParentGate.Question(6, 7, times = true)
        val gate = com.jaypetez.byrdman.ui.Screen.ParentGate(com.jaypetez.byrdman.ui.Screen.Title, com.jaypetez.byrdman.ui.ParentGate.For.FULL_FLIGHT, q)
        t.firstDown(0, MenuTaps.key(gate))
        t.down(1, MenuTaps.key(gate))
        assertTrue(t.up(0, MenuTaps.key(gate)))
        // The first key typed a digit: the screen value changed, but it is the same check.
        assertTrue(t.up(1, MenuTaps.key(gate.copy(entry = "4"))))
        // Another screen is still another screen.
        t.firstDown(0, MenuTaps.key(gate))
        assertFalse(t.up(0, MenuTaps.key(gate.copy(question = q.copy(a = 7)))))
        t.firstDown(0, MenuTaps.key(gate))
        assertFalse(t.up(0, MenuTaps.key(com.jaypetez.byrdman.ui.Screen.Title)))
    }
}
