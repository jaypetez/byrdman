package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.GROUND_TOP
import com.jaypetez.byrdman.core.TestLevels.flat
import com.jaypetez.byrdman.core.TestLevels.playOut
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** World 6's sky castle: bouncy clouds, ramparts, lightning, and gusts over cloud gaps. */
class SkyTest {
    private val t = Config.TILE

    /** Like [flat], with the clock starting at [startTick] (so a timed thing is met at any point of its beat). */
    private fun flatAt(width: Int, startTick: Int, vararg above: String): Game {
        val rows = above.map { it.padEnd(width, '.') } + "#".repeat(width) + "#".repeat(width)
        return Game.custom(Level.fromRows(*rows.toTypedArray()), startTick = startTick)
    }

    // ------------------------------------------------------------------ bouncy clouds

    /** Ground with a cloud gap over columns [from] until [to], bouncy clouds in its top row at [clouds]. */
    private fun cloudLevel(from: Int, to: Int, clouds: IntRange, width: Int = 80, vararg above: String): Game {
        val top = (CharArray(width) { c -> if (c in clouds) 'j' else if (c in from until to) '.' else '#' }).concatToString()
        val bottom = (CharArray(width) { c -> if (c in from until to) '.' else '#' }).concatToString()
        val rows = above.map { it.padEnd(width, '.') } + top + bottom
        return Game.custom(Level.fromRows(*rows.toTypedArray()))
    }

    @Test
    fun `a bouncy cloud throws you up as you land on it about five and a half tiles and nobody stands on it`() {
        assertEquals(Tile.CLOUD, Tile.of('j'))
        assertTrue(Tile.CLOUD.standable && !Tile.CLOUD.solid)
        // Run onto a cloud at the lip of a cloud gap with no input: it throws you up and over.
        val g = cloudLevel(20, 26, 20..21).started()
        g.until { player.x + Config.PLAYER_W > 18 * t }
        var bounced = -1
        var top = 0f
        var standing = 0
        while (g.player.x < 30 * t) {
            g.step(Input.NONE)
            if (bounced < 0 && GameEvent.SPRING in g.events) {
                bounced = g.tick
                assertEquals(Config.CLOUD_BOUNCE_VELOCITY, g.player.vy, "thrown up at once")
                assertFalse(g.player.onGround)
            }
            top = maxOf(top, g.player.y)
            if (g.player.onGround && Level.col(g.player.x) in 19..21 && g.player.x + Config.PLAYER_W > 20 * t) standing++
        }
        assertTrue(bounced >= 0, "it bounced")
        assertEquals(0, standing, "never stood on the cloud")
        val height = (top - GROUND_TOP) / t
        assertTrue(height in 5f..6f, "about 5.5 tiles high: $height")
        assertEquals(Phase.RUNNING, g.phase)
        assertTrue(g.player.onGround && g.player.y == GROUND_TOP, "landed past the gap")
        // A spring throws you higher: a cloud is the gentler bounce.
        assertTrue(Config.CLOUD_BOUNCE_VELOCITY < Config.SPRING_VELOCITY && Config.CLOUD_BOUNCE_VELOCITY > Config.JUMP_VELOCITY)
    }

