package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.GROUND_TOP
import com.jaypetez.byrdman.core.TestLevels.flat
import com.jaypetez.byrdman.core.TestLevels.playOut
import com.jaypetez.byrdman.core.TestLevels.run
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Springs, speed strips, updrafts, crumbling and moving platforms, saws, crushers, maces, rocks. */
class ObstaclesTest {
    private val t = Config.TILE

    companion object {
        /** Stage speed and top Endless speed, each with and without a speed strip. */
        val BOOSTED_SPEEDS = listOf(Config.RUN_SPEED, Config.ENDLESS_MAX_SPEED).flatMap { listOf(it, it * Config.BOOST_FACTOR) }

        /**
         * The speeds a Moon chunk (batch 38) is met at: none is in Endless or the daily, and the Moon has
         * no speed strips, so only a stage's pace, from the tough bird's to the dasher's dash. (At an
         * Endless speed with a strip, 6.7 a tick, a floaty jump carries over 20 tiles.)
         */
        val MOON_SPEEDS = listOf(Config.RUN_SPEED * Config.TOUGH_PACE, Config.RUN_SPEED, Config.RUN_SPEED * Config.DASH_FACTOR)

        /**
         * The speeds to try [chunk] at: [MOON_SPEEDS] for a Moon chunk of [content], and likewise for a
         * Clockwork Tower chunk (batch 39: none is in Endless or the daily, and the tower has no speed
         * strips: its belts are its own, in the chunk); [BOOSTED_SPEEDS] for every other.
         */
        fun speedsFor(content: Content, chunk: Chunk) =
            if (chunk.name in content.lowGravityChunks || chunk.name in towerChunks(content)) MOON_SPEEDS else BOOSTED_SPEEDS

        /** The chunks only World 10's stages and bonus stage use (none is in Endless: `ContentTest` checks). */
        fun towerChunks(content: Content): Set<String> {
            val all = content.stages + content.bonus
            fun world(id: String) = id.substringBefore('-').toIntOrNull() ?: 0
            val tower = all.filter { world(it.id) == 10 }.flatMap { it.chunks }.toSet()
            return tower - all.filter { world(it.id) != 10 }.flatMap { it.chunks }.toSet()
        }
    }

    @Test
    fun `a spring launches you about 7 tiles up and gives the double jump back`() {
        val g = flat(100, "..........S").started()
        g.step(Input.JUMP)
        g.run(3)
        g.step(Input.JUMP) // use the double jump before reaching the spring
        g.until { GameEvent.SPRING in events }
        assertFalse(g.player.airJumpUsed)
        var peak = 0f
        g.until { peak = maxOf(peak, player.y - GROUND_TOP); player.onGround }
        assertTrue(peak in 120f..140f, "spring peak $peak")
    }

    @Test
    fun `a speed strip speeds you up for a while`() {
        val g = flat(200, "....>>").started()
        g.until { GameEvent.BOOST in events }
        val x0 = g.player.x
        g.run(10)
        assertEquals(10 * Config.RUN_SPEED * Config.BOOST_FACTOR, g.player.x - x0, 0.01f)
        g.run(Config.BOOST_TICKS + 20) // the boost restarts while you're still on the strip
        val x1 = g.player.x
        g.run(10)
        assertEquals(10 * Config.RUN_SPEED, g.player.x - x1, 0.01f)
    }

    @Test
    fun `an updraft lifts you without jumping`() {
        val g = flat(100, *Array(8) { "......wwww" }).started()
        var peak = 0f
        g.until { peak = maxOf(peak, player.y - GROUND_TOP); player.x > 12 * t }
        assertTrue(peak > 3 * t, "lifted $peak")
    }

    @Test
    fun `a respawn puts crumbled bridges back`() {
        // A crumble bridge, then a pit to die in right after it.
        val g = Game.fromRows("######~~~~~~~~######" + ".".repeat(6) + "#".repeat(40),
            "######........######" + ".".repeat(6) + "#".repeat(40)).started()
        g.until { phase == Phase.RESPAWNING }
        assertTrue((6..13).any { g.tileAt(it, 1) == Tile.EMPTY }, "the bridge crumbled behind the runner")
        g.until { phase == Phase.RUNNING }
        for (c in 6..13) assertEquals(Tile.CRUMBLE, g.tileAt(c, 1), "col $c is back")
        g.until { player.x > 15 * t || phase != Phase.RUNNING }
        assertEquals(1, g.deaths, "crossed the bridge again without falling")
    }

