package com.jaypetez.byrdman

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Credits
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.ui.EndingRules
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The finale on a device (batch 40, #115): a save with the last boss unlocked, the King beaten, the
 * ending's panels (NEXT through every one), the credits flight flown with real gestures to THE END and
 * its one-time coins, then ENDING and CREDITS replayed from the last world's map (the replay pays
 * nothing). Back and SKIP on a first ending's panel each start the credits flight's game too.
 */
@RunWith(AndroidJUnit4::class)
class FinaleE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val finalStage = Progress.finalStageOf(Content.default.stages)!!

    @Before
    fun bossUnlocked() {
        // Every stage but the last boss cleared (a debug build has Full Flight open).
        val p = Progress()
        for (s in Content.default.stages) if (s.id != finalStage) p.record(StageResult(s.id, 100, 0, 0, 3, 1, 0, 0))
        context.getSharedPreferences("byrdman", 0).edit().clear()
            .putString("progress", p.encode())
            .putString("settings", "v=2;tutorialDone=1")
            .putBoolean(MainActivity.KEY_BOSS_PAYWALL, true)
            .commit()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
    }

    private fun screen() = view.withMenu { it!!.screen }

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
        val b = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).first { it.id == id } }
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

    private fun wallet() = view.withMenu { it!!.progress.goals.wallet }

    /** Flies the credits flight that is on with real gestures to its results. */
    private fun flyTheCredits() {
        waitFor("the credits flight", 3_000) { (screen() as? Screen.Playing)?.stageId == Credits.STAGE_ID }
        val sections = HashSet<Int>()
        val driver = GestureDriver(view)
        driver.play(60 * 180) { view.creditsSectionDrawn.let { if (it >= 0) sections += it }; screen() is Screen.Results }
        assertTrue("the credits' results (screen=${screen()})", screen() is Screen.Results)
        assertEquals("no hurt on the credits flight", 0, (screen() as Screen.Results).result.heartsLost)
        assertTrue("the backdrop changed section by section: $sections", sections.size >= 5)
    }

    /**
     * Opens the app, plays the last boss from the last world's map and beats him (the test's
     * autopilot steps the app's own game until the King is down, then real gestures run it to the
     * finish), and returns on his first results: the finale's.
     */
    private fun beatTheKing(): Int {
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
        waitFor("title", 3_000) { screen() == Screen.Title }
        val finalWorld = Progress.worldOf(finalStage)
        tap("play")
        waitFor("the last world's map", 3_000) { (screen() as? Screen.WorldMap)?.world == finalWorld }
        assertFalse("no ENDING before the King", view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).any { it.id == Menu.MAP_ENDING } })
        tap("stage:$finalStage")
        waitFor("the King's stage", 3_000) { (screen() as? Screen.Playing)?.stageId == finalStage }
        view.manualTicks = true
        view.withGame { g ->
            val bot = Autopilot()
            var n = 0
            while (n++ < 60 * 300 && g.level.entities.none { it.kind == EntityKind.CROW_KING && g.isDefeated(it) }) g.step(bot.decide(g))
            assertTrue("the King is beaten", g.level.entities.any { it.kind == EntityKind.CROW_KING && g.isDefeated(it) })
        }
        GestureDriver(view).play(60 * 60) { screen() is Screen.Results }
        assertTrue("the first clear of the King is the finale", (screen() as Screen.Results).finale)
        return finalWorld
    }

    /** A panel takes taps once it has been up a second (#189): wait that out before NEXT. */
    private fun waitOutTheTapGuard() =
        waitFor("the panel's tap guard", 3_000) { view.withMenu { it!!.endingPanelTicks } >= EndingRules.TAP_GUARD_TICKS }

    /** CONTINUE on the finale's results: the first panel comes up and is drawn. */
    private fun openThePanels() {
        tap("continue")
        waitFor("the ending", 3_000) { screen() is Screen.Ending }
        view.manualTicks = false
        waitFor("the first panel drawn", 3_000) { view.endingPanelDrawn == EndingRules.PANELS[0] }
    }

    /**
     * The panels led into the credits flight, and the app started its game: not only the menu's
     * screen (a missing hook leaves the King's finished stage under a Playing(credits) screen).
     */
    private fun assertTheCreditsGameStarted(how: String) {
        waitFor("$how: the credits flight", 3_000) { (screen() as? Screen.Playing)?.stageId == Credits.STAGE_ID }
        view.withGame { g ->
            assertTrue("$how: the game on is the credits flight (stage ${g.stageId})", g.credits)
            assertFalse("$how: and it is not over", g.phase == Phase.FINISHED)
        }
    }

    @Test
    fun beatTheKing_nextThroughEveryPanel_flyTheCredits_theEnd_thenReplayBothFromTheMap() {
        val finalWorld = beatTheKing()

        // The panels: CONTINUE opens them, and a tap on NEXT goes on, panel by panel, into the credits flight.
        openThePanels()
        val before = wallet()
        for (step in 1 until EndingRules.PANELS.size) {
            waitOutTheTapGuard()
            tap(Menu.ENDING_NEXT)
            waitFor("panel $step drawn", 3_000) { (screen() as? Screen.Ending)?.step == step && view.endingPanelDrawn == EndingRules.PANELS[step] }
        }
        waitOutTheTapGuard()
        tap(Menu.ENDING_NEXT)
        assertTheCreditsGameStarted("NEXT on the last panel")
        flyTheCredits()
        val end = screen() as Screen.Results
        // The test's autopilot never holds the glider up to the coins (#181): a first flight that
        // caught none doesn't use up the one-time coins, it waits for one that does (the paying
        // flight itself is RidesAndCreditsTest's and FinaleTest's).
        assertEquals("the autopilot catches no coins", 0, end.result.coins)
        assertTrue("a coinless first flight waits", end.credits?.waiting == true)
        assertFalse("and keeps the coins for later", view.withMenu { it!!.progress.creditsPaid })
        assertEquals("nothing banked", before, wallet())
        view.manualTicks = false
        waitFor("THE END drawn", 3_000) { view.finaleDrawn }
        tap("continue")
        waitFor("back on the last world's map", 3_000) { (screen() as? Screen.WorldMap)?.world == finalWorld }

        // From the map: the ending again (SKIP back to the map), then the credits again, paying nothing.
        tap(Menu.MAP_ENDING)
        waitFor("the ending replayed", 3_000) { (screen() as? Screen.Ending)?.then == EndingRules.Then.MAP }
        tap(Menu.ENDING_SKIP)
        waitFor("back on the map", 3_000) { screen() is Screen.WorldMap }
        // As if an earlier flight had caught coins and paid them: this one is a real replay.
        view.withMenu { it!!.progress.creditsPaid = true }
        val paid = wallet()
        tap(Menu.MAP_CREDITS)
        flyTheCredits()
        val replay = (screen() as Screen.Results).credits!!
        assertFalse("a replay is not the first", replay.first)
        assertFalse("a replay doesn't wait for anything", replay.waiting)
        assertEquals("a replay pays nothing", paid, wallet())
        assertTrue("the gold Byrdman is his", view.withMenu { it!!.progress.goldEarned() })
    }

    @Test
    fun beatTheKing_backOnAPanel_startsTheCreditsFlight() {
        beatTheKing()
        openThePanels()
        waitOutTheTapGuard()
        tap(Menu.ENDING_NEXT)
        waitFor("the second panel", 3_000) { (screen() as? Screen.Ending)?.step == 1 }
        // The system back key, through the activity's own back handling (not Menu.back directly).
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        assertTheCreditsGameStarted("back on a panel")
    }

    @Test
    fun beatTheKing_skipOnAPanel_startsTheCreditsFlight() {
        beatTheKing()
        openThePanels()
        tap(Menu.ENDING_SKIP)
        assertTheCreditsGameStarted("SKIP on the first ending")
    }
}
