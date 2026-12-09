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

/** World 5's volcano: lava, rising lava, fire spouts, crumbling basalt and fire bats. */
class VolcanoTest {
    private val t = Config.TILE

    /** Flat ground [width] wide with a lava pool (both ground rows) over columns [from] until [to]; [above] rows over the ground, top first. */
    private fun lavaLevel(from: Int, to: Int, width: Int = 120, vararg above: String, startTick: Int = 0, zen: Boolean = false, iron: Boolean = false): Game {
        val ground = (0 until width).joinToString("") { if (it in from until to) "l" else "#" }
        val rows = above.map { it.padEnd(width, '.') } + ground + ground
        return Game.custom(Level.fromRows(*rows.toTypedArray()), startTick = startTick, zen = zen, iron = iron)
    }

    /** Like [flat], with the clock starting at [startTick] (so a timed thing is met at any point of its beat). */
    private fun flatAt(width: Int, startTick: Int, vararg above: String): Game {
        val rows = above.map { it.padEnd(width, '.') } + "#".repeat(width) + "#".repeat(width)
        return Game.custom(Level.fromRows(*rows.toTypedArray()), startTick = startTick)
    }

    // ------------------------------------------------------------------ lava

    @Test
    fun `lava is no ground, and sinking into it burns you up like a pit, through a shield`() {
        assertEquals(Tile.LAVA, Tile.of('l'))
        assertFalse(Tile.LAVA.solid || Tile.LAVA.standable)
        val g = lavaLevel(20, 24).started()
        g.until(600) { phase != Phase.RUNNING }
        assertEquals(DeathCause.BURNED, g.deathCause)
        // Burned at the lava's surface, long before a fall out of the level, and no heart was lost first.
        assertTrue(g.player.y < GROUND_TOP - Config.LAVA_SURFACE && g.player.y > GROUND_TOP - Config.LAVA_SURFACE - Config.MAX_FALL_SPEED - 0.01f, "y ${g.player.y}")
        assertEquals(0, g.heartsLost)
        assertEquals(1, g.deaths)
        // A shield doesn't save you.
        val shielded = lavaLevel(20, 24, 120, ".....P").started()
        shielded.until { shield }
        shielded.until(600) { phase != Phase.RUNNING }
        assertEquals(DeathCause.BURNED, shielded.deathCause)
        // A plain pit of the same size kills only when you fall out of the level, much later.
        val pit = Game.fromRows(".".repeat(120), "#".repeat(20) + "...." + "#".repeat(96), "#".repeat(20) + "...." + "#".repeat(96)).started()
        pit.until(600) { phase != Phase.RUNNING }
        assertEquals(DeathCause.FELL, pit.deathCause)
        assertTrue(pit.tick > g.tick, "lava takes you at its surface (${g.tick}), a pit at the bottom (${pit.tick})")
    }

    @Test
    fun `running past a lava pool's edge is safe, and a hop clears it`() {
        // Half over the lava, still standing on the bank: nothing happens.
        val g = lavaLevel(20, 23).started()
        g.until { player.x + Config.PLAYER_W > 20 * t + 4f }
        assertTrue(g.player.onGround && g.player.y == GROUND_TOP, "on the bank, over the lava's edge")
        assertEquals(Phase.RUNNING, g.phase)
        // The autopilot hops it and finishes.
        val rows = (0 until 2).map { "#".repeat(19) + "lll" + "#".repeat(38) }
        val finished = Game.custom(Level.fromRows(".".repeat(55) + "F....", *rows.toTypedArray()))
        playOut(finished, limit = 60 * 30)
        assertTrue(assertNotNull(finished.result).flawless)
    }

