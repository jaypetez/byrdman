package com.jaypetez.byrdman

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Issue #78: the shared injection helper retries a refused injection. A fake injector stands in
 * for UiAutomation, so the refusal happens on every run, not only on a loaded host.
 */
@RunWith(AndroidJUnit4::class)
class InputInjectionTest {
    /** Refuses the first [refusals] calls, then accepts. Records what it was sent. */
    private class FakeInjector(private val refusals: Int) {
        val sent = mutableListOf<String>()
        val calls get() = sent.size
        fun inject(e: String): Boolean {
            sent += e
            return calls > refusals
        }
    }

    private fun tap(attempt: Int) = "tap#$attempt"

    @Test
    fun aRefusalOnceIsRetriedAfterSettling() {
        val fake = FakeInjector(refusals = 1)
        val settled = mutableListOf<Int>()
        InputInjection.injectWithRetry("tap", ::tap, settle = { settled += it }, inject = fake::inject)
        assertEquals("injected again after the refusal", 2, fake.calls)
        assertEquals("waited for idle and focus once, after attempt 1", listOf(1), settled)
    }

    @Test
    fun aRefusalEveryTimeFailsWithAClearMessageAfterTheBound() {
        val fake = FakeInjector(refusals = Int.MAX_VALUE)
        var settles = 0
        try {
            InputInjection.injectWithRetry("tap", ::tap, settle = { settles++ }, inject = fake::inject)
            fail("every injection was refused, so the helper must fail")
        } catch (e: AssertionError) {
            assertTrue(e.message!!, e.message!!.contains("refused tap ${InputInjection.ATTEMPTS} times"))
        }
        assertEquals(InputInjection.ATTEMPTS, fake.calls)
        assertEquals("settled after every refusal, the last included", InputInjection.ATTEMPTS, settles)
    }

    @Test
    fun aRefusedEventThatArrivedAnywayIsNotSentTwice() {
        val fake = FakeInjector(refusals = 1)
        InputInjection.injectWithRetry("tap", ::tap, delivered = { true }, settle = {}, inject = fake::inject)
        assertEquals("the view already has it: no second copy", 1, fake.calls)
    }

    /** Review of #86: the event sat in the app's queue and was handled while the helper settled. */
    @Test
    fun anEventHandledWhileSettlingIsNotSentTwice() {
        val fake = FakeInjector(refusals = Int.MAX_VALUE)
        var handled = false
        InputInjection.injectWithRetry("tap", ::tap, delivered = { handled }, settle = { handled = true }, inject = fake::inject)
        assertEquals("delivered() is asked after settling: no second copy", 1, fake.calls)
    }

    /** Review of #86: the last refused injection got through after all; that is not a failure. */
    @Test
    fun aLastRefusalThatWasDeliveredDoesNotFail() {
        val fake = FakeInjector(refusals = Int.MAX_VALUE)
        InputInjection.injectWithRetry("tap", ::tap, delivered = { fake.calls >= InputInjection.ATTEMPTS }, settle = {}, inject = fake::inject)
        assertEquals(InputInjection.ATTEMPTS, fake.calls)
    }

    /** Review of #86: each retry sends a fresh event, not the first one again. */
    @Test
    fun eachAttemptInjectsTheEventBuiltForIt() {
        val fake = FakeInjector(refusals = 2)
        InputInjection.injectWithRetry("tap", ::tap, settle = {}, inject = fake::inject)
        assertEquals(listOf("tap#1", "tap#2", "tap#3"), fake.sent)
    }

    @Test
    fun aRetimedEventIsTheSameTouchOnlyLater() {
        val down = SystemClock.uptimeMillis() - 5_000
        val e = MotionEvent.obtain(down, down, MotionEvent.ACTION_MOVE, 120f, 340f, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
        val r = InputInjection.retimed(e, 3_000)
        try {
            assertEquals("eventTime moves by the shift", down + 3_000, r.eventTime)
            assertEquals("the gesture's downTime stays", down, r.downTime)
            assertEquals(MotionEvent.ACTION_MOVE, r.action)
            assertEquals(120f, r.x, 0f)
            assertEquals(340f, r.y, 0f)
            assertEquals(InputDevice.SOURCE_TOUCHSCREEN, r.source)
            assertEquals(1, r.pointerCount)
        } finally {
            r.recycle()
            e.recycle()
        }
    }
}
