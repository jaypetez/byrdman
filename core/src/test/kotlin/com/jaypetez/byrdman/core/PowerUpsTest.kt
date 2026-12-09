package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.GROUND_TOP
import com.jaypetez.byrdman.core.TestLevels.playOut
import com.jaypetez.byrdman.core.TestLevels.run
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Batch 30: the timed power-ups (magnet, mega, rocket burst), their upgrade levels, and where they are allowed. */
class PowerUpsTest {
    private val t = Config.TILE
    private val maxed = PowerUps(on = true, magnet = 3, mega = 3, rocket = 3)

    /** A hand-made level: [rows] (top first) over two rows of ground [width] wide; `-` in [ground] is a pit column. */
    private fun level(width: Int, vararg rows: String, ground: String = ""): Level {
        val g = ground.padEnd(width, '#').map { if (it == '-') '.' else '#' }.joinToString("")
        return Level.fromRows(*(rows.map { it.padEnd(width, '.') } + g + g).toTypedArray())
    }

    private fun game(level: Level, powerUps: PowerUps = PowerUps.NONE, iron: Boolean = false, zen: Boolean = false) =
        Game.custom(level, powerUps = powerUps, iron = iron, zen = zen)

    // ------------------------------------------------------------------ mega

    @Test
    fun `mega smashes a breakable wall that stops a bird without it`() {
        // A wall four blocks high: too tall to jump, and no seeds are thrown.
        val wall = arrayOf("....................B", "....................B", "....................B", "....................B")
        val plain = game(level(80, *wall)).started()
        plain.until { player.blocked }
        assertEquals(0, plain.megaTicks)

        val mega = game(level(80, *wall.dropLast(1).toTypedArray(), "...g................B")).started()
        mega.until { GameEvent.MEGA in events }
        assertEquals(Tile.BREAKABLE, mega.tileAt(20, 2))
        mega.until { player.x > 24 * t }
        assertEquals(0, mega.deaths)
        assertEquals(Tile.EMPTY, mega.tileAt(20, 2), "the wall is smashed")
        assertEquals(Tile.EMPTY, mega.tileAt(20, 5), "all of it, as a seed would")
    }

    @Test
    fun `mega is unhurtable and smashes enemies for points`() {
        val g = game(level(80, "...g......^^^^....k..^^^^......q")).started()
        g.until { GameEvent.MEGA in events }
        g.until { player.x > 34 * t }
        assertEquals(0, g.heartsLost, "spikes do nothing to mega")
        assertEquals(2, g.enemiesDefeated, "the scorpion and the squirrel are smashed")
        assertEquals(2 * Config.ENEMY_VALUE, g.score)
        val plain = game(level(80, "..........^^^^....k..^^^^......q")).started()
        plain.until { player.x > 34 * t || phase != Phase.RUNNING }
        assertTrue(plain.heartsLost > 0, "the same run without mega gets hurt")
    }

    @Test
    fun `mega lasts longer at each upgrade level, then ends with a short blink`() {
        for (lv in 0..PowerUps.MAX_LEVEL) {
            val pu = PowerUps(on = true, mega = lv)
            val g = game(level(200, "...g"), pu).started()
            g.until { GameEvent.MEGA in events }
            assertEquals(Config.MEGA_TICKS + lv * Config.MEGA_TICKS_PER_LEVEL, g.megaTicks)
            var ticks = 0
            while (g.megaTicks > 0) {
                g.step(Input.NONE)
                ticks++
            }
            assertEquals(pu.megaTicks, ticks)
            assertTrue(GameEvent.POWER_END in g.events, "its end is an event (a sound and a buzz)")
            assertEquals(Config.POWER_GRACE_TICKS, g.invincibleTicks)
        }
    }

    // ------------------------------------------------------------------ rocket

