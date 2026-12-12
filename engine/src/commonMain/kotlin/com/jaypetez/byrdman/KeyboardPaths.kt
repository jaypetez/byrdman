package com.jaypetez.byrdman

/**
 * Which of iOS's two keyboard paths reaches the game (#37): GCKeyboard's key handler, or UIKit's presses
 * (and the app's Esc key command). Both report every key, and not in step: a quick press can come down and
 * up through one before the other reports its down, so taking both would make one press two.
 *
 * - UIKit's presses play until GCKeyboard has reported a key. A GCKeyboard can be connected and still report
 *   nothing (the simulator under XCUITest's typeKey: CI saw gcKeys=0, uiKeys=1).
 * - From GCKeyboard's first key on, it is the one path: UIKit's are only kept from the responder chain.
 * - That first GCKeyboard down is dropped when UIKit already delivered a down for the same key within
 *   [DUPLICATE_MS]: it is the same press, seen late (its release, which then finds nothing held, does nothing).
 *
 * [nowMs] is a monotonic clock in milliseconds (the app's boot clock; tests pass their own).
 */
class KeyboardPaths(private val nowMs: () -> Long) {
    /** A GCKeyboard is connected (the app sets it on GCKeyboard's connect and disconnect). */
    var gcConnected = false
        set(v) {
            field = v
            if (!v) gcDelivered = false
        }

    /** GCKeyboard has reported a key since it connected: it is the keyboard's one path. */
    var gcDelivered = false
        private set

    private val uiDownAt = HashMap<Int, Long>()

    /** Whether the key event with HID usage [usage] from [fromUIKit] (else GCKeyboard) should reach the game. */
    fun take(usage: Int, down: Boolean, fromUIKit: Boolean): Boolean {
        if (fromUIKit) {
            if (gcDelivered) return false
            if (down) uiDownAt[usage] = nowMs()
            return true
        }
        val first = !gcDelivered
        gcDelivered = true
        if (first && down) {
            val t = uiDownAt[usage]
            uiDownAt.clear()
            if (t != null && nowMs() - t <= DUPLICATE_MS) return false
        }
        return true
    }

    companion object {
        /** How close UIKit's down and GCKeyboard's first down for one key must be to be one press. */
        const val DUPLICATE_MS = 500L
    }
}
