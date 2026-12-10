package com.jaypetez.byrdman

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.Move

/**
 * Plays the game on a device with real finger gestures, one tick at a time.
 *
 * Each tick an [Autopilot] (run by the test, not the app) decides what to do, and the driver
 * does it the way a person would: a finger goes down and stays down to hold a jump, lifts to let
 * go, swipes down to slide and swipes right to throw. The events go through the real input
 * system, [GameView.onTouchEvent] and [TouchInput]; only then does the game take one tick
 * ([GameView.manualTicks]), so the clock can never make the test flaky.
 *
 * Tutorial prompts are answered like a new player would: first a wrong gesture (which must be
 * ignored while the game holds still), then the one asked for. A held jump is held a while, and
 * between the "tap to jump" and "tap again in the air" prompts the finger stays off.
 */
class GestureDriver(private val view: GameView) {
    private val autopilot = Autopilot()
    private val automation get() = InstrumentationRegistry.getInstrumentation().uiAutomation

    private var fingerDown = false
    private var downTime = 0L
    private var x = 0f
    private var y = 0f

    /** Gestures made, by kind. */
    val counts = mutableMapOf("press" to 0, "release" to 0, "slide" to 0, "throw" to 0)

    /** What the game actually received from the gestures, by kind (read from [GameView.lastInput]). */
    val received = mutableMapOf("slide" to 0, "throw" to 0)

    /** Swipe left, not right, to throw (the left-handed setting). */
    var leftHanded = false

    /** Tutorial prompts answered, in order. */
    val prompts = mutableListOf<Move>()

    /** Problems seen while a prompt waited (the game moved, the prompt went away on a wrong gesture). Should be empty. */
    val promptProblems = mutableListOf<String>()

    /** Ticks the skip button was up with no prompt waiting (it must only show with a prompt). Should be 0. */
    var skipWithoutPrompt = 0
        private set

    private fun skipShown() = view.withMenu { m -> m?.buttons(view.width.toFloat(), view.height.toFloat())?.any { it.id == "skip" } == true }

    /** Ticks left to keep holding after the "hold" prompt. */
    private var holdFor = 0

    /** Ticks where the input the game took (through TouchInput) differed from the one asked for. Should be 0. */
    var mismatches = 0
        private set

    /**
     * Plays until [done] or [maxTicks] ticks have passed, then gives the clock back. Returns the ticks
     * played. The autopilot picks the inputs, unless a [policy] is given (a deliberately clumsy player).
     */
    fun play(maxTicks: Int, policy: ((com.jaypetez.byrdman.core.Game) -> Input)? = null, done: () -> Boolean): Int {
        val wasManual = view.manualTicks
        view.manualTicks = true
        try {
            var ticks = 0
            while (ticks < maxTicks && !done()) {
                val prompt = view.tutorialPrompt
                if (prompt != null) {
                    answer(prompt)
                    ticks++
                    continue
                }
                if (skipShown()) skipWithoutPrompt++
                val input = when {
                    holdFor > 0 -> Input.JUMP.also { holdFor-- }
                    // A learner keeps the finger off in the air until "tap again" shows.
                    view.tutorialNext == Move.DOUBLE_JUMP && view.withGame { !it.player.onGround } -> Input.NONE
                    else -> view.withGame { if (it.phase == Phase.FINISHED) null else policy?.invoke(it) ?: autopilot.decide(it) } ?: Input.NONE
                }
                act(input)
                val taken = view.inputsTaken
                view.step()
                ticks++
                if (view.inputsTaken == taken) continue // the game didn't step (results, pause): nothing to compare
                val got = view.lastInput
                if (got.slide) received.merge("slide", 1, Int::plus)
                if (got.throwSeed) received.merge("throw", 1, Int::plus)
                if (got != input) {
                    mismatches++
                    autopilot.reset() // the plan assumed an input that didn't happen: plan again
                }
            }
            if (fingerDown) lift()
            return ticks
        } finally {
            view.manualTicks = wasManual
        }
    }