    @Test
    fun `a bounce gives the double jump back and a cloud is jumped up through from below`() {
        // Jump, double jump, then come down on a long row of clouds: the bounce gives the air jump back.
        val g = cloudLevel(22, 60, 22 until 60, 90).started()
        g.until { player.x > 18 * t }
        g.step(Input.JUMP)
        repeat(12) { g.step(Input.JUMP) }
        g.step(Input.NONE)
        g.until(30) { player.vy < 0f }
        g.step(Input.JUMP)
        assertTrue(GameEvent.DOUBLE_JUMP in g.events)
        g.step(Input.NONE)
        assertTrue(g.player.airJumpUsed)
        g.until(120) { GameEvent.SPRING in events }
        assertFalse(g.player.airJumpUsed, "the bounce gives the air jump back")
        g.until(10) { player.vy < Config.CLOUD_BOUNCE_VELOCITY - 1f }
        g.step(Input.JUMP)
        assertTrue(GameEvent.DOUBLE_JUMP in g.events, "and it can be used")
        // From below: a cloud two rows over the ground doesn't stop a jump up through it.
        val under = flat(60, ".".repeat(20) + "jjjj", "", "").started()
        under.until { player.x > 19 * t }
        under.step(Input.JUMP)
        var through = false
        repeat(40) {
            under.step(Input.JUMP)
            if (under.player.y > 5 * t) through = true
        }
        assertTrue(through, "up through the cloud")
    }

    @Test
    fun `a row of clouds over a long cloud gap is a run of bounces that carries a runner across`() {
        val c = Content.default
        val hops = Game.custom(Level.of(listOf("start", "cloud_hops", "finish").map(c::chunk))).started()
        var bounces = 0
        var n = 0
        while (hops.phase == Phase.RUNNING && n++ < 60 * 30) {
            hops.step(Input.NONE)
            if (GameEvent.SPRING in hops.events) bounces++
        }
        assertEquals(Phase.FINISHED, hops.phase, "carried across with no input")
        assertEquals(3, bounces)
        assertTrue(hops.result!!.flawless)
        // Without the clouds the same gap is a fall.
        val rows = (Config.VIEW_ROWS - 1 downTo 0).map { r -> (CharArray(c.chunk("cloud_hops").width) { col -> c.chunk("cloud_hops").tile(col, r).ch }).concatToString() }
        val bare = Chunk.parse("bare", 2, emptySet(), rows.map { it.replace('j', '.') })
        val fall = Game.custom(Level.of(listOf(c.chunk("start"), bare, c.chunk("finish")))).started()
        fall.until(60 * 30) { phase != Phase.RUNNING }
        assertEquals(DeathCause.FELL, fall.deathCause)
    }

    /** [chunk] between `start` and `finish`. */
    private fun around(chunk: String): Game {
        val c = Content.default
        return Game.custom(Level.of(listOf("start", chunk, "finish").map(c::chunk)))
    }

    @Test
    fun `letting go of jump mid-bounce doesn't cut a cloud's bounce short`() {
        // Jump held from the press that starts the run (so no new press ever fires a jump), carried
        // onto the cloud, then let go three ticks into the bounce: the bounce still goes its full
        // height and carries the runner across.
        for (name in listOf("cloud_hops", "cloud_ledges")) {
            val g = around(name)
            var bounceAt = -1
            var top = 0f
            var n = 0
            while (g.phase == Phase.RUNNING || g.phase == Phase.READY) {
                check(n++ < 60 * 30) { "$name: never finished" }
                val held = bounceAt < 0 || g.tick < bounceAt + 3
                g.step(if (held) Input.JUMP else Input.NONE)
                if (bounceAt < 0 && GameEvent.SPRING in g.events) bounceAt = g.tick
                if (bounceAt >= 0 && g.tick < bounceAt + 60) top = maxOf(top, g.player.y)
            }
            assertTrue(bounceAt >= 0, "$name: it bounced")
            assertTrue((top - GROUND_TOP) / t >= 4.5f, "$name: the first bounce rose ${(top - GROUND_TOP) / t} tiles")
            assertEquals(Phase.FINISHED, g.phase, "$name: ${g.deathCause}")
            assertTrue(g.result!!.flawless, "$name: ${g.result}")
        }
    }

