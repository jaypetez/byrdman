package com.jaypetez.byrdman

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.TimeoutException

/**
 * Issue #78: `UiAutomation.injectInputEvent(e, sync = true)` returns false when the system can't
 * deliver the event in time: the window has lost focus for a moment, or a loaded host is busy.
 * A single-shot `assertTrue(injectInputEvent(...))` turned that transient refusal into a failed
 * test. Every device test that injects input goes through [injectTouch] instead.
 */
internal object InputInjection {
    /** Tries per event, the first included. */
    const val ATTEMPTS = 5

    /** How long a retry waits for the view's window to have focus. */
    const val FOCUS_WAIT_MS = 2_000L

    /**
     * Injects the event [eventFor] builds for each attempt until [inject] returns true, at most
     * [attempts] times. After each refusal it runs [settle] (wait for idle and focus) and then asks
     * [delivered] whether the refused event got through after all: a sync injection can time out
     * while the event still waits in the app's input queue, and settling lets the app handle it.
     * If so it stops, so a touch is never handled twice, and that includes the last attempt.
     * Throws an [AssertionError] naming [what] and the attempts when every try is refused.
     */
    fun <E> injectWithRetry(
        what: Any?,
        eventFor: (attempt: Int) -> E,
        attempts: Int = ATTEMPTS,
        delivered: () -> Boolean = { false },
        settle: (failedAttempt: Int) -> Unit,
        inject: (E) -> Boolean,
    ) {
        require(attempts >= 1) { "attempts must be at least 1, was $attempts" }
        for (attempt in 1..attempts) {
            if (inject(eventFor(attempt))) return
            settle(attempt)
            if (delivered()) return
        }
        throw AssertionError(
            "injectInputEvent refused $what $attempts times in a row, after waiting for idle and " +
                "window focus between tries (issue #78): is a system dialog or another window on top?",
        )
    }

    /** Waits for the UI to go idle, then (with a [view]) for its window to have focus. */
    fun settle(view: View?) {
        try {
            InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(100, 1_000)
        } catch (_: TimeoutException) {
            // A game view animates; a busy UI is no reason to stop retrying.
        }
        if (view == null) return
        val end = SystemClock.uptimeMillis() + FOCUS_WAIT_MS
        while (!view.hasWindowFocus() && SystemClock.uptimeMillis() < end) SystemClock.sleep(20)
    }

    /**
     * A copy of [e] whose eventTime is [shiftMs] later, everything else (downTime, action,
     * pointers, source) the same. A retry sends this, shifted by the time spent retrying, so the
     * event is exactly as old as the caller made it, never older: InputDispatcher drops motion
     * events about 10 s stale, and a caller's deliberate eventTime (such as eventTime = downTime)
     * keeps its meaning.
     */
    fun retimed(e: MotionEvent, shiftMs: Long): MotionEvent {
        val n = e.pointerCount
        val props = Array(n) { i -> MotionEvent.PointerProperties().also { e.getPointerProperties(i, it) } }
        val coords = Array(n) { i -> MotionEvent.PointerCoords().also { e.getPointerCoords(i, it) } }
        return MotionEvent.obtain(
            e.downTime, e.eventTime + shiftMs, e.action, n, props, coords, e.metaState, e.buttonState,
            e.xPrecision, e.yPrecision, e.deviceId, e.edgeFlags, e.source, e.flags,
        )
    }
}

/**
 * Injects [event] synchronously through the instrumentation's UiAutomation, retrying a refusal
 * (see [InputInjection.injectWithRetry]) after waiting for idle and for [view]'s window focus.
 * Each retry sends a fresh copy, retimed by the time spent retrying ([InputInjection.retimed]).
 * Pass [delivered] when the caller can tell the event already reached the view. The caller still
 * owns and recycles [event].
 */
internal fun injectTouch(event: MotionEvent, view: View? = null, delivered: () -> Boolean = { false }) {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    val firstTry = SystemClock.uptimeMillis()
    InputInjection.injectWithRetry(
        what = event,
        eventFor = { attempt -> if (attempt == 1) event else InputInjection.retimed(event, SystemClock.uptimeMillis() - firstTry) },
        delivered = delivered,
        settle = { InputInjection.settle(view) },
        inject = { e ->
            try {
                automation.injectInputEvent(e, true)
            } finally {
                if (e !== event) e.recycle()
            }
        },
    )
}