    @Test
    fun `every coyote tick off a lava edge still jumps you clear, as off a pit`() {
        // Run off the bank with no input, then press jump d ticks after leaving it: the jump fires
        // for the same delays as off a pit's edge (all of coyote time), and every one that fires
        // clears the lava instead of burning first.
        fun level(fill: Char): Game {
            val ground = "#".repeat(20) + fill.toString().repeat(3) + "#".repeat(37)
            return Game.fromRows(".".repeat(55) + "F....", ground, ground).started()
        }
        fun tryAt(fill: Char, d: Int): Pair<Boolean, Game> {
            val g = level(fill)
            g.until { !player.onGround }
            repeat(d - 1) { g.step(Input.NONE) }
            var jumped = false
            repeat(20) { g.step(Input.JUMP); jumped = jumped || GameEvent.JUMP in g.events }
            g.until(400) { phase != Phase.RUNNING }
            return jumped to g
        }
        val fromPit = (1..Config.COYOTE_TICKS + 2).filter { tryAt('.', it).first }
        val fromLava = (1..Config.COYOTE_TICKS + 2).filter { tryAt('l', it).first }
        assertTrue(fromPit.size >= Config.COYOTE_TICKS - 1, "coyote jumps off a pit: $fromPit")
        assertEquals(fromPit, fromLava, "the jumps that fire off a lava edge")
        for (d in fromLava) {
            val g = tryAt('l', d).second
            assertEquals(Phase.FINISHED, g.phase, "jumping $d ticks off the lava edge: ${g.deathCause}")
        }
    }

    @Test
    fun `in Zen lava puts you back behind it, in Iron it ends the run`() {
        val zen = lavaLevel(30, 34, zen = true).started()
        zen.until(600) { deathCause == DeathCause.BURNED }
        assertEquals(Phase.RESPAWNING, zen.phase)
        zen.until { phase == Phase.RUNNING }
        assertTrue(zen.player.x < 30 * t && zen.player.onGround, "back on the ground before the lava")
        assertEquals(0, zen.zenHits)
        val iron = lavaLevel(30, 34, iron = true).started()
        iron.until(600) { phase != Phase.RUNNING }
        assertEquals(Phase.GAME_OVER, iron.phase)
        assertEquals(DeathCause.BURNED, iron.deathCause)
    }

    // ------------------------------------------------------------------ rising lava

    @Test
    fun `rising lava is the flood, rising from its marker, costing hearts, and gone after a respawn`() {
        val c = Content.default
        for (name in listOf("lava_rise", "magma_climb")) {
            val l = Level.of(listOf(c.chunk(name)))
            assertEquals(listOf(SectionKind.FLOOD), l.sections.map { it.kind }, name)
            assertTrue(l.sections.single().to < l.widthTiles * t, "$name: it ends")
        }
        // On magma_climb's low road, with no input, the lava catches you.
        val level = Level.of(listOf("start", "magma_climb", "finish").map(c::chunk))
        val flood = level.sections.single()
        val g = Game.custom(level).started()
        g.until { floodTick >= 0 }
        assertTrue(g.player.x >= flood.from)
        val start = g.tick
        g.until(400) { GameEvent.HURT in events }
        assertTrue(g.floodTop > g.player.y, "the lava reached his feet")
        assertEquals((g.tick - start) * Config.FLOOD_RISE, g.floodTop, 0.001f)
        g.until(2000) { phase == Phase.RESPAWNING }
        g.until { phase == Phase.RUNNING }
        assertEquals(-1, g.floodTick, "a respawn before it drains it")
        // Climbing the basalt outruns it.
        val climb = Game.custom(Level.of(listOf("start", "lava_rise", "finish").map(c::chunk)))
        playOut(climb, limit = 60 * 60)
        assertTrue(assertNotNull(climb.result).flawless)
    }

    // ------------------------------------------------------------------ fire spouts

