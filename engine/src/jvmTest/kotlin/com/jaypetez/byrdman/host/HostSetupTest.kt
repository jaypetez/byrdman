package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.billing.KeyValue
import com.jaypetez.byrdman.draw.JvmImages
import com.jaypetez.byrdman.ui.ParentGate
import com.jaypetez.byrdman.ui.Progress
import com.jaypetez.byrdman.core.StageResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The iOS app's saves (#33), wired by [HostSetup] as Android's MainActivity wires them: progress and
 * settings in the main store, the grown-up check's state in its own (never backed up) with its wait
 * on the boot clock.
 */
class HostSetupTest {
    private class Mem : KeyValue {
        val map = HashMap<String, Any>()
        override fun getBoolean(key: String, default: Boolean) = map[key] as? Boolean ?: default
        override fun putBoolean(key: String, value: Boolean) { map[key] = value }
        override fun getString(key: String) = map[key] as? String
        override fun putString(key: String, value: String?) { if (value == null) map.remove(key) else map[key] = value }
        override fun flush() = true
    }

    private var boot = 5_000_000L

    private fun host(main: Mem, gate: Mem) = HostSetup.create(JvmImages, HostSaves(main, gate, Mem()) { boot }, nanoTime = { 0L }).also {
        it.layout(2556, 1179, 3f)
    }

    @Test
    fun theHostsGrownUpCheckAsksTheQuestionSetPassedIn() {
        // The iOS shell passes ParentGate.IOS_QUESTIONS (#102); HARD is the set no default gives.
        val h = HostSetup.create(JvmImages, HostSaves(Mem(), Mem(), Mem()) { boot }, nanoTime = { 0L }, gateQuestions = ParentGate.Questions.HARD)
        assertEquals(ParentGate.Questions.HARD, h.menu.gateQuestions)
        // Left out (every host but iOS), the check asks the standard set.
        assertEquals(ParentGate.Questions.STANDARD, host(Mem(), Mem()).menu.gateQuestions)
    }

    @Test
    fun progressIsSavedAndReadBackOnTheNextLaunch() {
        val main = Mem()
        val h = host(main, Mem())
        h.menu.progress.record(StageResult("1-1", 100, 0, 3, 3, 0, 0, 0))
        h.onProgress()
        assertTrue(Progress.decode(main.getString(HostSetup.KEY_PROGRESS)).totalStars() > 0, "saved")
        // The next launch reads it back.
        assertTrue(host(main, Mem()).menu.progress.totalStars() > 0)
    }

    @Test
    fun theGrownUpChecksWaitOutlivesARelaunchOnTheBootClockOnly() {
        val main = Mem()
        val gate = Mem()
        val h = host(main, gate)
        h.menu.restoreGate(3, ParentGate.WAIT_TICKS.toLong()) // three misses: the full wait
        h.menu.onGateChanged(h.menu.gateMisses, h.menu.gateWaitTicksLeft)
        assertEquals("3", gate.getString(HostSetup.KEY_GATE_MISSES))
        val wakeAt = gate.getString(HostSetup.KEY_GATE_WAKE_AT)!!.toLong()
        assertTrue(wakeAt > boot, "wakes later on the boot clock: $wakeAt")
        // Relaunched 10 s later: still waiting, 10 s less.
        boot += 10_000
        val again = host(main, gate)
        assertEquals(ParentGate.WAIT_TICKS - 10L * 60, again.menu.gateWaitTicksLeft)
        // A day later the wait is over and forgotten.
        boot += 86_400_000
        val later = host(main, gate)
        assertEquals(0L, later.menu.gateWaitTicksLeft)
        assertNull(main.getString(HostSetup.KEY_GATE_MISSES), "the gate's state isn't in the backed-up store")
    }
}
