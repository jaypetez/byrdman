package com.jaypetez.byrdman

/**
 * Keys from several devices at once, for a platform that hands them over raw (iOS's GameController
 * framework and UIKit, #37), turned into the single key presses [KeyRouter] takes. Android needs none
 * of this: its system already merges devices, turns a pad's left stick into D-pad keys, and makes an
 * unused controller B into back. Here those three are done the same way, so both platforms play alike:
 *
 * - **Sources.** Each device (or part of one) is a source, 0 until [MAX_SOURCES]. A key is down while
 *   any source holds it: the first source to press it sends the press, the last to let go sends the
 *   release. So the keyboard's Up and a pad's D-pad up, or one key reported by both GCKeyboard and
 *   UIKit, never let go of each other's jump. A source pressing a key it already holds does nothing.
 * - **Stick.** [stick] turns a left stick into Up, Down and Right with some give: pushed past
 *   [STICK_PRESS] the key goes down, and it lets go only once back under [STICK_RELEASE], so a thumb
 *   resting near the edge doesn't chatter. (Left is no key in the game.)
 * - **B falls back to back.** Controller B the game didn't take (on the menus and the pause menu) is
 *   back, as Android's system does with it.
 *
 * [releaseAll] forgets every key without sending anything: for a pause, a focus loss or a background,
 * when the game has let go of everything anyway and a key's release may never arrive. A release for a
 * key nothing holds is ignored.
 *
 * One thread only (iOS: the main thread, where the handlers run).
 */
class KeyInput(
    private val router: KeyRouter,
    /** Back for an unused controller B; true when it went somewhere. */
    private val back: () -> Boolean,
) {
    private val held = IntArray(GameKey.entries.size)
    private val stickUp = BooleanArray(MAX_SOURCES)
    private val stickDown = BooleanArray(MAX_SOURCES)
    private val stickRight = BooleanArray(MAX_SOURCES)

    /** Key [key] from [source] went down or up. True when the game (or B's fallback to back) used it. */
    fun key(key: GameKey, source: Int, down: Boolean): Boolean {
        require(source in 0 until MAX_SOURCES) { "source $source" }
        val bit = 1 shl source
        val i = key.ordinal
        val before = held[i]
        if (down) {
            if (before and bit != 0) return false
            held[i] = before or bit
            if (before != 0) return true // another source holds it: still one press
            val used = router.key(key, down = true)
            if (!used && key == GameKey.PAD_B) return back()
            return used
        }
        if (before and bit == 0) return false
        held[i] = before and bit.inv()
        if (held[i] != 0) return true // another source still holds it
        return router.key(key, down = false)
    }

    /** Whether any source holds [key] (tests). */
    fun isDown(key: GameKey): Boolean = held[key.ordinal] != 0

    /**
     * [source]'s left stick is at ([x], [y]), each -1 to 1, y up (GameController's way). Up, Down and
     * Right go down past [STICK_PRESS] and up again under [STICK_RELEASE].
     */
    fun stick(source: Int, x: Float, y: Float) {
        require(source in 0 until MAX_SOURCES) { "source $source" }
        stickUp[source] = axis(stickUp[source], y, GameKey.UP, source)
        stickDown[source] = axis(stickDown[source], -y, GameKey.DOWN, source)
        stickRight[source] = axis(stickRight[source], x, GameKey.RIGHT, source)
    }

    private fun axis(was: Boolean, v: Float, key: GameKey, source: Int): Boolean {
        val now = if (was) v > STICK_RELEASE else v > STICK_PRESS
        if (now != was) key(key, source, now)
        return now
    }

    /** Every key [source] holds goes up, as if let go (a controller was disconnected). */
    fun releaseSource(source: Int) {
        require(source in 0 until MAX_SOURCES) { "source $source" }
        stickUp[source] = false
        stickDown[source] = false
        stickRight[source] = false
        for (k in GameKey.entries) key(k, source, down = false)
    }

    /** Forgets every key held, sending nothing (the game already let go: a pause, focus loss, background). */
    fun releaseAll() {
        held.fill(0)
        stickUp.fill(false)
        stickDown.fill(false)
        stickRight.fill(false)
    }

    companion object {
        /** Sources are 0 until this (bits of an Int). */
        const val MAX_SOURCES = 31

        /** How far a stick must be pushed for its key to go down. */
        const val STICK_PRESS = 0.5f

        /** How far back a pushed stick must come for its key to let go. */
        const val STICK_RELEASE = 0.3f
    }
}