    @Test
    fun `a rocket carries the bird over a gap he falls into without it`() {
        val gap = "------------".padStart(20, '#')
        val plain = game(level(100, ground = gap)).started()
        plain.until { phase != Phase.RUNNING }
        assertEquals(DeathCause.FELL, plain.deathCause)

        val g = game(level(100, "...y", ground = gap)).started()
        g.until { GameEvent.ROCKET in events }
        g.until { player.x > 40 * t }
        assertEquals(0, g.deaths)
        assertEquals(Phase.RUNNING, g.phase)
        assertEquals(0, g.heartsLost)
    }

    @Test
    fun `a rocket flies fast and high, and takes no jumps or slides`() {
        val g = game(level(200, "...y")).started()
        g.until { GameEvent.ROCKET in events }
        val x0 = g.player.x
        g.run(40)
        assertEquals(Config.RUN_SPEED * Config.ROCKET_FACTOR * 40, g.player.x - x0, 0.05f)
        assertEquals(GROUND_TOP + Config.ROCKET_ALTITUDE, g.player.y, 1f, "it holds its height over the ground")
        repeat(10) {
            g.step(Input.JUMP)
            assertTrue(GameEvent.JUMP !in g.events && GameEvent.DOUBLE_JUMP !in g.events)
            g.step(Input.SLIDE)
            assertFalse(g.player.sliding)
        }
    }

    @Test
    fun `a rocket whose last tick comes over a pit always runs out at its far lip, wherever the pit is`() {
        // Batch 39: held on its last tick over a pit, the rocket came down to the ground's height there and
        // reached the far lip a float's width under its top; easing up alone it never got there, never
        // landed, and flew on unhurtable for the rest of the stage. Every pit from 12 to 40 columns on.
        val stuck = (12..40).mapNotNull { from ->
            val pit = "#".repeat(from) + "-".repeat(13)
            val g = game(level(200, "...y", ground = pit)).started()
            g.until { GameEvent.ROCKET in events }
            var n = 0
            while (g.rocketTicks > 0 && n++ < 600) g.step(Input.NONE)
            if (g.rocketTicks == 0 && g.player.onGround) null else "a pit at $from: rocket ${g.rocketTicks}, y ${g.player.y}, at column ${Level.col(g.player.x)}"
        }
        assertTrue(stuck.isEmpty(), stuck.joinToString("\n"))
    }

    @Test
    fun `a rocket never runs out over a pit, and gives back the double jump when it does`() {
        // The pit is far longer than the rocket lasts.
        val pit = "-".repeat(60).padStart(10 + 60, '#')
        val g = game(level(160, "...y", ground = pit)).started()
        g.until { GameEvent.ROCKET in events }
        val ends = Config.ROCKET_TICKS
        g.run(ends + 20)
        assertTrue(Level.col(g.player.x) in 10..69, "still over the pit")
        assertEquals(1, g.rocketTicks, "held on its last tick")
        g.until(1000) { rocketTicks == 0 }
        assertTrue(GameEvent.POWER_END in g.events)
        assertTrue(Level.col(g.player.x) >= 70, "it ran out only past the pit")
        assertTrue(g.player.onGround, "it set him down on the ground first")
        assertFalse(g.player.airJumpUsed)
        assertEquals(0, g.deaths)
    }

