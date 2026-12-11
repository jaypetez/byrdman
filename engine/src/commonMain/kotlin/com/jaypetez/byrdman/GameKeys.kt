package com.jaypetez.byrdman

/**
 * A keyboard key or controller button the game uses (#171, #37), by what it is, not by any platform's
 * code for it. Each platform turns its own codes into these (Android: `AndroidKeys` from its key codes;
 * iOS: [HidKeys] from a keyboard's HID usages, and the app's GameController handlers for pads), and
 * [GameKeys] says what each one does, the same on both.
 *
 * The arrows and a controller's D-pad are the same keys, as on Android (both send DPAD_UP and the rest);
 * a controller's left stick pushed far enough is them too ([KeyInput.stick]).
 */
enum class GameKey {
    SPACE, ENTER, UP, DOWN, RIGHT, W, S, D, ESCAPE,

    /** Controller buttons: A (bottom), B (right), X (left), and Menu (Start on Android). */
    PAD_A, PAD_B, PAD_X, PAD_MENU,
}

/**
 * What each key does in play (#171), on every platform (#37). Gameplay keys only (the owner's launch
 * scope, DESIGN.md): the menus stay touch-only (on iOS a trackpad or mouse click is a tap).
 *
 * - Jump (held while down): Space, Enter, Up, W, controller A.
 * - Slide: Down, S, controller B.
 * - Throw: Right, D, controller X.
 * - Pause: controller Menu / Start (on a run, it pauses and unpauses, as back does).
 * - Back: Esc, the same as Android's back key wherever the game takes back.
 */
object GameKeys {
    fun actionFor(key: GameKey): KeyRouter.Action = when (key) {
        GameKey.SPACE, GameKey.ENTER, GameKey.UP, GameKey.W, GameKey.PAD_A -> KeyRouter.Action.JUMP
        GameKey.DOWN, GameKey.S, GameKey.PAD_B -> KeyRouter.Action.SLIDE
        GameKey.RIGHT, GameKey.D, GameKey.PAD_X -> KeyRouter.Action.THROW
        GameKey.PAD_MENU -> KeyRouter.Action.PAUSE
        GameKey.ESCAPE -> KeyRouter.Action.BACK
    }
}

/**
 * A hardware keyboard's keys by their USB HID usage (page 7), which is what iOS gives both `GCKeyCode`
 * and `UIKey.keyCode` as (#37): the game's keys, or null for one it doesn't use.
 */
object HidKeys {
    const val D = 0x07
    const val S = 0x16
    const val W = 0x1A
    const val RETURN = 0x28
    const val ESCAPE = 0x29
    const val SPACE = 0x2C
    const val RIGHT_ARROW = 0x4F
    const val DOWN_ARROW = 0x51
    const val UP_ARROW = 0x52
    const val KEYPAD_ENTER = 0x58

    fun keyFor(usage: Int): GameKey? = when (usage) {
        SPACE -> GameKey.SPACE
        RETURN, KEYPAD_ENTER -> GameKey.ENTER
        UP_ARROW -> GameKey.UP
        DOWN_ARROW -> GameKey.DOWN
        RIGHT_ARROW -> GameKey.RIGHT
        W -> GameKey.W
        S -> GameKey.S
        D -> GameKey.D
        ESCAPE -> GameKey.ESCAPE
        else -> null
    }
}