    @Test
    fun `holding slide across a cloud doesn't drag the bird back onto it`() {
        // Swiping down the whole way: a slide on the ground, but no fast-fall out of a bounce (which
        // would land him straight back on the cloud, bouncing on the spot every tick).
        for (name in listOf("cloud_hops", "cloud_ledges")) {
            val g = around(name)
            g.step(Input.JUMP)
            var bounces = 0
            var n = 0
            while (g.phase == Phase.RUNNING) {
                check(n++ < 60 * 30) { "$name: never finished" }
                g.step(Input.SLIDE)
                if (GameEvent.SPRING in g.events) bounces++
            }
            assertEquals(Phase.FINISHED, g.phase, "$name: ${g.deathCause}")
            assertTrue(g.result!!.flawless, "$name: ${g.result}")
            assertTrue(bounces in 1..3, "$name: $bounces bounces")
        }
        // A double jump out of a bounce hands the flight back: letting go cuts it like any jump.
        val g = cloudLevel(20, 26, 20..21).started()
        g.until(600) { GameEvent.SPRING in events }
        assertTrue(g.player.bounced && "bn" in g.player.toString())
        val d = g.copy()
        d.until(10) { player.vy < Config.CLOUD_BOUNCE_VELOCITY - 1f }
        d.step(Input.JUMP)
        assertTrue(GameEvent.DOUBLE_JUMP in d.events)
        assertFalse(d.player.bounced)
        val vy = d.player.vy
        d.step(Input.NONE)
        assertTrue(d.player.vy < vy * Config.JUMP_CUT + 0.01f, "the release cut the double jump")
        // Landing (past the gap) ends the bounce, and the fingerprint goes back to its old form.
        g.until(300) { player.onGround }
        assertFalse(g.player.bounced || "bn" in g.player.toString())
    }

    // ------------------------------------------------------------------ ramparts

    @Test
    fun `a rampart is solid stone that plays exactly like the ground`() {
        assertEquals(Tile.RAMPART, Tile.of('n'))
        assertTrue(Tile.RAMPART.solid && Tile.RAMPART.standable)
        // A wall of rampart pins a runner who does nothing, and a seed stops on it.
        val wall = flat(60, ".".repeat(20) + "n", ".".repeat(20) + "n", ".".repeat(20) + "n").started()
        wall.until(200) { player.blocked }
        assertTrue(wall.player.x + Config.PLAYER_W <= 20 * t + 0.01f)
        // The same run over ramparts and over plain stone: the same game, tick by tick.
        val r = Random(25)
        val inputs = List(900) { Input(r.nextInt(5) == 0, slide = r.nextInt(30) == 0, throwSeed = r.nextInt(25) == 0) }
        fun level(ch: Char) = Game.fromRows(
            ".".repeat(80),
            ".".repeat(30) + "${ch}${ch}${ch}" + ".".repeat(47),
            ".".repeat(12) + ch.toString().repeat(10) + ".".repeat(8) + ch.toString().repeat(6) + ".".repeat(44),
            "#".repeat(80), "#".repeat(80),
        )
        val a = level('n')
        val b = level('#')
        var met = 0
        for (i in inputs) {
            a.step(i)
            b.step(i)
            assertEquals(b.fingerprint(), a.fingerprint())
            // Pinned against a rampart, or standing on one: the run really met them.
            if (a.player.blocked || a.player.onGround && a.player.y > GROUND_TOP) met++
        }
        assertTrue(met > 0, "the run met the ramparts")
        // A seed thrown at a rampart wall stops on it, long before the end of its range.
        val seed = flat(60, ".".repeat(8) + "n", ".".repeat(8) + "n").started()
        seed.step(Input.THROW)
        assertEquals(1, seed.seedsInFlight.size)
        var flew = 0
        while (seed.seedsInFlight.isNotEmpty()) {
            seed.step(Input.NONE)
            flew++
        }
        assertTrue(flew < Config.SEED_RANGE / (Config.RUN_SPEED + Config.SEED_SPEED) / 2, "stopped on the rampart after $flew ticks")
    }

    // ------------------------------------------------------------------ lightning

