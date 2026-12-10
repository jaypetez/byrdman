package com.jaypetez.byrdman

import android.app.UiAutomation
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Bird
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.Goals
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Launch 08 on a device: the shade pauses a run (#174), a bird is saved at once (#205), a paused
 * Endless run's coins are saved when the app goes to the background (#163), Bold text keeps the run
 * (#161), RESUME counts down (#165) and a thumb put down during it jumps when it ends, a held finger through a back-pause doesn't swallow the next
 * jump (#203), GAME SPEED set back to 100% while paused leaves the run unassisted (#217), and the
 * grown-up check's wait outlives a relaunch (#235).
 */
@RunWith(AndroidJUnit4::class)
class LifecycleE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val automation: UiAutomation get() = instrumentation.uiAutomation
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val prefs get() = context.getSharedPreferences("byrdman", 0)

    @Before
    fun freshSave() {
        // World 1 done (Endless open), 1000 coins, the tutorial seen.
        prefs.edit().clear()
            .putString("progress", "v=8;endless=0;0-1=1;1-1=3;1-2=3;1-3=3;1-4=3;1-5=3;wallet=1000")
            .putString("settings", "v=2;tutorialDone=1")
            .commit()
        context.getSharedPreferences(MainActivity.GATE_PREFS, 0).edit().clear().commit()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
        // #235's test leaves a live wait in the grown-up check's prefs: don't hand it to the next class.
        context.getSharedPreferences(MainActivity.GATE_PREFS, 0).edit().clear().commit()
    }

    private fun shell(cmd: String): String {
        val pfd = automation.executeShellCommand(cmd)
        return android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
        waitFor("title", 3_000) { screen() == Screen.Title }
        view.seedForTests = 9
    }

    private fun screen() = view.withMenu { it!!.screen }
    private fun paused() = (screen() as? Screen.Playing)?.paused == true

    private fun waitFor(what: String, ms: Long, cond: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (cond()) return
            Thread.sleep(25)
        }
        throw AssertionError("timed out waiting for $what (screen=${screen()})")
    }

    private fun centre(id: String): Pair<Float, Float> {
        val b = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == id } }
        assertTrue("'$id' can be tapped", b.enabled)
        val loc = IntArray(2).also { view.getLocationOnScreen(it) }
        return loc[0] + (b.left + b.right) / 2 to loc[1] + (b.top + b.bottom) / 2
    }

    private fun send(down: Long, action: Int, x: Float, y: Float) {
        val before = view.touchEvents
        val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
        assertTrue("injected", automation.injectInputEvent(e, true))
        e.recycle()
        waitFor("the event to reach the view", 2_000) { view.touchEvents > before }
    }

    /** A real tap on the middle of the menu button [id]. */
    private fun tap(id: String) {
        val (x, y) = centre(id)
        val down = SystemClock.uptimeMillis()
        send(down, MotionEvent.ACTION_DOWN, x, y)
        send(down, MotionEvent.ACTION_UP, x, y)
    }

    /** A settings value row's left quarter (a step down) or right quarter (a step up) (#225). */
    private fun step(id: String, down: Boolean) {
        val (cx, y) = centre(id)
        val b = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == id } }
        val x = cx + (b.right - b.left) / 4 * (if (down) -1 else 1)
        val t = SystemClock.uptimeMillis()
        send(t, MotionEvent.ACTION_DOWN, x, y)
        send(t, MotionEvent.ACTION_UP, x, y)
    }

    /** The play area, clear of the pause button. */
    private fun playSpot(): Pair<Float, Float> {
        val loc = IntArray(2).also { view.getLocationOnScreen(it) }
        return loc[0] + view.width * 0.7f to loc[1] + view.height * 0.6f
    }

    private fun back() = instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)

    /** Endless on and running (a first tap started it), the clock still moving it. */
    private fun startEndless() {
        tap("endless")
        waitFor("endless on", 3_000) { screen() == Screen.Playing(null) }
        val (x, y) = playSpot()
        val down = SystemClock.uptimeMillis()
        send(down, MotionEvent.ACTION_DOWN, x, y)
        send(down, MotionEvent.ACTION_UP, x, y)
        waitFor("running", 3_000) { view.withGame { it.phase == Phase.RUNNING } }
    }

    @Test
    fun pullingDownTheShade_pausesTheRun_174() {
        DeviceCapabilities.assumeSystemUi()
        launch()
        startEndless()
        try {
            shell("cmd statusbar expand-notifications")
            waitFor("paused under the shade", 5_000) { paused() }
            val t = view.withGame { it.tick }
            Thread.sleep(500)
            assertEquals("no ticks behind the shade", t, view.withGame { it.tick })
        } finally {
            shell("cmd statusbar collapse")
        }
        Thread.sleep(500)
        assertTrue("still paused once the shade is gone", paused())
        assertEquals(Phase.RUNNING, view.withGame { it.phase })
    }

    @Test
    fun aBirdBoughtIsSavedAtOnce_205() {
        launch()
        tap("shop")
        waitFor("shop", 3_000) { screen() is Screen.Shop }
        tap("birds")
        waitFor("birds", 3_000) { screen() is Screen.Birds }
        tap("bird:hopper")
        waitFor("hopper", 2_000) { (screen() as? Screen.Birds)?.selected == Bird.HOPPER }
        tap("birdAction")
        waitFor("confirm guard", 3_000) { view.withMenu { it!!.buyConfirmReady } }
        tap("birdAction")
        waitFor("bought", 2_000) { view.withMenu { it!!.progress.goals.wallet } == 400 }
        // Saved without the app being paused (what a force-stop now would keep).
        val saved = Progress.decode(prefs.getString("progress", null))
        assertTrue("the bird is in the save", saved.birds.owns(Bird.HOPPER))
        assertEquals(400, saved.goals.wallet)
        tap("birdAction")
        waitFor("chosen", 2_000) { view.withMenu { it!!.progress.birds.chosen } == Bird.HOPPER }
        assertEquals("the choice is in the save", Bird.HOPPER, Progress.decode(prefs.getString("progress", null)).birds.chosen)
    }

    @Test
    fun anEndlessRunsCoins_areSavedWhenTheAppGoesToTheBackground_andPaidOnce_163() {
        launch()
        startEndless()
        // The player's run (not demo mode, which earns nothing), steered here by a test-side
        // autopilot until it holds a coin or two; the clock is stopped meanwhile.
        view.manualTicks = true
        val bot = com.jaypetez.byrdman.core.Autopilot()
        var n = 0
        while (view.withGame { it.coinsCollected } < 2 && n++ < 60 * 60) {
            view.withGame { g -> g.step(bot.decide(g)) }
        }
        val coins = view.withGame { Goals.runCoins(it.coinsCollected, it.bigCoinsCollected) }
        assertTrue("coins picked up", coins > 0)
        assertEquals(Phase.RUNNING, view.withGame { it.phase })
        // The wallet as it stands (badges for the stars in the save may have paid already).
        val before = view.withMenu { it!!.progress.goals.wallet }
        scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals("the coins so far are in the save", before + coins, Progress.decode(prefs.getString("progress", null)).goals.wallet)
        scenario.moveToState(Lifecycle.State.RESUMED)
        scenario.onActivity { view = it.gameView }
        waitFor("paused after coming back", 3_000) { paused() }
        tap("quit")
        waitFor("title", 3_000) { screen() == Screen.Title }
        val total = view.withGame { Goals.runCoins(it.coinsCollected, it.bigCoinsCollected) }
        assertEquals("paid once in all", before + total, view.withMenu { it!!.progress.goals.wallet })
    }

    @Test
    fun boldText_keepsThePausedRun_161() {
        assumeTrue("Bold text (fontWeightAdjustment) is Android 12+", Build.VERSION.SDK_INT >= 31)
        launch()
        startEndless()
        back()
        waitFor("paused", 2_000) { paused() }
        var before: MainActivity? = null
        scenario.onActivity { before = it }
        try {
            shell("settings put secure font_weight_adjustment 300")
            Thread.sleep(2_000)
            var after: MainActivity? = null
            scenario.onActivity { after = it }
            assertSame("the activity was not relaunched", before, after)
            assertTrue("the run is still paused on screen", paused())
        } finally {
            shell("settings put secure font_weight_adjustment 0")
            Thread.sleep(1_000)
        }
    }

    @Test
    fun resumeAndBack_holdTheRunThroughACountdown_165() {
        launch()
        startEndless()
        view.manualTicks = true
        tap("pause")
        waitFor("paused", 2_000) { paused() }
        tap("resume")
        waitFor("unpaused", 2_000) { (screen() as? Screen.Playing)?.paused == false }
        val t = view.withGame { it.tick }
        waitFor("3 drawn", 2_000) { view.resumeCountdownDrawn == 3 }
        view.step(Menu.RESUME_TICKS - 1)
        assertEquals("the run holds still through the countdown", t, view.withGame { it.tick })
        view.step(2)
        assertTrue("then it runs", view.withGame { it.tick } > t)
        // Back from the pause menu: the same.
        back()
        waitFor("paused by back", 2_000) { paused() }
        back()
        waitFor("unpaused by back", 2_000) { (screen() as? Screen.Playing)?.paused == false }
        val t2 = view.withGame { it.tick }
        view.step(Menu.RESUME_TICKS - 1)
        assertEquals(t2, view.withGame { it.tick })
        view.step(2)
        assertTrue(view.withGame { it.tick } > t2)
    }

    @Test
    fun aFingerHeldThroughABackPause_doesNotSwallowTheNextJump_203() {
        launch()
        startEndless()
        view.manualTicks = true
        // Land first.
        var n = 0
        while (!view.withGame { it.player.onGround } && n++ < 120) view.step()
        val (x, y) = playSpot()
        val first = SystemClock.uptimeMillis()
        send(first, MotionEvent.ACTION_DOWN, x, y)
        Thread.sleep(120)
        view.step(3)
        assertTrue("the hold is a jump", view.withGame { it.lastHeld })
        back()
        waitFor("paused by back", 2_000) { paused() }
        send(first, MotionEvent.ACTION_UP, x, y)
        back()
        waitFor("unpaused by back", 2_000) { (screen() as? Screen.Playing)?.paused == false }
        view.step(Menu.RESUME_TICKS)
        n = 0
        while (!view.withGame { it.player.onGround } && n++ < 180) view.step()
        assertTrue("landed", view.withGame { it.player.onGround })
        assertEquals(Phase.RUNNING, view.withGame { it.phase })
        // Press and hold again: it must jump.
        val second = SystemClock.uptimeMillis()
        send(second, MotionEvent.ACTION_DOWN, x, y)
        Thread.sleep(120)
        var jumped = false
        repeat(6) {
            view.step()
            if (view.withGame { GameEvent.JUMP in it.events }) jumped = true
        }
        send(second, MotionEvent.ACTION_UP, x, y)
        assertTrue("the press after resuming jumped", jumped)
    }

    @Test
    fun aFingerPutDownDuringTheCountdown_jumpsWhenItEnds_165() {
        launch()
        startEndless()
        view.manualTicks = true
        // Land first.
        var n = 0
        while (!view.withGame { it.player.onGround } && n++ < 120) view.step()
        assertTrue("landed", view.withGame { it.player.onGround })
        tap("pause")
        waitFor("paused", 2_000) { paused() }
        tap("resume")
        waitFor("unpaused", 2_000) { (screen() as? Screen.Playing)?.paused == false }
        view.step()
        assertTrue("counting down", view.withMenu { it!!.resumeTicks } > 0)
        // The thumb goes down ready during 3-2-1 and stays down.
        val (x, y) = playSpot()
        val down = SystemClock.uptimeMillis()
        send(down, MotionEvent.ACTION_DOWN, x, y)
        view.step(Menu.RESUME_TICKS)
        assertEquals("the countdown is over", 0, view.withMenu { it!!.resumeTicks })
        Thread.sleep(120) // past the hold delay
        var jumped = false
        repeat(6) {
            view.step()
            if (view.withGame { GameEvent.JUMP in it.events }) jumped = true
        }
        send(down, MotionEvent.ACTION_UP, x, y)
        assertTrue("the finger held through the countdown jumped", jumped)
    }

    /** One event with [points] down (pointer ids 0, 1, ...), in the view's own pixels, delivered on the main thread. */
    private fun sendPoints(downTime: Long, action: Int, points: List<Pair<Float, Float>>) {
        val props = Array(points.size) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val coords = Array(points.size) { i -> MotionEvent.PointerCoords().apply { x = points[i].first; y = points[i].second; pressure = 1f; size = 1f } }
        val e = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, points.size, props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
        instrumentation.runOnMainSync { view.dispatchTouchEvent(e) }
        e.recycle()
    }

    @Test
    fun aFingerHeldSinceBeforeThePause_neverTakesOverTheJump_203_165() {
        launch()
        startEndless()
        view.manualTicks = true
        var n = 0
        while (!view.withGame { it.player.onGround } && n++ < 120) view.step()
        val a = view.width * 0.7f to view.height * 0.6f
        val b = view.width * 0.4f to view.height * 0.7f
        val second = 1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT
        // Finger A holds a jump, and stays down through a back-pause and a back-resume.
        val down = SystemClock.uptimeMillis()
        sendPoints(down, MotionEvent.ACTION_DOWN, listOf(a))
        Thread.sleep(120)
        view.step(3)
        back()
        waitFor("paused by back", 2_000) { paused() }
        back()
        waitFor("counting down", 2_000) { (screen() as? Screen.Playing)?.paused == false }
        // Finger B joins A during 3-2-1 and is still down when the countdown ends.
        sendPoints(down, MotionEvent.ACTION_POINTER_DOWN or second, listOf(a, b))
        view.step(Menu.RESUME_TICKS)
        Thread.sleep(120)
        view.step(6)
        // B lifts; A, held since before the pause, stays down: it must not be holding a jump.
        sendPoints(down, MotionEvent.ACTION_POINTER_UP or second, listOf(a, b))
        view.step(30)
        val held = view.withGame { it.lastHeld }
        sendPoints(down, MotionEvent.ACTION_UP, listOf(a))
        assertFalse("a finger from before the pause holds no jump", held)
    }

    @Test
    fun gameSpeedCycledBackTo100WhilePaused_leavesTheRunUnassisted_217() {
        launch()
        startEndless()
        view.manualTicks = true
        tap("pause")
        waitFor("paused", 2_000) { paused() }
        tap("settings")
        waitFor("settings", 2_000) { screen() is Screen.Settings }
        tap("tab:assist")
        waitFor("assist tab", 2_000) { (screen() as? Screen.Settings)?.tab == "assist" }
        step("set:gameSpeed", down = true) // 100 -> 85
        step("set:gameSpeed", down = true) // -> 70
        assertEquals(70, view.withMenu { it!!.settings.gameSpeed })
        step("set:gameSpeed", down = false) // -> 85
        step("set:gameSpeed", down = false) // -> 100
        assertEquals(100, view.withMenu { it!!.settings.gameSpeed })
        tap("back")
        waitFor("pause menu", 2_000) { paused() }
        assertFalse("never ran slowed: not assisted", view.withGame { it.assist.slowed })
        // Really slowed: assisted once it ticks at 70%.
        tap("settings")
        waitFor("settings", 2_000) { screen() is Screen.Settings }
        tap("tab:assist")
        waitFor("assist tab", 2_000) { (screen() as? Screen.Settings)?.tab == "assist" }
        step("set:gameSpeed", down = true)
        step("set:gameSpeed", down = true)
        assertEquals(70, view.withMenu { it!!.settings.gameSpeed })
        tap("back")
        waitFor("pause menu", 2_000) { paused() }
        assertFalse("a tap alone doesn't mark it", view.withGame { it.assist.slowed })
        tap("resume")
        view.step(Menu.RESUME_TICKS + 2)
        assertTrue("a slowed tick marks it", view.withGame { it.assist.slowed })
    }

    @Test
    fun theGrownUpChecksWait_outlivesARelaunch_235() {
        context.getSharedPreferences(MainActivity.GATE_PREFS, 0).edit()
            .putInt(MainActivity.KEY_GATE_MISSES, 3)
            .putLong(MainActivity.KEY_GATE_WAKE_AT, SystemClock.elapsedRealtime() + 20_000L)
            .commit()
        launch()
        assertTrue("still waiting after the relaunch", view.withMenu { it!!.gateWaiting })
        val left = view.withMenu { it!!.gateWaitTicksLeft }
        assertTrue("about 20 s left: $left", left in 15L * 60..20L * 60)
    }
}
