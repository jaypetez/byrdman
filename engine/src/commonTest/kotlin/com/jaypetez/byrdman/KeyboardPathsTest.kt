package com.jaypetez.byrdman

import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** iOS's two keyboard paths (#37): one press is one press, whichever path reports it first. */
class KeyboardPathsTest {
    private var now = 10_000L
    private val paths = KeyboardPaths { now }.apply { gcConnected = true }
    private val space = HidKeys.SPACE

    @Test
    fun `UIKit down and up then GCKeyboard's first down for the same key is one press`() {
        assertTrue("UIKit down plays (GCKeyboard silent so far)", paths.take(space, down = true, fromUIKit = true))
        now += 30
        assertTrue(paths.take(space, down = false, fromUIKit = true))
        now += 40
        assertFalse("GCKeyboard's late down for that press is dropped", paths.take(space, down = true, fromUIKit = false))
        assertTrue("its release goes on (it finds nothing held)", paths.take(space, down = false, fromUIKit = false))
        assertTrue(paths.gcDelivered)
        // From now on GCKeyboard is the one path: its next press plays, UIKit's copy doesn't.
        now += 1_000
        assertTrue(paths.take(space, down = true, fromUIKit = false))
        assertFalse(paths.take(space, down = true, fromUIKit = true))
    }

    @Test
    fun `the Esc key command's press then GCKeyboard's Esc down is one back`() {
        val esc = HidKeys.ESCAPE
        paths.take(esc, down = true, fromUIKit = true)
        paths.take(esc, down = false, fromUIKit = true)
        now += 100
        assertFalse(paths.take(esc, down = true, fromUIKit = false))
    }

    @Test
    fun `GCKeyboard's first down for a key UIKit pressed long ago or another key plays`() {
        paths.take(space, down = true, fromUIKit = true)
        paths.take(space, down = false, fromUIKit = true)
        now += KeyboardPaths.DUPLICATE_MS + 1
        assertTrue("a new press", paths.take(space, down = true, fromUIKit = false))
        val other = KeyboardPaths { now }.apply { gcConnected = true }
        other.take(space, down = true, fromUIKit = true)
        assertTrue("another key", other.take(HidKeys.W, down = true, fromUIKit = false))
    }

    @Test
    fun `a GCKeyboard disconnecting hands the keyboard back to UIKit`() {
        paths.take(space, down = true, fromUIKit = false)
        assertFalse(paths.take(space, down = true, fromUIKit = true))
        paths.gcConnected = false
        assertTrue(paths.take(space, down = true, fromUIKit = true))
    }
}
