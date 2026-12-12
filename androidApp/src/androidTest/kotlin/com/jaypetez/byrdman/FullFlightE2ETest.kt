package com.jaypetez.byrdman

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.billing.FakeStore
import com.jaypetez.byrdman.billing.FullFlight
import com.jaypetez.byrdman.billing.OneTimeProduct
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Full Flight on a device, against the debug build's fake store (no Google Play): a locked card
 * opens the paywall, BUY unlocks it, the unlock survives a restart (offline too), a refund clears
 * it on the next resume, restore from Settings finds a purchase, a pending payment unlocks only
 * once paid, and a debug build is all open by default. Frames go to the app's external files
 * (`fullflight/`) for screenshots.
 */
@RunWith(AndroidJUnit4::class)
class FullFlightE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val unlockFile get() = File(context.dataDir, "shared_prefs/${FullFlight.PREFS}.xml")
    private val outDir get() = File(context.getExternalFilesDir(null), "fullflight").apply { mkdirs() }

    private fun fakePrefs() = context.getSharedPreferences(FakeStore.PREFS, 0)
    private fun unlockPrefs() = context.getSharedPreferences(FullFlight.PREFS, 0)

    @Before
    fun worldsOneAndTwoDone() {
        // Worlds 1 and 2 cleared, and World 3's free first stage (#277), so 3-2 would be open; the
        // tutorial seen, the boss paywall already shown.
        context.getSharedPreferences("byrdman", 0).edit().clear()
            .putString("progress", "v=5;endless=0;0-1=1;1-1=3;1-2=3;1-3=3;1-4=3;1-5=3;2-1=3;2-2=3;2-3=3;2-4=3;2-5=3;3-1=3")
            .putString("settings", "v=2;tutorialDone=1")
            .putBoolean(MainActivity.KEY_BOSS_PAYWALL, true)
            .commit()
        unlockPrefs().edit().clear().commit()
        // No grown-up check wait left over from another class (it outlives a relaunch, #235).
        context.getSharedPreferences(MainActivity.GATE_PREFS, 0).edit().clear().commit()
        // The fake store like a release build: nothing unlocked by the debug switch, nothing held, online.
        fakePrefs().edit().clear().putBoolean("unlockAll", false).commit()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
        // Other tests expect a debug build's default: everything open.
        fakePrefs().edit().clear().commit()
        unlockPrefs().edit().clear().commit()
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
    }

    private fun relaunch() {
        scenario.close()
        launch()
    }

    private fun screen() = view.withMenu { it!!.screen }
    private fun unlocked() = view.withMenu { it!!.fullFlight }
    private fun fake(): FakeStore {
        var s: FakeStore? = null
        scenario.onActivity { s = it.store as FakeStore }
        return s!!
    }
    private fun state(): Entitlement {
        var s: Entitlement? = null
        scenario.onActivity { s = it.fullFlight.state }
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

    private fun button(id: String) = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()).single { it.id == id } }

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

    private fun openWorld3() {
        waitFor("title", 3_000) { screen() == Screen.Title }
        tap("play")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        assertEquals("the map opens where the player can play: World 3's free first stage (#277)", Screen.WorldMap(3), screen())
        assertFalse("3-1 is the free taste", button("stage:3-1").fullFlight)
    }

    /** The grown-up check on screen, answered right: typed on the keypad, then OK (#109). */
    private fun answerTheGate(shot: String? = null) {
        waitFor("the grown-up check", 3_000) { screen() is Screen.ParentGate }
        if (shot != null) shot(shot)
        val q = (screen() as Screen.ParentGate).question
        for (ch in q.answer.toString()) tap("gate:$ch")
        tap("gate:ok")
    }

    /** The locked 3-2 card: the grown-up check first (#32), then, answered, the paywall. */
    private fun openPaywallFromTheCard(shot: String? = null) {
        tap("stage:3-2")
        waitFor("the grown-up check before any price", 3_000) { screen() is Screen.ParentGate }
        answerTheGate(shot)
        waitFor("paywall", 3_000) { screen() == Screen.Paywall(Screen.WorldMap(3)) }
    }

    /** BUY on the paywall (the grown-up check came before it, #32). */
    private fun buyThroughTheGate() {
        tap("buy")
    }

    /** The store answered the last check (each refresh, on create and on resume, clears it first). */
    private fun verified(): Boolean {
        var v = false
        scenario.onActivity { v = it.fullFlight.verified }
        return v
    }

    private fun misses(): Int {
        var n = 0
        scenario.onActivity { n = it.fullFlight.misses }
        return n
    }

    /**
     * Moves the last counted miss's time half a day back, so the next launch's empty answer counts
     * as it would a day later (#22: misses are at least [OneTimeProduct.MISS_GAP_MS] apart).
     */
    private fun halfADayLater() {
        val at = unlockPrefs().getString(OneTimeProduct.KEY_MISS_AT, null)!!.toLong()
        assertTrue(unlockPrefs().edit().putString(OneTimeProduct.KEY_MISS_AT, (at - OneTimeProduct.MISS_GAP_MS).toString()).commit())
    }

    /** The store's re-check on resume: pause and resume the activity. */
    private fun resume() {
        scenario.moveToState(Lifecycle.State.STARTED)
        scenario.moveToState(Lifecycle.State.RESUMED)
    }

    /**
     * Is the unlock on disk? The app writes full_flight.xml with apply() (in the background; it
     * renames the file away while it rewrites it), so the file is
     * read only after every write already asked for has finished: an empty commit() queues behind
     * any pending apply() on the same file and returns once they are all on disk (issue #81). A
     * write the app starts after that (a store callback) can still have the file renamed away for
     * a moment: missing or unreadable counts as "not stored yet", and [waitFor] asks again.
     */
    private fun storedOwned(): Boolean = ownedOnDisk() == true

    /** The file was read and has no owned flag: a read that missed the file is "not yet", never "cleared" (#71). */
    private fun storedCleared(): Boolean = ownedOnDisk() == false

    /** Whether the file says owned, or null when it couldn't be read just now. */
    private fun ownedOnDisk(): Boolean? {
        assertTrue("pending writes flushed", unlockPrefs().edit().commit())
        return storedText(unlockFile)?.contains("name=\"${FullFlight.KEY_OWNED}\" value=\"true\"")
    }

    @Test
    fun lockedCard_opensThePaywall_buyUnlocksIt_andARestartKeepsIt() {
        launch()
        openWorld3()
        assertFalse(unlocked())
        assertTrue("3-2 is locked behind Full Flight", button("stage:3-2").fullFlight)
        shot("locked-map")
        openPaywallFromTheCard(shot = "parent-gate")
        waitFor("the local price", 3_000) { button("buy").enabled }
        assertEquals("BUY FOR ${FakeStore.PRICE}", button("buy").label)
        shot("paywall")
        buyThroughTheGate()
        waitFor("bought: back on the map, unlocked", 3_000) { screen() == Screen.WorldMap(3) && unlocked() }
        assertEquals(Entitlement.OWNED, state())
        assertTrue("acknowledged", fake().acknowledged)
        waitFor("stored in its own file", 3_000) { storedOwned() }
        assertFalse(button("stage:3-2").fullFlight)
        tap("stage:3-2")
        waitFor("playing 3-2", 3_000) { (screen() as? Screen.Playing)?.stageId == "3-2" }

        // Closed and reopened: still unlocked.
        relaunch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertTrue(unlocked())
    }

    /**
     * The check is good for one visit (#32, review of PR 53): paused only (Play's purchase sheet
     * over the game) the paywall stays; out of sight (stopped) it closes onto where it came from.
     */
    @Test
    fun paywallThroughTheCheck_staysWhenPaused_closesWhenStopped() {
        launch()
        openWorld3()
        openPaywallFromTheCard()
        val back = Screen.WorldMap(3)

        // Paused, not stopped: what Play's purchase sheet does. The panel stays.
        scenario.moveToState(Lifecycle.State.STARTED)
        assertEquals("paused under a purchase sheet: the paywall stays", Screen.Paywall(back), screen())
        scenario.moveToState(Lifecycle.State.RESUMED)
        assertEquals("resumed: still the paywall", Screen.Paywall(back), screen())

        // Stopped (home, another app, the screen off): the visit is over.
        scenario.moveToState(Lifecycle.State.CREATED)
        assertEquals("stopped: the paywall closes onto where it came from", back, screen())
        scenario.moveToState(Lifecycle.State.RESUMED)
        waitFor("back in front, on the map", 3_000) { screen() == back }
        tap("stage:3-2")
        waitFor("the locked card asks the check again", 3_000) { screen() is Screen.ParentGate }
    }

    @Test
    fun gate_backThenReopen_asksTheSameQuestion_andCountsNoMiss() {
        // #263: leaving the grown-up check with the phone's Back and opening it again must not
        // draw a new question, or a child could reroll until an easy one comes up.
        launch()
        openWorld3()
        tap("stage:3-2")
        waitFor("the grown-up check", 3_000) { screen() is Screen.ParentGate }
        val q = (screen() as Screen.ParentGate).question
        repeat(3) {
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            waitFor("back on the map", 3_000) { screen() == Screen.WorldMap(3) }
            tap("stage:3-2")
            waitFor("the grown-up check again", 3_000) { screen() is Screen.ParentGate }
            assertEquals("the same question after Back", q, (screen() as Screen.ParentGate).question)
        }
        assertEquals("Back is not a miss", 0, view.withMenu { it!!.gateMisses })
        // Answered: the paywall, and the purchase goes ahead as usual.
        for (ch in q.answer.toString()) tap("gate:$ch")
        tap("gate:ok")
        waitFor("paywall with a price", 3_000) { screen() is Screen.Paywall && button("buy").enabled }
        tap("buy")
        waitFor("bought", 3_000) { unlocked() }
    }

    @Test
    fun offlineLaunch_trustsTheStoredUnlock() {
        // Bought earlier; now Play can't be reached.
        unlockPrefs().edit().putBoolean(FullFlight.KEY_OWNED, true).commit()
        fakePrefs().edit().putString("held", "PURCHASED").putBoolean("ack", true).putBoolean("online", false).commit()
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertTrue(unlocked())
        resume()
        Thread.sleep(300)
        assertTrue("no answer keeps the unlock", unlocked())
        assertTrue(storedOwned())
    }

    @Test
    fun emptyAnswers_quickRelaunchesNeverClearAPaidUnlock() {
        // Owned here, but Play's answer is empty (updating, signed out, a flaky network), and the
        // player backs out and reopens again and again within minutes (#22).
        unlockPrefs().edit().putBoolean(FullFlight.KEY_OWNED, true).commit()
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        waitFor("one miss counted", 3_000) { misses() == 1 }
        repeat(FullFlight.MISSES_TO_CLEAR + 1) { i ->
            relaunch()
            waitFor("title", 3_000) { screen() == Screen.Title }
            waitFor("the relaunch's check answered", 3_000) { verified() }
            resume()
            waitFor("the resume's check answered", 3_000) { verified() }
            assertTrue("kept after quick relaunch ${i + 1}", unlocked())
            assertEquals("nothing more counted after quick relaunch ${i + 1}", 1, misses())
        }
        assertEquals("counted once, not once per launch", 1, misses())
        assertEquals(Entitlement.OWNED, state())
        assertTrue(storedOwned())
    }

    @Test
    fun refund_clearsTheUnlockAfterThreeChecksHalfADayApartFindNothing() {
        unlockPrefs().edit().putBoolean(FullFlight.KEY_OWNED, true).commit()
        fakePrefs().edit().putString("held", "PURCHASED").putBoolean("ack", true).commit()
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertTrue(unlocked())
        fake().refund()
        resume()
        waitFor("one miss counted", 3_000) { misses() == 1 }
        assertTrue("one empty answer keeps it", unlocked())
        // Two more launches that find nothing, each half a day or more after the last (#22): cleared.
        halfADayLater()
        relaunch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        waitFor("two misses counted", 3_000) { misses() == 2 }
        assertTrue(unlocked())
        halfADayLater()
        relaunch()
        waitFor("refund seen", 3_000) { !unlocked() }
        assertEquals(Entitlement.NONE, state())
        // Said where the player is (#218), and remembered for later sessions.
        assertEquals(com.jaypetez.byrdman.ui.Menu.LAPSED, view.withMenu { it!!.progress.goals.toast })
        waitFor("cleared from its file", 3_000) { storedCleared() }
        shot("lapsed-toast")
        openWorld3()
        assertTrue(button("stage:3-2").fullFlight)
        relaunch()
        openWorld3()
        openPaywallFromTheCard()
        waitFor("the lapsed note, a session later", 3_000) { view.withMenu { it!!.paywallNote } == FullFlight.NOT_FOUND }
        assertTrue("RESTORE is on the paywall", button("restore").enabled)
        shot("paywall-lapsed")
    }

    @Test
    fun paywallRestore_findsAPurchaseMadeElsewhere_andSaysThankYou() {
        // Bought on another phone: nothing stored here, Play offline at launch.
        fakePrefs().edit().putString("held", "PURCHASED").putBoolean("ack", true).putBoolean("online", false).commit()
        launch()
        openWorld3()
        openPaywallFromTheCard()
        assertEquals(com.jaypetez.byrdman.ui.FullFlightRules.RESTORE_LABEL, button("restore").label)
        fake().online = true
        tap("restore")
        waitFor("restored, back on the map", 3_000) { unlocked() && screen() == Screen.WorldMap(3) }
        assertEquals(FullFlight.INFO.thanks, view.withMenu { it!!.progress.goals.toast })
        shot("restored-from-paywall")
        waitFor("stored in its own file", 3_000) { storedOwned() }
    }

    @Test
    fun aPurchaseShowsAThankYou_onAPlayableMap() {
        launch()
        openWorld3()
        openPaywallFromTheCard()
        waitFor("paywall with a price", 3_000) { button("buy").enabled }
        buyThroughTheGate()
        waitFor("bought", 3_000) { unlocked() && screen() is Screen.WorldMap }
        assertEquals(FullFlight.INFO.thanks, view.withMenu { it!!.progress.goals.toast })
        assertTrue("its cards play", button("stage:3-2").enabled && !button("stage:3-2").fullFlight)
        Thread.sleep(150)
        shot("after-purchase-thanks")
    }

    @Test
    fun paywallWorldList_fitsUnshrunk_onPhonesAndTablets() {
        // Issue #209: the eight names over two lines, at the list's own size (above the fine print), never shrunk.
        val m = com.jaypetez.byrdman.ui.Menu(com.jaypetez.byrdman.core.Content.default, com.jaypetez.byrdman.ui.Progress())
        val names = m.worlds.filter(com.jaypetez.byrdman.ui.FullFlightRules::needsFullFlight).map(m::worldName)
        assertEquals(2, com.jaypetez.byrdman.ui.FullFlightRules.worldListLines(names).size)
        // The pixel font (#31): drawn by the game's renderer, as it draws the paywall. Its sizes are whole steps:
        // 4 units rounds to the nearest (on a 1080-pixel screen the floor's step), and a 4:3 phone's 1354 pixels
        // hold four names a line at no step (nor does 16:10 at 1200 pixels, at its x4), so there the list takes three
        // lines, broken only between two names.
        // Review of #31: judged by what the renderer recorded drawing ([GameRenderer.fits]), not by re-measuring
        // worldListLines' own split (which can't fail): every list line is drawn whole, at the list's own step.
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val renderer = GameRenderer(context.assets)
        renderer.recordFits = true
        try {
            for ((w, h) in listOf(1920 to 1080, 2400 to 1080, 1440 to 1080, 1920 to 1200, 2560 to 1600, 1280 to 800)) {
                val u = h / 100f
                val paywall = com.jaypetez.byrdman.ui.Menu(com.jaypetez.byrdman.core.Content.default, com.jaypetez.byrdman.ui.Progress(), com.jaypetez.byrdman.ui.Settings(tutorialDone = true))
                for (s in com.jaypetez.byrdman.core.Content.default.stages.filter { com.jaypetez.byrdman.ui.Progress.worldOf(it.id) <= 2 }) {
                    paywall.progress.record(com.jaypetez.byrdman.core.StageResult(s.id, 100, 0, 3, 3, 0, 0, 0))
                }
                paywall.setFullFlight(false)
                for (id in listOf("settings", "tab:data", "set:fullFlight")) paywall.press(id)
                val q = (paywall.screen as Screen.ParentGate).question
                for (c in q.answer.toString()) paywall.press("gate:$c")
                paywall.press("gate:ok")
                assertTrue("${w}x$h: ${paywall.screen}", paywall.screen is Screen.Paywall)
                renderer.fits.clear()
                renderer.drawMenu(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)), paywall)
                val list = renderer.fits.filter { l -> l.text.split("  •  ").all { it in names } }
                assertEquals("${w}x$h: every name whole, in order: ${list.map { it.text }}", names, list.flatMap { it.text.split("  •  ") })
                val own = com.jaypetez.byrdman.draw.PixelFont.scaleOf(com.jaypetez.byrdman.ui.TextFit.scaled(com.jaypetez.byrdman.ui.FullFlightRules.WORLD_LIST_SIZE * u, 1f, u))
                // Three lines only where two don't fit at the list's own step (a 4:3 phone, and 16:10 at 1200 pixels).
                val px = com.jaypetez.byrdman.draw.PixelFont.sizeOf(own)
                val twoFit = com.jaypetez.byrdman.ui.FullFlightRules.worldListLines(names).all { com.jaypetez.byrdman.ui.TextFit.inked(renderer.menuTextWidth(it, px, true), px) <= w - 8 * u }
                assertTrue("${w}x$h: ${list.map { it.text }}", list.size == 2 || (list.size == 3 && !twoFit))
                for (l in list) {
                    val step = com.jaypetez.byrdman.draw.PixelFont.scaleOf(l.units * u)
                    assertEquals("${w}x$h: '${l.text}' drawn at x$step, the list's own step is x$own", own, step)
                    assertTrue("${w}x$h: '${l.text}' is ${l.width} px, room ${l.room}", l.width <= l.room)
                }
            }
        } finally {
            renderer.recordFits = false
        }
    }

    @Test
    fun restoreInSettings_findsAPurchaseMadeElsewhere() {
        // Bought on another phone (or before a reinstall): nothing stored here, Play offline at launch.
        fakePrefs().edit().putString("held", "PURCHASED").putBoolean("ack", true).putBoolean("online", false).commit()
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertFalse(unlocked())
        fake().online = true
        tap("settings")
        waitFor("settings", 3_000) { screen() is Screen.Settings }
        tap("tab:data")
        waitFor("data tab", 3_000) { (screen() as Screen.Settings).tab == "data" }
        shot("settings-restore")
        tap("set:restore")
        // RESTORE PURCHASE asks a grown-up first (#32): nothing is asked of the store before.
        waitFor("the grown-up check", 3_000) { (screen() as? Screen.ParentGate)?.gateFor == com.jaypetez.byrdman.ui.ParentGate.For.RESTORE }
        Thread.sleep(300)
        assertFalse("nothing restored before the check", unlocked())
        answerTheGate()
        waitFor("restored", 3_000) { unlocked() }
        assertEquals("Full Flight restored.", view.withMenu { it!!.purchaseNote })
        assertEquals("FULL FLIGHT: UNLOCKED", button("set:fullFlight").label)
        shot("settings-restored")
        // SharedPreferences.apply() writes the file in the background: storedOwned() waits for it.
        waitFor("stored in its own file", 3_000) { storedOwned() }
    }

    @Test
    fun pendingPayment_unlocksOnlyOncePaid() {
        fakePrefs().edit().putString("buyMode", "PENDING").commit()
        launch()
        openWorld3()
        openPaywallFromTheCard()
        waitFor("paywall with a price", 3_000) { button("buy").enabled }
        buyThroughTheGate()
        waitFor("pending", 3_000) { state() == Entitlement.PENDING }
        assertFalse(unlocked())
        assertEquals("PAYMENT PENDING", button("buy").label)
        assertFalse(button("buy").enabled)
        shot("paywall-pending")
        // The payment goes through: "Play" tells the app.
        fake().settlePending()
        waitFor("paid", 3_000) { unlocked() && screen() == Screen.WorldMap(3) }
    }

    @Test
    fun aLaunchExtraForALockedStage_opensTheMenusInstead() {
        scenario = ActivityScenario.launch(
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_STAGE, "3-2"),
        )
        scenario.onActivity { view = it.gameView }
        waitFor("surface", 10_000) { view.isShown && view.width > 0 }
        assertTrue("the menus, not a straight-in game", view.withMenu { it != null })
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertFalse(unlocked())
        scenario.close()
        // World 1 still starts straight away (tests and adb).
        scenario = ActivityScenario.launch(
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_STAGE, "1-1"),
        )
        scenario.onActivity { view = it.gameView }
        assertTrue(view.withMenu { it == null })
        assertEquals("1-1", view.withGame { it.stageId })
    }

    @Test
    fun theBossPaywallFlag_livesInTheBackedUpSave() {
        // A restored phone: the save (byrdman.xml) came back, the unlock file didn't.
        unlockPrefs().edit().clear().commit()
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertTrue("read from byrdman.xml", view.withMenu { it!!.bossPaywallShown })
        scenario.close()
        // Shown now: written to byrdman.xml, not to the backup-excluded full_flight.xml.
        context.getSharedPreferences("byrdman", 0).edit().remove(MainActivity.KEY_BOSS_PAYWALL).commit()
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertFalse(view.withMenu { it!!.bossPaywallShown })
        view.withMenu { it!!.onBossPaywallShown() }
        waitFor("saved in byrdman.xml", 3_000) {
            context.getSharedPreferences("byrdman", 0).getBoolean(MainActivity.KEY_BOSS_PAYWALL, false)
        }
        assertFalse(unlockPrefs().contains(MainActivity.KEY_BOSS_PAYWALL))
    }

    @Test
    fun debugBuild_isAllOpenByDefault() {
        fakePrefs().edit().clear().commit()
        launch()
        waitFor("title", 3_000) { screen() == Screen.Title }
        assertTrue(unlocked())
        assertEquals(Entitlement.NONE, state())
        tap("play")
        waitFor("map", 3_000) { screen() is Screen.WorldMap }
        assertEquals("all open: the furthest world", Screen.WorldMap(3), screen())
        assertFalse(button("stage:3-2").fullFlight)
    }
}
