package com.jaypetez.byrdman

/**
 * Which finger lifts count as menu taps (issue #211). Each finger is followed on its own: a tap is a
 * finger that went down and lifted on the same menu screen, wherever the other fingers are. So a
 * thumb resting on the glass doesn't swallow a tap from another finger, and the lift of a finger
 * that went down in the game (the stage just ended under it) is not a tap. No Android types, so it
 * is unit-tested on the JVM; the view feeds it pointer ids and the screen showing ([key]).
 */
class MenuTaps {
    private val downOn = HashMap<Int, Any>()

    /** The first finger of a new gesture went down on [screen]: fingers from before are forgotten. */
    fun firstDown(pointer: Int, screen: Any?) {
        downOn.clear()
        down(pointer, screen)
    }

    /** Another finger went down on [screen]. */
    fun down(pointer: Int, screen: Any?) {
        if (screen != null) downOn[pointer] = screen else downOn.remove(pointer)
    }

    /** Finger [pointer] lifted with [screen] showing: true when that lift is a tap. */
    fun up(pointer: Int, screen: Any?): Boolean {
        val was = downOn.remove(pointer)
        return was != null && was == screen
    }

    /** The gesture was cancelled, or play took the touches: no finger counts any more. */
    fun clear() = downOn.clear()

    companion object {
        /**
         * What "the same screen" means for a tap: the screen, except that the grown-up check's keypad
         * typing doesn't make it another one. So two keys pressed with overlapping fingers both
         * count (review, PR #243).
         */
        fun key(screen: com.jaypetez.byrdman.ui.Screen?): Any? =
            (screen as? com.jaypetez.byrdman.ui.Screen.ParentGate)?.copy(entry = "") ?: screen
    }
}
