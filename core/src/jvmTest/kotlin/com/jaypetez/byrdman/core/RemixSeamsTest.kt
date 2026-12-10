package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.playOut
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * RemixTest's every-pair seam check, on the JVM only: it plays every ordered pair of remix pieces
 * (about 60,000 runs), minutes on all the JVM's cores. It checks the level content, which is the same
 * on every platform, so iOS (one core, #28) skips it; the golden hashes check the platforms agree.
 */
class RemixSeamsTest {
    private val content = Content.default

    @Test
    fun `every seam joins - every piece can follow every piece, cleanly, with the autopilot`() {
        // Every ordered pair, start + A + B + finish: hazards near an edge, raised exits and drift (wind, ice) carried across the join.
        val pool = content.remixPool.values.flatten()
        val raised = pool.filter { it.tile(it.width - 1, 2).solid }
        assertTrue(raised.isNotEmpty(), "some pieces end on raised ground")
        val failures = pool.flatMap { a -> pool.map { b -> a to b } }.parMap { (a, b) ->
            // Each piece in its own gravity, as a remix lays it (a Moon piece keeps its low gravity, batch 38).
            val level = content.stitched(listOf(content.chunk("start"), a, b, content.chunk("finish")))
            val game = Game.custom(level)
            playOut(game, limit = 60 * 60)
            if (game.result == null || game.result!!.deaths > 0) "${a.name} -> ${b.name}: ${game.phase} deaths=${game.deaths}" else null
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }
}
