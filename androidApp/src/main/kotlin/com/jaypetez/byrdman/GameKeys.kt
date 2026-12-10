package com.jaypetez.byrdman

import android.view.KeyEvent

/**
 * Keyboard and gamepad keys for play (#171). Gameplay keys only (the owner's launch scope): the
 * menus stay touch-only. The back key itself stays the system's (predictive back, #134).
 *
 * - Jump (held while down): Space, Enter, Up, W, gamepad A.
 * - Slide: Down, S, gamepad B.
 * - Throw: Right, D, gamepad X.
 * - Pause: gamepad Start (on a run, it pauses and unpauses, as back does).
 * - Back: Esc, the same as the back key wherever the game takes back (on the title it is left
 *   to the system, as the back key is).
 *
 * Only ints, so it is unit-tested on the JVM.
 */
object GameKeys {
    /** The actions themselves are shared with iOS ([KeyRouter.Action], #29); the key codes are Android's. */
    fun actionFor(keyCode: Int): KeyRouter.Action? = when (keyCode) {
        KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_BUTTON_A,
        -> KeyRouter.Action.JUMP
        KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_BUTTON_B -> KeyRouter.Action.SLIDE
        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_BUTTON_X -> KeyRouter.Action.THROW
        KeyEvent.KEYCODE_BUTTON_START -> KeyRouter.Action.PAUSE
        KeyEvent.KEYCODE_ESCAPE -> KeyRouter.Action.BACK
        else -> null
    }
}
