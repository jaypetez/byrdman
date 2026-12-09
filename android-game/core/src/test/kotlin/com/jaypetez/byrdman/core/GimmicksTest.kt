package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.GROUND_TOP
import com.jaypetez.byrdman.core.TestLevels.flat
import com.jaypetez.byrdman.core.TestLevels.run
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Stage gimmicks: wind, ice, rising floods, chasing walls and darkness. */
class GimmicksTest {
    private val t = Config.TILE

    /** Distance run in [ticks] from the start of [g]. */
    private fun ran(g: Game, ticks: Int): Float {
        g.started()
        val x0 = g.player.x
        g.run(ticks)
        return g.player.x - x0
    }

    /** From a running start on the ground: how far a full held jump carries. */
    private fun jumpLength(g: Game): Float {
        g.until { player.onGround }
        val x0 = g.player.x
        g.run(20, Input.JUMP)
        g.until { player.onGround }
        return g.player.x - x0
    }

    // ------------------------------------------------------------------ wind

    @Test
    fun `a tailwind speeds the run up and a headwind slows it, and the drift fades after`() {
        val plain = ran(flat(300), 120)
        val tail = flat(300, ".".repeat(4) + "}".repeat(200)).also { ran(it, 120) }
        val head = flat(300, ".".repeat(4) + "{".repeat(200)).also { ran(it, 120) }
        val tailRun = tail.distance
        val headRun = head.distance
        assertEquals(plain, Config.RUN_SPEED * 120, 0.01f)
        assertTrue(tailRun > plain + 60f, "tailwind $tailRun vs $plain")
        assertTrue(headRun < plain - 60f, "headwind $headRun vs $plain")
        assertEquals(Config.WIND_SPEED, tail.player.drift)
        assertEquals(-Config.WIND_SPEED, head.player.drift)
        // Out of the wind, on plain ground, the drift is gone within a few dozen ticks.
        tail.until { player.x > 210 * t }
        tail.run(Math.ceil((Config.WIND_SPEED / Config.GROUND_GRIP).toDouble()).toInt() + 1)
        assertEquals(0f, tail.player.drift)
    }

    @Test
    fun `wind changes a jump's arc, longer with it behind you, shorter against you`() {
        val wall = { ch: Char -> List(6) { ".".repeat(4) + ch.toString().repeat(296) }.toTypedArray() }
        val plain = jumpLength(flat(300).started().apply { run(60) })
        val tail = jumpLength(flat(300, *wall('}')).started().apply { run(60) })
        val head = jumpLength(flat(300, *wall('{')).started().apply { run(60) })
        assertTrue(tail > plain + 1.5f * t, "tailwind jump $tail vs $plain")
        assertTrue(head < plain - 1.5f * t, "headwind jump $head vs $plain")
    }

    // ------------------------------------------------------------------ ice

    private fun iceLevel(iceFrom: Int, iceTo: Int, width: Int = 300): Game {
        val top = (0 until width).joinToString("") { if (it in iceFrom until iceTo) "I" else "#" }
        return Game.fromRows(".".repeat(width), top, "#".repeat(width))
    }

    @Test
    fun `ice builds speed, which carries off its end into a longer jump`() {
        val g = iceLevel(4, 80).started()
        g.run(10)
        assertTrue(g.player.drift > 0f)
        g.until { player.drift >= Config.ICE_SPEED }
        assertEquals(Config.ICE_SPEED, g.player.drift)
        // Jump just before the ice ends: the skid carries through the jump.
        g.until { player.x > 72 * t }
        val iceJump = jumpLength(g)
        val plainJump = jumpLength(flat(300).started().apply { run(60) })
        assertTrue(iceJump > plainJump + 1.5f * t, "ice jump $iceJump vs $plainJump")
        // Back on plain ground, the speed fades.
        g.run(40)
        assertEquals(0f, g.player.drift)
    }

