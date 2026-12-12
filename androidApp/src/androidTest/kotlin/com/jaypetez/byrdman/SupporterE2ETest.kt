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
import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.billing.FakeStore
import com.jaypetez.byrdman.billing.FullFlight
import com.jaypetez.byrdman.billing.OneTimeProduct
import com.jaypetez.byrdman.billing.SupporterPack
import com.jaypetez.byrdman.ui.Outfit
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The Supporter Pack on a device, against the debug build's fake store. Off sale for 1.0 (#132): no
 * Settings tab offers it and Play is never asked its price; a past owner keeps and wears its looks
 * across a restart (Full Flight not granted); RESTORE PURCHASE finds both products. (The dormant
 * Support screen and its grown-up check are covered by `SupporterMenuTest`.) Frames go to the
 * app's external files (`supporter/`).
 */
@RunWith(AndroidJUnit4::class)
class SupporterE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val packFile get() = File(context.dataDir, "shared_prefs/${SupporterPack.PREFS}.xml")
    private val outDir get() = File(context.getExternalFilesDir(null), "supporter").apply { mkdirs() }

    private fun fakePrefs() = context.getSharedPreferences(FakeStore.PREFS, 0)
    private fun packPrefs() = context.getSharedPreferences(SupporterPack.PREFS, 0)
    private fun unlockPrefs() = context.getSharedPreferences(FullFlight.PREFS, 0)

    @Before
    fun freshPlayer() {
        context.getSharedPreferences("byrdman", 0).edit().clear()
            .putString("progress", "v=5;endless=0;0-1=1;1-1=3")
            .putString("settings", "v=2;tutorialDone=1")
            .putBoolean(MainActivity.KEY_BOSS_PAYWALL, true)
            .commit()
        packPrefs().edit().clear().commit()
        unlockPrefs().edit().clear().commit()
        // Like a release build: nothing unlocked by the debug switch, nothing held, online.
        fakePrefs().edit().clear().putBoolean("unlockAll", false).commit()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
        fakePrefs().edit().clear().commit()
        packPrefs().edit().clear().commit()
        unlockPrefs().edit().clear().commit()
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
        waitFor("title", 3_000) { screen() == Screen.Title }
    }

    private fun relaunch() {
        scenario.close()
        launch()
    }

    private fun screen() = view.withMenu { it!!.screen }
    private fun owned() = view.withMenu { it!!.supporter }
    private fun fake(): FakeStore {
        var s: FakeStore? = null
        scenario.onActivity { s = it.store as FakeStore }
        return s!!
    }
    private fun packState(): Entitlement {
        var s: Entitlement? = null
        scenario.onActivity { s = it.supporter.state }
        return s!!
    }

    private fun waitFor(what: String, ms: Long, cond: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (cond()) return
            Thread.sleep(25)
        }
        throw AssertionError("timed out waiting for $what (screen=${screen()})")
    }

    private fun buttons() = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()) }
    private fun button(id: String) = buttons().single { it.id == id }

    /** A real tap on the middle of the menu button [id]. */
    private fun tap(id: String) {
        val b = button(id)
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

    private fun shot(name: String) {
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.drawFrame(Canvas(bmp))
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Settings, then every tab: the ids of the buttons on each. */
    private fun everySettingsTab(): Map<String, List<String>> {
        tap("settings")
        waitFor("settings", 3_000) { screen() is Screen.Settings }
        val tabs = buttons().filter { it.id.startsWith("tab:") }.map { it.id }
        // Never vacuous: the five tabs a release build has are all walked.
        assertTrue("tabs: $tabs", tabs.containsAll(listOf("tab:audio", "tab:feel", "tab:assist", "tab:controls", "tab:data")))
        return tabs.associateWith { tab ->
            tap(tab)
            waitFor(tab, 3_000) { (screen() as Screen.Settings).tab == tab.removePrefix("tab:") }
            buttons().map { it.id }
        }
    }

    private fun shelfIds(tab: String): List<String> {
        tap("shop:$tab")
        waitFor("$tab shelf", 3_000) { (screen() as Screen.Shop).tab == tab }
        // Every page (MORE goes round, back to the first).
        val ids = ArrayList<String>()
        do {
            ids += buttons().filter { it.id.startsWith("item:") }.map { it.id.removePrefix("item:") }
            if (buttons().none { it.id == "shopPage" }) break
            val page = (screen() as Screen.Shop).page
            tap("shopPage")
            waitFor("next page", 2_000) { (screen() as Screen.Shop).page != page }
        } while ((screen() as Screen.Shop).page != 0)
        return ids
    }

    /** Taps item [id], turning pages until it shows. */
    private fun tapItem(id: String) {
        repeat(3) {
            if (buttons().any { it.id == "item:$id" }) return tap("item:$id")
            val page = (screen() as Screen.Shop).page
            tap("shopPage")
            waitFor("next page", 2_000) { (screen() as Screen.Shop).page != page }
        }
        tap("item:$id")
    }

    private fun storedOwned() = storedText(packFile)?.contains("name=\"${OneTimeProduct.KEY_OWNED}\" value=\"true\"") == true

    @Test
    fun notOwned_theShopHidesThePack_andNothingElseOffersIt() {
        launch()
        for (b in buttons()) assertFalse("no Support button on the title: ${b.id}", b.id.contains("support", ignoreCase = true))
        tap("shop")
        waitFor("shop", 3_000) { screen() is Screen.Shop }
        assertTrue(shelfIds("skins").none { it == "aurora" || it == "starling" })
        assertTrue(shelfIds("hats").none { it == "halo" || it == "propeller" })
        shot("shop-without-pack")
    }

    @Test
    fun offSale_noSettingsTabOffersThePack_andPlayIsNeverAskedForItsPrice() {
        // 1.0 (#132): the Supporter Pack is off sale, its code dormant.
        launch()
        for ((tab, ids) in everySettingsTab()) assertFalse("no SUPPORT BYRDMAN on $tab: $ids", "set:support" in ids)
        shot("settings-data-no-support")
        assertFalse(view.withMenu { it!!.supporterOnSale })
        var onSale = true
        scenario.onActivity { onSale = it.supporter.onSale }
        assertFalse("the activity's pack is off sale", onSale)
        Thread.sleep(300)
        var price: String? = "unset"
        scenario.onActivity { price = it.supporter.price }
        assertNull("its price was never asked for", price)
    }

    @Test
    fun aPastOwner_keepsTheLooks_wearsThem_andARestartKeepsThem() {
        // Bought before it went off sale: Play holds it, and so does its file.
        fakePrefs().edit().putString("held:${SupporterPack.PRODUCT_ID}", "PURCHASED").putBoolean("ack:${SupporterPack.PRODUCT_ID}", true).commit()
        packPrefs().edit().putBoolean(OneTimeProduct.KEY_OWNED, true).commit()
        launch()
        waitFor("owned", 3_000) { owned() }
        assertEquals(Entitlement.OWNED, packState())
        assertFalse("Full Flight is not granted", view.withMenu { it!!.fullFlight })
        tap("shop")
        waitFor("shop", 3_000) { screen() is Screen.Shop }
        assertTrue(shelfIds("skins").containsAll(listOf("aurora", "starling")))
        tapItem("starling")
        tap("shopAction")
        assertTrue(shelfIds("hats").containsAll(listOf("halo", "propeller")))
        tapItem("propeller")
        tap("shopAction")
        waitFor("worn", 2_000) { view.withMenu { it!!.progress.wardrobe.outfit } == Outfit("starling", "propeller") }
        shot("shop-with-pack")

        // Closed and reopened: still owned, still worn, and still no Support row.
        relaunch()
        waitFor("owned", 3_000) { owned() }
        assertEquals(Outfit("starling", "propeller"), view.withMenu { it!!.progress.wardrobe.outfit })
        for ((tab, ids) in everySettingsTab()) assertFalse("no SUPPORT BYRDMAN on $tab", "set:support" in ids)
        waitFor("still stored in its own file", 3_000) { storedOwned() }
    }

    @Test
    fun restoreInSettings_findsBothProducts() {
        // Both bought on another phone: nothing stored here, Play offline at launch.
        fakePrefs().edit()
            .putString("held", "PURCHASED").putBoolean("ack", true)
            .putString("held:${SupporterPack.PRODUCT_ID}", "PURCHASED").putBoolean("ack:${SupporterPack.PRODUCT_ID}", true)
            .putBoolean("online", false).commit()
        launch()
        assertFalse(owned())
        assertFalse(view.withMenu { it!!.fullFlight })
        fake().online = true
        tap("settings")
        waitFor("settings", 3_000) { screen() is Screen.Settings }
        tap("tab:data")
        waitFor("data tab", 3_000) { (screen() as Screen.Settings).tab == "data" }
        tap("set:restore")
        // RESTORE PURCHASE asks a grown-up first (#32).
        waitFor("the grown-up check", 3_000) { screen() is Screen.ParentGate }
        val q = (screen() as Screen.ParentGate).question
        for (ch in q.answer.toString()) tap("gate:$ch")
        tap("gate:ok")
        waitFor("both restored", 3_000) { owned() && view.withMenu { it!!.fullFlight } }
        assertEquals("Full Flight restored.", view.withMenu { it!!.purchaseNote })
        assertEquals("Supporter Pack restored.", view.withMenu { it!!.supporterNote })
        assertTrue("off sale: still no Support row", buttons().none { it.id == "set:support" })
        shot("settings-restored-both")
        waitFor("stored in its own file", 3_000) { storedOwned() }
    }
}
