package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.GROUND_TOP
import com.jaypetez.byrdman.core.TestLevels.flat
import com.jaypetez.byrdman.core.TestLevels.playOut
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** World 7's night city: chimneys and their smoke, neon signs, pigeons and street lamps. */
class NightTest {
    private val t = Config.TILE

    /** Like [flat], with the clock starting at [startTick] (so a timed thing is met at any point of its beat). */
    private fun flatAt(width: Int, startTick: Int, vararg above: String): Game {
        val rows = above.map { it.padEnd(width, '.') } + "#".repeat(width) + "#".repeat(width)
        return Game.custom(Level.fromRows(*rows.toTypedArray()), startTick = startTick)
    }

    // ------------------------------------------------------------------ chimneys and smoke

    @Test
    fun `a chimney is solid brick, it stops a runner and a seed, and a hop clears it`() {
        assertEquals(Tile.CHIMNEY, Tile.of('m'))
        assertTrue(Tile.CHIMNEY.solid && Tile.CHIMNEY.standable)
        // Run into it with no input: pinned against it.
        val g = flat(60, ".".repeat(20) + "m").started()
        g.until(300) { player.blocked }
        assertEquals(20 * t - Config.PLAYER_W, g.player.x, 0.01f)
        // A seed thrown at it stops there.
        val s = flat(60, ".".repeat(20) + "m").started()
        s.step(Input.THROW)
        val seed = s.seedsInFlight.single()
        s.until(200) { seed !in seedsInFlight }
        assertTrue(seed.x < 20 * t + Config.TILE, "stopped at the chimney: ${seed.x}")
        // The autopilot hops it without a hit.
        val hop = Game.fromRows(".".repeat(40) + "F....", ".".repeat(20) + "m" + ".".repeat(24), "#".repeat(45), "#".repeat(45))
        playOut(hop, limit = 60 * 30)
        assertTrue(assertNotNull(hop.result).flawless)
    }

    @Test
    fun `chimney smoke keeps its beat, quiet then wisps then soot, the wisps always warning first`() {
        assertEquals(EntityKind.SMOKE, EntityKind.of('u'))
        val e = flat(40, ".".repeat(20) + "u", ".".repeat(20) + "m").level.entities.single { it.kind == EntityKind.SMOKE }
        val states = (0 until Config.SMOKE_PERIOD * 2).map { Motion.smokeState(e, it) }
        assertEquals(Config.SMOKE_PUFF_TICKS * 2, states.count { it == Motion.Spout.FLAME })
        assertEquals(Config.SMOKE_WARN_TICKS * 2, states.count { it == Motion.Spout.SPUTTER })
        for (i in 1 until states.size) {
            if (states[i] == Motion.Spout.FLAME && states[i - 1] != Motion.Spout.FLAME) {
                assertTrue((1..Config.SMOKE_WARN_TICKS).all { states[i - it] == Motion.Spout.SPUTTER }, "a puff at $i without its wisps")
            }
        }
        // Two chimneys side by side don't puff in lockstep.
        val two = flat(40, ".".repeat(20) + "u" + ".".repeat(8) + "u", ".".repeat(20) + "m" + ".".repeat(8) + "m").level.entities.filter { it.kind == EntityKind.SMOKE }
        assertTrue((0 until Config.SMOKE_PERIOD).any { Motion.smokeState(two[0], it) != Motion.smokeState(two[1], it) })
    }