    @Test
    fun `a slide on ice keeps going while the ice does`() {
        val ice = iceLevel(4, 200).started()
        val plain = flat(300).started()
        for (g in listOf(ice, plain)) {
            g.run(30)
            g.step(Input.SLIDE)
            g.run(Config.SLIDE_TICKS + 10)
        }
        assertTrue(ice.player.sliding, "still sliding on ice")
        assertFalse(plain.player.sliding, "stood up on plain ground")
    }

    @Test
    fun `ice is solid, a wall of it blocks and stops a skid`() {
        assertTrue(Tile.ICE.solid && Tile.ICE.standable)
        assertFalse(Tile.WIND_BACK.solid || Tile.WIND_FORWARD.standable)
        val g = Game.fromRows(
            "...........................I",
            "...........................I",
            "IIIIIIIIIIIIIIIIIIIIIIIIIIII",
            "############################",
        ).started()
        g.until { player.blocked }
        assertEquals(0f, g.player.drift)
    }

    /** Ticks from a rock starting to fall to the player's front reaching it, on [chunk] run with no input. */
    private fun rockWarning(chunk: String): Int {
        val c = Content.default
        val g = Game.custom(Level.of(listOf(c.chunk("start"), c.chunk(chunk), c.chunk("finish")))).started()
        val rock = g.level.entities.first { it.kind == EntityKind.ROCK }
        g.until { GameEvent.ROCK_FALL in events }
        val fell = g.tick
        g.until { player.x + Config.PLAYER_W >= rock.x }
        return g.tick - fell
    }

    @Test
    fun `a rock over ice falls in time, with as much warning as at the plain run speed`() {
        val usual = rockWarning("rockfall")
        val onIce = rockWarning("ice_rink")
        assertTrue(usual >= Config.ROCK_LEAD_TICKS - 8, "plain warning $usual")
        assertTrue(onIce >= usual - 2, "the ice-rink rock gives $onIce ticks of warning, plain $usual")
    }

    @Test
    fun `a diver in a tailwind swoops with the usual lead`() {
        val rows = arrayOf(".".repeat(40) + "d" + ".".repeat(59)) +
            Array(4) { ".".repeat(4) + "}".repeat(96) }
        val g = flat(100, *rows).started()
        val diver = g.level.entities.first { it.kind == EntityKind.DIVER }
        g.until { GameEvent.DIVE in events }
        val dove = g.tick
        g.until { player.x >= diver.x }
        assertTrue(g.tick - dove >= Config.DIVER_LEAD_TICKS - 3, "dove ${g.tick - dove} ticks ahead")
    }

    // ------------------------------------------------------------------ flood

    /** A flood from column 10 to column [end] on flat ground, the checkpoint before it. */
    private fun floodLevel(end: Int = 380) = flat(400, ".".repeat(10) + "%" + ".".repeat(end - 11) + "!")

    @Test
    fun `a flood starts when you pass its marker, rises at a fixed rate and ends at its end marker`() {
        val g = floodLevel(end = 25).started()
        assertEquals(-1, g.floodTick)
        assertEquals(listOf(Section(SectionKind.FLOOD, 10 * t, 25 * t)), g.level.sections)
        g.until { floodTick >= 0 }
        assertTrue(g.player.x >= 10 * t && g.player.x - Config.RUN_SPEED < 10 * t)
        assertEquals(10 * t, g.floodFrom)
        assertEquals(25 * t, g.floodTo)
        val start = g.tick
        g.run(50)
        assertEquals((g.tick - start) * Config.FLOOD_RISE, g.floodTop)
        assertEquals(50 * Config.FLOOD_RISE, g.floodTop, 0.001f)
        g.until { player.x >= 25 * t }
        assertEquals(-1, g.floodTick)
        assertEquals(Float.NEGATIVE_INFINITY, g.floodTop)
    }

