package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Issue #268 (BH-1203-3): a practice flag dropped on the ground where the run dies by itself
 * before the player could react is a doomed flag, like one in mid-air: every retry would die at
 * once. Quicksand, and its siblings: a chasing wall, a crumbling tile and a rising flood.
 */
class PracticeDoomedFlagTest {
    /** Flat ground whose top row is quicksand from column 4 to 250. */
    private fun sandPractice(): Game {
        val width = 300
        val top = (0 until width).joinToString("") { if (it in 4 until 250) "s" else "#" }
        return Game.custom(Level.fromRows(".".repeat(width - 5) + "F....", top, "#".repeat(width)), practice = true)
    }

    /** Steps a retry with NONE for [delay] ticks, then JUMP; returns the tick it died on (1-based), or -1 if alive after 120. */
    private fun ticksToDeath(session: Practice, delay: Int): Int {
        val g = session.retry()
        for (i in 1..120) {
            g.step(if (i > delay) Input.JUMP else Input.NONE)
            if (session.died(g)) return i
        }
        return -1
    }

    @Test
    fun `a flag cannot be dropped in quicksand that swallows the bird before he can react`() {
        val g = sandPractice().started()
        val session = Practice(g)
        g.until(limit = 300) { player.sink >= Config.QUICKSAND_SINK_TICKS - 2 }
        assertEquals(Phase.RUNNING, g.phase)
        val sink = g.player.sink
        val onGround = g.player.onGround
        val dropped = session.drop(g)
        val none = ticksToDeath(session, delay = Int.MAX_VALUE)
        val jumpAt1 = ticksToDeath(session, delay = 0)
        val jumpAt7 = ticksToDeath(session, delay = 6)
        val doom = if (dropped) " (every retry: no input dies at tick $none, jump on tick 7 dies at tick $jumpAt7, jump on tick 1 -> $jumpAt1)" else ""
        println("BH-1203-3: sink=$sink onGround=$onGround dropped=$dropped none=$none jumpAt1=$jumpAt1 jumpAt7=$jumpAt7")
        assertFalse(dropped, "a flag was accepted at sink $sink/${Config.QUICKSAND_SINK_TICKS}$doom")
        assertEquals(Practice.NoFlag.NOT_SAFE, session.refusal(g))
        assertFalse(session.flagged)
    }

    @Test
    fun `a flag in shallow quicksand, with time to jump out, is still allowed`() {
        val g = sandPractice().started()
        val session = Practice(g)
        g.until(limit = 300) { player.sink in 1..10 }
        assertTrue(g.player.onGround)
        assertTrue(session.drop(g), "shallow sand leaves plenty of time to react")
    }

    @Test
    fun `in quicksand the last flag allowed is at sink 74 and the first refused at sink 75`() {
        // Written out, not derived from the rule's own constants: a wrong REACT_TICKS or a wrong
        // death rule moves this boundary, where a test that re-runs Practice.doomed would follow it.
        assertEquals(90, Config.QUICKSAND_SINK_TICKS)
        assertEquals(15, Practice.REACT_TICKS)
        val g = sandPractice().started()
        val session = Practice(g)
        val allowedAt = sortedMapOf<Int, Boolean>()
        var n = 0
        while (g.phase == Phase.RUNNING && !session.died(g)) {
            if (g.player.onGround && g.player.sink > 0) allowedAt[g.player.sink] = session.canDrop(g)
            g.step(Input.NONE)
            check(n++ < 300) { "never sank" }
        }
        assertEquals(true, allowedAt[74], "sink 74: 16 ticks from being swallowed, a flag is allowed")
        assertEquals(false, allowedAt[75], "sink 75: 15 ticks from being swallowed, a flag is refused")
        assertEquals((1..74).toList(), allowedAt.filterValues { it }.keys.toList(), "every shallower sink allowed")
        assertEquals((75..89).toList(), allowedAt.filterValues { !it }.keys.toList(), "every deeper one refused")
    }

    /** A copy of [g] left with no input dies within [Practice.REACT_TICKS]. */
    private fun diesUntouched(session: Practice, g: Game): Boolean {
        val c = g.copy()
        repeat(Practice.REACT_TICKS) {
            c.step(Input.NONE)
            if (session.died(c)) return true
        }
        return false
    }

