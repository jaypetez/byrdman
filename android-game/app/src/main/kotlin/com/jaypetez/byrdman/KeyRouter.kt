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
 *
 * UI thread only (keys arrive there).
 */
class KeyRouter(private val touch: TouchInput, private val host: Host) {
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

    /** Handles one key; true when the game used it (the activity then doesn't pass it on). */
    fun key(keyCode: Int, down: Boolean, repeatCount: Int = 0): Boolean {
        val action = GameKeys.actionFor(keyCode) ?: return false
        val fresh = down && repeatCount == 0
        when (action) {
            GameKeys.Action.BACK -> {
                if (!down) return escTaken.also { escTaken = false }
                if (repeatCount > 0) return escTaken
                escTaken = host.wantsBack()
                if (escTaken) host.back()
                return escTaken
            }
            GameKeys.Action.PAUSE -> {
                if (host.where() == Where.MENUS) return false
                // Back on a run pauses or unpauses it (with the resume countdown), whichever it is now.
                if (fresh) host.back()
                return true
            }
            else -> Unit
        }
        // A jump key lifting is always let go of, even off a run (a pause already forgot it).
        if (!down && action == GameKeys.Action.JUMP) touch.onJumpKeyUp()
        return when (host.where()) {
            Where.MENUS, Where.PAUSED -> false
            Where.COUNTDOWN -> {
                if (fresh && action == GameKeys.Action.JUMP) touch.onJumpKeyDuringCountdown()
                true
            }
            Where.PLAYING -> {
                if (fresh) {
                    when (action) {
                        GameKeys.Action.JUMP -> touch.onJumpKeyDown()
                        GameKeys.Action.SLIDE -> touch.onSlideKey()
                        GameKeys.Action.THROW -> touch.onThrowKey()
                        GameKeys.Action.PAUSE, GameKeys.Action.BACK -> Unit
                    }
                }
                true
            }
        }
    }
}
