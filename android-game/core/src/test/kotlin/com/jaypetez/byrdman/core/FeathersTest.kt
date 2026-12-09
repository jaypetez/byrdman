package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Batch 27: hidden feathers in three tiers. */
class FeathersTest {
    private val content = Content.default

    /** Flat ground [width] tiles long under [above] (top first), as a level. */
    private fun level(width: Int, vararg above: String): Level {
        val pad = above.map { it.padEnd(width, '.') }
        return Level.fromRows(*(pad + "#".repeat(width) + "#".repeat(width)).toTypedArray())
    }

    // ------------------------------------------------------------------ level text

    @Test
    fun `feathers are written 5, 6 and 7 and stay out of the entities`() {
        val with = level(40, "....5...6...7....", ".....o..........F")
        val without = level(40, ".................", ".....o..........F")
        assertEquals(EntityKind.FEATHER_1, EntityKind.of('5'))
        assertEquals(listOf(1, 2, 3), listOf('5', '6', '7').map { EntityKind.of(it)!!.featherTier })
        assertEquals(3, with.feathers.size)
        assertEquals(listOf(1, 2, 3), with.feathers.map { it.tier })
        assertEquals(4 * Config.TILE, with.feathersOf(1).single().x)
        assertEquals(3 * Config.TILE, with.feathersOf(1).single().y)
        // Not entities: every entity keeps the id it had without them, and the cells stay empty.
        assertEquals(without.entities.map { "${it.id}:${it.kind}@${it.x}" }, with.entities.map { "${it.id}:${it.kind}@${it.x}" })
        assertEquals(Tile.EMPTY, with.tile(4, 3))
    }

    @Test
    fun `feathers txt parses, formats back the same and rejects junk`() {
        val text = "=== 1-1\n1: 3,4 9,5\n2: 12,7\n3:\n"
        val spots = Feathers.parse(text)
        assertEquals(listOf(Feathers.Spot(1, 3, 4), Feathers.Spot(1, 9, 5), Feathers.Spot(2, 12, 7)), spots.getValue("1-1"))
        assertEquals(spots, Feathers.parse(Feathers.format(spots)))
        assertFailsWith<IllegalArgumentException> { Feathers.parse("1: 3,4\n") }
        assertFailsWith<IllegalArgumentException> { Feathers.parse("=== 1-1\n4: 3,4\n") }
        assertFailsWith<IllegalArgumentException> { Feathers.parse("=== 1-1\n1: 3;4\n") }
        assertFailsWith<IllegalArgumentException> { Feathers.parse("=== 1-1\n1: 3,99\n") }
        assertFailsWith<IllegalArgumentException> { Feathers.parse("=== 1-1\n=== 1-1\n") }
        assertFailsWith<IllegalArgumentException> { Content.parse("=== a\n###\n", "=== 1-1 x\na\n", "=== 9-9\n1: 1,1\n") }
    }

    // ------------------------------------------------------------------ the rules

    @Test
    fun `a run picks up only the tier it looks for, once each, and keeps them through a death`() {
        // Tier 1 feathers in the bird's path (row 2) in columns 8 and 30, tier 2 in column 9; a pit at 14-16.
        val ground = "#".repeat(14) + "..." + "#".repeat(33)
        val lvl = Level.fromRows("........56....................5.........F.......", ground, ground)
        val g = Game.custom(lvl, featherTier = 1).started()
        assertEquals(2, g.feathers.size)
        g.until { GameEvent.FEATHER in events }
        assertEquals(0b01, g.feathersTaken)
        assertEquals(1, g.spots.count { it.event == GameEvent.FEATHER })
        // Runs into the pit: the respawn (back at the start) keeps the feather, and passing it again does nothing.
        g.until(600) { phase == Phase.RESPAWNING }
        g.until(600) { phase == Phase.RUNNING }
        assertEquals(0b01, g.feathersTaken)
        val bot = Autopilot()
        var again = 0
        var n = 0
        while (n++ < 3000 && g.phase != Phase.FINISHED) {
            g.step(bot.decide(g))
            if (GameEvent.FEATHER in g.events) again++
        }
        assertEquals(1, again, "only the second feather")
        val r = g.result!!
        assertEquals(1, r.featherTier)
        assertEquals(0b11, r.feathers)
        assertEquals(2, r.totalFeathers)
        assertTrue(r.featherTierComplete)
        // No tier: the same run finds nothing.
        val none = Game.custom(lvl).started()
        val bot2 = Autopilot()
        n = 0
        while (n++ < 3000 && none.phase != Phase.FINISHED) none.step(bot2.decide(none))
        assertEquals(0, none.feathersTaken)
        assertEquals(0, none.result!!.featherTier)
        assertTrue(none.feathers.isEmpty())
    }

