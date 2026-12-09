package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.playOut
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemixTest {
    private val content = Content.default
    private val allWorlds = content.remixPool.keys.toList()

    private fun names(course: Remix.Course) = content.remixChunks(course).map(Chunk::name)

    /** The world each pool chunk belongs to. */
    private val homeOf: Map<String, Int> = content.remixPool.flatMap { (w, list) -> list.map { it.name to w } }.toMap()

    @Test
    fun `the pool has pieces from every world with stages, and only pieces that are safe to stitch`() {
        val stageWorlds = content.stages.mapNotNull { it.id.substringBefore('-').toIntOrNull() }.filter { it >= 1 }.toSet()
        assertEquals(stageWorlds, content.remixPool.keys, "every world with stages gives pieces")
        for ((world, list) in content.remixPool) {
            assertTrue(list.size >= 5, "world $world has only ${list.size} pieces")
            for (c in list) {
                assertTrue(c.name !in Remix.FIXED, c.name)
                assertTrue(c.entities.none { it.kind.boss || it.kind == EntityKind.CHECKPOINT || it.kind == EntityKind.FINISH }, c.name)
                assertTrue(!Remix.gated(c), "${c.name} has a gate")
                assertTrue(Level.of(listOf(c)).sections.all { it.to.isFinite() }, "${c.name}: a section runs past its end")
                assertTrue(Remix.joins(c), "${c.name} doesn't join")
                // It belongs to the first world whose stages use it.
                val first = content.stages.filter { c.name in it.chunks }.mapNotNull { it.id.substringBefore('-').toIntOrNull() }.filter { it >= 1 }.min()
                assertEquals(first, world, c.name)
            }
        }
        val all = content.remixPool.values.flatten().map { it.name }
        // Named exclusions: the boss arenas, the open-ended dark and flood pieces, a piece ending in lava.
        for (out in listOf("crow_arena", "owl_arena", "hawk_arena", "vulture_arena", "phoenix_arena", "eagle_arena", "bat_arena", "crab_arena", "ufo_arena", "lights_out", "nightfall", "lamplight_intro", "dark_roofs", "bc_basalt", "start", "finish", "checkpoint")) {
            assertTrue(out !in all, "$out must not be a remix piece")
        }
        assertTrue("lava_intro" in all && "breeze" in all && "ice_rink" in all && "quicksand_intro" in all && "neon_gap" in all && "chimney_row" in all && "pigeon_roof" in all && "jelly_garden" in all && "crater_hops" in all)
        assertEquals(all.size, all.toSet().size, "each chunk in one world only")
    }

    @Test
    fun `a training-only chunk is never a piece, and a shared one counts as world 1`() {
        val c = Content.parse(
            """
            === start d=0
            ..........
            ##########
            ##########
            === checkpoint d=0
            ....K.....
            ##########
            ##########
            === finish d=0
            .....F....
            ##########
            ##########
            === shared d=0
            ...o......
            ##########
            ##########
            === trainonly d=0
            ...oo.....
            ##########
            ##########
            === forest d=0
            ...ooo....
            ##########
            ##########
            === arena d=0
            ...W....L.
            ........L.
            ##########
            ##########
            === leaky d=0
            ...%......
            ##########
            ##########
            === pit_end d=0
            ..........
            ########..
            ########..
            === wall_in d=0
            #.........
            #.........
            ##########
            ##########
            """.trimIndent(),
            """
            === 0-1 Training
            start shared trainonly finish
            === 1-1 Meadow
            start shared arena leaky pit_end wall_in finish
            === 2-1 Forest
            start forest shared finish
            """.trimIndent(),
        )
        assertEquals(mapOf(1 to listOf("shared"), 2 to listOf("forest")), c.remixPool.mapValues { (_, l) -> l.map { it.name } })
    }

    @Test
    fun `the same course always builds the same level, and other seeds or worlds build others`() {
        val seeds = (0L until 200L).map { Remix.seedFrom(it) }
        for (pieces in Remix.LENGTHS) {
            val courses = seeds.map { Remix.Course(it, pieces, allWorlds) }
            val built = courses.map(::names)
            assertEquals(built, courses.map(::names), "a course depends only on itself")
            assertTrue(built.toSet().size >= 195, "200 seeds give ${built.toSet().size} different $pieces-piece courses")
            for (n in built) {
                assertEquals("start", n.first())
                assertEquals("finish", n.last())
                val body = n.filter { it !in Remix.FIXED }
                assertEquals(pieces, body.size)
                assertEquals(body.size, body.toSet().size, "no piece twice: $body")
                assertEquals((pieces - 1) / Remix.CHECKPOINT_EVERY, n.count { it == "checkpoint" }, "$n")
            }
            // Pinned: changing the pick (or the pool) changes every saved best's course.
            if (pieces == 5) assertEquals(PINNED_5, names(Remix.Course(482913, 5, listOf(1, 2, 3, 4, 5))), "pinned course")
        }
        assertNotEquals(names(Remix.Course(7, 5, listOf(1, 2))), names(Remix.Course(7, 5, listOf(1, 2, 3))))
        assertNotEquals(names(Remix.Course(7, 5, allWorlds)), names(Remix.Course(7, 10, allWorlds)).take(7))
        // The seed itself: new for each play, always in range, and the same for the same input.
        assertEquals(Remix.seedFrom(123456789L), Remix.seedFrom(123456789L))
        assertTrue((0L until 1000L).map(Remix::seedFrom).all { it in 0 until Remix.SEEDS })
        assertTrue((0L until 1000L).map(Remix::seedFrom).toSet().size > 990)
    }

    @Test
    fun `a course only uses the worlds it is given`() {
        for (worlds in listOf(listOf(1), listOf(1, 2), listOf(2, 4), allWorlds)) {
            for (seed in 0L until 60L) {
                for (pieces in Remix.LENGTHS) {
                    val body = names(Remix.Course(seed, pieces, worlds)).filter { it !in Remix.FIXED }
                    assertTrue(body.all { homeOf.getValue(it) in worlds }, "worlds $worlds, seed $seed: $body")
                }
            }
            // Across seeds every world given shows up.
            val seen = (0L until 60L).flatMap { names(Remix.Course(it, 10, worlds)) }.filter { it !in Remix.FIXED }.map(homeOf::getValue).toSet()
            assertEquals(worlds.toSet(), seen)
        }
        // A world with no pieces (not in this content: the game without its Moon, batch 38) is
        // skipped; none at all is refused.
        val earth = Content(content.chunks, content.stages.filter { !it.id.startsWith("9-") })
        val onlyWorld1 = earth.remixChunks(Remix.Course(3, 5, listOf(1, 9))).map(Chunk::name).filter { it !in Remix.FIXED }
        assertTrue(onlyWorld1.all { homeOf.getValue(it) == 1 })
        assertFailsWith<IllegalArgumentException> { earth.remixChunks(Remix.Course(3, 5, listOf(9))) }
    }

    @Test
    fun `courses are checked when made and read`() {
        assertFailsWith<IllegalArgumentException> { Remix.Course(1, 6, listOf(1)) }
        assertFailsWith<IllegalArgumentException> { Remix.Course(-1, 5, listOf(1)) }
        assertFailsWith<IllegalArgumentException> { Remix.Course(Remix.SEEDS.toLong(), 5, listOf(1)) }
        assertFailsWith<IllegalArgumentException> { Remix.Course(1, 5, emptyList()) }
        assertFailsWith<IllegalArgumentException> { Remix.Course(1, 5, listOf(2, 1)) }
        assertEquals(Remix.Course(1, 5, listOf(1, 2)), Remix.Course.of(1, 5, setOf(2, 1, 2)))
        val c = Remix.Course(482913, 10, listOf(1, 3, 5))
        assertEquals("10_135_482913", c.encode())
        assertEquals(c, Remix.Course.decode(c.encode()))
        for (bad in listOf("", "5_12", "5__1", "5_1a_1", "7_1_1", "5_1_x", "5_01_1", "5_00_1", "5_1_-1")) {
            assertFailsWith<IllegalArgumentException>(bad) { Remix.Course.decode(bad) }
        }
        assertFailsWith<IllegalArgumentException> { Remix.Course(1, 5, listOf(11)) }
    }

    @Test
    fun `World 10 joins a course as 0, last, and every older course reads as it always did`() {
        // Batch 39: a world a digit, World 10 as `0` after the 9; no older course has a 0, so each reads the same.
        val all = Remix.Course(482913, 10, (1..10).toList())
        assertEquals("10_1234567890_482913", all.encode())
        assertEquals(all, Remix.Course.decode(all.encode()))
        assertEquals(listOf(10), Remix.Course.decode("5_0_7").worlds)
        assertEquals(listOf(1, 3, 5), Remix.Course.decode("10_135_482913").worlds)
        assertTrue(10 in allWorlds, "World 10's pieces are in the remix pool: $allWorlds")
    }

    @Test
    fun `every remix of 40 seeds of each length, from every world, can be finished without dying`() {
        val runs = Remix.LENGTHS.flatMap { pieces -> (0L until 40L).map { Remix.Course(Remix.seedFrom(it * 7919), pieces, allWorlds) } }
        val failures = runs.parallelStream().map { course ->
            val game = Game.remix(course)
            val rec = playOut(game, limit = 60 * 60 * 3)
            val r = game.result
            when {
                r == null -> "${course.encode()}: not finished (${game.phase}, x=${game.player.x})\n${names(course)}\n${AsciiRenderer.render(game)}"
                r.deaths > 0 -> "${course.encode()}: ${r.deaths} deaths ${names(course)}\n${rec.replay().encode().take(120)}"
                else -> null
            }
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), "${failures.size} of ${runs.size} remixes failed:\n" + failures.joinToString("\n"))
    }

    @Test
    fun `every seam joins - every piece can follow every piece, cleanly, with the autopilot`() {
        // Every ordered pair, start + A + B + finish: hazards near an edge, raised exits and drift (wind, ice) carried across the join.
        val pool = content.remixPool.values.flatten()
        val raised = pool.filter { it.tile(it.width - 1, 2).solid }
        assertTrue(raised.isNotEmpty(), "some pieces end on raised ground")
        val failures = pool.flatMap { a -> pool.map { b -> a to b } }.parallelStream().map { (a, b) ->
            // Each piece in its own gravity, as a remix lays it (a Moon piece keeps its low gravity, batch 38).
            val level = content.stitched(listOf(content.chunk("start"), a, b, content.chunk("finish")))
            val game = Game.custom(level)
            playOut(game, limit = 60 * 60)
            if (game.result == null || game.result!!.deaths > 0) "${a.name} -> ${b.name}: ${game.phase} deaths=${game.deaths}" else null
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test
    fun `a remix plays like a stage, at the stage speed, and finishes with a time`() {
        val course = Remix.Course(482913, 5, allWorlds)
        val game = Game.remix(course)
        assertEquals(Mode.REMIX, game.mode)
        assertEquals(Remix.STAGE_ID, game.stageId)
        assertEquals(course, game.course)
        assertEquals(course.seed, game.seed)
        playOut(game)
        val r = assertNotNull(game.result)
        assertEquals(Remix.STAGE_ID, r.stageId)
        assertEquals(Config.RUN_SPEED, game.speed, "no ramp")
        assertEquals(0, r.targetTicks)
        assertTrue(r.ticks in 5 * 60..90 * 60, "${r.ticks} ticks")
        val earned = r.coins * Config.COIN_VALUE + r.bigCoins * Config.BIG_COIN_VALUE + game.enemiesDefeated * Config.ENEMY_VALUE
        assertEquals(earned, r.score, "scores like a stage")
        // Ten pieces take longer.
        val ten = Game.remix(Remix.Course(482913, 10, allWorlds))
        playOut(ten)
        assertTrue(assertNotNull(ten.result).ticks > r.ticks)
        // Its look is neutral, picked by the seed like the daily's.
        assertEquals(StageLook.pick(StageLook.DAILY, course.seed), content.lookFor(Remix.STAGE_ID, course.seed))
        assertEquals(StageBackdrop.pick(StageBackdrop.DAILY, course.seed), content.backdropFor(Remix.STAGE_ID, course.seed))
        // Only a remix has a course.
        assertNull(Game.stage("1-1").course)
        assertFailsWith<IllegalArgumentException> { Replay(Mode.REMIX, 1, Remix.STAGE_ID, emptyList()) }
        assertFailsWith<IllegalArgumentException> { Replay(Mode.STAGE, 0, "1-1", emptyList(), course = course) }
    }

    @Test
    fun `a death in a remix goes back to a checkpoint`() {
        val game = Game.remix(Remix.Course(482913, 10, allWorlds))
        game.step(Input.JUMP)
        var t = 0
        while (game.deaths == 0 && t++ < 60 * 60) game.step(Input.NONE)
        assertEquals(1, game.deaths, "died once (${game.phase})")
        while (game.phase == Phase.RESPAWNING) game.step(Input.NONE)
        assertEquals(Phase.RUNNING, game.phase)
    }

    @Test
    fun `a remix replay plays back exactly from text, with its course, and copies stay in step`() {
        val course = Remix.Course(Remix.seedFrom(99), 5, listOf(1, 3, 5))
        val rec = Recorder(Game.remix(course))
        rec.step(Input.JUMP)
        // A death first, then the autopilot to the flag.
        var t = 0
        while (rec.game.deaths == 0 && t++ < 60 * 60) rec.step(Input.NONE)
        while (rec.game.phase == Phase.RESPAWNING) rec.step(Input.NONE)
        val copy = rec.game.copy()
        assertEquals(rec.game.fingerprint(), copy.fingerprint())
        assertEquals(course, copy.course)
        val bot = Autopilot()
        val inputs = ArrayList<Input>()
        t = 0
        while (rec.game.phase != Phase.FINISHED && t++ < 60 * 60 * 3) {
            val i = bot.decide(rec.game)
            inputs += i
            rec.step(i)
        }
        assertNotNull(rec.game.result)
        val text = rec.replay().encode()
        assertTrue(text.startsWith("byrdman2:remix:${course.encode()}:"), text.take(60))
        val back = Replay.decode(text)
        assertEquals(Mode.REMIX, back.mode)
        assertEquals(course, back.course)
        assertEquals(text, back.encode())
        val played = back.play()
        assertEquals(Phase.FINISHED, played.phase)
        assertEquals(rec.game.fingerprint(), played.fingerprint())
        for (i in inputs) copy.step(i)
        assertEquals(rec.game.fingerprint(), copy.fingerprint())
        // The fingerprint names the course: the same inputs on another course differ.
        assertTrue(" remix=${course.encode()}" in rec.game.fingerprint())
        // An assisted remix replay keeps its assist part.
        val assisted = Replay(Mode.REMIX, course.seed, Remix.STAGE_ID, listOf(1, 0), Assist(1, true), course = course).encode()
        assertTrue(assisted.endsWith(":h1s"), assisted)
        assertEquals(Assist(1, true), Replay.decode(assisted).assist)
        // Damaged course parts are refused.
        assertFailsWith<IllegalArgumentException> { Replay.decode("byrdman2:remix:6_1_1:a5") }
        assertFailsWith<IllegalArgumentException> { Replay.decode("byrdman2:remix:5_1:a5") }
    }

    @Test
    fun `older replays read and encode exactly as before`() {
        for (text in listOf("byrdman2:stage:1-1:a5b3", "byrdman2:endless:42:a5", "byrdman2:daily:-77:a5", "byrdman2:iron:1-1:a5", "byrdman2:zen:42:a5:h1")) {
            val r = Replay.decode(text)
            assertNull(r.course)
            assertEquals(text, r.encode())
        }
    }

    companion object {
        /**
         * names(Remix.Course(482913, 5, worlds 1-5)), written down: see the pinned check. Batch 31
         * moved chunks out of stages for its rides (so a few left their world's pool) and keeps ride
         * chunks out of remixes; this is the course since then.
         */
        val PINNED_5 = listOf("start", "pit_platform", "scorpion_intro", "scorpion_den", "checkpoint", "flyers", "dust_devil", "finish")
    }
}