    @Test
    fun `only the puff hurts, over the chimney, and a held jump over it clears the soot`() {
        // Hop the chimney low (a short press) at every point of the beat: hurt only when the hop
        // passes through the soot while it puffs; a hop in the wisps is safe.
        val i = Config.HAZARD_INSET
        var hurtInPuff = 0
        var safeInWisps = 0
        var jumpedOverPuff = 0
        for (start in 0 until Config.SMOKE_PERIOD step 3) {
            for (held in listOf(3, 28)) {
                val g = flatAt(60, start, ".".repeat(20) + "u", ".".repeat(20) + "m").started()
                val e = g.level.entities.single { it.kind == EntityKind.SMOKE }
                val soot = Box(Motion.smokeX(e) + i, e.y, Config.SMOKE_W - 2 * i, Config.SMOKE_HEIGHT - i)
                g.until { player.x + Config.PLAYER_W > 18 * t }
                var n = 0
                var touchedPuff = false
                var touchedWisps = false
                var overPuff = false
                while (g.player.x < 23 * t && g.phase == Phase.RUNNING) {
                    g.step(if (n++ < held) Input.JUMP else Input.NONE)
                    val state = Motion.smokeState(e, g.tick)
                    val inCloud = g.player.box.overlaps(soot)
                    if (inCloud && state == Motion.Spout.FLAME) touchedPuff = true
                    if (inCloud && state == Motion.Spout.SPUTTER) touchedWisps = true
                    val overColumn = g.player.x + Config.PLAYER_W > soot.x && g.player.x < soot.right
                    if (overColumn && state == Motion.Spout.FLAME && !inCloud) overPuff = true
                }
                assertEquals(touchedPuff, g.heartsLost > 0, "start $start held $held")
                if (touchedPuff) hurtInPuff++
                if (touchedWisps && !touchedPuff) safeInWisps++
                if (held == 28 && overPuff && !touchedPuff) jumpedOverPuff++
            }
        }
        assertTrue(hurtInPuff > 0, "a low hop meets the soot sometimes")
        assertTrue(safeInWisps > 0, "the wisps are harmless")
        assertTrue(jumpedOverPuff > 0, "a held jump clears a puff")
        // The puff reaches SMOKE_HEIGHT over the chimney's top: the autopilot clears it at every arrival.
        for (start in 0 until Config.SMOKE_PERIOD step 9) {
            val g = Game.custom(Level.fromRows(".".repeat(40) + "F....", ".".repeat(20) + "u" + ".".repeat(24), ".".repeat(20) + "m" + ".".repeat(24), "#".repeat(45), "#".repeat(45)), startTick = start)
            playOut(g, limit = 60 * 30)
            assertTrue(assertNotNull(g.result).flawless, "arriving at beat $start")
        }
    }

    // ------------------------------------------------------------------ neon signs

    @Test
    fun `a neon sign drifts round an oval, one sign per run of n, and carries whoever stands on it`() {
        assertEquals(EntityKind.NEON, EntityKind.of('t'))
        assertTrue(EntityKind.NEON.platform && EntityKind.NEON in EntityKind.merging)
        val level = Level.fromRows(".".repeat(40), ".".repeat(20) + "ttt", "#".repeat(40), "#".repeat(40))
        val e = level.entities.single { it.kind == EntityKind.NEON }
        assertEquals(3, e.tiles)
        val boxes = (0 until Config.NEON_PERIOD).map { Motion.platformBox(e, it) }
        assertEquals(e.x + Config.NEON_RANGE_X, boxes.maxOf { it.x }, 0.5f)
        assertEquals(e.x - Config.NEON_RANGE_X, boxes.minOf { it.x }, 0.5f)
        val top = e.y + t
        assertEquals(top + Config.NEON_RANGE_Y, boxes.maxOf { it.top }, 0.5f)
        assertEquals(top - Config.NEON_RANGE_Y, boxes.minOf { it.top }, 0.5f)
        // An oval, not a line: highest in the middle of its swing, at its middle height at the ends.
        val right = boxes.maxBy { it.x }
        assertEquals(top, right.top, 1f)
        val high = boxes.maxBy { it.top }
        assertEquals(e.x, high.x, 1f)
        // Smooth: no jump of more than a unit and a half a tick.
        for (k in 1 until boxes.size) assertTrue(abs(boxes[k].x - boxes[k - 1].x) < 1.5f && abs(boxes[k].top - boxes[k - 1].top) < 1.5f)
        // Standing on it, the bird goes round with it.
        val g = Game.fromRows(".".repeat(60), ".".repeat(60), ".".repeat(20) + "tttt" + ".".repeat(36), "##########" + ".".repeat(50), "##########" + ".".repeat(50)).started()
        val sign = g.level.entities.single { it.kind == EntityKind.NEON }
        var rode = 0
        val bot = Autopilot()
        repeat(400) {
            g.step(bot.decide(g))
            if (g.player.platform == sign.id && g.player.onGround) {
                rode++
                assertEquals(Motion.platformBox(sign, g.tick).top, g.player.y, 0.01f)
            }
        }
        assertTrue(rode > 5, "rode the sign ($rode ticks)")
    }