    @Test
    fun `a feather already found does nothing, and counts toward the tier`() {
        val lvl = level(40, "....5....5...............F")
        val g = Game.custom(lvl, featherTier = 1, feathersHad = 0b01).started()
        var events = 0
        g.until(2000) { events += this.events.count { it == GameEvent.FEATHER }; phase == Phase.FINISHED }
        assertEquals(1, events, "only the new one")
        assertEquals(0b10, g.feathersTaken)
        assertTrue(g.featherFound(0) && g.featherFound(1))
        assertTrue(g.result!!.featherTierComplete)
        assertEquals(0b01, g.result!!.feathersHad)
    }

    @Test
    fun `feathers are for plain stage runs only`() {
        val lvl = level(40, "....5")
        assertFailsWith<IllegalArgumentException> { Game.custom(lvl, featherTier = 1, iron = true) }
        assertFailsWith<IllegalArgumentException> { Game.custom(lvl, featherTier = 1, practice = true) }
        assertFailsWith<IllegalArgumentException> { Game.custom(lvl, featherTier = 1, zen = true) }
        assertFailsWith<IllegalArgumentException> { Game.custom(lvl, featherTier = 4) }
        assertFailsWith<IllegalArgumentException> { Game.custom(lvl, feathersHad = 1) }
    }

    @Test
    fun `copy keeps the feathers found, and the fingerprint has them only on a feather run`() {
        val lvl = level(60, "....5.....5................F")
        val g = Game.custom(lvl, featherTier = 1, feathersHad = 0b10).started()
        g.until { feathersTaken != 0 }
        val c = g.copy()
        assertEquals(g.fingerprint(), c.fingerprint())
        assertEquals(g.feathersTaken, c.feathersTaken)
        repeat(300) { g.step(Input.NONE); c.step(Input.NONE) }
        assertEquals(g.fingerprint(), c.fingerprint())
        assertTrue(" feathers=1:1/2" in g.fingerprint(), g.fingerprint())
        // Without a tier, feathers in the level text change no fingerprint at all.
        val plain = Game.custom(level(60, "...........................F")).started()
        val withText = Game.custom(lvl).started()
        repeat(500) { plain.step(Input.NONE); withText.step(Input.NONE) }
        assertEquals(plain.fingerprint(), withText.fingerprint())
        assertFalse("feathers" in plain.fingerprint())
        assertFalse("feathers" in plain.result.toString())
    }

    @Test
    fun `a stage run looks for a tier only when asked, and its replay (a ghost) plays the same`() {
        val bot = Autopilot()
        val rec = Recorder(Game.stage("1-1", featherTier = 2, feathersHad = 0b00101))
        while (rec.game.phase != Phase.FINISHED) rec.step(bot.decide(rec.game))
        val played = rec.replay().play()
        assertEquals(rec.game.result!!.score, played.result!!.score)
        assertEquals(rec.game.result!!.ticks, played.result!!.ticks)
        assertEquals(0, played.featherTier)
        assertNotEquals(rec.game.fingerprint(), played.fingerprint())
        assertEquals(5, Game.stage("1-1", featherTier = 3).feathers.size)
        assertTrue(Game.stage("1-1").feathers.isEmpty())
    }

    // ------------------------------------------------------------------ the content

    private val worldStages get() = content.stages.filter { Feathers.hasFeathers(it.id) }

    @Test
    fun `every stage of all 10 worlds hides 5 feathers in each of 3 tiers, and Training none`() {
        assertEquals((1..10).toSet(), worldStages.map { it.id.substringBefore('-').toInt() }.toSet())
        assertEquals(50, worldStages.size)
        for (s in worldStages) {
            val level = content.levelFor(s)
            for (t in 1..Feathers.TIERS) assertEquals(Feathers.PER_TIER, level.feathersOf(t).size, "${s.id} tier $t")
        }
        for (s in content.stages.filter { !Feathers.hasFeathers(it.id) }) assertTrue(content.levelFor(s).feathers.isEmpty(), s.id)
        assertEquals(worldStages.map { it.id }.toSet(), content.feathers.keys)
        // The chunk text has none: shared chunks would put them in other stages, Endless and the daily.
        assertTrue(content.chunks.values.none { c -> c.entities.any { it.kind.featherTier > 0 } })
    }

