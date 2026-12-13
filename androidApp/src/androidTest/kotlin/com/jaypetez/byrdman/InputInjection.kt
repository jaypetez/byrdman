package com.jaypetez.byrdman

import android.os.SystemClock
import android.view.InputEvent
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
     * Calls [inject] on [event] until it returns true, at most [attempts] times. Before each retry
     * it asks [delivered] whether an earlier refusal got through after all (a sync injection can
     * time out after the event was delivered), and stops if so, so a touch is never handled twice.
     * Otherwise it runs [settle] (wait for idle and focus) and tries again. Throws an
     * [AssertionError] naming the event and the attempts when every try is refused.
     */
    fun <E> injectWithRetry(
        event: E,
        attempts: Int = ATTEMPTS,
        delivered: () -> Boolean = { false },
        settle: (failedAttempt: Int) -> Unit,
        inject: (E) -> Boolean,
    ) {
        require(attempts >= 1) { "attempts must be at least 1, was $attempts" }
        for (attempt in 1..attempts) {
            if (inject(event)) return
            if (attempt == attempts) break
            if (delivered()) return
            settle(attempt)
        }
        throw AssertionError(
            "injectInputEvent refused $event $attempts times in a row, after waiting for idle and " +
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
}

/**
 * Injects [event] synchronously through the instrumentation's UiAutomation, retrying a refusal
 * (see [InputInjection.injectWithRetry]) after waiting for idle and for [view]'s window focus.
 * Pass [delivered] when the caller can tell the event already reached the view.
 */
internal fun injectTouch(event: InputEvent, view: View? = null, delivered: () -> Boolean = { false }) {
    val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
    InputInjection.injectWithRetry(
        event,
        delivered = delivered,
        settle = { InputInjection.settle(view) },
        inject = { automation.injectInputEvent(it, true) },
    )
}
