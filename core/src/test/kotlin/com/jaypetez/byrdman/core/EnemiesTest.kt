package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.GROUND_TOP
import com.jaypetez.byrdman.core.TestLevels.flat
import com.jaypetez.byrdman.core.TestLevels.run
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Flyers, hoverers, divers, squirrels, cannons, and the four power-ups. */
class EnemiesTest {
    private val t = Config.TILE

    @Test
    fun `a seed defeats a flyer for points, and it stops hurting`() {
        val g = flat(100, "..............b", "...............").started()
        val e = g.level.entities.single { it.kind == EntityKind.FLYER }
        g.until { player.x > 6 * t }
        g.until(60) { enemyBox(e).y < GROUND_TOP + Config.PLAYER_H - 4f && enemyBox(e).y > GROUND_TOP } // low: in a seed's path
        g.step(Input.THROW)
        g.until(60) { GameEvent.DEFEAT in events }
        assertTrue(g.isDefeated(e))
        assertEquals(1, g.enemiesDefeated)
        val spot = g.spots.single { it.event == GameEvent.DEFEAT }
        val box = g.enemyBox(e)
        assertEquals(box.x + box.w / 2, spot.x, 0.01f, "the effect is where the enemy was")
        g.until { player.x > 18 * t }
        assertEquals(0, g.heartsLost)
        assertEquals(Config.ENEMY_VALUE, g.score)
    }

    @Test
    fun `a flyer weaves a figure of eight and hurts on contact`() {
        val level = Level.fromRows("....b....", ".........", "#########")
        val e = level.entities.single()
        val boxes = (0 until Config.FLYER_PERIOD * 2).map { Motion.enemyBox(e, it, null) }
        assertTrue(boxes.maxOf { it.y } - boxes.minOf { it.y } > 2 * t)
        assertTrue(boxes.maxOf { it.x } - boxes.minOf { it.x } > t)
        val outcomes = (0 until Config.FLYER_PERIOD step 5).map { start ->
            Game.custom(Level.fromRows("..........b", "...........", "...........", "#".repeat(30), "#".repeat(30)), startTick = start)
                .started().also { g -> g.until { player.x > 14 * t } }.heartsLost
        }
        assertTrue(outcomes.any { it > 0 }, "running straight through gets hit at some timings")
    }

    @Test
    fun `cannons are armoured - a seed just stops`() {
        val g = flat(100, ".........c").started()
        val e = g.level.entities.single { it.kind == EntityKind.CANNON }
        g.step(Input.THROW)
        var last = g.seedsInFlight.single()
        g.until(60) { seedsInFlight.firstOrNull()?.let { last = it }; seedsInFlight.isEmpty() }
        assertFalse(g.isDefeated(e))
        assertTrue(last.travelled < Config.SEED_RANGE, "stopped by the cannon, not by running out of range")
        assertTrue(last.x + Config.SEED_SIZE >= e.x, "reached the cannon")
    }

    @Test
    fun `a squirrel rolls acorns along the ground at you, only while you're ahead of it and in range`() {
        val g = flat(200, ".".repeat(40) + "q").started()
        val q = g.level.entities.single { it.kind == EntityKind.SQUIRREL }
        g.until { GameEvent.SHOT in events }
        assertTrue(q.x - g.player.x <= Config.SHOT_RANGE + Config.PLAYER_W)
        val shot = g.enemyShots.single()
        assertEquals(GROUND_TOP, shot.y, "rolls along the ground")
        assertTrue(shot.vx < 0, "towards the player")
        // Once past it, no more acorns: watch every tick.
        g.until(1000) { player.x > q.x + 3 * t || phase != Phase.RUNNING }
        repeat(Config.SQUIRREL_PERIOD * 2) {
            g.step(Input.NONE)
            assertTrue(GameEvent.SHOT !in g.events, "fired at a player who had passed it")
        }
    }

