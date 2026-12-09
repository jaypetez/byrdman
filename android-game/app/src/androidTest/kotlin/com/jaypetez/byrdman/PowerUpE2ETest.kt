package com.jaypetez.byrdman

import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.core.PowerUps
import com.jaypetez.byrdman.ui.PowerRings
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.Upgrade
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Power-ups on a device (batch 30), with real taps and gestures: an Endless run from the title
 * picks one up and the HUD shows its timer ring (at standard strength, whatever the shop says);
 * the shop's power-up shelf takes coins for an upgrade, a stage then plays with that level, and the
 * level is saved (version 8) and still there after a relaunch.
 */
@RunWith(AndroidJUnit4::class)
class PowerUpE2ETest {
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

    private fun saveFrame(name: String) {
        val shot = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.drawFrame(android.graphics.Canvas(shot))
        java.io.File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }.resolve("$name.png").outputStream()
            .use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun endlessFromTheTitle_pickingUpAPowerUpShowsItsTimerRing() {
        // World 1 done (Endless open), and the mega upgraded twice in the shop: Endless ignores it.
        seed("v=8;endless=0;1-1=1;1-2=1;1-3=1;1-4=1;1-5=1;up.mega=2")
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertEquals(2, progress { it.upgrades.level(Upgrade.MEGA) })
        // A pinned course (a random one could bring a second power-up before the frame is drawn).
        view.seedForTests = ENDLESS_SEED
        // The test holds the clock from before the run starts to the ring check: no clock tick
        // moves this run, only the test's own steps.
        view.manualTicks = true
        try {
            tap("endless")
            waitFor("Endless on", 3_000) { screen() == Screen.Playing(null) }
            assertEquals("the pinned seed", ENDLESS_SEED, view.withGame { it.seed })
            assertEquals("Endless plays power-ups at standard strength", PowerUps.ON, view.withGame { it.powerUps })
            assertEquals("no ring before the first pickup", 0, view.withGame { running(it) })

            val driver = GestureDriver(view)
            // Stop on the first timer of any kind (rapid fire included: it draws a ring too, and
            // playing on past it could add a second ring before the frame).
            val ticks = driver.play(60 * 60) { view.withGame { running(it) > 0 } }
            assertEquals("gestures read as intended", 0, driver.mismatches)
            assertEquals("one power-up picked up (the first) in $ticks ticks", 1, view.withGame { running(it) })
            // The pinned course's first power-up is a mega, at standard strength (not the shop's level 2).
            val ring = view.withGame { g -> PowerRings.RINGS.single { PowerRings.left(g, it) > 0 } }
            assertEquals("the pinned course's first power-up", PowerRings.Ring.MEGA, ring)
            val before = view.withGame { PowerRings.left(it, ring) }
            assertEquals("standard mega, not the upgraded one", PowerUps.ON.megaTicks, before)
            // The frame now has that one timer ring on the HUD.
            saveFrame("powerups-e2e-endless")
            assertEquals(1, view.ringsDrawn)

            // And it empties: some ticks on, the same ring (still the only one) shows less time.
            driver.play(30) { false }
            assertEquals("gestures read as intended", 0, driver.mismatches)
            view.withGame { g ->
                assertEquals("still only that ring", 1, running(g))
                val left = PowerRings.left(g, ring)
                assertTrue("the mega ring drained: $left of $before left", left in 1 until before)
            }
            saveFrame("powerups-e2e-endless-later")
            assertEquals("one ring drawn after the frame moves on", 1, view.ringsDrawn)
        } finally {
            view.manualTicks = false
            view.seedForTests = null
        }
    }

