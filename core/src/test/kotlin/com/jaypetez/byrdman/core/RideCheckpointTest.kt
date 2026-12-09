package com.jaypetez.byrdman.core

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Rides change what a press does (#204), so a player may fall off one while learning it. That
 * first fall must cost little: every ride starts a short run past the stage's start or its last
 * checkpoint, never after a long leg the player has to play again for each guess at the control.
 */
class RideCheckpointTest {
    private val content = Content.default

    /** Seconds of plain running from the last checkpoint (or the start) to each ride, with where. */
    private fun rideLegs(): List<Pair<String, Float>> =
        (content.stages + content.bonus + listOfNotNull(content.credits)).flatMap { s ->
            val level = content.levelFor(s)
            val flags = level.entities.filter { it.kind == EntityKind.CHECKPOINT }.map { it.x }
            level.rides.map { r ->
                val back = flags.filter { it <= r.from }.maxOrNull() ?: 0f
                val chunk = level.chunkStarts.last { it.first <= r.from }.second
                "${s.id} ${r.kind} ($chunk)" to (r.from - back) / Config.RUN_SPEED / Config.TICKS_PER_SECOND
            }
        }

    @Test
    fun `every ride starts within a few seconds of a checkpoint or the start`() {
        val legs = rideLegs()
        assertTrue(legs.size >= 9, "the stages' rides are all found: $legs")
        val far = legs.filter { it.second > MAX_SECONDS }
        assertTrue(far.isEmpty(), "rides more than $MAX_SECONDS s past their checkpoint: ${far.joinToString { "${it.first} ${"%.1f".format(it.second)} s" }}")
    }

    @Test
    fun `1-3's glider is the first thing after its checkpoint`() {
        val stage = content.stage("1-3")
        val i = stage.chunks.indexOf("glider_cliffs")
        assertTrue(i > 0 && stage.chunks[i - 1] == "checkpoint", "1-3: ${stage.chunks}")
    }

    private companion object {
        /** The longest run to a ride, in seconds at the run's speed. */
        const val MAX_SECONDS = 8f
    }
}