    /** What [walk] saw: ground ticks with a flag allowed and refused, and those on a crumbling tile. */
    private data class Walk(val allowed: Int, val refused: Int, val allowedOnCrumble: Int, val refusedOnCrumble: Int)

    /**
     * Plays [level] in practice with no input until the bird dies by itself. Every tick on the
     * ground on the way, a flag is allowed exactly when the run survives [Practice.REACT_TICKS]
     * with no input from there.
     */
    private fun walk(what: String, level: Level): Walk {
        val g = Game.custom(level, practice = true)
        val session = Practice(g)
        g.started()
        var w = Walk(0, 0, 0, 0)
        var n = 0
        while (!session.died(g)) {
            if (g.phase == Phase.RUNNING && g.player.onGround) {
                val doomed = diesUntouched(session, g)
                assertEquals(!doomed, session.canDrop(g), "$what at tick ${g.tick}: allowed exactly when it survives the reaction window")
                if (doomed) assertEquals(Practice.NoFlag.NOT_SAFE, session.refusal(g), what)
                val p = g.player
                val under = g.level.tile(Level.col(p.x + Config.PLAYER_W / 2), Level.row(p.y - 1f))
                val crumble = if (under == Tile.CRUMBLE) 1 else 0
                w = if (doomed) {
                    w.copy(refused = w.refused + 1, refusedOnCrumble = w.refusedOnCrumble + crumble)
                } else {
                    w.copy(allowed = w.allowed + 1, allowedOnCrumble = w.allowedOnCrumble + crumble)
                }
            }
            g.step(Input.NONE)
            check(n++ < 60 * 60) { "$what: never died" }
        }
        assertFalse(session.flagged, what)
        return w
    }

    /** How many ground ticks [walk] refused as not safe. */
    private fun refusedOnTheWay(what: String, level: Level): Int = walk(what, level).refused

    @Test
    fun `a flag right in front of a chasing wall that catches him is refused`() {
        // A wall pins him at column 40 while the chase from column 10 catches up.
        val wall = ".".repeat(40) + "#"
        val refused = refusedOnTheWay("chase", Level.fromRows(wall, wall, wall, wall, wall, wall, ".".repeat(10) + "&" + ".".repeat(29) + "#", "#".repeat(100), "#".repeat(100)))
        assertTrue(refused > 0, "the last moments before the wall catches him are refused")
    }

    @Test
    fun `a flag in a rising flood about to drown him is refused`() {
        // A wall pins him at column 40 while the water from column 10 rises over him.
        val wall = ".".repeat(40) + "#"
        val refused = refusedOnTheWay("flood", Level.fromRows(wall, wall, wall, wall, wall, wall, ".".repeat(10) + "%" + ".".repeat(29) + "#", "#".repeat(100), "#".repeat(100)))
        assertTrue(refused > 0, "the last moments before the water drowns him are refused")
    }

    @Test
    fun `a flag on a crumbling tile is allowed only while the fall leaves time to react`() {
        // A wall on a crumbling bridge pins him on it; the tile under him gives way over the pit.
        // The fall itself outlasts the reaction window (there is time for the air jump), so the
        // rule refuses only what dies inside it: the same rule as every other doom.
        val w = walk("crumble", Level.fromRows("............##", "............##", "............##", "#####~~~~~~~~#", "#####........#"))
        assertTrue(w.allowedOnCrumble > 0, "he stood on a crumbling tile, and flags there were allowed: $w")
        assertEquals(CRUMBLE_ALLOWED, w.allowedOnCrumble, "$w")
        assertEquals(0, w.refused, "the fall outlasts the reaction window, so nothing is refused: $w")
    }

    @Test
    fun `the look-ahead never steps the run itself, so an allowed flag is still an exact copy`() {
        val g = sandPractice().started()
        val session = Practice(g)
        g.until(limit = 300) { player.sink >= 5 }
        val before = g.fingerprint()
        session.canDrop(g)
        session.refusal(g)
        assertEquals(before, g.fingerprint())
    }

    private companion object {
        /** Ground ticks on the crumbling bridge in the crumble level, all allowed (found by running it, 2026-12-03). */
        const val CRUMBLE_ALLOWED = 67
    }
}
