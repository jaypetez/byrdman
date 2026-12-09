package com.jaypetez.byrdman

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Iron and Zen on a device, with real taps and gestures: a stage with 3 stars (from an old
 * version 4 save) opens its Iron version on the map, a one-heart run is played to the finish
 * and the Iron badge is written to disk; and a Zen run from the title takes hits and falls and
 * never loses a heart, never ends and earns nothing.
 */
@RunWith(AndroidJUnit4::class)
class IronZenE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val prefsFile get() = java.io.File(context.dataDir, "shared_prefs/byrdman.xml")

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
    }

    private fun seed(progress: String) {
        context.getSharedPreferences("byrdman", 0).edit().clear()
            .putString("progress", progress)
            .putString("settings", "v=1;tutorialDone=1")
            .commit()
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
    }

    private fun screen() = view.withMenu { it!!.screen }
    private fun <T> progress(block: (Progress) -> T): T = view.withMenu { block(it!!.progress) }

    private fun waitFor(what: String, ms: Long, cond: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (cond()) return
            Thread.sleep(25)
        }
        throw AssertionError("timed out waiting for $what (screen=${screen()})")
    }

    /** A real tap on the middle of the menu button [id]. */
    private fun tap(id: String) {
        val b = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == id } }
        val loc = IntArray(2).also { view.getLocationOnScreen(it) }
        val x = loc[0] + (b.left + b.right) / 2
        val y = loc[1] + (b.top + b.bottom) / 2
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val before = view.touchEvents
        val down = SystemClock.uptimeMillis()
        for ((action, t) in listOf(MotionEvent.ACTION_DOWN to down, MotionEvent.ACTION_UP to down + 50)) {
            val e = MotionEvent.obtain(down, t, action, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            assertTrue("injected the tap on '$id'", automation.injectInputEvent(e, true))
            e.recycle()
        }
        waitFor("the tap on '$id' to reach the view", 2_000) { view.touchEvents >= before + 2 }
    }

    private fun buttonIds() = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).map { it.id } }

    @Test
    fun ironOpensAtThreeStars_isPlayedWithOneHeartToTheFinish_andItsBadgeIsSaved() {
        // An old (version 4) save: 0-1 has 3 stars, 0-2 one.
        seed("v=4;endless=0;0-1=3;0-2=1")
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        tap("play")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        while ((screen() as Screen.WorldMap).world != 0) {
            val world = (screen() as Screen.WorldMap).world
            tap("prevWorld")
            waitFor("previous world", 3_000) { (screen() as? Screen.WorldMap)?.world != world }
        }
        val ids = buttonIds()
        assertTrue("Iron is open on the 3-star stage: $ids", "iron:0-1" in ids)
        assertFalse("and not on the 1-star one: $ids", "iron:0-2" in ids)

        tap("iron:0-1")
        waitFor("Iron 0-1 on", 3_000) { screen() == Screen.Playing("0-1", iron = true) }
        view.withGame { g ->
            assertTrue(g.iron)
            assertEquals("one heart", 1, g.maxHearts)
            assertEquals(1, g.hearts)
        }
        val driver = GestureDriver(view)
        // One heart: a slip ends the run and the driver's tap starts it again from the start.
        val ticks = driver.play(4 * 60 * 60) { screen() is Screen.Results }
        val results = screen()
        assertTrue("no results after $ticks ticks: $results", results is Screen.Results)
        val r = (results as Screen.Results).result
        assertTrue("an Iron result", r.iron && !r.assisted)
        assertEquals(0, r.heartsLost)
        assertTrue("the badge is in memory", progress { it.hasIron("0-1") })
        assertTrue("the target was shown and kept", r.targetTicks > 0)

        // On disk, in the version 5 format, and still there after a relaunch.
        waitFor("the badge saved to ${prefsFile.name}", 5_000) {
            prefsFile.exists() && prefsFile.readText().let { ";iron=0-1;" in it && "v=${Progress.VERSION};" in it }
        }
        tap("continue")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        scenario.close()
        launch()
        assertTrue("the Iron badge after reopening", progress { it.hasIron("0-1") })
        assertTrue("and the Iron Will achievement", progress { it.goals.unlocked("iron") })
    }

    @Test
    fun zenFromTheTitleSurvivesHitsAndFalls_neverEnds_andEarnsNothing() {
        // World 1 done, so Endless and Zen are open.
        seed("v=5;endless=777;1-1=1;1-2=1;1-3=1;1-4=1;1-5=1")
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        // A pinned level, not the clock's (issue #53: a blind beat can stall at one pit on some seeds).
        view.seedForTests = ZEN_SEED
        val goalsBefore = progress { it.goals.encode() }
        tap("zen")
        waitFor("Zen on", 3_000) { screen() == Screen.Playing(null, zen = true) }
        assertTrue(view.withGame { it.zen })
        assertEquals("the pinned seed", ZEN_SEED, view.withGame { it.seed })
        assertEquals("still waiting for the first tap", Phase.READY, view.withGame { it.phase })

        // A clumsy player, with real gestures: hops and throws on a beat, whatever is ahead. The
        // beat counts the driver's own ticks (not the game's, which the clock may have moved while
        // the game waited for its first tap), so the run is the same every time.
        val driver = GestureDriver(view)
        var worstHearts = Config.MAX_HEARTS
        var sawGameOver = false
        val played = mutableListOf<Input>()
        val clumsy = { g: com.jaypetez.byrdman.core.Game ->
            worstHearts = minOf(worstHearts, g.hearts)
            if (g.phase == Phase.GAME_OVER) sawGameOver = true
            clumsyBeat(played.size).also { played += it }
        }
        // Hold the clock off until the checks below are done: the driver gives it back when it
        // stops, and a clock tick then would put the device a tick ahead of the headless game.
        view.manualTicks = true
        val taken = view.inputsTaken
        driver.play(90 * 60, clumsy) { false }
        assertEquals("every gesture became the input asked for", 0, driver.mismatches)
        assertEquals("every input was a tick", played.size, view.inputsTaken - taken)
        assertEquals("the beat core's IronZenTest checked on seed 7", BEAT_CHECKSUM, beatChecksum(played))
        // The same inputs on the same seed, headless, end in the same place: the device run is deterministic.
        // Built with the run's own power-ups (batch 30: Zen from the menus has them), so it is the same level.
        val headless = com.jaypetez.byrdman.core.Game.zen(ZEN_SEED, powerUps = view.withGame { it.powerUps }).also { g -> played.forEach(g::step) }
        view.withGame { g ->
            assertEquals("same tick as headless", headless.tick, g.tick)
            assertEquals("same x as headless", headless.player.x, g.player.x, 0f)
            assertEquals("same falls as headless", headless.deaths, g.deaths)
            assertEquals("same hits as headless", headless.zenHits, g.zenHits)
            assertTrue("it took hits (${g.zenHits}) and fell (${g.deaths})", g.zenHits > 0 && g.deaths > 0)
            assertEquals("no heart lost", Config.MAX_HEARTS, g.hearts)
            assertEquals(0, g.heartsLost)
            assertNotEquals(Phase.GAME_OVER, g.phase)
            assertEquals("no score", 0, g.score)
            assertTrue("it kept going", g.distance > 50 * Config.TILE)
        }
        assertEquals(Config.MAX_HEARTS, worstHearts)
        assertFalse(sawGameOver)
        assertEquals("still playing", Screen.Playing(null, zen = true), screen())
        view.manualTicks = false

        // Leave from the pause menu: no coins, stats, missions or Endless best.
        tap("pause")
        waitFor("paused", 3_000) { (screen() as? Screen.Playing)?.paused == true }
        tap("quit")
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertEquals("Zen earns nothing", goalsBefore, progress { it.goals.encode() })
        assertEquals(777, progress { it.endlessBest })
    }

    private companion object {
        /** Zen's level for the test: the beat below takes hits and falls on it and still gets far (core: IronZenTest). */
        const val ZEN_SEED = 7L

        /**
         * Tick [t] of the clumsy beat: hold 12 ticks of every 50, throw on the 30th. A copy of
         * `clumsyBeat` in core's IronZenTest, which proves seed 7 suits it: both copies check their
         * 90 s of inputs against [BEAT_CHECKSUM], so changing either one alone fails a test.
         */
        fun clumsyBeat(t: Int) = Input(jumpHeld = t % 50 < 12, throwSeed = t % 50 == 30)

        /** A checksum of [inputs]' codes, in order (the same sum as in IronZenTest). */
        fun beatChecksum(inputs: List<Input>): Long = inputs.fold(17L) { h, i -> h * 31 + i.code }

        /** 90 s of the clumsy beat; core's IronZenTest.BEAT_CHECKSUM must be the same number. */
        const val BEAT_CHECKSUM = -6884526606583123871L
    }
}
