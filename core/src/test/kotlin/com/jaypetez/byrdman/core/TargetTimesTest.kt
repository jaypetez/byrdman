package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.playOut
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TargetTimesTest {
    private val content = Content.default

    /** Each stage's autopilot finish (stage id to ticks), played once for every test here. */
    private val autopilot: Map<String, Int> by lazy {
        content.stages.parallelStream().map { s ->
            val game = Game.stage(s.id)
            playOut(game)
            s.id to (game.result?.ticks ?: -1)
        }.toList().toMap()
    }

    @Test
    fun `the target table matches the autopilot's times, for every stage and nothing else`() {
        val expected = content.stages.associate { it.id to TargetTimes.fromAutopilot(autopilot.getValue(it.id)) }
        val table = content.stages.joinToString("\n", "    val TICKS: Map<String, Int> = mapOf(\n", "\n    )") {
            "        \"${it.id}\" to ${expected[it.id]},"
        }
        assertTrue(autopilot.values.all { it > 0 }, "a stage was not finished: $autopilot")
        assertEquals(expected, TargetTimes.TICKS, "TargetTimes is out of date; paste this in:\n$table\n")
    }

    @Test
    fun `every target is reachable, the autopilot beats it on every stage`() {
        for (s in content.stages) {
            val ticks = autopilot.getValue(s.id)
            val target = TargetTimes.ticksFor(s.id, powerUps = false)
            assertTrue(ticks in 1..target, "${s.id}: autopilot $ticks, target $target")
        }
    }

    @Test
    fun `no target is loose, within the margin plus a second of the autopilot and near the run time`() {
        for (s in content.stages) {
            val ticks = autopilot.getValue(s.id)
            val target = TargetTimes.ticksFor(s.id, powerUps = false)
            assertTrue(target <= ticks * TargetTimes.MARGIN + Config.TICKS_PER_SECOND, "${s.id}: $target vs autopilot $ticks")
            assertTrue(target > ticks, "${s.id}: a target must leave some room")
            // Running the stage flat out takes length / speed; no target is more than 30% over that.
            val runTicks = content.levelFor(s).widthTiles * Config.TILE / Config.RUN_SPEED
            assertTrue(target <= runTicks * 1.3f, "${s.id}: target $target vs run time $runTicks")
        }
    }

    @Test
    fun `a finish under the target sets beatTarget, an assisted one or a slow one does not`() {
        val game = Game.stage("0-1")
        playOut(game)
        val r = game.result!!
        assertEquals(TargetTimes.ticksFor("0-1", powerUps = false), r.targetTicks)
        assertTrue(r.beatTarget)
        assertTrue(!r.copy(assisted = true).beatTarget)
        assertTrue(!r.copy(ticks = r.targetTicks + 1).beatTarget)
        assertTrue(r.copy(ticks = r.targetTicks).beatTarget)
        assertTrue(!r.copy(targetTicks = 0).beatTarget, "no target, no time star")
        assertEquals("1:05", TargetTimes.format(65 * 60))
        assertEquals("1:06", TargetTimes.format(65 * 60 + 1))
    }

    @Test
    fun `the daily and test levels have no target`() {
        assertEquals(0, TargetTimes.ticksFor(Daily.STAGE_ID, powerUps = false))
        assertEquals(0, TargetTimes.ticksFor(Game.CUSTOM, powerUps = false))
        val daily = Game.daily(Daily.seed(20261126))
        playOut(daily)
        assertEquals(0, daily.result!!.targetTicks)
    }

    /** Batch 30: each stage's autopilot finish with its power-up slots on (standard strength), collecting them. */
    private val powerAutopilot: Map<String, Int> by lazy {
        content.stages.parallelStream().map { s ->
            val game = Game.stage(s.id, powerUps = PowerUps.ON)
            playOut(game)
            s.id to (game.result?.ticks ?: -1)
        }.toList().toMap()
    }

    @Test
    fun `runs with power-ups have their own targets, from the autopilot collecting the slots, and every other run keeps its own`() {
        val expected = content.stages.associate { it.id to TargetTimes.fromAutopilot(powerAutopilot.getValue(it.id)) }
        val table = content.stages.joinToString("\n", "    val POWER_TICKS: Map<String, Int> = mapOf(\n", "\n    )") {
            "        \"${it.id}\" to ${expected[it.id]},"
        }
        assertTrue(powerAutopilot.values.all { it > 0 }, "a stage was not finished with power-ups: $powerAutopilot")
        assertEquals(expected, TargetTimes.POWER_TICKS, "TargetTimes.POWER_TICKS is out of date; paste this in:\n$table\n")
        // The rocket makes some stages quicker, so their power-up target is tighter.
        assertTrue(content.stages.any { TargetTimes.POWER_TICKS.getValue(it.id) < TargetTimes.TICKS.getValue(it.id) })
        // A run's result carries the target of its own rules.
        val on = Game.stage("0-3", powerUps = PowerUps.ON)
        playOut(on)
        assertEquals(TargetTimes.ticksFor("0-3", powerUps = true), on.result!!.targetTicks)
        val off = Game.stage("0-3")
        playOut(off)
        assertEquals(TargetTimes.ticksFor("0-3", powerUps = false), off.result!!.targetTicks)
        assertTrue(TargetTimes.ticksFor("0-3", powerUps = true) < TargetTimes.ticksFor("0-3", powerUps = false))
    }
}
