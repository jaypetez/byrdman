package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.audio.SoundMap
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.PowerUps
import com.jaypetez.byrdman.feel.HapticMap
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * #61: a player's tick allocates nothing once warmed up: the sim's step, then the tick's sound
 * effects ([SoundMap.sfxInto]) and its buzz ([HapticMap.buzzFor]), as GameView does them. Runs are
 * stepped with the autopilot's inputs as the player's hands (the game is not in autopilot mode, and
 * the autopilot's own thinking is not counted). This JVM runs C1 only (engine/build.gradle.kts): no
 * escape analysis, so an iterator, a boxed value or a short-lived [com.jaypetez.byrdman.core.Box]
 * counts here as it would on Android or Kotlin/Native.
 *
 * Every stage and bonus stage is played, some with power-ups on, plus Endless (with and without
 * power-ups), the daily and Zen, and a few careless runs (hands off now and then, throwing all the
 * while), so hits, deaths and respawns are measured too ([PLAYED] checks they happened). The first pass warms up (classes, the JIT); the second plays the
 * same runs again, on new games, and every tick of it must cost 0 bytes, but for the ticks that make
 * something the game then keeps ([KEEPS]: a shot fired, a seed thrown, a rock let go, a block broken,
 * the run's result). Those are counted, and must stay a small share of the ticks (a break is
 * measured on its own, by [BreakAllocationTest]). An endless level
 * is built ahead first: building it as the bird runs makes its new columns, which it keeps.
 *
 * It fails on the code as it was: iterators in the step's ride and enemy loops, a new box for the
 * player and each enemy shot, a `FloatArray` a tick, a `LinkedHashSet` and a list for the sounds,
 * and a list for the buzz.
 */
class TickAllocationTest {
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    private val sounds = ArrayList<String>()
    private var sink = 0

    /** A run; a [careless] one lets go of the controls now and then, so the bird is hit, falls and comes back. */
    private class Run(val name: String, val careless: Boolean = false, val start: () -> Game)

    private val powerUps = PowerUps(on = true, magnet = 1, mega = 1, rocket = 1)

    private val runs: List<Run> = buildList {
        val content = Content.default
        for (s in content.stages) add(Run(s.id) { Game.stage(s.id) })
        for (s in content.bonus) add(Run(s.id) { Game.stage(s.id) })
        for (s in content.stages.filterIndexed { i, _ -> i % 4 == 1 }) add(Run("${s.id}, power-ups") { Game.stage(s.id, powerUps = powerUps) })
        add(Run("endless") { Game.endless(61L) })
        add(Run("endless, power-ups") { Game.endless(61L, powerUps = powerUps) })
        add(Run("daily") { Game.daily(61L) })
        add(Run("zen") { Game.zen(61L, powerUps = powerUps) })
        for (id in listOf("2-3", "3-2", "4-3", "7-4", "10-2")) add(Run("$id, careless", careless = true) { Game.stage(id) })
        add(Run("zen, careless", careless = true) { Game.zen(61L) })
    }

    private var kept = 0
    /** Which events the measured pass played, by ordinal. */
    private val seen = BooleanArray(GameEvent.entries.size)
    private var totalTicks = 0

    /** The tick made something the game keeps ([KEEPS]). */
    private fun keeps(g: Game): Boolean {
        val events = g.events
        for (i in 0 until events.size) if (events[i] in KEEPS) return true
        return false
    }

    /** One tick as GameView plays it, after the step: the sounds, then the buzz. */
    private fun feel(g: Game) {
        SoundMap.sfxInto(g.events, g.phase, sounds)
        for (i in 0 until sounds.size) sink += sounds[i].length
        val buzz = HapticMap.buzzFor(g.events)
        if (buzz != null) sink += buzz.ordinal
    }

    /** Plays every run for [TICKS] ticks; returns what each cost, where, and how many ticks it played. */
    private fun pass(): List<String> {
        val report = ArrayList<String>()
        for (r in runs) {
            val g = r.start()
            if (g.mode != Mode.STAGE) g.level.buildTo(g.player.x + BUILT_AHEAD)
            val bot = Autopilot()
            var bytes = 0L
            var ticks = 0
            val at = ArrayList<String>()
            for (t in 0 until TICKS) {
                if (g.phase == Phase.FINISHED || g.phase == Phase.GAME_OVER) break
                val asked = bot.decide(g)
                // Careless: hands off for a second and a half in every four, throwing all the while otherwise.
                val input = if (!r.careless) asked else if (t % 240 >= 150) Input.NONE else Input(asked.jumpHeld, asked.slide, throwSeed = true)
                val before = threads.currentThreadAllocatedBytes
                g.step(input)
                feel(g)
                val cost = threads.currentThreadAllocatedBytes - before
                ticks++
                for (i in 0 until g.events.size) seen[g.events[i].ordinal] = true
                if (keeps(g)) {
                    kept++
                    continue
                }
                if (cost > 0) {
                    bytes += cost
                    if (at.size < 5) at += "tick ${g.tick} ${g.events}: $cost B"
                }
            }
            report += "${r.name}: $bytes B over $ticks ticks $at"
            totalTicks += ticks
        }
        return report
    }

    @Test
    fun aPlayersTickAllocatesNothingAfterWarmUp() {
        pass()
        kept = 0
        totalTicks = 0
        val report = pass()
        val costly = report.filter { !it.contains(": 0 B over") }
        assertEquals(emptyList(), costly, "a tick allocated after warm-up (sink $sink)")
        assertTrue(kept * 20 < totalTicks, "ticks that make something kept are a small share: $kept of $totalTicks")
        assertTrue(report.none { it.contains(" over 0 ticks") }, "every run played: $report")
        val missed = PLAYED.filter { !seen[it.ordinal] }
        assertEquals(emptyList(), missed, "the runs played these moments too")
    }

    companion object {
        /** At most this many ticks a run: enough for any stage to its finish, its boss fight included. */
        const val TICKS = 6000

        /** Moments the runs must have played, so the paths they take were measured too. */
        val PLAYED = listOf(
            GameEvent.COIN, GameEvent.HURT, GameEvent.DIED, GameEvent.RESPAWNED, GameEvent.DEFEAT, GameEvent.SPRING,
            GameEvent.MOUNT, GameEvent.SPLASH, GameEvent.METEOR, GameEvent.MAGNET, GameEvent.MEGA,
            GameEvent.ROCKET, GameEvent.BOSS_START, GameEvent.BOSS_HIT, GameEvent.BOSS_PHASE, GameEvent.BOSS_DEFEATED, GameEvent.FINISHED,
        )

        /** How far ahead (world units) an endless level is built before its run: past anywhere [TICKS] ticks reach. */
        const val BUILT_AHEAD = 100_000f

        /**
         * Events whose tick makes something the game keeps: a shot or a seed in flight, a rock falling,
         * a broken block's bit, a tile starting to crumble (its start kept), the start (a run's first tick) and the finish (its result).
         */
        val KEEPS = setOf(GameEvent.SHOT, GameEvent.THROW, GameEvent.ROCK_FALL, GameEvent.BREAK, GameEvent.CRUMBLE, GameEvent.STARTED, GameEvent.FINISHED)
    }
}