    @Test
    fun `crumbling platforms fall soon after you stand on them and grow back`() {
        // A wall on a crumbling bridge pins you on it, so the tile under you crumbles.
        val g = Game.fromRows(
            "............##", "............##", "............##",
            "#####~~~~~~~~#", "#####........#",
        ).started()
        g.until { GameEvent.CRUMBLE in events }
        g.until { player.blocked }
        val col = Level.col(g.player.x + 1f)
        g.until(Config.CRUMBLE_TICKS + 10) { tileAt(col, 1) == Tile.EMPTY }
        g.until { !player.onGround }
        g.until { phase == Phase.RESPAWNING }
        assertEquals(DeathCause.FELL, g.deathCause)
        g.until(2000) { tileAt(col, 1) == Tile.CRUMBLE }
    }

    @Test
    fun `a crumbled platform grows back on its own after the regrow time with no respawn`() {
        // Run over a crumble bridge and on: the tiles behind fall, then come back by the clock alone.
        val g = Game.fromRows("####~~~~~~~~~~####" + "#".repeat(200), "####..........####" + "#".repeat(200)).started()
        g.until { (4..13).any { tileAt(it, 1) == Tile.EMPTY } }
        val col = (4..13).first { g.tileAt(it, 1) == Tile.EMPTY }
        assertEquals(1f, g.crumbleProgress(col, 1), "gone")
        val goneAt = g.tick
        g.until(Config.CRUMBLE_REGROW_TICKS + 5) { tileAt(col, 1) == Tile.CRUMBLE }
        assertTrue(g.tick - goneAt >= Config.CRUMBLE_REGROW_TICKS - 1, "stayed gone ${g.tick - goneAt} ticks")
        assertEquals(0f, g.crumbleProgress(col, 1), "grown back whole, not shaking")
        assertEquals(0, g.deaths)
        assertEquals(Phase.RUNNING, g.phase, "grew back by the clock, not by a respawn")
    }

    @Test
    fun `running across a crumbling bridge is safe`() {
        val g = Game.fromRows("####~~~~~~~~~~####" + "#".repeat(40), "####..........####" + "#".repeat(40)).started()
        g.until { player.x > 20 * t }
        assertEquals(Phase.RUNNING, g.phase)
    }

    @Test
    fun `a moving platform carries you`() {
        val g = Game.fromRows(
            "......................",
            "####....MMMMMM......####" + "#".repeat(40),
            "####................####" + "#".repeat(40),
        ).started()
        g.until { player.x > 3 * t }
        g.run(14, Input.JUMP)
        g.until { player.platform >= 0 }
        val e = g.level.entities[g.player.platform]
        assertEquals(EntityKind.MOVER_H, e.kind)
        repeat(5) {
            val box = Motion.platformBox(e, g.tick)
            assertEquals(box.top, g.player.y, 0.01f)
            // Sideways, you move with the platform as well as running.
            val x0 = g.player.x
            val dx = Motion.platformBox(e, g.tick + 1).x - box.x
            g.step(Input.NONE)
            if (g.player.platform == e.id) assertEquals(Config.RUN_SPEED + dx, g.player.x - x0, 0.01f)
        }
    }

    @Test
    fun `a sinking platform keeps you on it every tick`() {
        // Find a start where the platform is sinking under you, then check you never float above it.
        val rows = arrayOf("..............", "####..UUUUUUUUUUUUUUUUUUUUUU..", "####..........................")
        var checked = 0
        for (start in 0 until Config.MOVER_PERIOD step 10) {
            val g = Game.custom(Level.fromRows(*rows), startTick = start).started()
            g.until { player.platform >= 0 || player.x > 30 * t }
            val e = g.level.entities.firstOrNull { it.id == g.player.platform } ?: continue
            repeat(20) {
                g.step(Input.NONE)
                if (g.player.platform == e.id) {
                    assertEquals(Motion.platformBox(e, g.tick).top, g.player.y, 0.01f, "start $start")
                    checked++
                }
            }
        }
        assertTrue(checked > 100, "checked $checked ticks on the platform")
    }

