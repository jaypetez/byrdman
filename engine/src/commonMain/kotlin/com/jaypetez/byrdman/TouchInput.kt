package com.jaypetez.byrdman

import com.jaypetez.byrdman.core.Input
import kotlin.concurrent.Volatile
import kotlin.math.abs

/**
 * Turns finger movement into one [Input] per game tick. No Android types, so it is unit-tested
 * on the JVM.
 *
 * - **Tap or hold** anywhere: jump (held longer = higher). A touch counts as a jump once it
 *   has stayed put for [holdDelayMs], or when it lifts before then.
 * - **Swipe down**: slide (in the air, fast-fall). **Swipe right**: throw a seed. A swipe
 *   is a touch that moves more than [slop] pixels before it becomes a jump, so it doesn't jump.
 *   Swiping down or right while holding a jump also works: it lets go of the jump and then acts.
 * - **A second finger** while one is down is a fresh press (for a two-thumb double jump), held while it stays down,
 *   whatever the first finger does (#194). Only the first finger swipes, until it lifts.
 * - **Keys** (a keyboard or gamepad, #171, mapped by [GameKeys] on every platform, #37): a jump key is a held jump while
 *   it is down; slide and throw keys are one swipe each.
 *
 * Touch events arrive faster than ticks, so presses and releases are latched until the next
 * [poll]. A tap that starts and ends between two ticks still holds for one tick.
 * Thread-safe: the UI thread feeds events, the game thread polls.
 */
class TouchInput(slop: Float, private val holdDelayMs: Long = DEFAULT_HOLD_DELAY_MS) {
    /** Pixels a finger must move to make a swipe (the swipe-sensitivity setting changes it). */
    @Volatile var slop: Float = slop

    /** Left-handed: swipe left, not right, to throw. */
    @Volatile var mirrored = false

    private var down = false
    private var deciding = false
    private var swiped = false
    private var jumpHeld = false

    /** The other fingers holding a jump, by the platform's id for each (#194): not the followed one, whose hold is [jumpHeld]. */
    private val others = HashSet<Long>()
    private var startX = 0f
    private var startY = 0f
    private var downTime = 0L

    private var pendingPress = false
    private var pendingRelease = false

    /** [pendingRelease] is only there to part [becomeJump]'s press from another finger's hold: a swipe takes both back. */
    private var partingRelease = false
    private var pendingSlide = false
    private var pendingThrow = false

    /** A jump key (keyboard or gamepad, #171) is down. Held like a still finger. */
    private var keyHeld = false

    /** A jump key went down during the resume countdown and is still down: [onCountdownEnded] makes it a press. */
    private var keyWaiting = false

    @JvmSynchronized fun onDown(x: Float, y: Float, time: Long) {
        down = true
        deciding = true
        swiped = false
        startX = x
        startY = y
        downTime = time
        others.clear()
    }

    /** Finger [id] went down while another was: a fresh press, held until [onSecondUp] (or [onSwitchFinger] follows it). */
    @JvmSynchronized fun onSecondDown(id: Long) {
        if (fingerHolds()) letGo()
        pendingPress = true
        others += id
    }

    /** Finger [id], not the followed one, lifted while another stays down. One [onSecondDown] never saw (it was on a button) does nothing. */
    @JvmSynchronized fun onSecondUp(id: Long) {
        if (others.remove(id) && !fingerHolds() && !keyHeld) letGo()
    }

    private fun letGo() {
        pendingRelease = true
        partingRelease = false
    }

    private fun fingerHolds() = jumpHeld || others.isNotEmpty()

    @JvmSynchronized fun onMove(x: Float, y: Float, time: Long) {
        if (!down || swiped) return
        val dx = x - startX
        val dy = y - startY // screen y grows downwards
        val needed = if (deciding) slop else slop * 1.5f
        val swipeDown = dy > needed && dy > abs(dx)
        val forward = if (mirrored) -dx else dx
        val swipeRight = forward > needed && forward > abs(dy)
        if (swipeDown || swipeRight) {
            if (swipeDown) pendingSlide = true else pendingThrow = true
            swiped = true
            deciding = false
            // A swipe is not a jump: cancel a press the game hasn't seen; let go of a held one.
            pendingPress = false
            if (partingRelease) {
                partingRelease = false
                pendingRelease = false
            }
            if (jumpHeld) {
                jumpHeld = false
                // A jump key or another finger still down keeps the jump held: no release, so no new press after it.
                if (!keyHeld && others.isEmpty()) letGo()
            }
        } else if (deciding && time - downTime >= holdDelayMs) {
            becomeJump()
        }
    }