    @Test
    fun `a rocket running out at Endless speed over double_gap's islands sets him down safely`() {
        // Wherever in the islands the rocket's time runs out, it ends with him standing on ground
        // (never dropping him from its height to overshoot a 3-tile island into the next pit), and
        // from there he plays on (the autopilot's hops) to the far side.
        val gap = Content.default.chunk("double_gap")
        val tail = Chunk.parse("tail", 0, emptySet(), listOf("#".repeat(40), "#".repeat(40)))
        for (k in 0 until 36) {
            val lead = Chunk.parse("lead", 0, emptySet(), listOf("...y" + ".".repeat(k + 4), "#".repeat(k + 8), "#".repeat(k + 8)))
            val g = Game.custom(Level.of(listOf(lead, gap, gap, gap, gap, gap, tail)), speed = Config.ENDLESS_MAX_SPEED, powerUps = PowerUps.ON).started()
            g.until { GameEvent.ROCKET in events }
            val bot = Autopilot()
            var n = 0
            while (g.player.x <= (k + 8 + 5 * 18 + 4) * t && g.phase == Phase.RUNNING && n++ < 2000) {
                val standing = g.player.onGround
                g.step(bot.decide(g))
                if (GameEvent.POWER_END in g.events) assertTrue(standing, "lead $k: the rocket ended with him on the ground")
            }
            assertEquals(0, g.deaths, "lead $k: no fall")
            assertEquals(Phase.RUNNING, g.phase, "lead $k")
        }
    }

    @Test
    fun `a rocket climbs over a wall in its way`() {
        val wall = Array(4) { "..........................#" }
        val g = game(level(80, *wall.dropLast(1).toTypedArray(), "...y......................#")).started()
        g.until { GameEvent.ROCKET in events }
        g.until { player.x > 30 * t || phase != Phase.RUNNING }
        assertEquals(Phase.RUNNING, g.phase)
        assertTrue(g.player.x > 30 * t)
    }

    @Test
    fun `a rocket flown into a low ceiling burns out over the ground, and a slide gets under`() {
        // The low_ceiling shape: a block from the second row up to the top, a slide's gap under it.
        val rows = Array(Config.VIEW_ROWS - 2) { "............#####" }
        rows[rows.size - 1] = "...y.............."
        val g = game(level(80, *rows), maxed).started()
        g.until { GameEvent.ROCKET in events }
        g.until(400) { rocketTicks == 0 }
        assertTrue(GameEvent.POWER_END in g.events)
        assertTrue(g.rocketTicks == 0 && g.player.blocked, "it ran into the block and burned out")
        assertTrue(g.invincibleTicks > 0)
        g.until { player.onGround }
        repeat(30) { g.step(Input.SLIDE); g.step(Input.NONE) }
        g.until { player.x > 20 * t || phase != Phase.RUNNING }
        assertEquals(0, g.deaths, "he slid under")
    }

    @Test
    fun `a rocket lasts longer at each upgrade level`() {
        val ticks = (0..PowerUps.MAX_LEVEL).map { lv ->
            val g = game(level(400, "...y"), PowerUps(on = true, rocket = lv)).started()
            g.until { GameEvent.ROCKET in events }
            val start = g.rocketTicks
            var n = 0
            while (g.rocketTicks > 0) { g.step(Input.NONE); n++ }
            assertEquals(start, n)
            n
        }
        assertEquals((0..3).map { Config.ROCKET_TICKS + it * Config.ROCKET_TICKS_PER_LEVEL }, ticks)
    }

    // ------------------------------------------------------------------ magnet

    @Test
    fun `the magnet reaches further and lasts longer at each upgrade level`() {
        // Coins 5 rows over the ground: out of a level-0 magnet's reach, inside a level-1 one's.
        val rows = arrayOf("..........oooooo", ".", ".", ".", ".", "..G")
        val l0 = game(level(100, *rows), PowerUps.ON).started()
        l0.until { player.x > 20 * t }
        assertEquals(0, l0.coinsCollected)
        val l1 = game(level(100, *rows), PowerUps(on = true, magnet = 1)).started()
        l1.until { player.x > 20 * t }
        assertEquals(6, l1.coinsCollected)
        assertEquals(Config.MAGNET_RADIUS + Config.TILE, PowerUps(on = true, magnet = 1).magnetRadius)

        val g = game(level(700, "..G"), PowerUps(on = true, magnet = 3)).started()
        g.until { GameEvent.MAGNET in events }
        assertEquals(Config.MAGNET_TICKS + 3 * Config.MAGNET_TICKS_PER_LEVEL, g.magnetTicks)
        g.until(2000) { magnetTicks == 0 }
        // Its own end event: a sound, but no buzz (only mega's and the rocket's end buzz, see POWER_END).
        assertTrue(GameEvent.MAGNET_END in g.events)
        assertFalse(GameEvent.POWER_END in g.events)
    }

