package com.jaypetez.byrdman.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The difficulty curve (polish P3, #83-#86): measured as close dodges ([Difficulty]), the worlds
 * climb steadily from the Meadow to the Clockwork Tower, nothing spikes, the later worlds are hard
 * by their own things, and the bosses get harder to the last, the Mecha Crow King. Writes the table to
 * `build/difficulty.txt`.
 */
class DifficultyCurveTest {
    private val stages get() = Difficulty.worldStages
    private fun avg(world: Int) = Difficulty.worldAverage(world)
    private fun close(id: String) = stages.getValue(id).close
    private fun arena(world: Int) = stages.getValue("$world-5").arenaClose

    /** A table of [Difficulty.worldStages], for the PR, `research/DIFFICULTY.md` and tuning (JVM only: `%.1f`). */
    private fun report(): String = buildString {
        appendLine("id\ts\tpresses\tclose\tarena\tfight_s\tby chunk")
        for (m in stages.values.sortedWith(compareBy({ it.id.substringBefore('-').toIntOrNull() ?: 0 }, { it.id }))) {
            appendLine(
                "${m.id}\t${"%.1f".format(m.ticks / 60.0)}\t${m.presses}\t${m.close}\t${m.arenaClose}\t${"%.1f".format(m.fightTicks / 60.0)}\t" +
                    m.byChunk.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                        .joinToString(" ") { "${it.key}x${it.value}" },
            )
        }
        appendLine((1..10).joinToString("  ") { "W$it ${"%.1f".format(avg(it))}" })
    }

    /** The world of stage [id] ("10-2" is World 10, not World 1). */
    private fun worldOf(id: String) = id.substringBefore('-').toInt()

    @Test
    fun `the table is written and every stage is finished by the autopilot`() {
        val text = report()
        File("build/difficulty.txt").writeText(text)
        println(text)
        assertTrue(stages.size == 50, "${stages.keys}")
        assertTrue(stages.values.all { it.finished }, stages.values.filter { !it.finished }.joinToString { it.id })
    }

    @Test
    fun `the audit in research DIFFICULTY md matches the curve as measured`() {
        // CLAUDE.md: research is saved with the decision. Its per-world table's last column is
        // today's curve, so a layout change that moves the curve must update the audit too.
        val doc = File("../docs/research/DIFFICULTY.md")
        assertTrue(doc.isFile, "docs/research/DIFFICULTY.md is missing")
        val rows = doc.readLines().mapNotNull { Regex("""^\| (\d+) [^|]+\|[^|]+\|[^|]+\| ([\d.]+) \|$""").find(it)?.destructured }
            .associate { (w, after) -> w.toInt() to after }
        assertEquals((1..10).toList(), rows.keys.sorted(), "the per-world table: $rows")
        for (w in 1..10) assertEquals("%.1f".format(avg(w)), rows.getValue(w), "World $w in research/DIFFICULTY.md")
    }

    @Test
    fun `the worlds climb steadily, each harder than the one before, World 10 the hardest`() {
        // DESIGN.md: each world averages more than the one before. Strictly, no dip allowed.
        val avgs = (1..10).associateWith { avg(it) }
        for (w in 2..10) assertTrue(avgs.getValue(w) > avgs.getValue(w - 1), "World $w averages ${avgs[w]}, World ${w - 1} ${avgs[w - 1]}: $avgs")
        // The two halves: Worlds 5-7 ask for clearly more than Worlds 2-4.
        assertTrue((5..7).map { avgs.getValue(it) }.average() > (2..4).map { avgs.getValue(it) }.average() + 1, "$avgs")
    }

    @Test
    fun `World 2 is a step up from World 1, not a wall (#83)`() {
        assertTrue(close("2-1") <= close("1-4") + 2, "2-1 has ${close("2-1")} close dodges, 1-4 ${close("1-4")}")
        assertTrue(avg(2) <= 2 * avg(1), "World 2 averages ${avg(2)}, World 1 ${avg(1)}")
    }

    @Test
    fun `no one chunk makes a stage, and World 3 is no peak (#84)`() {
        // #84: no chunk makes more than 3 close dodges in a stage, every use of it added together
        // (boss arenas aside: a fight is measured on its own).
        val spikes = stages.values.flatMap { m -> m.byPiece.filterValues { it > 3 }.map { (chunk, n) -> "${m.id}: ${chunk}x$n" } }
        assertTrue(spikes.isEmpty(), "a chunk asks for more than 3 close dodges in a stage: $spikes")
        assertTrue(avg(3) <= avg(4) + 2, "World 3 averages ${avg(3)}, World 4 ${avg(4)}")
    }

    @Test
    fun `a close dodge is the hazard's chunk's, not the chunk the bird pressed in`() {
        // 1-2's `stairs` then `spikes2`: the hop over the spikes is pressed coming down the stairs,
        // but the spikes are what it dodges. The stairs themselves ask for no timing.
        val text = Content.resource("levels/chunks.txt")
        val content = Content.parse(text, "=== 9-1 probe\nstart flat stairs spikes2 flat\nfinish")
        val m = Difficulty.measure("9-1") { Game.stage("9-1", content) }
        assertTrue(m.close >= 1, "$m")
        assertEquals(mapOf("spikes2" to m.close), m.byChunk, "every close dodge here dodges spikes2's spikes")
    }

    @Test
    fun `every stage from World 2 on asks for some timing, the sky castle and night city included (#85)`() {
        val flat = stages.values.filter { worldOf(it.id) >= 2 && it.close < 2 }.map { "${it.id}: ${it.close}" }
        assertTrue(flat.isEmpty(), "stages with under 2 close dodges: $flat")
        for (w in 6..10) assertTrue(avg(w) >= 1.5 * avg(1), "World $w averages ${avg(w)}, World 1 ${avg(1)}")
    }

    @Test
    fun `the sky castle, the night city, the coral reef, the Moon and the Clockwork Tower are hard by their own things, not older worlds' critters (#85, #111, #112, #114)`() {
        // Most of each World 6 and 7 stage's close dodges (its boss fight aside) come from that
        // world's own chunks: lightning, gusts, clouds and ramparts; chimneys, pigeons, neon,
        // roofs and the dark.
        val home = Difficulty.homeWorlds()
        val borrowed = stages.values.filter { worldOf(it.id) >= 6 }.mapNotNull { m ->
            val world = m.id.substringBefore('-').toInt()
            val own = m.byPiece.filterKeys { home[it] == world }.values.sum()
            val all = m.byPiece.values.sum()
            if (2 * own > all) null else "${m.id}: $own of $all from its own chunks (${m.byPiece})"
        }
        assertTrue(borrowed.isEmpty(), borrowed.joinToString("\n"))
        // Forest and snow critter pieces are guests there: each at most once a stage.
        val content = Content.default
        for (s in content.stages.filter { it.id[0] != '0' && worldOf(it.id) >= 6 }) {
            for (guest in listOf("diver_gap", "hawk_pass")) {
                assertTrue(s.chunks.count { it == guest } <= 1, "${s.id} has ${s.chunks.count { it == guest }} $guest")
            }
        }
    }

    @Test
    fun `every boss arena leaves a missed opening or two of spare runway before its gate`() {
        // A fight still on at the gate pins the bird there until it dies stuck, and the boss
        // comes back at full strength. The autopilot's fight is a perfect one; a person who
        // misses an opening waits a whole beat, so every arena keeps 6 s or more to spare.
        val short = (1..10).map { stages.getValue("$it-5") }.filter { it.runwayTicks - it.fightTicks < 6 * 60 }
            .map { "${it.id}: fight ${it.fightTicks} ticks, gate ${it.runwayTicks} ticks away" }
        assertTrue(short.isEmpty(), short.joinToString("\n"))
    }

    @Test
    fun `the boss fights need timing, more from the vulture on, the giant bat more than any before it, the crab and UFO more again, and the Crow King the most (#86, #111, #112, #114)`() {
        val arenas = (1..10).associateWith { arena(it) }
        // The crow (World 1, the gentle one) is the exception: it asks for none.
        for (w in 2..10) assertTrue(arenas.getValue(w) >= 1, "the World $w boss fight has no close dodge: $arenas")
        // #86: every boss arena from 4-5 on has at least as many as the boss before it.
        for (w in 4..10) assertTrue(arenas.getValue(w) >= arenas.getValue(w - 1), "the World $w boss is easier than the one before: $arenas")
        for (w in 1..6) assertTrue(arenas.getValue(7) > arenas.getValue(w), "the giant bat is not the hardest fight: $arenas")
        assertTrue(arenas.getValue(7) >= 3, "$arenas")
        // #111: the giant crab (World 8) is harder than the bat; #112: the giant UFO (World 9) harder than the crab. The Crow King (#114) goes above it.
        for (w in 1..7) assertTrue(arenas.getValue(8) > arenas.getValue(w), "the giant crab is not harder than the World $w boss: $arenas")
        assertTrue(Motion.CRAB.hp > Motion.BAT.hp, "more hits than the bat")
        for (w in 1..8) assertTrue(arenas.getValue(9) > arenas.getValue(w), "the giant UFO is not harder than the World $w boss: $arenas")
        assertTrue(Motion.UFO.hp > Motion.CRAB.hp, "the UFO has more hits than the crab")
        // #114: the Mecha Crow King, the last boss, is the hardest fight in the game, with the most hits of all.
        for (w in 1..9) assertTrue(arenas.getValue(10) > arenas.getValue(w), "the Crow King is not harder than the World $w boss: $arenas")
        assertTrue(Motion.CROW_KING.hp > Motion.UFO.hp, "the Crow King has more hits than the UFO")
        // About 45 to 60 s in all, and no phase much longer than 20 s (the autopilot's fight), each phase
        // asking for timing of its own. 45 s is a hard floor on a deterministic measure: as built the
        // fight is 2742 ticks (45.7 s), so a change that shortens it by about a second trips this on
        // purpose. Re-measure and re-decide the band then; don't just lower it.
        val king = stages.getValue("10-5")
        assertTrue(king.fightTicks in 45 * 60..60 * 60, "the Crow King's fight lasts ${king.fightTicks} ticks")
        val phases = king.phaseTicks
        assertEquals(Motion.CROW_KING.phases.size, phases.size, "his phases: $phases ticks")
        for ((i, len) in phases.withIndex()) assertTrue(len <= 22 * 60, "phase ${i + 1} lasts $len ticks: $phases")
        val starts = listOf(0) + king.phaseAt
        for (i in phases.indices) {
            assertTrue(king.arenaAt.any { it >= starts[i] && it < starts[i] + phases[i] }, "no close dodge in phase ${i + 1}: dodges at ${king.arenaAt}, phases $phases")
        }
        // #86: the crow's fight lasts about 10 s, no longer over in a few.
        assertTrue(stages.getValue("1-5").fightTicks >= 10 * 60, "crow fight ${stages.getValue("1-5").fightTicks} ticks")
    }
}
