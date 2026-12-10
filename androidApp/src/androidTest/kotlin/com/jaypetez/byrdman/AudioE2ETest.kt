package com.jaypetez.byrdman

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.audio.AudioPlayer
import com.jaypetez.byrdman.audio.SoundMap
import com.jaypetez.byrdman.audio.Track
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Sound on a device: every effect loads, the right music plays per screen, and the settings switch it off. */
@RunWith(AndroidJUnit4::class)
class AudioE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView

    @Before
    fun freshPrefs() {
        // The emulator's ringer mode is not ours to set: don't let "quiet on silent" decide the test.
        ApplicationProvider.getApplicationContext<android.content.Context>().getSharedPreferences("byrdman", 0).edit()
            .clear().putString("settings", "v=3;quietOnSilent=0;tutorialDone=1").commit()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
    }

    private fun screen() = view.withMenu { it!!.screen }

    private fun audio(): AudioPlayer.Snapshot = view.audio!!.snapshot()!!

    /**
     * How long the 26 sound effects may take to load. SoundPool decodes them one by one, and on a busy
     * host (several emulators and the CI container at once) 10 s was too short: the overnight
     * launch-15 run saw 18 to 25 of 26 loaded at 10 s, twice in a row, with nothing wrong in the game.
     * Since #158's gapless chain two music players decode beside the pool from launch, and on the
     * tablet render AVD (emulator-5572, software codecs) all 26 loaded, every one with status 0, in
     * 36 s (launch 22, logged per load): 30 s failed it twice in a row, on origin/main too.
     */
    private val SOUNDS_LOAD_MS = 60_000L

    private fun waitFor(what: String, ms: Long, cond: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (cond()) return
            Thread.sleep(25)
        }
        throw AssertionError("timed out waiting for $what (screen=${screen()}, audio=${view.audio?.snapshot()})")
    }

    private fun tap(id: String) {
        val b = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == id } }
        val loc = IntArray(2).also { view.getLocationOnScreen(it) }
        val x = loc[0] + (b.left + b.right) / 2
        val y = loc[1] + (b.top + b.bottom) / 2
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val down = SystemClock.uptimeMillis()
        for ((action, t) in listOf(MotionEvent.ACTION_DOWN to down, MotionEvent.ACTION_UP to down + 50)) {
            val e = MotionEvent.obtain(down, t, action, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            assertTrue("injected the tap on '$id'", automation.injectInputEvent(e, true))
            e.recycle()
        }
    }

    @Test
    fun effectsLoadMusicFollowsTheScreenFocusAndLifecycle_andTheSettingsSilenceIt() {
        launch()
        waitFor("every effect loaded", SOUNDS_LOAD_MS) { audio().let { it.soundsTotal == SoundMap.ALL_SFX.size && it.soundsLoaded == it.soundsTotal } }
        waitFor("title music", 5_000) { audio().playing == Track.TITLE }

        tap("play")
        waitFor("world 1 map", 3_000) { screen() is Screen.WorldMap }
        tap("stage:1-1")
        waitFor("stage on", 3_000) { screen() == Screen.Playing("1-1") }
        waitFor("Meadow music", 5_000) { audio().playing == Track.MEADOW }

        // Another app takes audio focus for a while (a call, a voice note): the game goes quiet, then comes back.
        val am = ApplicationProvider.getApplicationContext<android.content.Context>().getSystemService(android.media.AudioManager::class.java)
        val other = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setOnAudioFocusChangeListener { }.build()
        assertEquals(android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED, am.requestAudioFocus(other))
        waitFor("quiet while another app has focus", 5_000) { audio().playing == null }
        am.abandonAudioFocusRequest(other)
        waitFor("Meadow back when focus returns", 5_000) { audio().playing == Track.MEADOW }

        // Leaving the app pauses the music; coming back carries on.
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        waitFor("quiet in the background", 5_000) { audio().playing == null }
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        scenario.onActivity { view = it.gameView }
        // Coming back shows the pause menu; the stage's music plays under it.
        waitFor("Meadow after coming back", 5_000) { audio().playing == Track.MEADOW }

        if ((screen() as? Screen.Playing)?.paused != true) tap("pause")
        waitFor("paused", 3_000) { (screen() as? Screen.Playing)?.paused == true }
        tap("settings")
        waitFor("settings", 3_000) { screen() is Screen.Settings }
        tap("tab:audio")
        waitFor("audio tab", 3_000) { (screen() as Screen.Settings).tab == "audio" }
        assertEquals("settings from a paused stage keep the stage's music", Track.MEADOW, audio().playing)

        // Menu taps click; with effects off they don't.
        val clicks = view.audio!!.sfxPlayed
        assertTrue("the taps so far clicked ($clicks)", clicks > 0)
        tap("set:sfx")
        waitFor("effects off", 3_000) { !view.withMenu { it!!.settings.sfx } }
        Thread.sleep(300)
        val afterOff = view.audio!!.sfxPlayed
        assertEquals("turning effects off makes no click", clicks, afterOff)
        tap("tab:audio")
        Thread.sleep(300)
        assertEquals("no clicks with effects off", afterOff, view.audio!!.sfxPlayed)
        tap("set:sfx")
        waitFor("turning effects on clicks", 3_000) { view.audio!!.sfxPlayed > afterOff }

        tap("set:music")
        waitFor("music off", 5_000) { !view.withMenu { it!!.settings.music } && audio().playing == null }

        // Still off after reopening the app.
        scenario.close()
        launch()
        waitFor("effects loaded again", SOUNDS_LOAD_MS) { audio().let { it.soundsLoaded == it.soundsTotal } }
        Thread.sleep(800)
        assertEquals("no music with music off", null, audio().playing)
    }

    private fun prefs(line: String) {
        ApplicationProvider.getApplicationContext<android.content.Context>().getSharedPreferences("byrdman", 0).edit()
            .clear().putString("settings", line).commit()
    }

    private fun shell(cmd: String) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(cmd).close()
    }

    @Test
    fun aMutedGameNeverTakesFocus_soAnotherAppKeepsPlaying_untilASoundIsTurnedOn_186() {
        prefs("v=3;music=0;sfx=0;tutorialDone=1")
        // "Another app" playing music holds focus for good.
        val am = ApplicationProvider.getApplicationContext<android.content.Context>().getSystemService(android.media.AudioManager::class.java)
        val changes = java.util.concurrent.CopyOnWriteArrayList<Int>()
        val other = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN)
            .setOnAudioFocusChangeListener { changes += it }.build()
        assertEquals(android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED, am.requestAudioFocus(other))
        try {
            launch()
            waitFor("effects loaded", SOUNDS_LOAD_MS) { audio().let { it.soundsLoaded == it.soundsTotal } }
            tap("play")
            waitFor("world map", 3_000) { screen() is Screen.WorldMap }
            tap("back")
            waitFor("title", 3_000) { screen() == Screen.Title }
            Thread.sleep(500)
            assertEquals("the muted game took no focus from the other app", emptyList<Int>(), changes.toList())
            // Turning the music on is the player asking for the game's sound: now it takes focus.
            tap("settings")
            waitFor("settings", 3_000) { screen() is Screen.Settings }
            tap("set:music")
            waitFor("the other app loses focus", 5_000) { android.media.AudioManager.AUDIOFOCUS_LOSS in changes }
            waitFor("title music", 5_000) { audio().playing == Track.TITLE }
        } finally {
            am.abandonAudioFocusRequest(other)
        }
    }

    @Test
    fun onVibrateTheGameStillPlays_andWithQuietOnSilentTheAudioTabSaysWhy_212() {
        prefs("v=1;quietOnSilent=1;tutorialDone=1") // an old save: the switch was on by default then
        val am = ApplicationProvider.getApplicationContext<android.content.Context>().getSystemService(android.media.AudioManager::class.java)
        val startMode = when (am.ringerMode) { // put back whatever the device had, not NORMAL
            android.media.AudioManager.RINGER_MODE_SILENT -> "SILENT"
            android.media.AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"
            else -> "NORMAL"
        }
        shell("cmd audio set-ringer-mode VIBRATE")
        try {
            // The shell command is how the test changes the ringer. On aosp_atd the command runs but the ringer never reads back VIBRATE.
            val end = SystemClock.uptimeMillis() + 2_000
            while (am.ringerMode != android.media.AudioManager.RINGER_MODE_VIBRATE && SystemClock.uptimeMillis() < end) Thread.sleep(50)
            org.junit.Assume.assumeTrue("the ringer didn't move to VIBRATE after `cmd audio set-ringer-mode` (read back ${am.ringerMode}; an aosp_atd image?); run on byrdman_render (emulator-5570)", am.ringerMode == android.media.AudioManager.RINGER_MODE_VIBRATE)
        } catch (e: Throwable) {
            shell("cmd audio set-ringer-mode $startMode")
            throw e
        }
        try {
            launch()
            waitFor("ringer seen as silent", 5_000) { view.audio!!.phoneSilent }
            assertEquals("the old default is gone", false, view.withMenu { it!!.settings.quietOnSilent })
            waitFor("title music on vibrate", 5_000) { audio().playing == Track.TITLE }
            tap("settings")
            waitFor("settings", 3_000) { screen() is Screen.Settings }
            fun label(id: String) = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == id }.label }
            assertEquals("MUSIC: ON", label("set:music"))
            tap("set:quietOnSilent")
            waitFor("muted", 5_000) { audio().playing == null }
            assertEquals("MUSIC: ON${com.jaypetez.byrdman.ui.Menu.MUTED_BY_PHONE}", label("set:music"))
        } finally {
            shell("cmd audio set-ringer-mode $startMode")
        }
    }
}