    @Test
    fun `a fire spout keeps its beat, quiet then sputtering then flame, the sputter always warning first`() {
        assertEquals(EntityKind.FIRE_SPOUT, EntityKind.of('f'))
        val e = flat(40, ".".repeat(20) + "f").level.entities.single { it.kind == EntityKind.FIRE_SPOUT }
        val states = (0 until Config.SPOUT_PERIOD * 2).map { Motion.spoutState(e, it) }
        assertEquals(Config.SPOUT_FLAME_TICKS * 2, states.count { it == Motion.Spout.FLAME })
        assertEquals(Config.SPOUT_WARN_TICKS * 2, states.count { it == Motion.Spout.SPUTTER })
        // Every flame comes straight after a full sputter, and the sputter after quiet.
        for (i in 1 until states.size) {
            if (states[i] == Motion.Spout.FLAME && states[i - 1] != Motion.Spout.FLAME) {
                assertTrue((1..Config.SPOUT_WARN_TICKS).all { states[i - it] == Motion.Spout.SPUTTER }, "flame at $i without its warning")
            }
            if (states[i] == Motion.Spout.SPUTTER && states[i - 1] != Motion.Spout.SPUTTER) assertEquals(Motion.Spout.QUIET, states[i - 1])
        }
        // Two spouts side by side don't flame in lockstep.
        val two = flat(40, ".".repeat(20) + "f" + ".".repeat(6) + "f").level.entities.filter { it.kind == EntityKind.FIRE_SPOUT }
        assertTrue((0 until Config.SPOUT_PERIOD).any { Motion.spoutState(two[0], it) != Motion.spoutState(two[1], it) })
    }

    @Test
    fun `only the flame hurts, from the ground to its height, and a jump clears it`() {
        // Run into a spout with no input, arriving at every point of its beat: hurt exactly when
        // the runner is in the flame's column while it flames, never in the sputter.
        var hurt = 0
        var sputterPasses = 0
        for (start in 0 until Config.SPOUT_PERIOD step 4) {
            val g = flatAt(60, start, ".".repeat(20) + "f").started()
            val e = g.level.entities.single { it.kind == EntityKind.FIRE_SPOUT }
            val i = Config.HAZARD_INSET
            val flame = Box(Motion.spoutFlameX(e) + i, e.y, Config.SPOUT_W - 2 * i, Config.SPOUT_HEIGHT - i)
            var expected = -1
            var sputtered = false
            var got = -1
            while (g.player.x < 24 * t) {
                g.step(Input.NONE)
                val inColumn = g.player.box.overlaps(flame)
                val state = Motion.spoutState(e, g.tick)
                if (inColumn && state == Motion.Spout.FLAME && expected < 0) expected = g.tick
                if (inColumn && state == Motion.Spout.SPUTTER) sputtered = true
                if (GameEvent.HURT in g.events && got < 0) got = g.tick
            }
            assertEquals(expected, got, "arriving at beat $start")
            if (got >= 0) hurt++
            if (sputtered && got < 0) sputterPasses++
        }
        assertTrue(hurt > 0 && hurt < Config.SPOUT_PERIOD / 4, "some arrivals meet the flame: $hurt")
        assertTrue(sputterPasses > 0, "running through a sputter is safe")
        // The flame reaches SPOUT_HEIGHT: a held jump over it while it flames is untouched.
        val jumped = (0 until Config.SPOUT_PERIOD step 4).count { start ->
            val g = flatAt(60, start, ".".repeat(20) + "f").started()
            val e = g.level.entities.single { it.kind == EntityKind.FIRE_SPOUT }
            g.until { player.x + Config.PLAYER_W > 18 * t }
            var overFlame = false
            var held = 0
            while (g.player.x < 24 * t) {
                g.step(if (held++ < 28) Input.JUMP else Input.NONE)
                val i = Config.HAZARD_INSET
                val fx = Motion.spoutFlameX(e)
                if (Motion.spoutState(e, g.tick) == Motion.Spout.FLAME && g.player.x + Config.PLAYER_W > fx + i && g.player.x < fx + Config.SPOUT_W - i) {
                    overFlame = true
                    assertTrue(g.player.y >= GROUND_TOP + Config.SPOUT_HEIGHT - i, "over the flame at ${g.player.y}")
                }
            }
            assertEquals(0, g.heartsLost, "jumping at beat $start")
            overFlame
        }
        assertTrue(jumped > 0, "some jumps passed over a burning flame")
    }