    @Test
    fun `a wide gap is crossed on a neon sign at every arrival, and can't be jumped without it`() {
        val c = Content.default
        for (start in 0 until Config.NEON_PERIOD step 8) {
            val g = Game.custom(Level.of(listOf("start", "neon_intro", "finish").map(c::chunk)), startTick = start)
            var rode = false
            val bot = Autopilot()
            var n = 0
            while (g.phase != Phase.FINISHED && n++ < 60 * 30) {
                g.step(bot.decide(g))
                if (g.player.platform >= 0) rode = true
            }
            assertTrue(assertNotNull(g.result, "arriving at $start").flawless)
            assertTrue(rode, "rode the sign arriving at $start")
        }
    }

    /** [chunk]'s level text (top row first), with [cell] deciding each character from the original one. */
    private fun rewrite(chunk: Chunk, cell: (c: Int, r: Int, ch: Char) -> Char): Chunk {
        fun ch(c: Int, r: Int) = chunk.entities.firstOrNull { it.row == r && c in it.col until it.col + it.tiles }?.kind?.ch ?: chunk.tile(c, r).ch
        val rows = (Config.VIEW_ROWS - 1 downTo 0).map { r -> String(CharArray(chunk.width) { c -> cell(c, r, ch(c, r)) }) }
        return Chunk.parse(chunk.name, chunk.difficulty, emptySet(), rows)
    }

    /**
     * Can the bird cross the gap in [level] from [from] to [to] (columns, both in the gap) with no
     * sign, by the longest jump and double jump there are? Every takeoff, from well before its lip to
     * the last coyote tick after it, and every moment for the double jump, held to the full.
     */
    private fun jumpable(level: () -> Game, from: Int, to: Int): String? {
        val lip = from * t
        val base = level().started()
        base.until(600) { player.x + Config.PLAYER_W >= lip - 3 * t }
        var takeoff = 0
        while (true) {
            val g0 = base.copy()
            repeat(takeoff) { g0.step(Input.NONE) }
            if (g0.player.x > lip + Config.COYOTE_TICKS * Config.RUN_SPEED + t || g0.phase != Phase.RUNNING) return null
            for (second in 2..60) {
                val g = g0.copy()
                repeat(second - 1) { g.step(Input.JUMP) }
                g.step(Input.NONE)
                repeat(40) { g.step(Input.JUMP) }
                var n = 0
                while (g.phase == Phase.RUNNING && n++ < 200) {
                    if (g.player.onGround && g.player.x > (to + 1) * t - Config.PLAYER_W) return "takeoff +$takeoff, double jump at $second: landed at ${g.player.x}"
                    g.step(Input.NONE)
                }
            }
            takeoff++
        }
    }

    @Test
    fun `no neon sign's gap can be jumped without riding the sign, however the jumps are timed`() {
        val c = Content.default
        val signed = c.chunks.values.filter { ch -> ch.entities.any { it.kind == EntityKind.NEON } }
        assertTrue(signed.map { it.name }.containsAll(listOf("neon_intro", "neon_gap", "neon_hop", "bc_neon")), signed.map { it.name }.toString())
        var gaps = 0
        for (chunk in signed) {
            // The gaps under the signs, as column ranges (open in the ground's bottom row).
            val open = (0 until chunk.width).filter { !chunk.tile(it, 0).solid }
            val ranges = open.fold(mutableListOf<IntRange>()) { acc, col ->
                if (acc.isNotEmpty() && acc.last().last == col - 1) acc[acc.size - 1] = acc.last().first..col else acc += col..col
                acc
            }
            for (gap in ranges) {
                assertTrue(chunk.entities.any { it.kind == EntityKind.NEON && it.col in gap }, "${chunk.name}: a sign over $gap")
                // The chunk with no signs, and every other gap filled in, so only this one is in the way.
                val bare = rewrite(chunk) { col, r, ch ->
                    when {
                        ch == EntityKind.NEON.ch -> '.'
                        r < 2 && col !in gap && ranges.any { col in it } -> '#'
                        else -> ch
                    }
                }
                val startW = c.chunk("start").width
                val result = jumpable({ Game.custom(Level.of(listOf(c.chunk("start"), bare, c.chunk("finish")))) }, startW + gap.first, startW + gap.last)
                assertEquals(null, result, "${chunk.name}: the gap at $gap is jumped without its sign")
                gaps++
            }
        }
        assertEquals(6, gaps) // 5 in the night stages, 1 in the 7-B bonus stage
        // The check has teeth: a gap the same as the old 9-tile ones is jumped.
        val old = Chunk.parse("old", 1, emptySet(), listOf("......................", "######.........#######", "######.........#######"))
        val startW = c.chunk("start").width
        assertTrue(jumpable({ Game.custom(Level.of(listOf(c.chunk("start"), old, c.chunk("finish")))) }, startW + 6, startW + 14) != null)
    }

