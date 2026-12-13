package com.jaypetez.byrdman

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
    /** Refuses the first [refusals] calls, then accepts. */
    private class FakeInjector(private val refusals: Int) {
        var calls = 0
        fun inject(e: String): Boolean {
            calls++
            return calls > refusals
        }
    }

    @Test
    fun aRefusalOnceIsRetriedAfterSettling() {
        val fake = FakeInjector(refusals = 1)
        val settled = mutableListOf<Int>()
        InputInjection.injectWithRetry("tap", settle = { settled += it }, inject = fake::inject)
        assertEquals("injected again after the refusal", 2, fake.calls)
        assertEquals("waited for idle and focus once, after attempt 1", listOf(1), settled)
    }

    @Test
    fun aRefusalEveryTimeFailsWithAClearMessageAfterTheBound() {
        val fake = FakeInjector(refusals = Int.MAX_VALUE)
        var settles = 0
        try {
            InputInjection.injectWithRetry("tap", settle = { settles++ }, inject = fake::inject)
            fail("every injection was refused, so the helper must fail")
        } catch (e: AssertionError) {
            assertTrue(e.message!!, e.message!!.contains("refused tap ${InputInjection.ATTEMPTS} times"))
        }
        assertEquals(InputInjection.ATTEMPTS, fake.calls)
        assertEquals("no settle after the last try", InputInjection.ATTEMPTS - 1, settles)
    }

    @Test
    fun aRefusedEventThatArrivedAnywayIsNotSentTwice() {
        val fake = FakeInjector(refusals = 1)
        InputInjection.injectWithRetry("tap", delivered = { true }, settle = { fail("no settle needed") }, inject = fake::inject)
        assertEquals("the view already has it: no second copy", 1, fake.calls)
    }
}
