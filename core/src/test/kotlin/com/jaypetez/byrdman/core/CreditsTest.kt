package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.playOut
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The credits flight (batch 40, #115): a calm special stage, a glider ride over every world, nothing to hurt. */
class CreditsTest {
    private val content = Content.default
    private val stage get() = assertNotNull(content.credits, "levels/credits.txt holds the credits flight")

    /** The worlds that have stages (1 and up), from the content. */
    private val worlds get() = content.stages.map { it.id.substringBefore('-').toInt() }.filter { it >= 1 }.distinct().sorted()

    @Test
    fun `the credits flight is a stage of its own, outside the stage list and every table`() {
        assertEquals(Credits.STAGE_ID, stage.id)
        assertEquals(stage, content.stage(Credits.STAGE_ID), "found by id like any stage")
        assertTrue(content.stages.none { it.id == Credits.STAGE_ID }, "not in the stage list (unlocks, stars, feathers, missions)")
        assertTrue(content.bonus.none { it.id == Credits.STAGE_ID })
        assertEquals(0, TargetTimes.ticksFor(Credits.STAGE_ID, powerUps = false) + TargetTimes.ticksFor(Credits.STAGE_ID, powerUps = true), "no target time")
        assertTrue(Credits.STAGE_ID !in content.feathers, "no feathers")
        // Its own chunks: used by no stage or bonus stage, tagged for nothing (so never in Endless or the daily), never a remix piece.
        val own = stage.chunks.filter { it.startsWith(Credits.SECTION_PREFIX) }
        assertEquals(stage.chunks - setOf("start", "finish"), own, "only the shared start and finish besides its own")
        val elsewhere = (content.stages + content.bonus).flatMap { it.chunks }.toSet()
        for (name in own) {
            assertTrue(name !in elsewhere, "$name is the credits' own")
            assertTrue(content.chunk(name).tags.isEmpty(), "$name is tagged for nothing")
        }
        assertTrue(content.endlessPool.none { it.name in own })
        assertTrue(content.remixPool.values.flatten().none { it.name in own }, "no remix piece")
    }

    @Test
    fun `the credits flight plays the standard bird whichever bird is chosen`() {
        for (chosen in Bird.entries) {
            val game = Game.stage(Credits.STAGE_ID, bird = chosen)
            assertEquals(Bird.STANDARD, game.bird, "$chosen asked for: the glider is everyone's")
            assertTrue(!game.birdAllowed)
        }
    }

    @Test
    fun `nothing in the credits flight can hurt or kill`() {
        val level = content.levelFor(stage)
        // Every tile is empty air or plain ground, and every column has ground under it (no pit).
        for (col in 0 until level.widthTiles) {
            for (row in 0 until Config.VIEW_ROWS) {
                val t = level.tile(col, row)
                assertTrue(t == Tile.EMPTY || t == Tile.SOLID, "col $col row $row is $t")
            }
            assertEquals(Tile.SOLID, level.tile(col, 0), "col $col has ground")
            assertEquals(Tile.SOLID, level.tile(col, 1), "col $col has ground")
            assertEquals(Tile.EMPTY, level.tile(col, 2), "col $col: flat, nothing to run into")
        }
        // Coins and the finish only: no hazard, enemy, boss, pickup or checkpoint.
        assertEquals(setOf(EntityKind.COIN, EntityKind.FINISH, EntityKind.RIDE_GLIDER, EntityKind.RIDE_END), level.entities.map { it.kind }.toSet())
        assertTrue(level.entities.count { it.kind == EntityKind.COIN } >= 50, "coins line the flight")
        assertTrue(level.sections.isEmpty(), "no flood, chase, darkness or water")
        // One glider ride, from the take-off to the landing.
        assertEquals(listOf(RideKind.GLIDER), level.rides.map { it.kind })
    }

    @Test
    fun `the autopilot flies the credits to the finish without a scratch, in about a minute`() {
        val g = Game.stage(Credits.STAGE_ID)
        playOut(g, limit = 60 * 180)
        val r = assertNotNull(g.result, "finished")
        assertEquals(0, r.heartsLost)
        assertEquals(0, r.deaths)
        val seconds = r.ticks / Config.TICKS_PER_SECOND
        assertTrue(seconds in 50..90, "$seconds s")
    }

    @Test
    fun `the credits flight has no power-ups, Iron, practice or feathers`() {
        val g = Game.stage(Credits.STAGE_ID, powerUps = PowerUps(true, 1, 1, 1))
        assertTrue(g.credits && !g.bonus)
        assertEquals(PowerUps.NONE, g.powerUps)
        assertTrue(g.level.entities.none { it.kind in Content.POWER_KINDS }, "no power-up slots")
        assertFailsWith<IllegalArgumentException> { Game.stage(Credits.STAGE_ID, iron = true) }
        assertFailsWith<IllegalArgumentException> { Game.practice(Credits.STAGE_ID) }
        assertFailsWith<IllegalArgumentException> { Game.stage(Credits.STAGE_ID, featherTier = 1) }
        assertTrue(!Game.stage("1-1").credits)
    }

    @Test
    fun `a section per world, in order, each with its world's look, ending at sunrise over the tower`() {
        val level = content.levelFor(stage)
        val starts = Credits.sectionStarts(level)
        assertEquals(worlds.size, starts.size)
        assertEquals(worlds, level.chunkStarts.mapNotNull { Credits.worldOf(it.second) }, "one per world, in order")
        assertTrue(starts.toList() == starts.sorted())
        // The section the bird is in, from where he is: the take-off counts as the first, the landing as the last.
        assertEquals(0, Credits.sectionAt(starts, 0f))
        for (i in starts.indices) {
            assertEquals(i, Credits.sectionAt(starts, starts[i]))
            assertEquals(i, Credits.sectionAt(starts, starts[i] + Config.TILE))
            if (i > 0) assertEquals(i - 1, Credits.sectionAt(starts, starts[i] - 1f))
        }
        assertEquals(starts.size - 1, Credits.sectionAt(starts, level.widthTiles * Config.TILE.toFloat()))

        val sections = Credits.sections(content)
        assertEquals(worlds, sections.map { it.world })
        for (s in sections.dropLast(1)) {
            val first = content.stages.first { it.id.substringBefore('-').toInt() == s.world }
            assertEquals(first.backdrop, s.backdrop, "world ${s.world}")
            assertEquals(first.look, s.look, "world ${s.world}")
        }
        val last = sections.last()
        assertEquals(content.stages.last { it.id.substringBefore('-').toInt() == last.world }.backdrop, last.backdrop, "the tower")
        assertEquals(TimeOfDay.DAWN, last.look.time, "the first sunrise")
    }
}
