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
import com.jaypetez.byrdman.art.Cosmetics
import com.jaypetez.byrdman.ui.Outfit
import com.jaypetez.byrdman.ui.Screen
import com.jaypetez.byrdman.ui.ShopKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The shop on a device: with coins in the save, SHOP is opened from the title with real taps, a
 * skin and a hat are bought (each with a second tap to confirm) and put on, a stage is started
 * and the bird on screen wears them, and after closing and reopening the app they are still
 * owned and on (read from the preferences file on disk too).
 */
@RunWith(AndroidJUnit4::class)
class ShopE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val prefsFile get() = java.io.File(context.dataDir, "shared_prefs/byrdman.xml")

    @Before
    fun saveWithCoins() {
        // A version-2 save (before the shop): 1000 coins, 0-1 done, the tutorial seen.
        context.getSharedPreferences("byrdman", 0).edit().clear()
            .putString("progress", "v=2;endless=0;0-1=1;wallet=1000")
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
    private fun outfit() = view.withMenu { it!!.progress.wardrobe.outfit }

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

    /** Buys the item [id] on the open shop tab (BUY, then the confirming tap) and puts it on. */
    private fun buyAndWear(id: String, price: Int) {
        tap("item:$id")
        waitFor("$id looked at", 2_000) { (screen() as Screen.Shop).selected == id }
        val coins = wallet()
        tap("shopAction")
        waitFor("buy asks to confirm", 2_000) { view.withMenu { it!!.confirmingBuy } }
        // A person's second tap, not a double tap: it counts after the guard (#159).
        waitFor("the confirm guard gone by", 3_000) { view.withMenu { it!!.buyConfirmReady } }
        assertEquals("the first tap only asks", coins, wallet())
        tap("shopAction")
        waitFor("$id bought", 2_000) { wallet() == coins - price }
        tap("shopAction")
    }


    @Test
    fun buyASkinAndAHat_wearThemInAStage_andKeepThemAfterARelaunch() {
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertEquals(1000, wallet())
        assertEquals("an old save wears the classic bird", Outfit(), outfit())

        tap("shop")
        waitFor("shop", 3_000) { screen() == Screen.Shop("skins", "classic") }
        val bluebird = Cosmetics.skin("bluebird")!!
        buyAndWear("bluebird", bluebird.price)
        waitFor("bluebird on", 2_000) { outfit().skin == "bluebird" }

        tap("shop:hats")
        waitFor("hats tab", 3_000) { (screen() as? Screen.Shop)?.tab == "hats" }
        val party = Cosmetics.hat("party")!!
        buyAndWear("party", party.price)
        waitFor("party hat on", 2_000) { outfit() == Outfit("bluebird", "party") }
        assertEquals(1000 - bluebird.price - party.price, wallet())

        // Can't buy what the wallet can't pay: the top hat's button is greyed (it is on the first page;
        // batch 37's Starfish put the crown on the second).
        tap("item:tophat")
        waitFor("top hat looked at", 2_000) { (screen() as Screen.Shop).selected == "tophat" }
        val tophat = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == "shopAction" } }
        assertFalse("top hat too dear: ${tophat.label}", tophat.enabled)

        // A BUY asked for and then the app sent to the background: it isn't one tap from buying.
        tap("item:cap")
        waitFor("cap looked at", 2_000) { (screen() as Screen.Shop).selected == "cap" }
        tap("shopAction")
        waitFor("buy asks to confirm", 2_000) { view.withMenu { it!!.confirmingBuy } }
        // A person's second tap, not a double tap: it counts after the guard (#159).
        waitFor("the confirm guard gone by", 3_000) { view.withMenu { it!!.buyConfirmReady } }
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        assertFalse("the confirm is forgotten in the background", view.withMenu { it!!.confirmingBuy })
        tap("shopAction")
        waitFor("buy asks again", 2_000) { view.withMenu { it!!.confirmingBuy } }
        assertEquals("nothing bought", 1000 - bluebird.price - party.price, wallet())
        tap("item:party")

        // Into a stage: the renderer draws the bird in his new skin and hat.
        tap("back")
        waitFor("title", 3_000) { screen() == Screen.Title }
        tap("play")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        val world = (screen() as Screen.WorldMap).world
        val stage = view.withMenu { m -> m!!.stagesIn(world).first().id }
        tap("stage:$stage")
        waitFor("stage on", 3_000) { screen() == Screen.Playing(stage) }
        waitFor("the bird drawn in the stage wearing them", 3_000) { view.drawnOutfit == Outfit("bluebird", "party") }
        // The view's own frame, drawn into a bitmap (a screenshot can't see into a SurfaceView).
        val shot = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.drawFrame(android.graphics.Canvas(shot))
        java.io.File(context.getExternalFilesDir(null), "frames").apply { mkdirs() }.resolve("shop-e2e-stage.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // In the bird's own area: every body pixel in bluebird colours and every party hat pixel
        // exactly over the middle of his head, its band right above his eyes.
        val game = view.withGame { it }
        assertEquals("waiting for the first tap", com.jaypetez.byrdman.core.Phase.READY, game.phase)
        val hatPixels = BirdCheck.assertWorn(shot, game, "bluebird", "party", "e2e stage")
        assertTrue("party hat drawn ($hatPixels px)", hatPixels > 20)

        // Saved to the file on disk, and still owned and on after closing and reopening.
        waitFor("shop items saved to ${prefsFile.name}", 5_000) {
            prefsFile.exists() && prefsFile.readText().let {
                "skins=classic,bluebird;" in it && "hats=none,party;" in it && "skin=bluebird;" in it && "hat=party" in it && "v=${com.jaypetez.byrdman.ui.Progress.VERSION};" in it
            }
        }
        scenario.close()
        // The stage may have paid a badge meanwhile (First Flight, for the old save's stars): the
        // wallet kept is the one in memory when the app closed.
        val kept = wallet()
        assertTrue("kept $kept", kept >= 1000 - bluebird.price - party.price)
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertEquals(Outfit("bluebird", "party"), outfit())
        assertEquals(kept, wallet())
        view.withMenu { m ->
            val w = m!!.progress.wardrobe
            assertTrue(w.owns(ShopKind.SKIN.item("bluebird")!!))
            assertTrue(w.owns(ShopKind.HAT.item("party")!!))
            assertFalse(w.owns(ShopKind.HAT.item("crown")!!))
        }
    }
}