    @Test
    fun `lightning keeps its beat quiet then a long glowing warning then the strike`() {
        assertEquals(EntityKind.LIGHTNING, EntityKind.of('z'))
        assertTrue(Config.LIGHTNING_WARN_TICKS >= 60, "a second's warning at least")
        val e = flat(40, ".".repeat(20) + "z").level.entities.single { it.kind == EntityKind.LIGHTNING }
        val states = (0 until Config.LIGHTNING_PERIOD * 2).map { Motion.lightningState(e, it) }
        assertEquals(Config.LIGHTNING_STRIKE_TICKS * 2, states.count { it == Motion.Lightning.STRIKE })
        assertEquals(Config.LIGHTNING_WARN_TICKS * 2, states.count { it == Motion.Lightning.WARN })
        // Every strike comes straight after a full warning, and the warning after quiet.
        for (i in 1 until states.size) {
            if (states[i] == Motion.Lightning.STRIKE && states[i - 1] != Motion.Lightning.STRIKE) {
                assertTrue((1..Config.LIGHTNING_WARN_TICKS).all { states[i - it] == Motion.Lightning.WARN }, "a strike at $i without its warning")
            }
            if (states[i] == Motion.Lightning.WARN && states[i - 1] != Motion.Lightning.WARN) assertEquals(Motion.Lightning.QUIET, states[i - 1])
        }
        // Two clouds side by side don't strike in lockstep.
        val two = flat(40, ".".repeat(20) + "z" + ".".repeat(6) + "z").level.entities.filter { it.kind == EntityKind.LIGHTNING }
        assertTrue((0 until Config.LIGHTNING_PERIOD).any { Motion.lightningState(two[0], it) != Motion.lightningState(two[1], it) })
    }

    @Test
    fun `only the bolt hurts from the ground up to its cloud and a held jump clears it`() {
        // Run under a cloud with no input, arriving at every point of its beat: hurt exactly when
        // the runner is in the bolt's column while it strikes, never in the warning.
        var hurt = 0
        var warnPasses = 0
        for (start in 0 until Config.LIGHTNING_PERIOD step 4) {
            val g = flatAt(60, start, ".".repeat(20) + "z").started()
            val e = g.level.entities.single { it.kind == EntityKind.LIGHTNING }
            val i = Config.HAZARD_INSET
            val bolt = Box(Motion.lightningBoltX(e) + i, e.y, Config.LIGHTNING_W - 2 * i, Config.LIGHTNING_HEIGHT - i)
            var expected = -1
            var warned = false
            var got = -1
            while (g.player.x < 24 * t) {
                g.step(Input.NONE)
                val inColumn = g.player.box.overlaps(bolt)
                val state = Motion.lightningState(e, g.tick)
                if (inColumn && state == Motion.Lightning.STRIKE && expected < 0) expected = g.tick
                if (inColumn && state == Motion.Lightning.WARN) warned = true
                if (GameEvent.HURT in g.events && got < 0) got = g.tick
            }
            assertEquals(expected, got, "arriving at beat $start")
            if (got >= 0) hurt++
            if (warned && got < 0) warnPasses++
        }
        assertTrue(hurt > 0 && hurt < Config.LIGHTNING_PERIOD / 4, "some arrivals meet the bolt: $hurt")
        assertTrue(warnPasses > 0, "running through the warning is safe")
        // The bolt stops at the cloud: a held jump over it while it strikes is untouched.
        val jumped = (0 until Config.LIGHTNING_PERIOD step 4).count { start ->
            val g = flatAt(60, start, ".".repeat(20) + "z").started()
            val e = g.level.entities.single { it.kind == EntityKind.LIGHTNING }
            g.until { player.x + Config.PLAYER_W > 18 * t }
            var over = false
            var held = 0
            while (g.player.x < 24 * t) {
                g.step(if (held++ < 28) Input.JUMP else Input.NONE)
                val i = Config.HAZARD_INSET
                val bx = Motion.lightningBoltX(e)
                if (Motion.lightningState(e, g.tick) == Motion.Lightning.STRIKE && g.player.x + Config.PLAYER_W > bx + i && g.player.x < bx + Config.LIGHTNING_W - i) {
                    over = true
                    assertTrue(g.player.y >= GROUND_TOP + Config.LIGHTNING_HEIGHT - i, "over the bolt at ${g.player.y}")
                }
            }
            assertEquals(0, g.heartsLost, "jumping at beat $start")
            over
        }
        assertTrue(jumped > 0, "some jumps passed over a striking bolt")
    }