    // ------------------------------------------------------------------ pigeons

    @Test
    fun `a pigeon struts on the roof, flaps, flutters up over your head, hangs there and glides down`() {
        assertEquals(EntityKind.PIGEON, EntityKind.of('p'))
        assertTrue(EntityKind.PIGEON.enemy && EntityKind.PIGEON.defeatable)
        val g = flat(60, ".".repeat(30) + "p").started()
        val e = g.level.entities.single { it.kind == EntityKind.PIGEON }
        val lifts = (0 until Config.PIGEON_PERIOD).map { Motion.pigeonLift(e, it) }
        assertEquals(0f, lifts.min())
        assertEquals(Config.PIGEON_RISE, lifts.max())
        assertEquals(Config.PIGEON_AIR_TICKS, lifts.count { it == Config.PIGEON_RISE })
        assertEquals(Config.PIGEON_PERIOD - Config.PIGEON_UP_TICKS - Config.PIGEON_AIR_TICKS - Config.PIGEON_DOWN_TICKS, lifts.count { it == 0f })
        // In the air it is over a standing head; on the roof it is low enough to hop.
        assertTrue(e.y + Config.PIGEON_RISE + Config.HAZARD_INSET > GROUND_TOP + Config.PLAYER_H)
        assertTrue(Config.PIGEON_H < Config.PLAYER_H / 2 + 3f)
        // Every take-off comes straight after the flapping tell, a whole tell long.
        for (k in 1 until Config.PIGEON_PERIOD * 2) {
            if (Motion.pigeonLift(e, k) > 0f && Motion.pigeonLift(e, k - 1) == 0f) {
                assertTrue((1..Config.PIGEON_TELL_TICKS).all { Motion.pigeonFlapping(e, k - it) && Motion.pigeonLift(e, k - it) == 0f }, "a take-off at $k without its tell")
            }
            if (Motion.pigeonFlapping(e, k)) assertEquals(0f, Motion.pigeonLift(e, k))
        }
        // It struts both ways, and its box in the game is the motion's.
        assertTrue(Motion.pigeonFacing(e, 0) != Motion.pigeonFacing(e, Config.PIGEON_STRUT_PERIOD / 2))
        repeat(200) {
            g.step(Input.NONE)
            if (g.phase == Phase.RUNNING) assertEquals(Motion.enemyBox(e, g.tick, null), g.enemyBox(e))
        }
    }

    @Test
    fun `a runner who does nothing meets a pigeon on the roof, not one in the air, and a seed defeats it`() {
        var hitOnRoof = 0
        var passedUnder = 0
        for (start in 0 until Config.PIGEON_PERIOD step 4) {
            val g = flatAt(60, start, ".".repeat(30) + "p").started()
            val e = g.level.entities.single { it.kind == EntityKind.PIGEON }
            var under = false
            while (g.player.x < 34 * t && g.phase == Phase.RUNNING) {
                g.step(Input.NONE)
                val b = Motion.enemyBox(e, g.tick, null)
                if (b.x < g.player.box.right && b.right > g.player.x && Motion.pigeonLift(e, g.tick) == Config.PIGEON_RISE) under = true
            }
            if (g.heartsLost > 0) hitOnRoof++ else if (under) passedUnder++
        }
        assertTrue(hitOnRoof > 0, "some arrivals meet it on the roof")
        assertTrue(passedUnder > 0, "some run under it in the air")
        // A seed thrown standing hits it on the roof.
        var defeated = false
        for (start in 0 until Config.PIGEON_PERIOD step 10) {
            val g = flatAt(60, start, ".".repeat(30) + "p").started()
            val e = g.level.entities.single { it.kind == EntityKind.PIGEON }
            while (g.player.x < 26 * t && !g.isDefeated(e)) g.step(if (g.player.x > 20 * t) Input.THROW else Input.NONE)
            if (g.isDefeated(e)) {
                defeated = true
                assertEquals(1, g.enemiesDefeated)
            }
        }
        assertTrue(defeated, "a seed defeats it")
    }

