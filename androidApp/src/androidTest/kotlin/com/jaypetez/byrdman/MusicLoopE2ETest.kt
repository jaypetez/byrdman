package com.jaypetez.byrdman

import android.content.Intent
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jaypetez.byrdman.audio.AudioPlayer
import com.jaypetez.byrdman.audio.Track
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Gapless music (#158) on a device: the title track plays with its next player chained behind it,
 * goes round its loop point through the chain (no stop and restart), and the chain survives the
 * app going to the background and back and the audio focus rules ([com.jaypetez.byrdman.audio.FocusKeeper], #186):
 * a short loss goes quiet and comes back by itself, a lasting one stays quiet until the app is
 * opened again. The emulators have no audio out, so the owner gives it the final listen on a phone.
 */
@RunWith(AndroidJUnit4::class)
class MusicLoopE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val am get() = ApplicationProvider.getApplicationContext<android.content.Context>().getSystemService(AudioManager::class.java)
    /** The focus requests this test made: given up in [close] too, so a failure part way never leaves another test without focus. */
    private val focusRequests = ArrayList<AudioFocusRequest>()

    @Before
    fun freshPrefs() {
        ApplicationProvider.getApplicationContext<android.content.Context>().getSharedPreferences("byrdman", 0).edit()
            .clear().putString("settings", "v=3;quietOnSilent=0;tutorialDone=1").commit()
    }

    @After
    fun close() {
        for (r in focusRequests) am.abandonAudioFocusRequest(r)
        if (::scenario.isInitialized) scenario.close()
    }

    /** Takes audio focus as another app would ([gain]), kept for [close] to give up. */
    private fun takeFocus(gain: Int): AudioFocusRequest =
        AudioFocusRequest.Builder(gain).setOnAudioFocusChangeListener { }.build().also {
            focusRequests += it
            assertEquals(AudioManager.AUDIOFOCUS_REQUEST_GRANTED, am.requestAudioFocus(it))
        }

    private fun audio(): AudioPlayer.Snapshot = view.audio!!.snapshot()!!

    private fun waitFor(what: String, ms: Long, cond: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (cond()) return
            Thread.sleep(25)
        }
        throw AssertionError("timed out waiting for $what (audio=${view.audio?.snapshot()})")
    }

    /** [cond] holds throughout the next [ms] (checked every 25 ms). */
    private fun holdsFor(what: String, ms: Long, cond: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (!cond()) throw AssertionError("$what (audio=${view.audio?.snapshot()})")
            Thread.sleep(25)
        }
    }

    /**
     * Moves the title track to just before its loop point and waits for the chain to carry it round.
     *
     * It seeks only once the player is seen moving (#79). A player the chain has only just started,
     * or one just started again, can be "playing" before its audio output is going; a seek then
     * leaves it stuck at the seek point for good (the platform logs "audio sink is not ready"), so
     * the loop never comes round. The game never seeks, and a hand-over followed at once by a focus
     * loss and a restart (no seek) went on fine in the same runs, so it is the test's seek that sticks.
     */
    private fun goesRound(what: String) {
        val before = audio().loops
        assertTrue("$what: chained before the loop point", audio().chained)
        val from = audio().positionMs
        waitFor("$what: the player moving before the seek", 5_000) { audio().positionMs >= from + MOVING_MS }
        assertTrue("$what: seeked near the end", view.audio!!.seekNearLoopEnd())
        waitFor("$what: round the loop point through the chain", 10_000) { audio().loops > before }
        waitFor("$what: still the title music, chained again", 5_000) { audio().let { it.playing == Track.TITLE && it.chained } }
    }

    @Test
    fun theTitleLoopIsChained_goesRoundGapless_andSurvivesPauseResumeAndFocus() {
        scenario = ActivityScenario.launch(Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
        waitFor("title music, chained", 10_000) { audio().let { it.playing == Track.TITLE && it.chained } }
        goesRound("first loop")
        goesRound("second loop")

        // The app goes to the background: quiet, and the chain is kept for when it comes back.
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        waitFor("quiet in the background", 5_000) { audio().playing == null }
        assertTrue("still chained while paused", audio().chained)
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        scenario.onActivity { view = it.gameView }
        waitFor("title music back", 5_000) { audio().playing == Track.TITLE }
        goesRound("after pause and resume")

        // A short focus loss (a voice note): quiet, then back by itself, still chained.
        val brief = takeFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        waitFor("quiet while another app has focus", 5_000) { audio().playing == null }
        assertTrue("chained through a short loss", audio().chained)
        am.abandonAudioFocusRequest(brief)
        waitFor("back when focus returns", 5_000) { audio().playing == Track.TITLE }
        goesRound("after a short focus loss")

        // A lasting loss (another app starts its music): quiet, and the game doesn't take focus back
        // by itself when that app stops; opening the game again does.
        val lasting = takeFocus(AudioManager.AUDIOFOCUS_GAIN)
        waitFor("quiet after a lasting loss", 5_000) { audio().playing == null }
        am.abandonAudioFocusRequest(lasting)
        holdsFor("not taken back by itself", 1_000) { audio().playing == null }
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        scenario.onActivity { view = it.gameView }
        waitFor("back once the game is opened again", 5_000) { audio().playing == Track.TITLE }
        goesRound("after a lasting loss")
    }

    private companion object {
        /**
         * How far the player must move (ms) before [goesRound] seeks: its audio output is running. 300 is what
         * the loaded diagnostic measured (#79: none stuck in 75 hand-overs).
         */
        const val MOVING_MS = 300
    }
}