    /**
     * The finger being followed lifted while another, [id], stays down: follow that one from where it
     * is now ([x], [y]), so moving from one finger to the other isn't read as a swipe. It goes on holding
     * its jump, if it was a press ([onSecondDown] saw it), and can swipe. [lifted]: false when the system
     * cancelled the finger that is gone, which is then no tap.
     */
    @JvmSynchronized fun onSwitchFinger(id: Long, x: Float, y: Float, lifted: Boolean = true) {
        val tap = deciding && lifted
        startX = x
        startY = y
        down = true
        deciding = false
        swiped = false
        jumpHeld = others.remove(id)
        if (tap) { // a press of its own, beside any the other fingers hold
            letGo()
            pendingPress = true
        } else if (!fingerHolds() && !keyHeld) {
            letGo()
        }
    }

    @JvmSynchronized fun onUp() {
        if (deciding) pendingPress = true // a quick tap
        deciding = false
        down = false
        jumpHeld = false
        others.clear()
        if (!keyHeld) letGo() // a jump key still down keeps the jump held (#171)
    }

    /**
     * A jump key went down (#171): a fresh press, held until [onJumpKeyUp]. A key already down
     * (auto-repeat) changes nothing. While a finger holds a jump too, the key is a new press, like
     * a second finger, so the game sees a press edge.
     */
    @JvmSynchronized fun onJumpKeyDown() {
        if (keyHeld) return
        if (fingerHolds()) letGo()
        keyHeld = true
        pendingPress = true
    }

    /** The jump key lifted (#171). A press the game hasn't seen yet still counts for one tick, like a quick tap. */
    @JvmSynchronized fun onJumpKeyUp() {
        keyWaiting = false
        if (!keyHeld) return
        keyHeld = false
        // A finger still holding the jump keeps it held: no release (and so no new press after it).
        if (!fingerHolds()) letGo()
    }

    /**
     * A jump key went down during the resume countdown (#165, #171): the game isn't taking input
     * yet. If it is still down when the countdown ends ([onCountdownEnded]), it is a fresh press,
     * as a finger put down then is. A key held from before the pause never is: pausing forgot it.
     */
    @JvmSynchronized fun onJumpKeyDuringCountdown() {
        keyWaiting = true
    }

    /** The countdown is over (each tick the game plays): a jump key waiting from it goes down now. */
    @JvmSynchronized fun onCountdownEnded() {
        if (!keyWaiting) return
        keyWaiting = false
        onJumpKeyDown()
    }

    /**
     * A slide key (#171): one slide, as a swipe down. Unlike a swipe it doesn't let go of a held jump
     * key: the keys are separate buttons, so jump can stay held through a slide or a throw.
     */
    @JvmSynchronized fun onSlideKey() {
        pendingSlide = true
    }

    /** A throw key (#171): one seed, as a swipe forward (left-handed doesn't mirror keys). */
    @JvmSynchronized fun onThrowKey() {
        pendingThrow = true
    }

    @JvmSynchronized fun onCancel() {
        deciding = false
        down = false
        jumpHeld = false
        others.clear()
        if (!keyHeld) letGo()
    }

    /**
     * How many times [reset] has run. [KeyRouter] reads it to forget the jump keys it counts as
     * down when play forgot them (#68).
     */
    @Volatile var resets = 0
        private set

    /** Forgets every finger: play stopped (pause, menus) or a new game started. Nothing stays held. */
    @JvmSynchronized fun reset() {
        resets++
        down = false
        deciding = false
        swiped = false
        jumpHeld = false
        others.clear()
        keyHeld = false
        keyWaiting = false
        pendingPress = false
        pendingSlide = false
        pendingThrow = false
        letGo()
    }

    /**
     * Whether a finger was down as a held jump (a quick tap never is, but a second finger counts from its first
     * poll) when the last [poll] ran.
     * Set inside [poll], so it always matches that poll's input: a finger lifting right after
     * can't slip in between. The tutorial's "hold" stop reads it.
     */
    @Volatile var heldAtPoll = false
        private set

    /** This tick's input. [lastHeld] is whether the game saw jump held last tick. */
    @JvmSynchronized fun poll(now: Long, lastHeld: Boolean): Input {
        if (deciding && now - downTime >= holdDelayMs) becomeJump()
        heldAtPoll = fingerHolds() || keyHeld
        val slide = pendingSlide
        val throwSeed = pendingThrow
        pendingSlide = false
        pendingThrow = false
        partingRelease = false
        if (pendingRelease) {
            pendingRelease = false
            // Give the game a released tick first, so a following press counts as new.
            if (lastHeld) return Input(false, slide, throwSeed)
        }
        val held = fingerHolds() || keyHeld || pendingPress
        pendingPress = false
        return Input(held, slide, throwSeed)
    }

    companion object {
        /** How long a touch must stay put before it is a held jump rather than a possible swipe. */
        const val DEFAULT_HOLD_DELAY_MS = 60L
    }

    private fun becomeJump() {
        deciding = false
        if (others.isNotEmpty() && !pendingRelease) { // its own press, beside the jump another finger holds
            pendingRelease = true
            partingRelease = true
        }
        jumpHeld = true
        pendingPress = true
    }
}
