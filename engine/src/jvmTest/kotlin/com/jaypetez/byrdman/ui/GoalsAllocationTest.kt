package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * #58: [Goals.record], which GameView calls every tick of a player's run (and skips for the
 * autopilot's demo runs), allocates nothing a tick once warmed up. Runs are stepped here with the
 * autopilot's inputs as the player's hands, and each tick goes through [Goals.record] exactly as
 * GameView sends it, on a [Progress] that counts it (not practice, not a demo): only that call is
 * counted, on this thread. This JVM runs C1 only (engine/build.gradle.kts): no escape analysis, so
 * an iterator, a boxed value or a lambda counts here as it would on Android or Kotlin/Native.
 *
 * Warm-up is a first pass over every run, then the first [WARM_UP] ticks of each run in the
 * second pass, which plays the same runs again on the same progress. A tick that finishes
 * something (a mission, a badge, a banked run: [Goals.record] returns true, "save now") may
 * allocate its toast and results line; every other tick after warm-up must cost 0 bytes.
 *
 * It fails on the Goals as they were: the badges checked every tick through a filtered list of
 * stage ids per world, `withIndex` and iterators, a new [ActiveMission] each time a mission moved,
 * and, with an event on, an iterator, an `ArrayList` and two dates per event-mission bump.
 */
class GoalsAllocationTest {
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    private fun allocated(): Long = threads.currentThreadAllocatedBytes

    /** A player's progress; with [event], a seasonal event on, as Menu wires it ([Goals.eventSource]). */
    private fun progress(event: EventKey?): Progress = Progress().also { p ->
        if (event != null) p.goals.eventSource = { event.also { p.events.observe(it) } }
    }

    private class Run(val name: String, val progress: Progress, val start: () -> Game)

    private val plain = progress(null)
    // An event whose missions count distance (bumped every metre) and big coins.
    private val evented = progress(EventKey(SeasonEvent.entries.first { e -> e.missions.any { it.kind == MissionKind.DISTANCE } }, 2026))

    private val runs = listOf(
        Run("stage 1-2", plain) { Game.stage("1-2") },
        Run("stage 4-3", plain) { Game.stage("4-3") },
        Run("endless", plain) { Game.endless(58L) },
        Run("daily", plain) { Game.daily(58L) },
        Run("zen", plain) { Game.zen(58L) },
        Run("stage 1-2, event on", evented) { Game.stage("1-2") },
        Run("endless, event on", evented) { Game.endless(58L) },
    )

    /** Plays every run for [TICKS] ticks through [Goals.record]; returns what each cost after its warm-up, and where. */
    private fun pass(): List<String> {
        val report = ArrayList<String>()
        for (r in runs) {
            val g = r.start()
            val bot = Autopilot()
            var bytes = 0L
            var counted = 0
            val at = ArrayList<String>()
            for (t in 0 until TICKS) {
                if (g.phase == Phase.FINISHED || g.phase == Phase.GAME_OVER) break
                g.step(bot.decide(g))
                val before = allocated()
                val save = r.progress.goals.record(g.events, g, r.progress)
                val cost = allocated() - before
                if (t < WARM_UP || save) continue
                counted++
                if (cost > 0) {
                    bytes += cost
                    if (at.size < 5) at += "tick ${g.tick} ${g.events}: $cost B"
                }
            }
            report += "${r.name}: $bytes B over $counted ticks $at"
        }
        return report
    }

    @Test
    fun aPlayersRunAllocatesNothingATickInGoalsRecordAfterWarmUp() {
        pass()
        val report = pass()
        println(report.joinToString("; "))
        assertTrue(report.all { !it.contains(" over 0 ticks") }, "every run counted ticks: $report")
        assertTrue(plain.goals[Stat.JUMPS] > 0 && plain.goals[Stat.COINS] > 0, "the runs moved stats and missions")
        val key = evented.goals.eventSource()!!
        assertTrue(key.event.missions.indices.any { evented.events.progress(key, it) > 0 }, "the event missions moved")
        val costly = report.filter { !it.contains(": 0 B over") }
        assertEquals(emptyList(), costly, "Goals.record allocated after warm-up")
    }

    companion object {
        const val TICKS = 1500
        const val WARM_UP = 120
    }
}
