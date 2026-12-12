package com.jaypetez.byrdman

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.art.FeatherArt
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Hidden feathers (batch 27) on a device, with real taps and gestures: the stage cards show each
 * stage's feather tier and the ones found; a stage played from the map looks for its tier, draws
 * its feathers (the found ones faint) and the HUD count; finding the rest completes the tier,
 * which is saved to disk (version 9) and moves the card on to the next tier.
 */
@RunWith(AndroidJUnit4::class)
class FeatherE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val prefsFile get() = File(context.dataDir, "shared_prefs/byrdman.xml")
    private val outDir get() = File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
    }

    private fun seed(progress: String, settings: String) {
        context.getSharedPreferences("byrdman", 0).edit().clear()
            .putString("progress", progress)
            .putString("settings", settings)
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

    private fun button(id: String) = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == id } }

    /** A real tap on the middle of the menu button [id]. */
    private fun tap(id: String) {
        val b = button(id)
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

    /** Draws the screen now into a bitmap (and a PNG in `frames/`). */
    private fun frame(name: String): Bitmap {
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.drawFrame(Canvas(bmp))
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    /** Pixels of exactly [color] inside the menu button [id]. */
    private fun pixelsOf(bmp: Bitmap, id: String, color: Int): Int {
        val b = button(id)
        var n = 0
        for (y in b.top.toInt() until b.bottom.toInt()) for (x in b.left.toInt() until b.right.toInt()) {
            if (bmp.getPixel(x, y) == color) n++
        }
        return n
    }

    private fun top(bmp: Bitmap, id: String): String {
        val b = button(id)
        val counts = HashMap<Int, Int>()
        for (y in b.top.toInt() until b.bottom.toInt()) for (x in b.left.toInt() until b.right.toInt()) counts.merge(bmp.getPixel(x, y), 1, Int::plus)
        return counts.entries.sortedByDescending { it.value }.take(12).joinToString { Integer.toHexString(it.key) + "x" + it.value } + " box $b"
    }

    @Test
    fun featherProgressOnTheMap_aRunFindsTheRest_andTheTierIsSaved() {
        // 1-1: tier 1 done, two of tier 2 found. 1-2 open with nothing found.
        seed("v=9;endless=0;0-1=3;1-1=1;fe.1-1=31,3,0", "v=2;tutorialDone=1;ghost=0")
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        view.manualTicks = true
        tap("play")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        while ((screen() as Screen.WorldMap).world != 1) {
            val now = (screen() as Screen.WorldMap).world
            tap("nextWorld")
            waitFor("world change", 3_000) { (screen() as? Screen.WorldMap)?.world != now }
        }
        val map = frame("feathers_map")
        assertEquals("1-1: tier 2, two pips lit", 2 to 2, view.cardFeathers("1-1"))
        assertEquals("1-2: tier 1, none yet", 1 to 0, view.cardFeathers("1-2"))
        // Each card shows its tier's colour: 1-1 the pink of tier 2, 1-2 the cyan of tier 1.
        assertTrue("tier 2's pink on 1-1: ${top(map, "stage:1-1")}", pixelsOf(map, "stage:1-1", FeatherArt.colors(2).fill) > 10)
        assertTrue("tier 1's cyan on 1-2", pixelsOf(map, "stage:1-2", FeatherArt.colors(1).fill) > 10)
        map.recycle()

        // Play 1-1 from the map: it looks for tier 2, with the two already found.
        tap("stage:1-1")
        waitFor("playing", 3_000) { screen() == Screen.Playing("1-1") }
        view.withGame { g ->
            assertEquals(2, g.featherTier)
            assertEquals(0b00011, g.feathersHad)
            assertEquals(5, g.feathers.size)
        }
        // A player who hunts feathers (the hunting autopilot's choices, made as real gestures).
        val hunter = Autopilot(hunt = true)
        val driver = GestureDriver(view)
        var maxDrawn = 0
        var maxFound = 0
        var calls = 0
        // One long play (a chunk boundary would lift a held finger); a frame drawn every 20 ticks.
        driver.play(60 * 200, { hunter.decide(it) }) {
            if (calls++ % 20 == 0) {
                frame("feathers_run").recycle()
                maxDrawn = maxOf(maxDrawn, view.feathersDrawn)
                maxFound = maxOf(maxFound, view.foundFeathersDrawn)
            }
            view.withGame { it.phase == Phase.FINISHED }
        }
        assertEquals("gestures matched the hunter", 0, driver.mismatches)
        assertTrue("a feather still to find was drawn", maxDrawn > 0)
        assertTrue("a found one was drawn (faint)", maxFound > 0)
        val r = view.withGame { it.result }!!
        assertEquals(2, r.featherTier)
        assertTrue("tier 2 complete: $r", r.featherTierComplete)
        assertEquals(0b11100, r.feathers)

        // The results, then the map: 1-1 has moved on to tier 3, and it is on disk.
        waitFor("results", 5_000) { screen() is Screen.Results }
        assertTrue(progress { it.feathers.complete("1-1", 2) })
        tap("continue")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        frame("feathers_map_after").recycle()
        assertEquals(3 to 0, view.cardFeathers("1-1"))
        waitFor("saved to disk", 5_000) { storedText(prefsFile)?.contains("fe.1-1=31,31,0") == true }
        waitFor("in the current format", 5_000) { storedText(prefsFile)?.contains("v=${Progress.VERSION};") == true }
        scenario.close()
        launch()
        assertEquals("after a relaunch", 3, progress { it.feathers.tierFor("1-1") })
    }
}
