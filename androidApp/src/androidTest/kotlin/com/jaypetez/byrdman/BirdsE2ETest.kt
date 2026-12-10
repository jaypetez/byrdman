package com.jaypetez.byrdman

import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.Bird
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Picking a bird on a device (batch 32): with earned coins in the save, the shop's BIRDS page is
 * opened with real taps, the high jumper is bought (a second tap to confirm) and chosen, a stage
 * then plays and draws it, its Iron version plays and draws the standard bird, and after closing
 * and reopening the app it is still owned and chosen (read from the preferences file on disk too).
 */
@RunWith(AndroidJUnit4::class)
class BirdsE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val prefsFile get() = java.io.File(context.dataDir, "shared_prefs/byrdman.xml")

    @Before
    fun saveWithCoins() {
        // A version-8 save (before birds): 1000 coins, World 1's first stage at 3 stars (its Iron open), the tutorial seen.
        context.getSharedPreferences("byrdman", 0).edit().clear()
            .putString("progress", "v=8;endless=0;0-1=1;1-1=3;wallet=1000")
            .putString("settings", "v=2;tutorialDone=1")
            .commit()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
    }

    private fun screen() = view.withMenu { it!!.screen }
    private fun wallet() = view.withMenu { it!!.progress.goals.wallet }
    private fun chosen() = view.withMenu { it!!.progress.birds.chosen }
    private fun has(id: String) = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).any { it.id == id } }

    /** On the world map, steps to World 1 (real taps on the arrows). */
    private fun toWorld1() {
        repeat(8) {
            val w = (screen() as Screen.WorldMap).world
            if (w == 1) return
            tap(if (w > 1) "prevWorld" else "nextWorld")
            waitFor("world changed", 2_000) { (screen() as Screen.WorldMap).world != w }
        }
    }

    /** Pause and quit a stage back to the map, with real taps. */
    private fun quitToMap() {
        tap("pause")
        waitFor("paused", 2_000) { (screen() as? Screen.Playing)?.paused == true }
        tap("quit")
        waitFor("map again", 3_000) { screen() is Screen.WorldMap }
    }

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
        assertTrue("'$id' can be tapped", b.enabled)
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

    @Test
    fun buyAndPickABird_aStagePlaysIt_rankedRunsPlayTheStandardBird_andItIsKeptAfterARelaunch() {
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertEquals("an old save plays the standard bird", Bird.STANDARD, chosen())

        tap("shop")
        waitFor("shop", 3_000) { screen() is Screen.Shop }
        tap("birds")
        waitFor("birds page", 3_000) { (screen() as? Screen.Birds)?.selected == Bird.STANDARD }
        tap("bird:hopper")
        waitFor("hopper looked at", 2_000) { (screen() as? Screen.Birds)?.selected == Bird.HOPPER }
        tap("birdAction")
        waitFor("buy asks to confirm", 2_000) { view.withMenu { it!!.confirmingBuy } }
        // A person's second tap, not a double tap: it counts after the guard (#159).
        waitFor("the confirm guard gone by", 3_000) { view.withMenu { it!!.buyConfirmReady } }
        assertEquals("the first tap only asks", 1000, wallet())
        tap("birdAction")
        waitFor("hopper bought", 2_000) { wallet() == 400 }
        assertEquals("buying doesn't choose", Bird.STANDARD, chosen())
        tap("birdAction")
        waitFor("hopper chosen", 2_000) { chosen() == Bird.HOPPER }

        // A stage plays the high jumper, and draws it.
        tap("back")
        waitFor("shop again", 3_000) { screen() is Screen.Shop }
        tap("back")
        waitFor("title", 3_000) { screen() == Screen.Title }
        tap("play")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        toWorld1()
        tap("stage:1-1")
        waitFor("stage on", 3_000) { screen() == Screen.Playing("1-1") }
        waitFor("the game plays the hopper", 3_000) { view.withGame { it.bird } == Bird.HOPPER }
        waitFor("the bird drawn is the hopper", 3_000) { view.drawnBird == Bird.HOPPER }

        // Iron is ranked: the standard bird, whatever is chosen.
        quitToMap()
        toWorld1()
        assertTrue("Iron open", has("iron:1-1"))
        tap("iron:1-1")
        waitFor("Iron on", 3_000) { screen() == Screen.Playing("1-1", iron = true) }
        waitFor("Iron plays the standard bird", 3_000) { view.withGame { it.iron && it.bird == Bird.STANDARD } }
        waitFor("and draws it", 3_000) { view.drawnBird == Bird.STANDARD }
        quitToMap()

        // Saved to the file on disk, and still owned and chosen after closing and reopening.
        waitFor("birds saved to ${prefsFile.name}", 5_000) {
            prefsFile.exists() && prefsFile.readText().let { "birds=standard,hopper;bird=hopper" in it && "v=${com.jaypetez.byrdman.ui.Progress.VERSION};" in it }
        }
        scenario.close()
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertEquals(Bird.HOPPER, chosen())
        assertTrue(view.withMenu { it!!.progress.birds.owns(Bird.HOPPER) })
    }
}