    @Test
    fun `the water costs a heart when it reaches your feet, drowns you, and drains when you respawn`() {
        val g = floodLevel().started()
        g.until { floodTick >= 0 }
        val start = g.tick
        g.until { GameEvent.HURT in events }
        // Hurt the tick the water is FLOOD_GRACE over the feet, not before.
        assertEquals(Config.MAX_HEARTS - 1, g.hearts)
        assertTrue(g.floodTop > GROUND_TOP + Config.FLOOD_GRACE)
        assertTrue((g.tick - start - 1) * Config.FLOOD_RISE <= GROUND_TOP + Config.FLOOD_GRACE)
        g.until(limit = 2000) { phase == Phase.RESPAWNING }
        assertEquals(DeathCause.HEARTS, g.deathCause)
        g.until { phase == Phase.RUNNING }
        assertEquals(-1, g.floodTick, "the flood drains on a respawn before it")
        assertEquals(Config.MAX_HEARTS, g.hearts)
        // Running past the marker again starts it afresh.
        g.until { floodTick >= 0 }
        assertEquals(0f, g.floodTop)
    }

    @Test
    fun `coming back at a checkpoint inside a flood starts it afresh from the bottom`() {
        val g = flat(300, ".".repeat(10) + "%" + ".".repeat(9) + "K" + ".".repeat(250) + "!").started()
        g.until { taken(EntityKind.CHECKPOINT) }
        g.until(limit = 3000) { phase == Phase.RESPAWNING }
        g.until { phase == Phase.RUNNING }
        assertEquals(g.tick, g.floodTick)
        assertEquals(0f, g.floodTop)
    }

    private fun Game.taken(kind: EntityKind) = level.entities.any { it.kind == kind && isTaken(it) }

    // ------------------------------------------------------------------ chase

    @Test
    fun `a chasing wall starts behind you, gains slowly, and stops at its end`() {
        val g = flat(300, ".".repeat(10) + "&" + ".".repeat(89) + "!").started()
        g.until { chasing }
        assertEquals(g.player.x - Config.CHASE_START_GAP + Config.RUN_SPEED + Config.CHASE_GAIN, g.chaseX, 0.01f)
        val gap0 = g.player.x - g.chaseX
        g.run(100)
        assertEquals(gap0 - 100 * Config.CHASE_GAIN, g.player.x - g.chaseX, 0.05f)
        g.until { player.x >= 100 * t }
        assertFalse(g.chasing)
        assertEquals(0, g.deaths)
    }

    @Test
    fun `a chase kills you when you fall behind, before a wall pins you for good, and resets on respawn`() {
        val wall = ".".repeat(40) + "#"
        val g = flat(100, wall, wall, wall, wall, wall, wall, ".".repeat(10) + "&" + ".".repeat(29) + "#").started()
        g.until { chasing }
        g.until(limit = 1000) { phase == Phase.RESPAWNING }
        assertEquals(DeathCause.CAUGHT, g.deathCause)
        assertTrue(g.stuckTicks < Config.STUCK_TICKS)
        g.until { phase == Phase.RUNNING }
        assertFalse(g.chasing, "the chase is gone after a respawn before it")
        g.until { chasing }
        assertEquals(g.player.x - Config.CHASE_START_GAP + Config.RUN_SPEED + Config.CHASE_GAIN, g.chaseX, 0.01f)
    }

    // ------------------------------------------------------------------ darkness

    @Test
    fun `darkness is a flag read from level text, from its marker to its end`() {
        val c = Content.parse(
            "=== start\n....\n####\n=== lit\n........\n########\n=== night\n..D.....!.\n##########\n",
            "=== 9-1 Test\nstart lit night lit\n",
        )
        val level = c.levelFor(c.stage("9-1"))
        assertTrue(level.dark)
        assertEquals(listOf(Section(SectionKind.DARK, (12 + 2) * t, (12 + 8) * t)), level.sections)
        assertFalse(level.darkAt(13 * t))
        assertTrue(level.darkAt(15 * t))
        assertFalse(level.darkAt(21 * t))
        assertFalse(c.levelFor(StageDef("x", "x", listOf("start", "lit"))).dark)
        // Darkness plays no part in the game: the same run with and without it is the same.
        val dark = Game.fromRows("..D.............", "################", "################").started()
        val lit = Game.fromRows("................", "################", "################").started()
        dark.run(100)
        lit.run(100)
        assertEquals(lit.player.toString(), dark.player.toString())
    }