    // ------------------------------------------------------------------ determinism

    /** One level with every sky thing in it; you die in it with no input. */
    private fun skyLevel(): Game {
        val c = Content.default
        return Game.custom(Level.of(listOf("start", "cloud_hops", "lightning_row", "rampart_walk", "gust_gaps", "storm_gap", "finish").map(c::chunk)))
    }

    @Test
    fun `the sky replays exactly and a copy plays out like the original through a death and a respawn`() {
        val r = Random(25)
        var held = false
        val inputs = List(5000) { i ->
            if (r.nextInt(9) == 0) held = !held
            if (i in 400..900) Input.NONE else Input(held, slide = r.nextInt(50) == 0, throwSeed = r.nextInt(40) == 0)
        }
        val rec = Recorder(skyLevel())
        var copy: Game? = null
        var copyAt = -1
        var bounces = 0
        val causes = HashSet<DeathCause>()
        inputs.forEachIndexed { i, input ->
            rec.step(input)
            val g = rec.game
            g.deathCause?.let { causes += it }
            if (GameEvent.SPRING in g.events) bounces++
            // Mid-strike, after a death: a copy there.
            val striking = g.level.entities.any { it.kind == EntityKind.LIGHTNING && Motion.lightningState(it, g.tick) == Motion.Lightning.STRIKE }
            if (copy == null && g.deaths >= 1 && g.phase == Phase.RUNNING && striking) {
                copy = g.copy()
                copyAt = i
                assertEquals(g.fingerprint(), copy!!.fingerprint())
            }
        }
        assertTrue(causes.isNotEmpty() && bounces > 0, "died ($causes) and bounced ($bounces)")
        val c = assertNotNull(copy)
        inputs.drop(copyAt + 1).forEach(c::step)
        assertEquals(rec.game.fingerprint(), c.fingerprint(), "copy diverged")
        assertEquals(rec.game.fingerprint(), Replay.decode(rec.replay().encode()).playOn(skyLevel()).fingerprint(), "replay diverged")
    }

    @Test
    fun `a copy in mid-bounce in a gust and under a striking bolt plays out exactly`() {
        val g = skyLevel().started()
        val bot = Autopilot()
        var n = 0
        while (n++ < 60 * 60 && !(g.player.vy > 0f && !g.player.onGround && g.tick > 5 && GameEvent.SPRING in g.events)) g.step(bot.decide(g))
        assertTrue(GameEvent.SPRING in g.events, "mid-bounce")
        val c = g.copy()
        assertEquals(g.fingerprint(), c.fingerprint())
        repeat(1500) { val i = bot.decide(g); g.step(i); c.step(i) }
        assertEquals(g.fingerprint(), c.fingerprint())
        assertEquals(Phase.FINISHED, g.phase)
        assertTrue(g.result!!.flawless)
    }

    @Test
    fun `the sky adds no state of its own so a run without it keeps its old fingerprint`() {
        // A sky level's fingerprint has no new fields: bouncing, lightning and ramparts are the
        // player's own state, the run's clock and the level.
        val g = skyLevel().started()
        playOut(g, limit = 60 * 60)
        val f = g.fingerprint()
        assertFalse("strike(" in f || "flood=" in f || "rolls=" in f, f)
        assertEquals(Phase.FINISHED, g.phase)
    }
}