    @Test
    fun `every feather sits in open air, in its own cell, away from everything else`() {
        val bad = ArrayList<String>()
        for (s in worldStages) {
            val level = content.levelFor(s)
            val cells = HashSet<Pair<Int, Int>>()
            val taken = level.entities.map { Level.col(it.x) to Level.row(it.y) }.toSet()
            val finish = level.entities.first { it.kind == EntityKind.FINISH }.x
            for (f in level.feathers) {
                val cell = f.col to f.row
                if (!cells.add(cell)) bad += "${s.id}: two feathers in $cell"
                if (level.tile(f.col, f.row) != Tile.EMPTY) bad += "${s.id}: $f is inside ${level.tile(f.col, f.row)}"
                if (cell in taken) bad += "${s.id}: $f shares its cell with an entity"
                if (f.x >= finish) bad += "${s.id}: $f is past the finish"
                TestLevels.rideOrLandingAt(level, f.col)?.let { bad += "${s.id}: $f is in a ride or its landing (${it.kind} ${Level.col(it.from)}..${Level.col(it.to)})" }
            }
        }
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    @Test
    fun `the tiers are on different routes, each higher and none on the plain run`() {
        val bad = ArrayList<String>()
        for (s in worldStages) {
            val level = content.levelFor(s)
            // The plain run (no hunting) never touches a feather: each one takes a move made for it.
            val g = Game.stage(s.id)
            val bot = Autopilot()
            val boxes = level.feathers
            val touched = HashSet<Feather>()
            var n = 0
            while (n++ < 60 * 240 && g.phase != Phase.FINISHED) {
                g.step(bot.decide(g))
                for (f in boxes) if (g.player.box.overlaps(f.box)) touched += f
            }
            if (touched.isNotEmpty()) bad += "${s.id}: the plain run passes through $touched"
            val mean = (1..Feathers.TIERS).map { t -> level.feathersOf(t).map { it.row }.average() }
            if (!(mean[0] < mean[1] && mean[1] < mean[2])) bad += "${s.id}: tier heights $mean"
            // Different spots: no feather of one tier within a column of another tier's.
            for (a in level.feathers) for (b in level.feathers) {
                if (a.tier < b.tier && kotlin.math.abs(a.col - b.col) <= 1 && kotlin.math.abs(a.row - b.row) <= 2) bad += "${s.id}: $a and $b"
            }
        }
        assertTrue(bad.isEmpty(), bad.joinToString("\n"))
    }

    @Test
    fun `the feather-hunting autopilot reaches every feather of every tier on every stage of all 10 worlds`() = hunts(PowerUps.NONE)

    @Test
    fun `and with power-ups on as players have them - level 0 (new), 1, 2 and 3 (fully upgraded) - it still reaches every one`() {
        for (level in 0..3) hunts(PowerUps(on = true, magnet = level, mega = level, rocket = level))
    }

    private fun hunts(powerUps: PowerUps) {
        val runs = worldStages.flatMap { s -> (1..Feathers.TIERS).map { s to it } }
        assertEquals(150, runs.size)
        val failures = runs.parallelStream().map { (s, tier) ->
            val g = Game.stage(s.id, powerUps = powerUps, featherTier = tier)
            val bot = Autopilot(hunt = true)
            var n = 0
            while (n++ < 60 * 240 && g.phase != Phase.FINISHED) g.step(bot.decide(g))
            val r = g.result
            when {
                r == null -> "${s.id} tier $tier: not finished (${g.phase})"
                !r.featherTierComplete -> "${s.id} tier $tier: found ${Feathers.count(r.feathers)} of ${r.totalFeathers}: missed " +
                    g.feathers.filterIndexed { i, _ -> !g.featherFound(i) }
                else -> null
            }
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test
    fun `the hunt plays exactly like the usual autopilot on a run with no feathers`() {
        val a = Game.stage("2-1")
        val b = Game.stage("2-1")
        val plain = Autopilot()
        val hunter = Autopilot(hunt = true)
        repeat(1500) {
            a.step(plain.decide(a))
            b.step(hunter.decide(b))
        }
        assertEquals(a.fingerprint(), b.fingerprint())
    }

    @Test
    fun `feathers never change a stage's play, so target times and ghosts stand`() {
        // The plain autopilot's run is the same with or without a tier to look for (bar the feather bits).
        val a = Game.stage("3-2")
        val b = Game.stage("3-2", featherTier = 1)
        val bot1 = Autopilot()
        val bot2 = Autopilot()
        while (a.phase != Phase.FINISHED) a.step(bot1.decide(a))
        while (b.phase != Phase.FINISHED) b.step(bot2.decide(b))
        assertEquals(a.result!!.ticks, b.result!!.ticks)
        assertEquals(a.result!!.score, b.result!!.score)
        assertEquals(a.result!!.coins, b.result!!.coins)
        assertEquals(a.player.toString(), b.player.toString())
    }
}
