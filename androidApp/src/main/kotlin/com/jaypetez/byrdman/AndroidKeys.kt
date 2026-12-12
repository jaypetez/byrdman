package com.jaypetez.byrdman

import android.view.KeyEvent

/**
 * Android's key codes as the game's keys (#171). Which key does what is shared with iOS (#37):
 * [GameKeys] in :engine, so both platforms map identically; only the codes are Android's here.
 *
 * - Space, Enter (and the keypad's), D-pad / arrow Up, W, gamepad A: [GameKey]s for jump.
 * - D-pad Down, S, gamepad B: slide. D-pad Right, D, gamepad X: throw.
 * - Gamepad Start: [GameKey.PAD_MENU] (pause). Esc: [GameKey.ESCAPE] (back).
 *
 * The back key itself stays the system's (predictive back, #134). Only ints, so it is unit-tested on
 * the JVM.
 */
object AndroidKeys {
    fun keyFor(keyCode: Int): GameKey? = when (keyCode) {
        KeyEvent.KEYCODE_SPACE -> GameKey.SPACE
        KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> GameKey.ENTER
        KeyEvent.KEYCODE_DPAD_UP -> GameKey.UP
        KeyEvent.KEYCODE_W -> GameKey.W
        KeyEvent.KEYCODE_BUTTON_A -> GameKey.PAD_A
        KeyEvent.KEYCODE_DPAD_DOWN -> GameKey.DOWN
        KeyEvent.KEYCODE_S -> GameKey.S
        KeyEvent.KEYCODE_BUTTON_B -> GameKey.PAD_B
        KeyEvent.KEYCODE_DPAD_RIGHT -> GameKey.RIGHT
        KeyEvent.KEYCODE_D -> GameKey.D
        KeyEvent.KEYCODE_BUTTON_X -> GameKey.PAD_X
        KeyEvent.KEYCODE_BUTTON_START -> GameKey.PAD_MENU
        KeyEvent.KEYCODE_ESCAPE -> GameKey.ESCAPE
        else -> null
    }

    /** What an Android key does in play: [GameKeys.actionFor] of its [GameKey]. */
    fun actionFor(keyCode: Int): KeyRouter.Action? = keyFor(keyCode)?.let(GameKeys::actionFor)
}
