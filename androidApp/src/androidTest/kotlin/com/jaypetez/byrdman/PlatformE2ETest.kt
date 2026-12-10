package com.jaypetez.byrdman

import android.app.UiAutomation
import android.content.Intent
import android.graphics.Rect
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
import com.jaypetez.byrdman.ui.Button
import com.jaypetez.byrdman.ui.HudLayout
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Launch 06 on a device: predictive back (#134), the safe area round a display cutout (#135) and
 * the landscape lock on a large screen (#136). Back goes through the system (the back key), never
 * `Menu.back` directly.
 */
@RunWith(AndroidJUnit4::class)
class PlatformE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var activity: MainActivity
    private lateinit var view: GameView
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val automation: UiAutomation get() = instrumentation.uiAutomation

    @Before
    fun freshProgress() {
        ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSharedPreferences("byrdman", 0).edit().clear()
            .putString("settings", "v=1;tutorialDone=1").commit()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
    }

    private fun shell(cmd: String): String {
        val pfd = automation.executeShellCommand(cmd)
        return android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java))
        scenario.onActivity {
            activity = it
            view = it.gameView
        }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
        waitFor("title", 3_000) { screen() == Screen.Title }
    }

    private fun screen() = view.withMenu { it!!.screen }

    private fun waitFor(what: String, ms: Long, cond: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (cond()) return
            Thread.sleep(25)
        }
        throw AssertionError("timed out waiting for $what")
    }

    private fun tap(id: String) {
        val b = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == id } }
        val loc = IntArray(2).also { view.getLocationOnScreen(it) }
        val x = loc[0] + (b.left + b.right) / 2
        val y = loc[1] + (b.top + b.bottom) / 2
        val before = view.touchEvents
        val down = SystemClock.uptimeMillis()
        for ((action, t) in listOf(MotionEvent.ACTION_DOWN to down, MotionEvent.ACTION_UP to down + 50)) {
            val e = MotionEvent.obtain(down, t, action, x, y, 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            assertTrue("injected the tap on '$id'", automation.injectInputEvent(e, true))
            e.recycle()
        }
        waitFor("the tap on '$id' to reach the view", 2_000) { view.touchEvents >= before + 2 }
    }

    private fun back() = instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)

    private fun registered(): Boolean {
        var r = false
        scenario.onActivity { r = it.backCallbackRegistered }
        return r
    }

    @Test
    fun back_isTheSystemsOnTheTitle_andTheGamesEverywhereElse() {
        assumeTrue("the platform back callback is Android 13+", Build.VERSION.SDK_INT >= 33)
        launch()
        // On the title no callback is registered: the system handles back (back-to-home preview).
        Thread.sleep(300)
        assertFalse("no back callback on the title", registered())

        // Settings: back returns to the title.
        tap("settings")
        waitFor("settings", 3_000) { screen() is Screen.Settings }
        waitFor("the callback registered off the title", 2_000) { registered() }
        back()
        waitFor("back to the title", 3_000) { screen() == Screen.Title }
        waitFor("the callback dropped on the title", 2_000) { !registered() }

        // Mid-run back pauses.
        tap("play")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        val stage = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).first { it.id.startsWith("stage:") && it.enabled }.id }
        tap(stage)
        waitFor("playing", 3_000) { (screen() as? Screen.Playing)?.paused == false }
        waitFor("the callback registered in play", 2_000) { registered() }
        back()
        waitFor("paused by back", 3_000) { (screen() as? Screen.Playing)?.paused == true }
        // Out to the title again: QUIT, then back from the map.
        tap("quit")
        waitFor("map after quit", 3_000) { screen() is Screen.WorldMap }
        back()
        waitFor("title from the map", 3_000) { screen() == Screen.Title }
        waitFor("the callback dropped on the title", 2_000) { !registered() }

        // On the title back leaves the game: the system moves the task back (or finishes it).
        back()
        waitFor("the game left", 5_000) { scenario.state == Lifecycle.State.CREATED || scenario.state == Lifecycle.State.DESTROYED }
    }

    @Test
    fun aCutout_keepsThePauseButtonAndTheHudClearOfIt() {
        assumeTrue("window insets ignoring visibility are Android 11+", Build.VERSION.SDK_INT >= 30)
        val overlay = "com.android.internal.display.cutout.emulation.hole"
        assumeTrue("the AVD has the cutout overlay", shell("cmd overlay list").contains(overlay))
        shell("cmd overlay enable $overlay")
        try {
            // The overlay takes a moment to reach the display.
            Thread.sleep(2_000)
            launch()
            waitFor("the cutout in the insets", 5_000) { view.rootWindowInsets?.displayCutout != null && !view.safe.none }
            val cutouts = view.rootWindowInsets!!.displayCutout!!.boundingRects.filter { !it.isEmpty }
            assertTrue("a cutout to avoid", cutouts.isNotEmpty())
            tap("play")
            waitFor("map", 3_000) { screen() is Screen.WorldMap }
            val stage = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).first { it.id.startsWith("stage:") && it.enabled }.id }
            tap(stage)
            waitFor("playing", 3_000) { (screen() as? Screen.Playing)?.paused == false }
            val w = view.width.toFloat()
            val h = view.height.toFloat()
            val loc = IntArray(2).also { view.getLocationInWindow(it) }
            val (buttons, hud) = view.withMenu { m ->
                val safe = m!!.safe
                val iw = safe.width(w)
                val ih = safe.height(h)
                val unit = m.hudUnit(ih)
                m.buttons(w, h) to listOf(HudLayout.leftColumn(iw, ih, unit), HudLayout.rightColumn(iw, ih, unit)).map(safe::toScreen)
            }
            val pause = buttons.single { it.id == "pause" }
            fun clear(b: Button) = cutouts.none { r -> Rect.intersects(r, Rect((b.left + loc[0]).toInt(), (b.top + loc[1]).toInt(), (b.right + loc[0]).toInt(), (b.bottom + loc[1]).toInt())) }
            assertTrue("pause $pause clear of $cutouts", clear(pause))
            for (c in hud) assertTrue("${c.id} $c clear of $cutouts", clear(c))
            // The cutout itself is in the safe area (not just the bars): each side at least its cutout inset.
            val cut = view.rootWindowInsets!!.displayCutout!!
            val s = view.safe
            assertTrue("safe $s covers the cutout $cut", s.left >= cut.safeInsetLeft && s.top >= cut.safeInsetTop && s.right >= cut.safeInsetRight && s.bottom >= cut.safeInsetBottom)
            assertTrue("the cutout reaches into the screen", cut.safeInsetLeft + cut.safeInsetTop + cut.safeInsetRight + cut.safeInsetBottom > 0)
        } finally {
            shell("cmd overlay disable $overlay")
        }
    }

    @Test
    fun aLargeScreenTurnedToPortrait_keepsTheGameLandscape() {
        val config = ApplicationProvider.getApplicationContext<android.content.Context>().resources.configuration
        assumeTrue("a large screen (sw600dp+), where Android 16 may ignore the orientation lock", config.smallestScreenWidthDp >= 600)
        launch()
        try {
            // The natural orientation of a tablet is landscape: 90 degrees turns it to portrait.
            automation.setRotation(UiAutomation.ROTATION_FREEZE_90)
            Thread.sleep(2_500)
            waitFor("a surface after the turn", 5_000) { view.width > 0 && view.height > 0 }
            assertTrue("still landscape: ${view.width}x${view.height}", view.width > view.height)
            assertEquals(Screen.Title, screen())
        } finally {
            automation.setRotation(UiAutomation.ROTATION_FREEZE_0)
            automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
        }
    }
}