    /** Answers a tutorial prompt: a wrong gesture (ignored, nothing moves), then the right one, which is that tick's input. */
    private fun answer(prompt: Move) {
        prompts += prompt
        if (!skipShown()) promptProblems += "$prompt: no skip button while it waits"
        val tick = view.withGame { it.tick }
        val taken = view.inputsTaken
        // Wrong first: a swipe down for a jump prompt, a quick tap for the others (a tap is not a hold).
        when (prompt) {
            Move.TAP, Move.DOUBLE_JUMP -> swipe(downward = true)
            Move.HOLD, Move.SLIDE, Move.THROW -> {
                if (fingerDown) lift()
                down()
                lift()
            }
        }
        view.step(5)
        if (view.tutorialPrompt != prompt) promptProblems += "$prompt: a wrong gesture ended the prompt"
        if (view.withGame { it.tick } != tick || view.inputsTaken != taken) promptProblems += "$prompt: the game moved while waiting"
        // Right.
        val want = when (prompt) {
            Move.TAP, Move.DOUBLE_JUMP -> {
                if (fingerDown) lift()
                down()
                lift()
                Input.JUMP
            }
            Move.HOLD -> {
                if (fingerDown) lift()
                down()
                SystemClock.sleep(HOLD_DELAY_MS + 10)
                holdFor = HOLD_TICKS
                Input.JUMP
            }
            Move.SLIDE -> Input.SLIDE.also { swipe(downward = true) }
            Move.THROW -> Input.THROW.also { swipe(downward = false) }
        }
        view.step()
        if (view.inputsTaken != taken + 1) promptProblems += "$prompt: the right gesture didn't start the game again"
        if (view.lastInput != want) {
            mismatches++
            promptProblems += "$prompt: the game got ${view.lastInput}, not $want"
        }
        if (view.tutorialPrompt == prompt) promptProblems += "$prompt: still waiting after the right gesture"
        autopilot.reset()
    }

    /** A swipe down, or forward (right; left when [leftHanded]). */
    private fun swipe(downward: Boolean) {
        val d = view.height / 4f
        if (!fingerDown) down()
        if (downward) move(x, y + d) else move(x + (if (leftHanded) -d else d), y)
        lift()
    }

    private fun act(input: Input) {
        when {
            input.slide || input.throwSeed -> {
                swipe(downward = input.slide)
                counts.merge(if (input.slide) "slide" else "throw", 1, Int::plus)
            }
            input.jumpHeld && !fingerDown -> {
                down()
                // A touch becomes a held jump once it has stayed put a moment (TouchInput.holdDelayMs).
                SystemClock.sleep(HOLD_DELAY_MS + 10)
                counts.merge("press", 1, Int::plus)
            }
            !input.jumpHeld && fingerDown -> {
                lift()
                counts.merge("release", 1, Int::plus)
            }
        }
    }

    private fun down() {
        val loc = IntArray(2).also { view.getLocationOnScreen(it) }
        x = loc[0] + view.width / 2f
        y = loc[1] + view.height * 0.6f
        downTime = SystemClock.uptimeMillis()
        send(MotionEvent.ACTION_DOWN, x, y)
        fingerDown = true
    }

    private fun move(toX: Float, toY: Float) {
        x = toX
        y = toY
        send(MotionEvent.ACTION_MOVE, x, y)
    }

    private fun lift() {
        send(MotionEvent.ACTION_UP, x, y)
        fingerDown = false
    }

    /** Injects one event and waits until the view has handled it. */
    private fun send(action: Int, x: Float, y: Float) {
        val before = view.touchEvents
        val e = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
        e.source = InputDevice.SOURCE_TOUCHSCREEN
        check(automation.injectInputEvent(e, true)) { "could not inject $e" }
        e.recycle()
        val end = SystemClock.uptimeMillis() + 2_000
        while (view.touchEvents == before) {
            check(SystemClock.uptimeMillis() < end) { "the view never got the touch event" }
            SystemClock.sleep(1)
        }
    }

    companion object {
        const val HOLD_DELAY_MS = TouchInput.DEFAULT_HOLD_DELAY_MS

        /** How long the "hold" prompt's jump is held: about a full jump. */
        const val HOLD_TICKS = 24
    }
}