    // ------------------------------------------------------------------ deaths, checkpoints, practice

    @Test
    fun `a death costs mega and the rocket, and the power-ups past the checkpoint come back`() {
        // Mega past the checkpoint, then a pit mega can't save you from.
        val g = game(level(120, "..K...g", ground = "##########------")).started()
        val mega = g.level.entities.single { it.kind == EntityKind.MEGA }
        g.until { GameEvent.MEGA in events }
        assertTrue(g.isTaken(mega))
        g.until { phase == Phase.RESPAWNING }
        assertEquals(DeathCause.FELL, g.deathCause, "mega is no help over a pit")
        g.until { phase == Phase.RUNNING }
        assertEquals(0, g.megaTicks)
        assertEquals(0, g.rocketTicks)
        assertFalse(g.isTaken(mega), "it is back for the next try")
        g.until { GameEvent.MEGA in events }
    }

    @Test
    fun `a rocket pinned against a wall rising out of a pit burns out at once, and he falls as he would without it`() {
        // A wall up to the top of the level: no rocket climbs it. Even over a pit it burns out on
        // touching it (it is never left pinned there until the wall's STUCK death).
        val wall = Array(Config.VIEW_ROWS - 2) { "......#" }
        wall[wall.size - 1] = "...y..#"
        val g = game(level(80, *wall, ground = "####--"), maxed).started()
        g.until { GameEvent.ROCKET in events }
        g.until(100) { rocketTicks == 0 }
        assertTrue(GameEvent.POWER_END in g.events)
        assertTrue(g.player.blocked)
        g.until(2000) { phase == Phase.RESPAWNING }
        assertEquals(DeathCause.FELL, g.deathCause, "into the pit, not pinned")
        g.until { phase == Phase.RUNNING }
        assertEquals(0, g.rocketTicks)
    }

    @Test
    fun `a practice flag dropped during mega comes back with exactly that much mega`() {
        val lvl = level(200, "...g", ground = "#".repeat(60) + "--")
        val run = Game.custom(lvl, practice = true, powerUps = maxed).started()
        val practice = Practice(run)
        run.until { GameEvent.MEGA in events }
        run.run(30)
        assertTrue(practice.drop(run))
        val mega = run.megaTicks
        assertTrue(mega > 0)
        var g = run
        var died = false
        var n = 0
        while (!died && n++ < 1500) {
            val next = practice.step(g, Input.NONE)
            died = next !== g
            g = next
        }
        assertTrue(died, "the pit kills him")
        assertEquals(mega, g.megaTicks, "back at the flag, mega as it was")
        assertEquals(practice.retry().fingerprint(), g.fingerprint())
    }

    // ------------------------------------------------------------------ copies and replays

    @Test
    fun `a copy mid-mega and mid-rocket plays out exactly like the original`() {
        for (kind in listOf("g", "y")) {
            val g = game(level(300, "...$kind....oooo..B..b...^^...", ground = "#".repeat(40) + "------"), maxed).started()
            g.until { megaTicks > 0 || rocketTicks > 0 }
            g.run(10)
            val c = g.copy()
            assertEquals(g.fingerprint(), c.fingerprint())
            val r = Random(3)
            repeat(600) {
                val i = Input(r.nextInt(8) == 0, r.nextInt(30) == 0, r.nextInt(30) == 0)
                g.step(i)
                c.step(i)
                assertEquals(g.fingerprint(), c.fingerprint())
            }
        }
    }