    // ------------------------------------------------------------------ crumbling basalt

    @Test
    fun `crumbling basalt holds a runner across, but drops whoever stays on it into the lava`() {
        val c = Content.default
        // Run across with no input: it holds.
        val across = Game.custom(Level.of(listOf("start", "basalt_intro", "finish").map(c::chunk))).started()
        var n = 0
        while (across.phase == Phase.RUNNING && n++ < 60 * 30) across.step(Input.NONE)
        assertEquals(Phase.FINISHED, across.phase)
        assertTrue(across.result!!.flawless)
        // Held up by a wall on it: it crumbles away under you and you drop into the lava.
        val wall = ".".repeat(10) + "#"
        val g = Game.fromRows(wall, wall, wall, wall, "####~~~~~~#####", "####llllll#####").started()
        g.until(300) { phase != Phase.RUNNING }
        assertEquals(DeathCause.BURNED, g.deathCause)
        assertTrue(g.tick < Config.STUCK_TICKS, "burned before being stuck that long (${g.tick})")
        // A respawn puts it back.
        g.until { phase == Phase.RUNNING }
        assertEquals(Tile.CRUMBLE, g.tileAt(9, 1))
    }

    // ------------------------------------------------------------------ fire bats

    @Test
    fun `a fire bat swoops back and forth in a U, low enough to hit a standing runner and high enough to slide under`() {
        assertEquals(EntityKind.FIRE_BAT, EntityKind.of('e'))
        assertTrue(EntityKind.FIRE_BAT.enemy && EntityKind.FIRE_BAT.defeatable)
        // Written 5 rows up, on standard ground.
        val g = flat(80, ".".repeat(30) + "e", "", "", "").started()
        val bat = g.level.entities.single { it.kind == EntityKind.FIRE_BAT }
        assertEquals(5 * t, bat.y)
        val boxes = (0 until Config.FIRE_BAT_PERIOD).map { Motion.enemyBox(bat, it, null) }
        val cx = bat.x + t / 2
        val cy = bat.y + t / 2
        assertEquals(cx + Config.FIRE_BAT_AMP_X, boxes.maxOf { it.x + it.w / 2 }, 0.5f)
        assertEquals(cx - Config.FIRE_BAT_AMP_X, boxes.minOf { it.x + it.w / 2 }, 0.5f)
        // High at each end, lowest in the middle: a U.
        val lowest = boxes.minBy { it.y }
        assertEquals(cy - Config.FIRE_BAT_DEPTH, lowest.y + lowest.h / 2, 0.5f)
        assertEquals(cx, lowest.x + lowest.w / 2, 1.5f)
        for (b in boxes) if (kotlin.math.abs(b.x + b.w / 2 - cx) > Config.FIRE_BAT_AMP_X - 1f) assertTrue(b.y + b.h / 2 > cy - 3f, "high at the ends: $b")
        assertTrue(lowest.y + Config.HAZARD_INSET > GROUND_TOP + Config.SLIDE_H, "a slide passes under its lowest dip")
        assertTrue(lowest.y + Config.HAZARD_INSET < GROUND_TOP + Config.PLAYER_H, "a standing runner is hit there")
        // Both ways, and its box in the game is the motion's.
        assertTrue(Motion.fireBatFacing(bat, 0) != Motion.fireBatFacing(bat, Config.FIRE_BAT_PERIOD / 2))
        repeat(200) {
            g.step(Input.NONE)
            assertEquals(Motion.enemyBox(bat, g.tick, null), g.enemyBox(bat))
        }
    }