    @Test
    fun `the gimmick stages carry their gimmicks, gently, and the others none`() {
        val content = Content.default
        fun level(id: String) = content.levelFor(content.stage(id))
        fun tiles(id: String) = level(id).let { l -> (0 until l.widthTiles).flatMap { c -> (0 until Config.VIEW_ROWS).map { r -> l.tile(c, r) } }.toSet() }
        assertTrue(Tile.WIND_BACK in tiles("1-3") && Tile.WIND_FORWARD in tiles("1-3"), "1-3 Windy Ridge has wind")
        assertTrue(Tile.ICE in tiles("3-2"), "3-2 Icicle Caverns has ice")
        assertTrue(level("2-4").dark, "2-4 Deepwood is dark")
        // Gently: a short first dark stretch that ends well before the first checkpoint, lit in
        // the middle, and dark again only from the second checkpoint on.
        val l24 = level("2-4")
        val darks = l24.sections.filter { it.kind == SectionKind.DARK }
        val flags = l24.entities.filter { it.kind == EntityKind.CHECKPOINT }.map { it.x }
        assertEquals(2, darks.size, "2-4 dark sections: $darks")
        assertTrue(darks[0].to - darks[0].from <= 60 * t && darks[0].to < flags[0], "2-4's first dark stretch: ${darks[0]}")
        assertTrue(darks[1].from >= flags[1], "2-4 is lit until its second checkpoint: ${darks[1]}")
        assertTrue(level("2-3").sections.any { it.kind == SectionKind.FLOOD }, "2-3 Thorn Thicket floods")
        assertTrue(level("3-3").sections.any { it.kind == SectionKind.CHASE }, "3-3 Avalanche Pass has a chase")
        for (id in listOf("5-1", "5-3", "5-4")) assertTrue(level(id).sections.any { it.kind == SectionKind.FLOOD }, "$id has rising lava")
        // Every world has one; bosses have none.
        // The night city's lamplit dark, in three of its stages, never at the bat.
        for (id in listOf("7-1", "7-3", "7-4")) assertTrue(level(id).dark, "$id has lamplit darkness")
        for (id in listOf("1-5", "2-5", "3-5", "4-5", "5-5", "6-5", "7-5", "8-5", "9-5")) {
            assertTrue(level(id).sections.isEmpty(), id)
            assertTrue(tiles(id).none { it == Tile.ICE || it == Tile.WIND_BACK || it == Tile.WIND_FORWARD }, id)
        }
        // A safe start: nothing begins before the first checkpoint's third of a stage is under way,
        // and every flood and chase ends before the finish.
        for (s in content.stages + content.bonus) {
            val l = level(s.id)
            for (sec in l.sections) {
                assertTrue(sec.from >= 20 * t, "${s.id}: ${sec.kind} starts at once")
                if (sec.kind != SectionKind.DARK) assertTrue(sec.to < l.widthTiles * t, "${s.id}: ${sec.kind} never ends")
            }
        }
    }

    // ------------------------------------------------------------------ determinism

    private fun randomInputs(n: Int, seed: Int): List<Input> {
        val r = Random(seed)
        var held = false
        return List(n) {
            if (r.nextInt(10) == 0) held = !held
            Input(held, slide = r.nextInt(40) == 0, throwSeed = r.nextInt(60) == 0)
        }
    }

    /** Hand-made levels, one per gimmick, each one you die in with no input. */
    private val gimmickLevels: List<Pair<String, () -> Game>> = listOf(
        "wind" to { flat(200, *Array(4) { ".".repeat(6) + "}".repeat(40) + "{".repeat(40) + "..^^......" + "}".repeat(30) + "...." + "^".repeat(60) }) },
        "ice" to { Game.fromRows(".".repeat(200), "####" + "I".repeat(60) + "...." + "I".repeat(40) + "#".repeat(92), "####" + "#".repeat(60) + "...." + "#".repeat(132)) },
        "flood" to { floodLevel() },
        "chase" to { flat(200, ".".repeat(60) + "#", ".".repeat(60) + "#", ".".repeat(60) + "#", ".".repeat(10) + "&" + ".".repeat(49) + "#") },
    )

