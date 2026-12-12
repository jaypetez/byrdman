package com.jaypetez.byrdman

/**
 * Where a keyboard or gamepad key goes (#171), and whether the game uses it. [GameView] is a thin
 * adapter over it: it says where play is ([Host.where]) and does back. No Android types, so it is
 * unit-tested on the JVM.
 *
 * - Jump, slide and throw feed [touch] only while a run is on ([Where.PLAYING]). During the resume
 *   countdown they are taken but do nothing, so gamepad B there can't fall back to back and pause
 *   again; a jump key still down when the countdown ends is a fresh press (as a finger is, #165).
 *   On the menus and the pause menu they are left to the system: the menus stay touch-only, and
 *   gamepad B there falls back to back.
 * - Start pauses or unpauses a run (as back does there); off a run it is left to the system.
 * - Esc is back wherever the game takes back ([Host.wantsBack], as the predictive-back callback,
 *   #134); on the title it is left to the system.
 * - Auto-repeat (repeatCount > 0) does nothing new.
 * - Jump is bound to several keys: a held jump lasts until the last jump key the game took lifts
 *   (#68), so tapping one (or nudging the stick up) while holding another doesn't cut it short.
 *
 * Which key does what is the platform's ([actionFor]: `GameKeys` on Android, from its key codes);
 * what each does is decided here, the same on every platform (#29).
 *
 * UI thread only (keys arrive there).
 */
class KeyRouter(
    private val touch: TouchInput,
    private val host: Host,
    /** The game action a platform key code stands for, or null for a key the game doesn't use. */
    private val actionFor: (keyCode: Int) -> Action?,
) {
    /** What a gameplay key does (#171). */
    enum class Action { JUMP, SLIDE, THROW, PAUSE, BACK }

    /** Where play is when a key arrives. */
    enum class Where {
        /** A menu screen (not a run). */
        MENUS,

        /** A run, on its pause menu. */
        PAUSED,

        /** A run, unpaused, while the resume countdown runs (#165). */
        COUNTDOWN,

        /** A run the game is playing. */
        PLAYING,
    }

    interface Host {
        fun where(): Where

        /** True when back has somewhere to go (every screen but the title). */
        fun wantsBack(): Boolean

        /** Does back (pauses or unpauses a run, or goes back a menu). */
        fun back()
    }

    /** The game took the last Esc down (as back), so it takes its up too. */
    private var escTaken = false

    /**
     * The jump keys the game took (on a run or its countdown) that are still down (#68). A fixed
     * array, so a key costs no allocation. [TouchInput.reset] forgets them (a pause forgets every
     * held key), checked through [TouchInput.resets] when the next key arrives.
     */
    private val jumpKeys = IntArray(MAX_JUMP_KEYS)
    private var jumpKeyCount = 0
    private var jumpKeysResets = touch.resets

    /** Handles one key; true when the game used it (the activity then doesn't pass it on). */
    fun key(keyCode: Int, down: Boolean, repeatCount: Int = 0): Boolean {
        val action = actionFor(keyCode) ?: return false
        val fresh = down && repeatCount == 0
        when (action) {
            Action.BACK -> {
                if (!down) return escTaken.also { escTaken = false }
                if (repeatCount > 0) return escTaken
                escTaken = host.wantsBack()
                if (escTaken) host.back()
                return escTaken
            }
            Action.PAUSE -> {
                if (host.where() == Where.MENUS) return false
                // Back on a run pauses or unpauses it (with the resume countdown), whichever it is now.
                if (fresh) host.back()
                return true
            }
            else -> Unit
        }
        // The last jump key lifting is always let go of, even off a run (a pause already forgot it).
        // One of several lifting is not (#68): the others still hold the jump.
        if (!down && action == Action.JUMP) {
            if (liftJumpKey(keyCode)) touch.onJumpKeyUp()
        }
        return when (host.where()) {
            Where.MENUS, Where.PAUSED -> false
            Where.COUNTDOWN -> {
                if (fresh && action == Action.JUMP) {
                    holdJumpKey(keyCode)
                    touch.onJumpKeyDuringCountdown()
                }
                true
            }
            Where.PLAYING -> {
                if (fresh) {
                    when (action) {
                        Action.JUMP -> {
                            holdJumpKey(keyCode)
                            touch.onJumpKeyDown()
                        }
                        Action.SLIDE -> touch.onSlideKey()
                        Action.THROW -> touch.onThrowKey()
                        Action.PAUSE, Action.BACK -> Unit
                    }
                }
                true
            }
        }
    }

    /** Forgets the held jump keys if [touch] was reset since the last key: pausing forgot them (#68). */
    private fun syncJumpKeys() {
        val resets = touch.resets
        if (resets != jumpKeysResets) {
            jumpKeysResets = resets
            jumpKeyCount = 0
        }
    }

    private fun holdJumpKey(keyCode: Int) {
        syncJumpKeys()
        for (i in 0 until jumpKeyCount) if (jumpKeys[i] == keyCode) return
        if (jumpKeyCount < MAX_JUMP_KEYS) jumpKeys[jumpKeyCount++] = keyCode
    }

    /** A jump key lifted; true when no jump key the game took is still down, so the jump lets go. */
    private fun liftJumpKey(keyCode: Int): Boolean {
        syncJumpKeys()
        for (i in 0 until jumpKeyCount) {
            if (jumpKeys[i] == keyCode) {
                jumpKeys[i] = jumpKeys[--jumpKeyCount]
                break
            }
        }
        return jumpKeyCount == 0
    }

    private companion object {
        /** More jump keys than any platform binds (Android has six). */
        const val MAX_JUMP_KEYS = 8
    }
}