    @Test
    fun theShopUpgradesAPowerUp_aStagePlaysWithIt_andTheLevelIsSaved() {
        // An old (version 5) save with coins: every power-up at level 0.
        seed("v=5;endless=0;0-1=3;0-2=1;wallet=1000")
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertEquals(PowerUps.ON, progress { it.upgrades.powerUps() })
        tap("shop")
        waitFor("shop", 3_000) { screen() is Screen.Shop }
        tap("shop:power-ups")
        waitFor("power-ups shelf", 3_000) { (screen() as? Screen.Shop)?.tab == "power-ups" }
        tap("item:rocket")
        waitFor("rocket looked at", 2_000) { (screen() as Screen.Shop).selected == "rocket" }
        // Opening the old save may already have paid a badge or two: count from what is in the wallet now.
        val coins = progress { it.goals.wallet }
        tap("shopAction")
        waitFor("upgrade asks to confirm", 2_000) { view.withMenu { it!!.confirmingBuy } }
        // A person's second tap, not a double tap: it counts after the guard (#159).
        waitFor("the confirm guard gone by", 3_000) { view.withMenu { it!!.buyConfirmReady } }
        assertEquals("the first tap only asks", 0, progress { it.upgrades.level(Upgrade.ROCKET) })
        tap("shopAction")
        waitFor("rocket upgraded", 2_000) { progress { it.upgrades.level(Upgrade.ROCKET) } == 1 }
        assertEquals("150 coins for the first level", coins - 150, progress { it.goals.wallet })
        val kept = progress { it.goals.wallet }
        val label = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == "shopAction" }.label }
        assertEquals("UPGRADE: 300 COINS", label)
        saveFrame("powerups-e2e-shop")

        // A stage started now plays with the rocket at level 1; its Iron version with none.
        tap("back")
        waitFor("title", 3_000) { screen() == Screen.Title }
        tap("play")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        while ((screen() as Screen.WorldMap).world != 0) {
            val world = (screen() as Screen.WorldMap).world
            tap("prevWorld")
            waitFor("previous world", 3_000) { (screen() as? Screen.WorldMap)?.world != world }
        }
        tap("stage:0-2")
        waitFor("0-2 on", 3_000) { screen() == Screen.Playing("0-2") }
        assertEquals(PowerUps(on = true, rocket = 1), view.withGame { it.powerUps })
        assertTrue("its power-up slots are in the level", view.withGame { g -> g.level.entities.any { it.kind.timed } })
        tap("pause")
        waitFor("paused", 3_000) { (screen() as? Screen.Playing)?.paused == true }
        tap("quit")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        tap("iron:0-1")
        waitFor("Iron 0-1 on", 3_000) { screen() == Screen.Playing("0-1", iron = true) }
        assertEquals("no power-ups in Iron", PowerUps.NONE, view.withGame { it.powerUps })
        assertFalse(view.withGame { g -> g.level.entities.any { it.kind.timed } })

        // Saved in the current format (version 8 added the upgrade keys), and still there after a relaunch.
        waitFor("the upgrade saved to ${prefsFile.name}", 5_000) {
            prefsFile.exists() && prefsFile.readText().let { "up.rocket=1" in it && "v=${Progress.VERSION};" in it && Progress.VERSION >= 8 }
        }
        // The old save's stars earn "First Flight" (+20) on a stage's first game tick, on the game
        // thread. Wait for it: read before that tick, the wallet here would miss coins the close then saves.
        waitFor("the First Flight badge paid", 5_000) { progress { it.goals.unlocked("first") } }
        val atClose = progress { it.goals.wallet }
        assertTrue("the upgrade was not refunded", atClose >= kept)
        scenario.close()
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertEquals(1, progress { it.upgrades.level(Upgrade.ROCKET) })
        assertEquals(atClose, progress { it.goals.wallet })
    }

    companion object {
        /**
         * An Endless course whose first power-up is a mega, alone (tick ~288 for the autopilot,
         * nothing else picked up for 30 ticks after it), so the upgraded mega can be checked.
         */
        const val ENDLESS_SEED = 7L

        /** How many timer rings [g] should show: one per power-up kind running (magnet, mega, rocket, rapid). */
        fun running(g: com.jaypetez.byrdman.core.Game): Int = PowerRings.RINGS.count { PowerRings.left(g, it) > 0 }
    }
}