    @Test
    fun `each gimmick replays exactly, and a copy plays out like the original, through a death and a respawn`() {
        for ((name, make) in gimmickLevels) {
            val inputs = randomInputs(1500, name.hashCode()).mapIndexed { i, input -> if (i in 60..700) Input.NONE else input }
            val rec = Recorder(make())
            var copy: Game? = null
            var copyAt = -1
            inputs.forEachIndexed { i, input ->
                rec.step(input)
                val g = rec.game
                val busy = g.player.drift != 0f || g.floodTick >= 0 || g.chasing
                if (copy == null && busy) {
                    copy = g.copy()
                    copyAt = i
                    assertEquals(g.fingerprint(), copy!!.fingerprint(), "$name: copy")
                }
            }
            val c = copy ?: error("$name: the gimmick never ran")
            inputs.drop(copyAt + 1).forEach(c::step)
            assertTrue(rec.game.deaths >= 1, "$name: no death (${rec.game.phase})")
            assertEquals(rec.game.fingerprint(), c.fingerprint(), "$name: copy diverged")
            val replay = Replay.decode(rec.replay().encode())
            assertEquals(rec.game.fingerprint(), replay.playOn(make()).fingerprint(), "$name: replay diverged")
        }
    }

    @Test
    fun `the fingerprint carries the gimmick state, and only while it runs`() {
        val g = floodLevel().started()
        assertFalse("flood=" in g.fingerprint())
        g.until { floodTick >= 0 }
        val a = g.copy()
        g.step(Input.NONE)
        assertTrue("flood=" in g.fingerprint())
        assertTrue(a.fingerprint() != g.fingerprint())
        val wind = flat(100, ".".repeat(5) + "}".repeat(40)).started()
        wind.run(20)
        assertTrue(",d=" in wind.fingerprint())
        // A run with no gimmick keeps its old fingerprint: no drift, flood or chase in it.
        val plain = Game.stage("0-1")
        TestLevels.playOut(plain)
        val f = plain.fingerprint()
        assertFalse(",d=" in f || "flood=" in f || "chase=" in f, f)
    }

    /** The stages with a gimmick, and when it is running. */
    private val gimmickStages: List<Pair<String, (Game) -> Boolean>> = listOf(
        "1-3" to { g -> g.player.drift != 0f },
        "2-3" to { g -> g.floodTick >= 0 },
        "2-4" to { g -> g.level.darkAt(g.player.x) },
        "3-2" to { g -> g.player.drift != 0f },
        "3-3" to { g -> g.chasing },
        "5-3" to { g -> g.floodTick >= 0 }, // batch 24: rising lava
        "6-4" to { g -> g.player.drift != 0f }, // batch 25: gusts in the storm front
    )

    @Test
    fun `each gimmick stage replays exactly and copies exactly, through a death in its gimmick`() {
        val failures = gimmickStages.parallelStream().map { (id, running) ->
            val rec = Recorder(Game.stage(id))
            val bot = Autopilot()
            var t = 0
            while (!running(rec.game) && t++ < 60 * 120) rec.step(bot.decide(rec.game))
            if (!running(rec.game)) return@map "$id: the gimmick never ran"
            val copy = rec.game.copy()
            // Do nothing until something goes wrong, then play on with the autopilot.
            val tail = ArrayList<Input>()
            repeat(60 * 25) {
                val input = if (rec.game.deaths == 0) Input.NONE else bot.decide(rec.game)
                tail += input
                rec.step(input)
            }
            tail.forEach(copy::step)
            val replayed = Replay.decode(rec.replay().encode()).play()
            when {
                rec.game.deaths == 0 -> "$id: no death"
                copy.fingerprint() != rec.game.fingerprint() -> "$id: copy diverged"
                replayed.fingerprint() != rec.game.fingerprint() -> "$id: replay diverged"
                else -> null
            }
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }
}
