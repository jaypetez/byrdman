package com.jaypetez.byrdman

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** How the game is started and kept in front: one copy per task (#227), the screen kept on (#223). */
@RunWith(AndroidJUnit4::class)
class LaunchE2ETest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun close() {
        scenario?.close()
        MainActivity.keepAwakeIdleMs = 5 * 60 * 1000L
        // Anything a launcher-style start left behind, a sheet in the game's task with it. Not with Back: a key that
        // no window takes opens the system's "not responding" dialog, over every test after this one (#143).
        instrumentation.runOnMainSync { games().forEach { it.finishAndRemoveTask() } }
        waitFor("no game left", 20_000) { onMain { games().isEmpty() } }
    }

    private fun <T> onMain(block: () -> T): T {
        var out: T? = null
        instrumentation.runOnMainSync { out = block() }
        @Suppress("UNCHECKED_CAST")
        return out as T
    }

    /**
     * The MainActivity copies alive now (any stage but destroyed), finishing ones included. Main
     * thread only. A copy that finished itself stays here until the system destroys it, which it does
     * only once the game under it is resumed and its thread idle: late in a long device run that took
     * 2.5 s (#254). Count [playing] for what the player has, and wait for [games] to empty or shrink.
     */
    private fun games(): List<Activity> = listOf(Stage.PRE_ON_CREATE, Stage.CREATED, Stage.STARTED, Stage.RESUMED, Stage.PAUSED, Stage.STOPPED, Stage.RESTARTED)
        .flatMap { ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(it) }
        .filterIsInstance<MainActivity>()
        .distinct()

    /** The copies that are not finishing: the games a player can be shown. Main thread only (#254). */
    private fun playing(): List<Activity> = games().filter { !it.isFinishing }

    private fun waitFor(what: String, ms: Long, cond: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + ms
        while (SystemClock.uptimeMillis() < end) {
            if (cond()) return
            Thread.sleep(50)
        }
        throw AssertionError("timed out waiting for $what")
    }

    private fun keptOn(a: Activity): Boolean = onMain { a.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0 }

    /** The launcher's intent for the game, as Home and the app icon send it. */
    private fun launcherIntent(): Intent = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

    /**
     * A see-through activity on top of [game], in its task, as Play Billing's purchase sheet is
     * (androidx.test's own floating activity, from the test APK; it runs in that APK's process, so
     * it is watched through `dumpsys`). The game stays visible, paused. Opened once the screen has turned
     * for the game: a sheet open while it turns is made again, and its new window may never get the focus (#143).
     */
    private fun sheetOver(game: Activity) {
        waitFor("the screen turned, and the game in front with the focus", 10_000) { screenIsWide() && onMain { game.hasWindowFocus() } }
        val sheet = Intent().setClassName(instrumentation.context.packageName, "androidx.test.core.app.InstrumentationActivityInvoker\$EmptyFloatingActivity")
        instrumentation.runOnMainSync { game.startActivity(sheet) }
        waitFor("the sheet shown and the game paused under it", 10_000) {
            sheetShown() && onMain { ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(game) } == Stage.PAUSED
        }
        waitFor("the sheet to have the focus", 10_000) { "EmptyFloatingActivity" in focusedWindow() }
    }

    /**
     * The display itself is wider than tall, as the input system has it. Not asked through a context: the app's
     * configuration, and any Display it is given, say landscape before the screen has turned for it (#144 review).
     */
    private fun screenIsWide(): Boolean {
        val frame = Regex("""Viewport \w+: displayId=0,.*?logicalFrame=\[(-?\d+), (-?\d+), (-?\d+), (-?\d+)]""").find(shell("dumpsys input")) ?: return false
        val (left, top, right, bottom) = frame.destructured
        return right.toInt() - left.toInt() > bottom.toInt() - top.toInt()
    }

    /** The window that gets keys now, as the input system names it (its id, then its activity); empty for none. */
    private fun focusedWindow(): String = shell("dumpsys input").lines()
        .dropWhile { !it.trimStart().startsWith("FocusedWindows:") }.drop(1)
        .takeWhile { it.trimStart().startsWith("displayId=") }.joinToString(" ") { it.trim() }

    /** The sheet is in the activity stack (the system's own list). */
    private fun sheetShown(): Boolean = sheetLines().isNotEmpty()

    private fun sheetLines(): List<String> = shell("dumpsys activity activities").lines()
        .filter { "EmptyFloatingActivity" in it && it.trimStart().startsWith("* Hist") }

    /** Back closes the sheet, as a parent backing out of the purchase would. */
    private fun closeSheet() {
        waitFor("the sheet to have the focus, to take Back", 10_000) { "EmptyFloatingActivity" in focusedWindow() }
        shell("input keyevent KEYCODE_BACK")
        try {
            waitFor("the sheet closed", 10_000) { !sheetShown() }
        } catch (e: AssertionError) {
            throw AssertionError("${e.message}: ${sheetLines()}")
        }
    }

    private fun shell(cmd: String): String {
        val pfd = instrumentation.uiAutomation.executeShellCommand(cmd)
        return android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    @Test
    fun aLauncherStartAfterAnotherStartReturnsToTheOneGame() {
        context.getSharedPreferences("byrdman", 0).edit().clear().commit()
        // Like `adb shell am start -n` or an installer's Open: an explicit intent, a new task.
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        waitFor("the first game", 10_000) { onMain { games().any { it.isResumedNow() } } }
        val first = onMain { games().single() }
        // Then from the launcher: its intent doesn't match the task's first one, so Android makes a
        // new copy on top, which must step aside.
        context.startActivity(launcherIntent())
        // Give a second copy time to appear, if one is let through.
        Thread.sleep(2_000)
        waitFor("a game in front", 10_000) { onMain { games().any { it.isResumedNow() } } }
        // The copy finished itself in onCreate: it is not a game the player has, even before the
        // system gets round to destroying it (#254: that came 2.5 s late in a full device run).
        val alive = onMain { playing() }
        assertEquals("one game in the task, not a copy on top: $alive", 1, alive.size)
        assertTrue("it is the game that was already running", alive.single() === first)
        assertTrue("the running game is in front", onMain { first.isResumedNow() })
        // And the copy really goes: it is destroyed, not left finishing.
        waitFor("the copy destroyed", 20_000) { onMain { games() == listOf(first) } }
    }

    /**
     * #254, made certain. The copy finishes itself in onCreate, the game under it is resumed, and
     * only then does the system destroy the copy: right away on a quiet phone, but 2.5 s later late
     * in a full device run, where the count above then saw two games. Counted the moment the game
     * is resumed, the copy is always still there, finishing; it is still not a second game.
     */
    @Test
    fun aCopyNotYetDestroyedIsNotASecondGame() {
        context.getSharedPreferences("byrdman", 0).edit().clear().commit()
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        waitFor("the first game", 10_000) { onMain { games().any { it.isResumedNow() } } }
        val first = onMain { games().single() }
        val seen = java.util.concurrent.atomic.AtomicReference<Pair<List<Activity>, List<Activity>>>()
        val atResume = androidx.test.runner.lifecycle.ActivityLifecycleCallback { a, stage ->
            if (a === first && stage == Stage.RESUMED) seen.compareAndSet(null, games() to playing())
        }
        val monitor = ActivityLifecycleMonitorRegistry.getInstance()
        monitor.addLifecycleCallback(atResume)
        try {
            context.startActivity(launcherIntent())
            waitFor("the game back in front", 10_000) { seen.get() != null }
        } finally {
            monitor.removeLifecycleCallback(atResume)
        }
        val (all, shown) = seen.get()
        assertEquals("the copy is still there, finishing, when the game is resumed: $all", 2, all.size)
        assertTrue("the copy has finished itself", onMain { all.single { it !== first }.isFinishing })
        assertEquals("one game, not the finishing copy too", listOf(first), shown)
        waitFor("the copy destroyed", 20_000) { onMain { games() == listOf(first) } }
    }

    @Test
    fun aLauncherStartKeepsAPurchaseSheetOnTopOfTheGame() {
        context.getSharedPreferences("byrdman", 0).edit().clear().commit()
        context.startActivity(launcherIntent())
        waitFor("the game", 10_000) { onMain { games().any { it.isResumedNow() } } }
        val game = onMain { games().single() }
        sheetOver(game)
        val sheet = focusedWindow()
        // The parent goes Home, then taps the icon again.
        context.startActivity(launcherIntent())
        Thread.sleep(2_000)
        // #143: opened while the screen was still turning, the sheet was made again, and once its new window never
        // got the focus.
        assertEquals("the sheet's window is the one that was opened", sheet, focusedWindow())
        assertTrue("the sheet above the game survives a launcher start", sheetShown())
        val stage = onMain { ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(game) }
        assertEquals("the game is still under the sheet", Stage.PAUSED, stage)
        assertEquals("still one game", listOf(game), onMain { playing() })
        closeSheet()
    }

    private fun Activity.isResumedNow(): Boolean =
        ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(this) == Stage.RESUMED

    @Test
    fun theScreenIsKeptOnInFrontThenLetGoAfterAnIdleSpell() {
        context.getSharedPreferences("byrdman", 0).edit().clear().commit()
        val s = ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).also { scenario = it }
        var activity: MainActivity? = null
        s.onActivity { activity = it }
        val a = activity!!
        assertTrue("kept on while the game is in front", keptOn(a))
        // A short idle spell from the next input on (a key, as a gamepad or keyboard sends).
        MainActivity.keepAwakeIdleMs = 1_500
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_UNKNOWN)
        // No touch or key for longer than the idle spell: the phone's own timeout takes over.
        waitFor("the keep-on flag dropped after the idle spell", 10_000) { !keptOn(a) }
        // Any input keeps it on again.
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_UNKNOWN)
        waitFor("kept on again after input", 5_000) { keptOn(a) }
        assertFalse("the flag is not left on for good", run { Thread.sleep(3_000); keptOn(a) })
    }

    @Test
    fun theScreenIsLetGoUnderAPurchaseSheetToo() {
        context.getSharedPreferences("byrdman", 0).edit().clear().commit()
        val s = ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)).also { scenario = it }
        var activity: MainActivity? = null
        s.onActivity { activity = it }
        val a = activity!!
        MainActivity.keepAwakeIdleMs = 1_500
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_UNKNOWN)
        // The game is paused under the sheet but still on screen: the flag must still drop.
        sheetOver(a)
        waitFor("the keep-on flag dropped while the game is paused under the sheet", 10_000) { !keptOn(a) }
        closeSheet()
        // Back in front: kept on again.
        waitFor("kept on again once the game is in front", 10_000) { keptOn(a) }
    }
}