    @Test
    fun `a replay keeps the upgrade levels, so it plays back the same run`() {
        val rec = Recorder(Game.zen(7, powerUps = PowerUps(on = true, magnet = 2, mega = 1, rocket = 3)))
        val r = Random(9)
        var held = false
        val picked = HashSet<GameEvent>()
        repeat(6000) {
            if (r.nextInt(14) == 0) held = !held
            rec.step(Input(held, slide = r.nextInt(60) == 0, throwSeed = r.nextInt(40) == 0))
            picked += rec.game.events.filter { it == GameEvent.MAGNET || it == GameEvent.MEGA || it == GameEvent.ROCKET }
        }
        assertTrue(picked.isNotEmpty(), "the run picked up power-ups")
        val text = rec.replay().encode()
        assertTrue(text.endsWith(":p213"), text)
        val decoded = Replay.decode(text)
        assertEquals(PowerUps(true, 2, 1, 3), decoded.powerUps)
        assertEquals(rec.game.fingerprint(), decoded.play().fingerprint())
        // The levels matter: the same inputs at standard strength are another run.
        assertNotEquals(rec.game.fingerprint(), decoded.copy(powerUps = PowerUps.ON).play().fingerprint())
    }

    @Test
    fun `assist and power-up parts read back in any combination, and a damaged one is refused`() {
        val base = Replay(Mode.STAGE, 0, "1-1", listOf(0, 1))
        for (r in listOf(base, base.copy(assist = Assist(2, true)), base.copy(powerUps = maxed), base.copy(assist = Assist(1), powerUps = PowerUps.ON))) {
            assertEquals(r, Replay.decode(r.encode()))
        }
        assertEquals("byrdman2:stage:1-1:a1b1", base.encode(), "a run without power-ups writes what it always did")
        // The daily and Iron never have power-ups: a replay saying so is refused, not played as something it isn't.
        for (bad in listOf("byrdman2:daily:42:a1:p000", "byrdman2:iron:1-1:a1:p100", "byrdman2:iron:1-1:a1:h1:p000")) {
            assertTrue(runCatching { Replay.decode(bad) }.isFailure, bad)
        }
        assertTrue(runCatching { Replay(Mode.DAILY, 1, Daily.STAGE_ID, emptyList(), powerUps = PowerUps.ON) }.isFailure)
        assertTrue(runCatching { Replay(Mode.STAGE, 0, "1-1", emptyList(), iron = true, powerUps = PowerUps.ON) }.isFailure)
        for (bad in listOf("byrdman2:stage:1-1:a1:p4", "byrdman2:stage:1-1:a1:p12", "byrdman2:stage:1-1:a1:p123:h1", "byrdman2:stage:1-1:a1:h1:p123:p000")) {
            assertTrue(runCatching { Replay.decode(bad) }.isFailure, bad)
        }
    }

    @Test
    fun `a run without power-ups writes no power-up state in its fingerprint`() {
        val g = Game.stage("0-3").started()
        assertFalse(" pu=" in g.fingerprint())
        val on = Game.stage("0-3", powerUps = maxed)
        assertTrue(on.fingerprint().endsWith(" pu=p333"))
    }

    // ------------------------------------------------------------------ where they are

    @Test
    fun `Iron and the daily have no power-up slots, upgrades, megas or rockets, but a placed magnet works as it always did`() {
        val iron = Game.stage("1-1", iron = true, powerUps = maxed)
        assertEquals(PowerUps.NONE, iron.powerUps)
        assertFalse(iron.powerUpsAllowed)
        assertTrue(iron.level.entities.none { it.kind.timed }, "no slots in Iron")
        assertEquals(PowerUps.NONE, Game.practice("1-1", iron = true, powerUps = maxed).powerUps)
        val daily = Game.daily(Daily.seed(20261127))
        assertFalse(daily.powerUpsAllowed)
        assertEquals(PowerUps.NONE, daily.powerUps)

        // A placed magnet is picked up at its standard strength; a mega or rocket is left where it is.
        val lvl = level(60, "...G..g..y")
        val g = game(lvl, iron = true).started()
        g.until { GameEvent.MAGNET in events }
        assertEquals(Config.MAGNET_TICKS, g.magnetTicks)
        g.until { player.x > 14 * t }
        assertTrue(g.level.entities.filter { it.kind == EntityKind.MEGA || it.kind == EntityKind.ROCKET }.none(g::isTaken))
        assertEquals(0, g.megaTicks + g.rocketTicks)
        val stage = game(lvl).started()
        stage.until { player.x > 14 * t }
        assertTrue(stage.level.entities.filter { it.kind.timed }.all(stage::isTaken), "the same level as a stage: all three taken")
    }