    @Test
    fun `a platform never carries you into a wall`() {
        for (start in 0 until Config.MOVER_PERIOD step 5) {
            val g = Game.custom(Level.fromRows("..........#", "..........#", "####MMMMMM.", "####......."), startTick = start).started()
            repeat(300) {
                g.step(Input.NONE)
                if (g.phase == Phase.RUNNING) {
                    val b = g.player.box
                    assertFalse(b.right > 10 * t + 0.01f && b.x < 11 * t && b.y < 4 * t && b.top > 2 * t, "start $start: inside the wall at x=${b.x}")
                }
            }
        }
    }

    @Test
    fun `a rising platform never pushes you into a ceiling`() {
        val rows = arrayOf("....######################", "..........................", "..........................",
            "####UUUUUUUUUUUUUUUUUUUUUU", "####......................", "####......................")
        for (start in 0 until Config.MOVER_PERIOD step 6) {
            val g = Game.custom(Level.fromRows(*rows), startTick = start).started()
            repeat(200) {
                g.step(Input.NONE)
                assertTrue(g.player.box.top <= 5 * t + 0.01f || g.phase != Phase.RUNNING, "start $start: head ${g.player.box.top} in the ceiling")
            }
        }
    }

    @Test
    fun `a platform wider than the look-up window still holds you all the way`() {
        val g = Game.fromRows("####" + "M".repeat(30) + "####", "####" + ".".repeat(30) + "####").started()
        g.until(600) { player.x > 34 * t }
        assertEquals(0, g.deaths, "never fell through the long platform")
    }

    @Test
    fun `a rising platform lifts you with it`() {
        val g = Game.fromRows(
            "..............",
            "####..UUUUUUUUUUUUUUUU..",
            "####....................",
        ).started()
        g.until { player.platform >= 0 }
        val e = g.level.entities[g.player.platform]
        val tops = ArrayList<Float>()
        repeat(40) {
            g.step(Input.NONE)
            if (g.player.platform == e.id) {
                assertEquals(Motion.platformBox(e, g.tick).top, g.player.y, 0.01f)
                tops += g.player.y
            }
        }
        assertTrue(tops.max() - tops.min() > 5f, "it moved: ${tops.min()}..${tops.max()}")
    }

    @Test
    fun `a saw on the ground hurts a jump over it doesn't`() {
        val hit = flat(100, ".........X").started()
        hit.until { player.x > 12 * t }
        assertEquals(1, hit.heartsLost)

        val clear = flat(100, ".........X").started()
        clear.until { player.x > 6.5f * t }
        clear.run(20, Input.JUMP)
        clear.until { player.x > 12 * t }
        assertEquals(0, clear.heartsLost)
    }

    @Test
    fun `a crusher hurts when it's down and is safe to run under when it's up`() {
        val level = Level.fromRows(".........TT.........", "#".repeat(30), "#".repeat(30))
        val e = level.entities.single { it.kind == EntityKind.CRUSHER }
        val outcomes = (0 until Config.CRUSHER_PERIOD step 5).map { start ->
            val g = Game.custom(level, startTick = start).started()
            g.until { player.x > 13 * t }
            g.heartsLost
        }
        assertTrue(outcomes.any { it == 0 }, "some timings run under it safely")
        assertTrue(outcomes.any { it > 0 }, "some timings get crushed")
        // Geometry: it rests CRUSHER_RISE up and comes down onto its own row.
        val ys = (0 until Config.CRUSHER_PERIOD).map { Motion.crusherBox(e, it).y }
        assertEquals(e.y, ys.min(), 0.01f)
        assertEquals(e.y + Config.CRUSHER_RISE, ys.max(), 0.01f)
    }

    @Test
    fun `a mace swings on its chain`() {
        val level = Level.fromRows("....Q....", ".........", "#########")
        val e = level.entities.single()
        val px = e.x + t / 2
        val py = e.y + t / 2
        val xs = (0 until Config.MACE_PERIOD).map { tick ->
            val (x, y) = Motion.maceBall(e, tick)
            assertEquals(Config.MACE_CHAIN, hypot(x - px, y - py), 0.01f)
            assertTrue(y < py, "below the pivot")
            x
        }
        assertTrue(xs.max() - xs.min() > 2 * t, "swings ${xs.min()}..${xs.max()}")
    }

