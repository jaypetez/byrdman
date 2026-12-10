package com.jaypetez.byrdman.audio

import com.jaypetez.byrdman.audio.FocusKeeper.Change
import com.jaypetez.byrdman.audio.FocusKeeper.Request
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

/** When the game asks for audio focus, gives it up, and waits (#186, #178). */
class FocusKeeperTest {
    /** A fake AudioManager: answers each request with [answer] and counts the calls. */
    private class FakeApi(var answer: Request = Request.GRANTED) : FocusKeeper.Api {
        var requests = 0
        var abandons = 0
        override fun request(): Request {
            requests++
            return answer
        }

        override fun abandon() {
            abandons++
        }
    }

    private val api = FakeApi()
    private val focus = FocusKeeper(api)

    @Test
    fun `a game that can be heard takes focus in front and gives it up in the background`() {
        focus.setAudible(true)
        assertEquals("not before the app is in front", 0, api.requests)
        focus.resume()
        assertEquals(1, api.requests)
        assertFalse(focus.quiet)
        focus.pause()
        assertEquals(1, api.abandons)
        assertTrue(focus.quiet)
    }

    @Test
    fun `with music and effects off the game never asks for focus so the player's music keeps playing - 186`() {
        focus.setAudible(false)
        focus.resume()
        focus.retry() // a new screen
        focus.pause()
        focus.resume()
        assertEquals(0, api.requests)
        // Muted while holding focus: it is given back at once.
        focus.setAudible(true)
        assertEquals(1, api.requests)
        focus.setAudible(false)
        assertEquals(1, api.abandons)
        assertTrue(focus.quiet)
    }

    @Test
    fun `after another app takes focus for good a new screen doesn't take it back - 186`() {
        focus.setAudible(true)
        focus.resume()
        focus.onChange(Change.LOSS)
        assertTrue(focus.quiet)
        assertEquals("a lost focus is let go", 1, api.abandons)
        repeat(3) { focus.retry() } // title -> stage -> results -> stage
        assertEquals("only the first request", 1, api.requests)
        assertTrue(focus.quiet)
        // Coming back to the app is the player asking for the game again.
        focus.pause()
        focus.resume()
        assertEquals(2, api.requests)
        assertFalse(focus.quiet)
    }

    @Test
    fun `after a loss turning a sound on asks again`() {
        focus.setAudible(true)
        focus.resume()
        focus.onChange(Change.LOSS)
        focus.setAudible(false)
        focus.setAudible(true)
        assertEquals(2, api.requests)
        assertFalse(focus.quiet)
    }

    @Test
    fun `asked during a call the delayed gain brings the sound back when the call ends - 178`() {
        api.answer = Request.DELAYED
        focus.setAudible(true)
        focus.resume()
        assertTrue("quiet while the call goes on", focus.quiet)
        focus.retry()
        assertEquals("no second request while one waits", 1, api.requests)
        focus.onChange(Change.GAIN) // the call ended
        assertFalse(focus.quiet)
    }

    @Test
    fun `a refused request is asked again on the next screen - 178`() {
        api.answer = Request.FAILED
        focus.setAudible(true)
        focus.resume()
        assertTrue(focus.quiet)
        api.answer = Request.GRANTED
        focus.retry()
        assertEquals(2, api.requests)
        assertFalse(focus.quiet)
    }

    @Test
    fun `a delayed gain that arrives after the game was muted or paused is ignored`() {
        api.answer = Request.DELAYED
        focus.setAudible(true)
        focus.resume()
        focus.pause()
        assertEquals("the waiting request is withdrawn", 1, api.abandons)
        focus.onChange(Change.GAIN)
        assertTrue(focus.quiet)
    }

    @Test
    fun `a short loss quiets the game until the gain and a duck only softens it`() {
        focus.setAudible(true)
        focus.resume()
        focus.onChange(Change.LOSS_TRANSIENT)
        assertTrue(focus.quiet)
        focus.retry()
        assertEquals("focus comes back by itself", 1, api.requests)
        focus.onChange(Change.GAIN)
        assertFalse(focus.quiet)
        focus.onChange(Change.LOSS_TRANSIENT_CAN_DUCK)
        assertFalse(focus.quiet)
        assertTrue(focus.ducked)
        focus.onChange(Change.GAIN)
        assertFalse(focus.ducked)
    }
}
