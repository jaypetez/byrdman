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
import com.jaypetez.byrdman.ui.Licences
import com.jaypetez.byrdman.ui.Menu
import com.jaypetez.byrdman.ui.ParentGate
import com.jaypetez.byrdman.ui.PrivacyLink
import com.jaypetez.byrdman.ui.Screen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Settings > ABOUT on a device (#137, #138): the open-source licences load from the asset, draw and
 * turn their pages; PRIVACY POLICY asks a grown-up, opens nothing on a wrong answer and hands the
 * policy's address to the activity on a right one (caught here, so no browser opens). Frames go to
 * the app's external files (`licences/`).
 */
@RunWith(AndroidJUnit4::class)
class LicencesE2ETest {
    private lateinit var scenario: ActivityScenario<MainActivity>
    private lateinit var view: GameView
    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val outDir get() = File(context.getExternalFilesDir(null), "licences").apply { mkdirs() }

    @Volatile private var opened: String? = null

    @Before
    fun freshPlayer() {
        context.getSharedPreferences("byrdman", 0).edit().clear()
            .putString("progress", "v=5;endless=0;0-1=1;1-1=3")
            .putString("settings", "v=2;tutorialDone=1")
            .putBoolean(MainActivity.KEY_BOSS_PAYWALL, true)
            .commit()
        context.getSharedPreferences(MainActivity.GATE_PREFS, 0).edit().clear().commit()
    }

    @After
    fun close() {
        if (::scenario.isInitialized) scenario.close()
        context.getSharedPreferences(MainActivity.GATE_PREFS, 0).edit().clear().commit()
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java))
        scenario.onActivity {
            view = it.gameView
            // The browser is caught: the test only checks the address the activity would open.
            view.onLink = { url -> opened = url }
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
        throw AssertionError("timed out waiting for $what (screen=${screen()})")
    }

    private fun buttons() = view.withMenu { m -> m!!.buttons(view.width.toFloat(), view.height.toFloat()) }

    /** A real tap on the middle of the menu button [id]. */
    private fun tap(id: String) {
        val b = buttons().single { it.id == id }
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

    private fun openAbout() {
        tap("settings")
        waitFor("settings", 2_000) { screen() is Screen.Settings }
        tap("tab:about")
        waitFor("about tab", 2_000) { (screen() as? Screen.Settings)?.tab == "about" }
    }

    /** Types the grown-up check's answer ([right] false: a wrong one) on its keypad, then OK. */
    private fun answer(right: Boolean) {
        val gate = screen() as Screen.ParentGate
        val n = if (right) gate.question.answer else gate.question.answer + 1
        for (ch in n.toString()) tap(ParentGate.id(ch.toString()))
        tap(ParentGate.id(ParentGate.OK))
    }

    @Test
    fun aboutOpensTheLicences_whichDrawAndTurnTheirPages_andBackReturns() {
        launch()
        val pages = view.withMenu { it!!.licencePages.size }
        assertTrue("the asset loaded into pages: $pages", pages > 10)
        openAbout()
        shot("about")
        val settings = screen()
        tap("set:licences")
        waitFor("licences", 2_000) { screen() == Screen.Licences(settings) }
        waitFor("page 1 drawn", 2_000) { view.licencePageDrawn == 0 && view.licenceLinesDrawn > 0 }
        shot("licences-1")
        tap(Licences.NEXT)
        waitFor("page 2 drawn", 2_000) { view.licencePageDrawn == 1 && view.licenceLinesDrawn > 0 }
        repeat(pages / Licences.jump(pages) + 1) { if (buttons().single { it.id == Licences.FAR_NEXT }.enabled) tap(Licences.FAR_NEXT) }
        waitFor("last page drawn", 2_000) { view.licencePageDrawn == pages - 1 }
        shot("licences-last")
        tap("back")
        waitFor("back in Settings", 2_000) { screen() == settings }
        assertNull("nothing opened", opened)
    }

    @Test
    fun privacyPolicy_asksAGrownUp_aWrongAnswerOpensNothing_theRightOneOpensThePolicy() {
        launch()
        openAbout()
        val settings = screen()
        tap("set:privacy")
        waitFor("the grown-up check", 2_000) { (screen() as? Screen.ParentGate)?.gateFor == ParentGate.For.PRIVACY }
        shot("privacy-gate")
        answer(right = false)
        waitFor("back in Settings", 2_000) { screen() == settings }
        Thread.sleep(300)
        assertNull("a wrong answer opens nothing", opened)
        assertEquals(Menu.NOT_OPENED, buttons().single { it.id == "set:privacy" }.label)
        tap("set:privacy")
        waitFor("the grown-up check again", 2_000) { screen() is Screen.ParentGate }
        answer(right = true)
        waitFor("the policy handed to the activity", 2_000) { opened != null }
        assertEquals(PrivacyLink.URL, opened)
        assertEquals(settings, screen())
    }
}
