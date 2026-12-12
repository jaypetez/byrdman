package com.jaypetez.byrdman

import com.jaypetez.byrdman.KeyRouter.Action
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertNull
import kotlin.test.Test

/** Which key does what, shared by Android and iOS (#171, #37), and iOS's keyboard keys by HID usage. */
class GameKeysTest {
    @Test
    fun `every game key does what Android's did`() {
        val want = mapOf(
            GameKey.SPACE to Action.JUMP, GameKey.ENTER to Action.JUMP, GameKey.UP to Action.JUMP,
            GameKey.W to Action.JUMP, GameKey.PAD_A to Action.JUMP,
            GameKey.DOWN to Action.SLIDE, GameKey.S to Action.SLIDE, GameKey.PAD_B to Action.SLIDE,
            GameKey.RIGHT to Action.THROW, GameKey.D to Action.THROW, GameKey.PAD_X to Action.THROW,
            GameKey.PAD_MENU to Action.PAUSE, GameKey.ESCAPE to Action.BACK,
        )
        assertEquals("every key is in the table", GameKey.entries.toSet(), want.keys)
        for ((k, a) in want) assertEquals("$k", a, GameKeys.actionFor(k))
    }

    @Test
    fun `a keyboard's HID usages are the game's keys`() {
        assertEquals(GameKey.SPACE, HidKeys.keyFor(0x2C))
        assertEquals(GameKey.ENTER, HidKeys.keyFor(0x28))
        assertEquals("the keypad's Enter too", GameKey.ENTER, HidKeys.keyFor(0x58))
        assertEquals(GameKey.UP, HidKeys.keyFor(0x52))
        assertEquals(GameKey.DOWN, HidKeys.keyFor(0x51))
        assertEquals(GameKey.RIGHT, HidKeys.keyFor(0x4F))
        assertEquals(GameKey.W, HidKeys.keyFor(0x1A))
        assertEquals(GameKey.S, HidKeys.keyFor(0x16))
        assertEquals(GameKey.D, HidKeys.keyFor(0x07))
        assertEquals(GameKey.ESCAPE, HidKeys.keyFor(0x29))
        // Keys the game doesn't use: Left, A, Tab, Q.
        for (u in listOf(0x50, 0x04, 0x2B, 0x14)) assertNull("usage $u", HidKeys.keyFor(u))
        // Every keyboard game key has a usage; only the controller's buttons don't.
        val fromKeyboard = (0..0xFF).mapNotNull { HidKeys.keyFor(it) }.toSet()
        assertEquals(GameKey.entries.filterNot { it.name.startsWith("PAD_") }.toSet(), fromKeyboard)
    }
}
