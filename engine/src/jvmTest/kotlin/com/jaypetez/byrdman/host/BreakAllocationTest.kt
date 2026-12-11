package com.jaypetez.byrdman.host

import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * #61 (PR #67 review): a seed that crumbles a breakable block allocates nothing. [TickAllocationTest]
 * skips the ticks that break a block, so this one measures them: the game's broken-tile set is sized
 * to the level when the game is made, and the crumble queue to the biggest block a seed can crumble,
 * so neither grows on a break. This JVM runs C1 only (engine/build.gradle.kts), like the other
 * allocation tests.
 *
 * Two walls of breakable blocks, the second far along (its tiles' keys past what an unsized set holds)
 * and three columns thick (more tiles to look at than an unsized queue holds). A first game warms up
 * (classes, the JIT); a second, new game plays the same and its two breaking ticks must cost 0 bytes.
 */
class BreakAllocationTest {
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    private fun level(): Game {
        val width = 200
        fun row() = StringBuilder(".".repeat(width)).apply {
            setCharAt(15, 'B')
            for (c in 120..122) setCharAt(c, 'B')
        }.toString()
        val rows = Array(6) { row() } + "#".repeat(width) + "#".repeat(width)
        return Game.fromRows(*rows)
    }

    /** Plays the level: a seed thrown at each wall from a few tiles off. Returns each breaking tick's bytes. */
    private fun play(): List<Long> {
        val g = level()
        g.step(Input.JUMP)
        g.step(Input.NONE)
        val breaks = ArrayList<Long>()
        val throwAt = floatArrayOf(10 * Config.TILE, 115 * Config.TILE)
        var next = 0
        var t = 0
        while (t < 3000 && g.player.x < 150 * Config.TILE) {
            val input = if (next < throwAt.size && g.player.x > throwAt[next]) { next++; Input.THROW } else Input.NONE
            val before = threads.currentThreadAllocatedBytes
            g.step(input)
            val cost = threads.currentThreadAllocatedBytes - before
            if (GameEvent.BREAK in g.events) {
                assertTrue(GameEvent.THROW !in g.events, "a break on a throwing tick")
                breaks += cost
            }
            t++
        }
        return breaks
    }

    @Test
    fun `a seed breaking a block allocates nothing - 61`() {
        play()
        val breaks = play()
        assertEquals(2, breaks.size, "both walls broke: $breaks")
        assertEquals(listOf(0L, 0L), breaks, "bytes on each breaking tick")
    }
}