    // ------------------------------------------------------------------ street lamps

    @Test
    fun `a street lamp is no part of the game, lit or dark`() {
        assertEquals(EntityKind.LAMP, EntityKind.of('i'))
        val k = EntityKind.LAMP
        assertFalse(k.enemy || k.pickup || k.platform || k.boss || k.marker)
        val lamps = Game.fromRows("..D......i.......i.......i......", "################################", "################################").started()
        val none = Game.fromRows("................................", "################################", "################################").started()
        repeat(150) { lamps.step(Input.NONE); none.step(Input.NONE) }
        assertEquals(none.player.toString(), lamps.player.toString())
        assertEquals(none.phase, lamps.phase)
    }

    // ------------------------------------------------------------------ determinism

    /** One level with every night thing in it, the dark included; you die in it with no input. */
    private fun nightLevel(): Game {
        val c = Content.default
        return Game.custom(Level.of(listOf("start", "chimney_row", "pigeon_roof", "neon_gap", "dark_roofs", "dark_chimneys", "lamps_out", "finish").map(c::chunk)))
    }

    @Test
    fun `the night city replays exactly, and a copy plays out like the original, through a death and a respawn`() {
        val r = Random(26)
        var held = false
        val inputs = List(4000) { i ->
            if (r.nextInt(9) == 0) held = !held
            if (i in 40..300) Input.NONE else Input(held, slide = r.nextInt(50) == 0, throwSeed = r.nextInt(40) == 0)
        }
        val rec = Recorder(nightLevel())
        var copy: Game? = null
        var copyAt = -1
        inputs.forEachIndexed { i, input ->
            rec.step(input)
            val g = rec.game
            // After a death, with a sign moving and a pigeon in the air: a copy there.
            val flying = g.level.entities.any { it.kind == EntityKind.PIGEON && Motion.pigeonLift(it, g.tick) > 0f }
            if (copy == null && g.deaths >= 1 && g.phase == Phase.RUNNING && flying) {
                copy = g.copy()
                copyAt = i
                assertEquals(g.fingerprint(), copy!!.fingerprint())
            }
        }
        assertTrue(rec.game.deaths >= 1)
        val c = assertNotNull(copy)
        inputs.drop(copyAt + 1).forEach(c::step)
        assertEquals(rec.game.fingerprint(), c.fingerprint(), "copy diverged")
        assertEquals(rec.game.fingerprint(), Replay.decode(rec.replay().encode()).playOn(nightLevel()).fingerprint(), "replay diverged")
    }

    @Test
    fun `a copy riding a neon sign after the dark plays out exactly, and the night adds nothing to the fingerprint`() {
        val g = Game.custom(Level.of(listOf("start", "dark_roofs", "dark_chimneys", "lamps_out", "neon_gap", "finish").map(Content.default::chunk))).started()
        val bot = Autopilot()
        var n = 0
        while (n++ < 60 * 60 && g.player.platform < 0) g.step(bot.decide(g))
        assertTrue(g.player.platform >= 0, "on a sign")
        val c = g.copy()
        assertEquals(g.fingerprint(), c.fingerprint())
        // Nothing new is written: signs, pigeons and smoke are all on the run's clock.
        for (word in listOf("neon", "pigeon", "smoke", "lamp", "rolls=", "flood=", "chase=")) assertFalse(word in g.fingerprint(), word)
        repeat(900) { val i = bot.decide(g); g.step(i); c.step(i) }
        assertEquals(g.fingerprint(), c.fingerprint())
        assertEquals(Phase.FINISHED, g.phase)
    }
}