    @Test
    fun `an acorn hits a runner on the ground, and a hop clears it`() {
        fun play(hop: Boolean): Int {
            val g = flat(200, ".".repeat(40) + "q").started()
            g.until { GameEvent.SHOT in events }
            val a = g.enemyShots.single()
            g.until(400) {
                if (hop && a.x - (player.x + Config.PLAYER_W) in 0f..14f && player.onGround) step(Input.JUMP)
                heartsLost > 0 || a.x + a.size < player.x - 4f
            }
            return g.heartsLost
        }
        assertEquals(1, play(hop = false))
        assertEquals(0, play(hop = true))
    }

    @Test
    fun `a cannonball flies at head height - sliding goes under it`() {
        fun play(slide: Boolean): Int {
            val g = flat(200, ".".repeat(40) + "c").started()
            g.until { GameEvent.SHOT in events }
            val b = g.enemyShots.single()
            assertTrue(b.y > GROUND_TOP + Config.SLIDE_H - 1f && b.y < GROUND_TOP + Config.PLAYER_H, "head height: ${b.y}")
            var slid = false
            g.until(400) {
                if (slide && !slid && b.x - (player.x + Config.PLAYER_W) < 20f) { step(Input.SLIDE); slid = true }
                heartsLost > 0 || b.x + b.size < player.x - 4f
            }
            return g.heartsLost
        }
        assertEquals(1, play(slide = false))
        assertEquals(0, play(slide = true))
    }

    @Test
    fun `a diver swoops to the ground as you approach, then climbs back`() {
        val g = flat(200, "..............................d", "...............................", "...............................",
            "...............................").started()
        val d = g.level.entities.single { it.kind == EntityKind.DIVER }
        val top = g.enemyBox(d).y
        g.until { GameEvent.DIVE in events }
        assertTrue(d.x - g.player.x <= Config.DIVER_LEAD_TICKS * Config.RUN_SPEED + 0.01f)
        g.run(Config.DIVE_DOWN_TICKS)
        assertEquals(top - Config.DIVE_DEPTH, g.enemyBox(d).y, 0.01f, "at the bottom of the swoop")
        assertTrue(g.enemyBox(d).y < GROUND_TOP + Config.PLAYER_H, "low enough to hit a standing runner")
        g.run(Config.DIVE_HOLD_TICKS + Config.DIVE_UP_TICKS)
        assertEquals(top, g.enemyBox(d).y, 0.01f, "back up")
    }

    @Test
    fun `a diver swoops once, and a respawn re-arms divers and clears shots`() {
        // A diver and a cannon, then a pit to die in.
        val rows = arrayOf(
            "..............d.........", "........................", "........................", "........................",
            ("." .repeat(30) + "c"), ("#".repeat(31) + "......" + "#".repeat(10)), ("#".repeat(31) + "......" + "#".repeat(10)),
        )
        val g = Game.fromRows(*rows).started()
        val d = g.level.entities.single { it.kind == EntityKind.DIVER }
        var dives = 0
        var shotsSeen = 0
        g.until(2000) {
            if (GameEvent.DIVE in events) dives++
            shotsSeen = maxOf(shotsSeen, enemyShots.size)
            phase == Phase.RESPAWNING
        }
        assertEquals(1, dives, "one swoop per run past it")
        assertTrue(shotsSeen > 0, "the cannon fired during the run")
        g.until { phase == Phase.RUNNING }
        assertTrue(g.enemyShots.isEmpty(), "shots cleared on respawn")
        assertEquals(0f, Motion.diveDrop(g.tick, null))
        assertEquals(d.y + t / 2 - Config.FLYER_H / 2, g.enemyBox(d).y, 0.01f, "diver back up, waiting")
        g.until { GameEvent.DIVE in events }
    }

    @Test
    fun `a heart at full health or a second shield is left for later`() {
        val g = flat(100, "....H..P..P......^......H").started()
        g.until { player.x > 6 * t }
        assertFalse(g.level.entities.first { it.kind == EntityKind.HEART }.let(g::isTaken), "full health: left in place")
        g.until { player.x > 12 * t }
        val shields = g.level.entities.filter { it.kind == EntityKind.SHIELD }
        assertTrue(g.isTaken(shields[0]))
        assertFalse(g.isTaken(shields[1]), "already shielded: left in place")
    }