    @Test
    fun `a boosted runner still finds the rock already on the ground`() {
        val content = Content.default
        val level = Level.of(listOf(content.chunk("start"), content.chunk("rockfall"), content.chunk("finish")))
        val g = Game.custom(level, speed = Config.ENDLESS_MAX_SPEED * Config.BOOST_FACTOR).started()
        val rocks = g.level.entities.filter { it.kind == EntityKind.ROCK }
        g.until(2000) {
            for (r in rocks) if (player.x + Config.PLAYER_W >= r.x) assertTrue(rock(r)?.landed == true, "rock at ${r.x} still falling")
            player.x > rocks.maxOf { it.x } + t
        }
    }

    @Test
    fun `a rock high up has landed in time even for the fastest boosted runner`() {
        for (rowsUp in 6..12) {
            val above = Array(rowsUp + 1) { i -> if (i == 0) ".".repeat(40) + "R" else "" }
            val g = Game.custom(Level.fromRows(*above, "#".repeat(100), "#".repeat(100)),
                speed = Config.ENDLESS_MAX_SPEED * Config.BOOST_FACTOR).started()
            val r = g.level.entities.single { it.kind == EntityKind.ROCK }
            g.until(600) { player.x + Config.PLAYER_W >= r.x }
            assertTrue(g.rock(r)?.landed == true, "rock $rowsUp rows up still falling when reached")
        }
    }

    @Test
    fun `a rock hangs until you come near falls then sits on the ground to jump over`() {
        val g = flat(200, "....................R", ".....................", ".....................",
            ".....................", ".....................", ".....................").started()
        val e = g.level.entities.single { it.kind == EntityKind.ROCK }
        assertNull(g.rock(e))
        g.until { GameEvent.ROCK_FALL in events }
        assertTrue(e.x - g.player.x <= Config.ROCK_LEAD_TICKS * Config.RUN_SPEED + 0.01f)
        g.until { rock(e)!!.landed }
        val rock = assertNotNull(g.rock(e))
        assertTrue(rock.y < GROUND_TOP, "resting on the ground: ${rock.y}")
        assertTrue(g.player.x < e.x - t, "landed before the player got there")

        val hit = flat(200, "....................R", ".....................", ".....................",
            ".....................", ".....................", ".....................").started()
        hit.until { player.x > 23 * t }
        assertEquals(1, hit.heartsLost, "running into the fallen rock hurts")
    }

    @JvmOnly
    @Test
    fun `every timed obstacle can be cleared whenever you arrive at every speed boosted or not`() {
        val content = Content.default
        val timed = setOf(EntityKind.MOVER_H, EntityKind.MOVER_V, EntityKind.SAW_MOVING, EntityKind.CRUSHER, EntityKind.MACE, EntityKind.FIRE_SPOUT, EntityKind.LIGHTNING, EntityKind.NEON, EntityKind.SMOKE, EntityKind.METEOR)
        val chunks = content.chunks.values.filter { c -> c.entities.any { it.kind in timed } }
        assertTrue(chunks.size >= 5, chunks.map { it.name }.toString())
        assertTrue(chunks.count { c -> c.entities.any { it.kind == EntityKind.NEON || it.kind == EntityKind.SMOKE } } >= 7, "the night city's signs and smoke are checked")
        // Every arrival over a whole beat: a neon sign's loop is longer than the others' beats.
        assertTrue(chunks.count { c -> c.entities.any { it.kind == EntityKind.METEOR } } >= 5, "the Moon's meteors are checked")
        // A meteor's beat (batch 38) is longer still.
        fun beat(c: Chunk) = when {
            c.entities.any { it.kind == EntityKind.METEOR } -> Config.METEOR_PERIOD
            c.entities.any { it.kind == EntityKind.NEON } -> Config.NEON_PERIOD
            else -> 180
        }
        val cases = chunks.flatMap { c ->
            speedsFor(content, c).flatMap { speed -> (0 until beat(c) step 4).map { Triple(c, speed, it) } }
        }
        val failures = cases.parMap { (chunk, speed, start) ->
            // In the chunk's own gravity: a Moon chunk keeps its low gravity (batch 38).
            val game = Game.custom(content.stitched(listOf(content.chunk("start"), chunk, content.chunk("finish"))), speed, start)
            playOut(game, limit = 60 * 60)
            val r = game.result
            if (r != null && r.flawless) null else "${chunk.name} at speed $speed, tick $start: ${r ?: game.phase}"
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), "${failures.size} of ${cases.size} failed:\n" + failures.joinToString("\n"))
    }
}