    @Test
    fun `whenever you arrive, a runner who does nothing can be hit by a fire bat, one who keeps sliding never is, and a seed defeats it`() {
        var hitStanding = 0
        for (start in 0 until Config.FIRE_BAT_PERIOD step 5) {
            val idle = flatAt(80, start, ".".repeat(30) + "e", "", "", "").started()
            while (idle.player.x < 40 * t) idle.step(Input.NONE)
            if (idle.heartsLost > 0) hitStanding++
            val slider = flatAt(80, start, ".".repeat(30) + "e", "", "", "").started()
            while (slider.player.x < 40 * t) slider.step(Input.SLIDE)
            assertEquals(0, slider.heartsLost, "sliding through at beat $start")
        }
        assertTrue(hitStanding > 0, "some arrivals meet its dip")
        // Seeds thrown standing, as it comes: a seed meets it in its dip, at some arrivals.
        val defeated = (0 until Config.FIRE_BAT_PERIOD step 10).count { start ->
            val shot = flatAt(80, start, ".".repeat(30) + "e", "", "", "").started()
            val bat = shot.level.entities.single { it.kind == EntityKind.FIRE_BAT }
            while (shot.player.x < 29 * t && !shot.isDefeated(bat)) shot.step(if (shot.player.x > 18 * t) Input.THROW else Input.NONE)
            if (shot.isDefeated(bat)) assertEquals(1, shot.enemiesDefeated)
            shot.isDefeated(bat)
        }
        assertTrue(defeated > 0, "a seed defeats it")
    }

    // ------------------------------------------------------------------ determinism

    /** One level with every volcano thing in it; you die in it with no input. */
    private fun volcanoLevel(): Game {
        val c = Content.default
        return Game.custom(Level.of(listOf("start", "lava_pools", "spout_row", "firebat_pair", "basalt_bridge", "lava_rise", "finish").map(c::chunk)))
    }

    @Test
    fun `the volcano replays exactly, and a copy plays out like the original, through a death and a respawn`() {
        val r = Random(24)
        var held = false
        val inputs = List(4000) { i ->
            if (r.nextInt(9) == 0) held = !held
            if (i in 40..400) Input.NONE else Input(held, slide = r.nextInt(50) == 0, throwSeed = r.nextInt(40) == 0)
        }
        val rec = Recorder(volcanoLevel())
        var copy: Game? = null
        var copyAt = -1
        val causes = HashSet<DeathCause>()
        inputs.forEachIndexed { i, input ->
            rec.step(input)
            val g = rec.game
            g.deathCause?.let { causes += it }
            // Mid-flame, after a death, with the lava rising or not: a copy there.
            val flaming = g.level.entities.any { it.kind == EntityKind.FIRE_SPOUT && Motion.spoutState(it, g.tick) == Motion.Spout.FLAME }
            if (copy == null && g.deaths >= 1 && g.phase == Phase.RUNNING && flaming) {
                copy = g.copy()
                copyAt = i
                assertEquals(g.fingerprint(), copy!!.fingerprint())
            }
        }
        assertTrue(DeathCause.BURNED in causes, "burned in the lava: $causes")
        val c = assertNotNull(copy)
        inputs.drop(copyAt + 1).forEach(c::step)
        assertEquals(rec.game.fingerprint(), c.fingerprint(), "copy diverged")
        assertEquals(rec.game.fingerprint(), Replay.decode(rec.replay().encode()).playOn(volcanoLevel()).fingerprint(), "replay diverged")
    }

    @Test
    fun `a copy in rising lava, on crumbling basalt and under a fire bat plays out exactly`() {
        val g = volcanoLevel().started()
        val bot = Autopilot()
        var n = 0
        var sawCrumble = false
        while (n++ < 60 * 60 && g.floodTick < 0) {
            g.step(bot.decide(g))
            sawCrumble = sawCrumble || GameEvent.CRUMBLE in g.events
        }
        assertTrue(g.floodTick >= 0 && sawCrumble, "in the rising lava, past the basalt")
        val c = g.copy()
        assertEquals(g.fingerprint(), c.fingerprint())
        assertTrue("flood=" in g.fingerprint())
        repeat(900) { val i = bot.decide(g); g.step(i); c.step(i) }
        assertEquals(g.fingerprint(), c.fingerprint())
        assertEquals(Phase.FINISHED, g.phase)
    }
}