    @Test
    fun `a remix has no power-ups either, its bests stay comparable, and a replay saying otherwise is refused`() {
        val course = Remix.Course(482913, 5, listOf(1, 2, 3, 4, 5))
        val g = Game.remix(course)
        assertFalse(g.powerUpsAllowed)
        assertEquals(PowerUps.NONE, g.powerUps)
        assertTrue(g.level.entities.none { it.kind == EntityKind.MEGA || it.kind == EntityKind.ROCKET }, "no slots in a remix")
        assertTrue(runCatching { Replay(Mode.REMIX, course.seed, Remix.STAGE_ID, emptyList(), course = course, powerUps = PowerUps.ON) }.isFailure)
        assertTrue(runCatching { Replay.decode("byrdman2:remix:${course.encode()}:a1:p000") }.isFailure)
        assertEquals(Replay(Mode.REMIX, course.seed, Remix.STAGE_ID, listOf(0), course = course), Replay.decode("byrdman2:remix:${course.encode()}:a1"))
    }

    /** A digest of a whole autopilot run's fingerprints (every 25 ticks, and its end). */
    private fun digest(g: Game): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        val bot = Autopilot()
        var i = 0
        while (i < 60 * 60 * 5 && g.phase != Phase.FINISHED && g.phase != Phase.GAME_OVER) {
            g.step(bot.decide(g))
            if (i % 25 == 0) md.update(g.fingerprint().toByteArray())
            i++
        }
        md.update(g.fingerprint().toByteArray())
        return md.digest().take(8).joinToString("") { "%02x".format(it) }
    }

    @Test
    fun `an Iron run that takes its placed magnet plays exactly as it did before power-ups`() {
        // Iron 0-3 goes through magnet_coins. Its digest was computed on main before batch 30
        // (b3f2fa0), so saved Iron ghosts and bests that took the magnet stay valid. (The daily's
        // is StageLookTest's golden "daily".)
        val g = Game.stage("0-3", iron = true)
        val lvl = g.level
        assertTrue(lvl.entities.any { it.kind == EntityKind.MAGNET })
        assertEquals("7d46349f30e20596", digest(g))
        assertEquals(Phase.FINISHED, g.phase)
        assertTrue(lvl.entities.filter { it.kind == EntityKind.MAGNET }.all(g::isTaken), "it took the magnet")
    }

    @Test
    fun `Endless plays power-ups at standard strength, Zen and stages at their upgraded strength`() {
        assertEquals(PowerUps.ON, Game.endless(5, powerUps = maxed).powerUps)
        assertEquals(PowerUps.ON, Replay(Mode.ENDLESS, 5, "endless", emptyList(), powerUps = maxed).start().powerUps)
        assertEquals(maxed, Game.zen(5, powerUps = maxed).powerUps)
        assertEquals(maxed, Game.stage("1-1", powerUps = maxed).powerUps)
        assertEquals(maxed, Game.practice("1-1", powerUps = maxed).powerUps)
    }

    @Test
    fun `each checkpoint in a stage has a power-up just past it, on its ground, the kinds taking turns`() {
        val content = Content.default
        val seen = HashSet<EntityKind>()
        for ((index, stage) in content.stages.withIndex()) {
            val plain = content.levelFor(stage)
            val on = content.levelFor(stage, powerUps = true)
            val placed = plain.entities.filter { it.kind.timed }.map { it.x to it.y }.toSet()
            val slots = on.entities.filter { it.kind.timed && (it.x to it.y) !in placed }
            assertEquals(stage.chunks.count { it == Content.CHECKPOINT }, slots.size, stage.id)
            for ((k, slot) in slots.withIndex()) {
                val cp = on.entities.single { it.kind == EntityKind.CHECKPOINT && it.x == slot.x - 3 * t }
                assertEquals(cp.y, slot.y, "${stage.id}: just past checkpoint $k")
                assertEquals(Content.POWER_KINDS[(index + k) % 3], slot.kind, "${stage.id}: the kinds take turns")
                val col = Level.col(slot.x)
                val row = Level.row(slot.y)
                assertEquals(Tile.EMPTY, on.tile(col, row), "${stage.id}: an empty cell")
                assertTrue(on.tile(col, row - 1).solid, "${stage.id}: on the ground")
                seen += slot.kind
            }
            // Nothing else moves: the plain level's things are all there, in order.
            assertEquals(plain.entities.map { it.kind to it.x }, (on.entities - slots.toSet()).map { it.kind to it.x })
        }
        assertEquals(Content.POWER_KINDS.toSet(), seen)
    }

    @Test
    fun `Endless with power-ups is the same level plus a power-up piece every sixth chunk`() {
        val plain = Content.default.endlessLevel(42)
        val on = Content.default.endlessLevel(42, powerUps = true)
        plain.buildTo(400 * t * 18)
        on.buildTo(400 * t * 18)
        val a = plain.chunkStarts.map { it.second }
        val b = on.chunkStarts.map { it.second }
        val n = minOf(a.size, b.size)
        assertTrue(n > 60)
        for (i in 0 until n) {
            if (i > 0 && i % Content.POWER_EVERY == Content.POWER_EVERY / 2) {
                assertTrue(b[i].startsWith("powerup+"), "chunk $i is a power-up piece: ${b[i]}")
            } else {
                assertEquals(a[i], b[i], "chunk $i is the one it would be anyway")
            }
        }
        assertEquals(Content.POWER_KINDS.toSet(), b.filter { it.startsWith("powerup+") }.map { name -> EntityKind.valueOf(name.removePrefix("powerup+").uppercase()) }.toSet())
    }

    @Test
    fun `power-up and tile letters never clash`() {
        val chars = Tile.entries.map { it.ch } + EntityKind.entries.map { it.ch }
        assertEquals(chars.size, chars.toSet().size, "every letter means one thing: ${chars.groupBy { it }.filter { it.value.size > 1 }.keys}")
        assertEquals(EntityKind.MEGA, EntityKind.of('g'))
        assertEquals(EntityKind.ROCKET, EntityKind.of('y'))
    }

    @Test
    fun `the autopilot clears every stage with power-ups at their strongest`() {
        val content = Content.default
        val bad = content.stages.parallelStream().map { s ->
            val g = Game.stage(s.id, content, powerUps = maxed)
            playOut(g, limit = 60 * 60 * 6)
            s.id to g.phase
        }.toList().filter { it.second != Phase.FINISHED }
        assertEquals(emptyList(), bad)
    }

    @Test
    fun `pickups and expiries of power-ups are events`() {
        val g = game(level(200, "...g......y"), PowerUps.ON).started()
        g.until { GameEvent.MEGA in events }
        g.until { GameEvent.ROCKET in events }
        assertTrue(g.megaTicks > 0 && g.rocketTicks > 0)
        g.until(1000) { GameEvent.POWER_END in events }
        assertEquals(0, g.rocketTicks, "the rocket, the shorter, ran out first")
        assertTrue(g.megaTicks > 0)
        assertNull(PowerUps.decode("p9"))
        assertNotNull(PowerUps.decode("p030"))
    }
}