    @Test
    fun `a death costs your power-ups`() {
        val g = Game.fromRows("..P.G.r.........", "######....######", "######....######").started()
        g.until { player.x > 5.5f * t }
        assertTrue(g.shield && g.magnetTicks > 0 && g.rapidTicks > 0)
        g.until { phase == Phase.RESPAWNING }
        g.until { phase == Phase.RUNNING }
        assertFalse(g.shield)
        assertEquals(0, g.magnetTicks)
        assertEquals(0, g.rapidTicks)
    }

    @Test
    fun `a shield absorbs one hit without costing a heart or the flawless star`() {
        val g = flat(100, "..P.........^" + ".".repeat(30) + "^.......F").started()
        g.until { GameEvent.SHIELD in events }
        assertTrue(g.shield)
        g.until { GameEvent.SHIELD_BREAK in events }
        assertFalse(g.shield)
        assertEquals(Config.MAX_HEARTS, g.hearts)
        g.until { phase == Phase.FINISHED }
        assertEquals(1, g.heartsLost, "the second spike, after invincibility, costs a heart")
    }

    @Test
    fun `a magnet collects coins out of reach`() {
        val g = flat(100, "...........oooo", "...............", "...........oooo", "..G............").started()
        g.until { GameEvent.MAGNET in events }
        g.until { player.x > 17 * t }
        assertEquals(8, g.coinsCollected)
        val plain = flat(100, "...........oooo", "...............", "...........oooo", "...............").started()
        plain.until { player.x > 17 * t }
        assertTrue(plain.coinsCollected < 8)
    }

    @Test
    fun `rapid fire tops up seeds, and throws cost nothing and come quickly`() {
        val g = flat(300, "..........r").started()
        g.step(Input.THROW)
        assertEquals(Config.START_SEEDS - 1, g.seeds)
        g.until { GameEvent.RAPID in events }
        assertEquals(Config.MAX_SEEDS, g.seeds)
        var thrown = 0
        repeat(60) {
            g.step(Input.THROW)
            if (GameEvent.THROW in g.events) thrown++
        }
        assertTrue(thrown >= 10, "thrown $thrown in a second")
        assertEquals(Config.MAX_SEEDS, g.seeds)
    }

    @Test
    fun `a heart pickup gives a heart back, never past the most`() {
        val g = flat(100, "......^......H....H").started()
        g.until { GameEvent.HURT in events }
        assertEquals(2, g.hearts)
        g.until { player.x > 20 * t }
        assertEquals(Config.MAX_HEARTS, g.hearts)
    }

    @Test
    fun `every enemy chunk can be cleared by dodging alone, whenever you arrive, at every speed`() {
        val content = Content.default
        val chunks = content.chunks.values.filter { c -> c.entities.any { it.kind.enemy } }
        assertTrue(chunks.size >= 5, chunks.map { it.name }.toString())
        val cases = chunks.flatMap { c ->
            ObstaclesTest.speedsFor(content, c).flatMap { speed -> (0 until 260 step 5).map { Triple(c, speed, it) } }
        }
        val failures = cases.parallelStream().map { (chunk, speed, start) ->
            // In its own gravity: a Moon chunk keeps its low gravity (batch 38).
            val game = Game.custom(content.stitched(listOf(content.chunk("start"), chunk, content.chunk("finish"))), speed, start)
            val bot = Autopilot(allowThrow = false)
            var n = 0
            while (n++ < 3600 && game.phase != Phase.FINISHED) game.step(bot.decide(game))
            val r = game.result
            if (r != null && r.flawless) null else "${chunk.name} at speed $speed, tick $start: ${r ?: game.phase}"
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), "${failures.size} of ${cases.size} failed:\n" + failures.joinToString("\n"))
    }
}
