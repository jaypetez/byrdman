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
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.PowerUps
import com.jaypetez.byrdman.ui.BonusRules
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Secret bonus stages (batch 28) on a device, with real taps and gestures: World 1's bonus card
 * is locked with a feather hint while one stage's Sky feathers are missing; a test hook grants
 * them and the card opens; a tap plays 1-B (no power-ups, no feathers) to its finish with
 * gestures; the results show its coins, the best is saved to disk (version 11) and shows on the
 * card, and survives a relaunch.
 */
@RunWith(AndroidJUnit4::class)
class BonusE2ETest {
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

    private fun toWorld(world: Int) {
        tap("play")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        while ((screen() as Screen.WorldMap).world != world) {
            val now = (screen() as Screen.WorldMap).world
            tap(if (now < world) "nextWorld" else "prevWorld")
            waitFor("world change", 3_000) { (screen() as? Screen.WorldMap)?.world != now }
        }
    }

    @Test
    fun lockedWithAHint_featherHookOpensIt_aGestureRunFinishes_andTheBestIsSaved() {
        // World 1 cleared; every Sky (tier 1) feather found but 1-5's.
        val stars = (1..5).joinToString(";") { "1-$it=3" }
        val feathers = (1..4).joinToString(";") { "fe.1-$it=31,0,0" }
        seed("v=11;endless=0;0-1=3;$stars;$feathers", "v=2;tutorialDone=1;ghost=0")
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        view.manualTicks = true
        toWorld(1)

        // Locked: a lock, "SECRET BONUS STAGE" and the hint with the feathers found so far; nothing to tap.
        val locked = frame("bonus_locked")
        assertFalse("locked", button("bonus:1").enabled)
        assertEquals(listOf("SECRET BONUS STAGE", "Find every Sky feather in Buttercup Meadows: 20/25"), view.bonusCard(1))
        assertTrue("the dark panel is drawn", pixelsOf(locked, "bonus:1", BonusRules.LOCKED_FILL) > 500)
        assertTrue("its white hint is drawn", pixelsOf(locked, "bonus:1", BonusRules.LOCKED_HINT) > 30)
        locked.recycle()
        tap("bonus:1")
        assertEquals("a locked card does nothing", Screen.WorldMap(1), screen())

        // The test hook: 1-5's Sky feathers found. The card opens at once.
        view.withMenu { it!!.progress.feathers.grantForTests("1-5", 1) }
        assertTrue(progress { it.feathers.tier1CompleteForWorld(1) })
        val open = frame("bonus_open")
        assertTrue("open", button("bonus:1").enabled)
        assertEquals("BONUS: PETAL SKYWAY", view.bonusCard(1)!!.first())
        assertTrue("the gold panel is drawn", pixelsOf(open, "bonus:1", BonusRules.OPEN_FILL) > 500)
        open.recycle()

        // Play it from the map: a bonus run, no power-ups, no feathers.
        tap("bonus:1")
        waitFor("playing", 3_000) { screen() == Screen.Playing("1-B") }
        view.withGame { g ->
            assertTrue(g.bonus)
            assertEquals(PowerUps.NONE, g.powerUps)
            assertEquals(0, g.featherTier)
        }
        val driver = GestureDriver(view)
        driver.play(60 * 90) {
            view.withGame { it.phase == Phase.FINISHED }
        }
        assertEquals("gestures matched the autopilot", 0, driver.mismatches)
        val r = view.withGame { it.result }!!
        assertEquals("1-B", r.stageId)
        assertTrue("a coin-rich run: ${r.coins}", r.coins >= 80)

        // The results: its coins, a first clear, paid in full (the day's first). The best and the
        // day of the full pay are kept and saved to disk (version 12).
        waitFor("results", 5_000) { screen() is Screen.Results }
        val outcome = (screen() as Screen.Results).bonus!!
        assertEquals(r.coins, outcome.coins)
        assertEquals(null, outcome.before)
        assertTrue("the day's first finish pays in full", outcome.full)
        assertEquals(r.coins, outcome.paid)
        assertEquals(r.coins, view.withMenu { it!!.progress.goals.lastRun.banked })
        assertEquals(com.jaypetez.byrdman.ui.BonusRecord.FULL_LINE, view.withMenu { it!!.progress.goals.lastRun.completed.first() })
        frame("bonus_results").recycle()
        assertEquals(r.coins, progress { it.bonus.best(1) })
        assertFalse("no stars for a bonus stage", progress { "1-B" in it.stars })
        waitFor("saved to disk", 5_000) { storedText(prefsFile)?.let { "bn.1=${r.coins}" in it && ";bd.1=" in it } == true }
        waitFor("in the current format", 5_000) { storedText(prefsFile)?.contains("v=${Progress.VERSION};") == true }
        assertTrue(Progress.VERSION >= 13)

        // Back on the map, the card shows the best.
        tap("continue")
        waitFor("map", 3_000) { screen() == Screen.WorldMap(1) }
        frame("bonus_map_after").recycle()
        val total = progress { it.bonus.total(1) }
        val line = view.bonusCard(1)!![1]
        assertTrue(line, line == "Best ${r.coins} / $total coins" || line == "All $total coins!")

        // A relaunch keeps the best and the feathers that opened it.
        scenario.close()
        launch()
        assertEquals(r.coins, progress { it.bonus.best(1) })
        assertTrue(progress { it.feathers.tier1CompleteForWorld(1) })
    }
}
