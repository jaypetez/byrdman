package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.GROUND_TOP
import com.jaypetez.byrdman.core.TestLevels.playOut
import com.jaypetez.byrdman.core.TestLevels.run
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** World 9's Moon: low gravity, fuel cans, meteor showers and rovers. (The giant UFO is in [BossTest].) */
class MoonTest {
    private val t = Config.TILE

    /** Flat ground [width] wide with [above] over the two ground rows (top first, padded); low gravity everywhere when [low]. */
    private fun moon(width: Int = 200, vararg above: String, low: Boolean = true, startTick: Int = 0, bird: Bird = Bird.STANDARD, powerUps: PowerUps = PowerUps.NONE): Game {
        val rows = above.map { it.padEnd(width, '.') } + "#".repeat(width) + "#".repeat(width)
        val level = Level.fromRows(*rows.toTypedArray())
        if (low) level.addLowGravity()
        return Game.custom(level, startTick = startTick, bird = bird, powerUps = powerUps)
    }

    /** A held jump from the ground: how high his feet rise over it, the ticks he is in the air, and how far he goes. */
    private class Arc(val height: Float, val ticks: Int, val along: Float)

    private fun arc(g: Game, hold: Int = 40, double: Boolean = false): Arc {
        g.started()
        g.run(5)
        val x0 = g.player.x
        var top = 0f
        var n = 0
        g.step(Input.JUMP)
        while (!g.player.onGround || n == 0) {
            n++
            val held = n < hold
            val press = double && n == 24 // let go, then press again for the double jump
            g.step(if (press || (held && !(double && n in 22..23))) Input.JUMP else Input.NONE)
            top = maxOf(top, g.player.y - GROUND_TOP)
            check(n < 600) { "never landed" }
        }
        return Arc(top, n, g.player.x - x0)
    }

    // ------------------------------------------------------------------ low gravity

    @Test
    fun `a gravity low line puts a stage under low gravity, and nothing else has it`() {
        val c = Content.parse(
            "=== start d=0\n..........\n##########\n##########\n=== finish d=0\n....F.....\n##########\n##########",
            "=== 1-1 Earth\nstart finish\n=== 9-1 Moon\nbackdrop: lunar_base\ngravity: low\nlook: night stardust\nstart finish",
        )
        assertFalse(c.stage("1-1").lowGravity)
        assertTrue(c.stage("9-1").lowGravity)
        val moon = c.levelFor(c.stage("9-1"))
        assertTrue(moon.lowGravity && moon.lowGravityAt(-1000f) && moon.lowGravityAt(1e6f))
        assertFalse(c.levelFor(c.stage("1-1")).lowGravity)
        // Only "low" is a gravity; a second line or a line after the chunks is refused.
        assertFailsWith<IllegalArgumentException> { Content.parse("=== start d=0\n..\n##", "=== 9-1 M\ngravity: high\nstart") }
        assertFailsWith<IllegalArgumentException> { Content.parse("=== start d=0\n..\n##", "=== 9-1 M\ngravity: low\ngravity: low\nstart") }
        assertFailsWith<IllegalArgumentException> { Content.parse("=== start d=0\n..\n##", "=== 9-1 M\nstart\ngravity: low") }
        // The game's own: World 9 and its bonus stage are on the Moon, no other stage is.
        val content = Content.default
        for (s in content.stages + content.bonus) assertEquals(s.id.startsWith("9-"), s.lowGravity, s.id)
        assertEquals(setOf(9), content.lowGravityWorlds)
    }

    @Test
    fun `on the Moon a held jump goes higher, hangs longer and carries much further`() {
        val earth = arc(moon(low = false))
        val low = arc(moon())
        // Earth: about 4.5 tiles up, 44 ticks, 6 tiles along.
        assertTrue(earth.height in 4.2f * t..4.8f * t, "earth ${earth.height / t}")
        assertTrue(low.height in 5.0f * t..5.7f * t, "moon ${low.height / t} tiles up")
        assertTrue(low.ticks >= 60 && low.ticks > earth.ticks * 4 / 3, "moon ${low.ticks} ticks, earth ${earth.ticks}")
        assertTrue(low.along >= 8 * t, "moon ${low.along / t} tiles along")
        // A tap is still a hop, low enough to pass under a low ceiling.
        val hop = arc(moon(), hold = 1)
        assertTrue(hop.height < 2.2f * t, "a moon hop rises ${hop.height / t} tiles")
        // The double jump adds about 3.5 tiles, well under the top of the level.
        val dbl = arc(moon(), double = true)
        assertTrue(dbl.height > low.height + 2 * t, "double ${dbl.height / t}")
        assertTrue(dbl.height + Config.PLAYER_H + GROUND_TOP < Config.VIEW_ROWS * t, "the double jump stays in the level")
    }

    @Test
    fun `on the Moon he falls slowly, a fast-fall included`() {
        val g = moon(200, *Array(9) { "." }, ".".repeat(20) + "=".repeat(4)).started()
        // Up onto nothing in particular: a full jump, then a swipe down.
        g.step(Input.JUMP)
        repeat(30) { g.step(Input.JUMP) }
        g.step(Input.NONE)
        var fastest = 0f
        repeat(10) { g.step(Input.NONE); fastest = minOf(fastest, g.player.vy) }
        g.step(Input.SLIDE)
        fastest = minOf(fastest, g.player.vy)
        repeat(20) { g.step(Input.NONE); fastest = minOf(fastest, g.player.vy) }
        assertEquals(-Config.MOON_MAX_FALL, fastest, "a fast-fall on the Moon is the Moon's fastest fall")
        assertTrue(Config.MOON_MAX_FALL < Config.MAX_FALL_SPEED)
    }

    @Test
    fun `low gravity holds only where the level has it`() {
        // A level low only from column 40 on: a jump at column 10 is Earth's, at column 60 the Moon's.
        fun jumpAt(col: Int): Arc {
            val level = Level.fromRows("#".repeat(120), "#".repeat(120)).also { it.addLowGravity(40 * t, 120 * t) }
            val g = Game.custom(level).started()
            g.until { player.x >= col * t }
            return arc(g)
        }
        val earth = jumpAt(10)
        val low = jumpAt(60)
        assertTrue(low.ticks > earth.ticks + 10, "${low.ticks} vs ${earth.ticks}")
        val l = Level.fromRows("##", "##").also { it.addLowGravity(5f, 10f) }
        assertTrue(l.lowGravity && l.lowGravityAt(5f) && l.lowGravityAt(9.9f))
        assertFalse(l.lowGravityAt(4.9f) || l.lowGravityAt(10f))
        assertFailsWith<IllegalArgumentException> { l.addLowGravity(10f, 5f) }
    }

    @Test
    fun `a remix keeps a Moon piece's low gravity over its own columns only`() {
        val content = Content.default
        val moonPieces = content.remixPool[9].orEmpty()
        assertTrue(moonPieces.size >= 10, "${moonPieces.map { it.name }}")
        assertEquals(moonPieces.map { it.name }.toSet(), content.lowGravityPieces)
        val earthPiece = content.remixPool.getValue(1).first()
        val piece = moonPieces.first()
        val chunks = listOf("start", earthPiece.name, piece.name, "finish").map(content::chunk)
        val level = content.stitched(chunks)
        val from = level.chunkStarts[2].first
        val to = from + piece.width * t
        assertTrue(level.lowGravityAt(from) && level.lowGravityAt(to - 1f))
        assertFalse(level.lowGravityAt(from - 1f) || level.lowGravityAt(to))
        // A course with Moon pieces is low where they are.
        val course = (0L until 200L).map { Remix.Course(Remix.seedFrom(it), 5, listOf(9)) }.first()
        val g = Game.remix(course)
        assertTrue(g.level.lowGravity)
        assertFalse(Game.remix(Remix.Course(1, 5, listOf(1, 2))).level.lowGravity)
    }

    @Test
    fun `the Moon is written in the fingerprint only on a level that has it, and copies play the same`() {
        val earth = moon(low = false).started()
        earth.run(50)
        assertFalse(" moon" in earth.fingerprint())
        val g = moon(200, ".".repeat(30) + "^^" + ".".repeat(30) + "+").started()
        assertTrue(" moon" in g.fingerprint())
        val c = g.copy()
        val bot = Autopilot()
        repeat(500) { val i = bot.decide(g); g.step(i); c.step(i) }
        assertEquals(g.fingerprint(), c.fingerprint())
        // Same inputs, same place, but Earth's gravity: a different game.
        assertTrue(g.player.x > 60 * t)
    }

    @Test
    fun `a replay of a Moon run plays back exactly`() {
        fun make() = moon(200, ".".repeat(50) + "+", ".".repeat(30) + "^^" + ".".repeat(40) + "-" + ".".repeat(20) + "?")
        val g = make()
        val rec = playOut(g, limit = 3000)
        val again = make()
        rec.replay().playOn(again)
        assertEquals(g.fingerprint(), again.fingerprint())
    }

    // ------------------------------------------------------------------ birds, power-ups, rides on the Moon

    @Test
    fun `the high jumper goes higher on the Moon too, and the glider glides slower than the Moon's fall`() {
        val std = arc(moon())
        val hop = arc(moon(bird = Bird.HOPPER))
        assertTrue(hop.height > std.height * 1.15f, "hopper ${hop.height / t} vs ${std.height / t}")
        assertTrue(hop.height + Config.PLAYER_H + GROUND_TOP < Config.VIEW_ROWS * t, "and stays in the level")
        val glide = arc(moon(bird = Bird.GLIDER), hold = 200)
        assertTrue(glide.ticks > std.ticks + 5, "gliding ${glide.ticks} vs ${std.ticks}")
        assertTrue(Config.GLIDE_FALL < Config.MOON_MAX_FALL)
    }

    @Test
    fun `a rocket flies itself on the Moon exactly as on Earth, and lands him`() {
        fun fly(low: Boolean): List<Float> {
            val g = moon(200, ".".repeat(12) + "y", low = low, powerUps = PowerUps.ON).started()
            val ys = ArrayList<Float>()
            g.until { rocketTicks > 0 }
            while (g.rocketTicks > 0) { g.step(Input.NONE); ys += g.player.y }
            assertTrue(g.player.onGround, "it set him down")
            return ys
        }
        assertEquals(fly(false), fly(true))
    }

    @Test
    fun `a ride keeps its own physics on the Moon`() {
        // A mine cart's jump is the same height under low gravity: a vehicle ignores it.
        fun cart(low: Boolean): Float {
            val g = moon(200, ".".repeat(8) + "2" + ".".repeat(150) + "0", low = low).started()
            g.until { ride == RideKind.CART }
            g.step(Input.NONE)
            assertFalse(g.moon, "no low gravity while riding")
            g.run(10)
            g.step(Input.JUMP)
            g.step(Input.NONE)
            var top = 0f
            while (!g.player.onGround) { g.step(Input.NONE); top = maxOf(top, g.player.y) }
            return top
        }
        assertEquals(cart(false), cart(true))
    }

    // ------------------------------------------------------------------ fuel

    @Test
    fun `a fuel can fires a jet burst, hands back the double jump, and comes back after a respawn`() {
        assertEquals(EntityKind.FUEL, EntityKind.of('+'))
        assertTrue(EntityKind.FUEL.pickup)
        // Flat ground to a pit at column 120.
        val rows = arrayOf(".".repeat(200), ".".repeat(20) + "+" + ".".repeat(179), "#".repeat(120) + ".".repeat(80), "#".repeat(120) + ".".repeat(80))
        val g = Game.custom(Level.fromRows(*rows).also { it.addLowGravity() }).started()
        g.until { GameEvent.FUEL in events }
        assertEquals(Config.FUEL_JET_TICKS, g.jetTicks)
        assertFalse(g.player.airJumpUsed)
        val y0 = g.player.y
        var top = y0
        while (g.jetTicks > 0) { g.step(Input.NONE); top = maxOf(top, g.player.y); assertTrue(g.player.vy >= Config.FUEL_JET_VY || g.jetTicks == 0) }
        repeat(40) { g.step(Input.NONE); top = maxOf(top, g.player.y) }
        assertTrue(top - y0 > 5 * t, "the jet lifts him ${(top - y0) / t} tiles")
        val can = g.level.entities.single { it.kind == EntityKind.FUEL }
        assertTrue(g.isTaken(can))
        // Run into the spikes until the hearts run out: back at the start, the can is there again.
        g.until(3000) { phase == Phase.RESPAWNING }
        g.until(200) { phase == Phase.RUNNING }
        assertFalse(g.isTaken(can))
        assertEquals(0, g.jetTicks)
    }

    @Test
    fun `the jet is in the fingerprint only while it burns, and copies burn the same`() {
        val g = moon(100, ".".repeat(14) + "+").started()
        assertFalse(" jet=" in g.fingerprint())
        g.until { jetTicks > 0 }
        assertTrue(" jet=${g.jetTicks}" in g.fingerprint())
        val c = g.copy()
        g.run(10); c.run(10)
        assertEquals(g.fingerprint(), c.fingerprint())
        g.until { jetTicks == 0 }
        assertFalse(" jet=" in g.fingerprint())
    }

    @Test
    fun `a fuel can waits while he rides or a rocket flies him`() {
        // A can on the ground in a mine cart ride: the cart rolls right through it, and it is left
        // where it is (a vehicle keeps its own physics). Past the ride, on foot, he takes the next one.
        val g = moon(200, ".".repeat(8) + "2" + ".".repeat(21) + "+" + ".".repeat(30) + "0" + ".".repeat(20) + "+").started()
        val (inRide, after) = g.level.entities.filter { it.kind == EntityKind.FUEL }.sortedBy { it.x }
        g.until { ride == RideKind.CART }
        g.until(400) { player.x > inRide.x + t }
        assertFalse(g.isTaken(inRide), "rolled through it on the cart")
        assertEquals(0, g.jetTicks)
        g.until(600) { ride == null && player.x > after.x + t }
        assertTrue(g.isTaken(after), "on foot again, he takes the next")
        // Nor while a rocket flies him: a can at the height it holds him (3 tiles up) waits for after it.
        val r = moon(200, ".".repeat(22) + "+", ".", ".", ".".repeat(10) + "y", powerUps = PowerUps.ON).started()
        val can = r.level.entities.single { it.kind == EntityKind.FUEL }
        r.until { rocketTicks > 0 }
        var met = false
        r.until(400) { met = met || player.box.overlaps(can.pickupBox); player.x > can.x + t }
        assertTrue(met, "the rocket flew him through the can")
        assertTrue(r.rocketTicks > 0, "still flying")
        assertFalse(r.isTaken(can))
    }

    // ------------------------------------------------------------------ meteors

    /** The meteor of a 60-wide Moon with one at column 30. */
    private fun moonMeteor() = moon(60, ".".repeat(30) + "?").level.entities.single { it.kind == EntityKind.METEOR }

    /**
     * A game started at [start] with the runner put down so this tick's run leaves him at [x]
     * (on the ground by its meteor), then that tick played: the game, its meteor, and whether it was an impact tick.
     */
    private fun meteorTick(start: Int, x: Float): Triple<Game, Entity, Boolean> {
        val g = moon(60, ".".repeat(30) + "?", startTick = start).started()
        val e = g.level.entities.single { it.kind == EntityKind.METEOR }
        assertTrue(g.player.onGround)
        g.player.x = x - Config.RUN_SPEED
        g.step(Input.NONE)
        assertEquals(x, g.player.x, 0.001f)
        return Triple(g, e, Motion.meteorState(e, g.tick) == Motion.Meteor.IMPACT)
    }

    @Test
    fun `a meteor falls with its shadow growing (harmless), then hits, and a row of them is a shower`() {
        assertEquals(EntityKind.METEOR, EntityKind.of('?'))
        val g = moon(40, ".".repeat(20) + "???")
        val row = g.level.entities.filter { it.kind == EntityKind.METEOR }
        val e = row.first()
        val states = (0 until Config.METEOR_PERIOD).map { Motion.meteorState(e, it) }
        assertEquals(Config.METEOR_WARN_TICKS, states.count { it == Motion.Meteor.FALLING })
        assertEquals(Config.METEOR_IMPACT_TICKS, states.count { it == Motion.Meteor.IMPACT })
        // The warning always comes first: every impact follows a whole fall.
        for (k in states.indices) if (states[k] == Motion.Meteor.IMPACT && states[(k - 1 + states.size) % states.size] != Motion.Meteor.IMPACT) {
            for (j in 1..Config.METEOR_WARN_TICKS) assertEquals(Motion.Meteor.FALLING, states[(k - j + states.size) % states.size])
        }
        // The fall's progress grows steadily from the top of the sky to the ground.
        val falls = (0 until Config.METEOR_PERIOD).map { Motion.meteorFall(e, it) }.filter { it >= 0f }
        assertEquals(Config.METEOR_WARN_TICKS, falls.size)
        // Side by side, they hit one after another (a shower), never all at once.
        val impacts = row.map { m -> (0 until Config.METEOR_PERIOD).first { Motion.meteorState(m, it) == Motion.Meteor.IMPACT && Motion.meteorState(m, it - 1) != Motion.Meteor.IMPACT } }
        assertEquals(3, impacts.toSet().size, "$impacts")
    }

    @Test
    fun `a meteor's impact hurts a runner who runs into it, its fall does not`() {
        // Doing nothing, a runner passing under it is hit at some arrivals (as it lands), not at most.
        val hits = (0 until Config.METEOR_PERIOD step 4).count { start ->
            val g = moon(60, ".".repeat(30) + "?", startTick = start).started()
            g.until(600) { player.x > 34 * t }
            g.heartsLost > 0
        }
        assertTrue(hits > 0, "doing nothing, a runner is hit at some arrivals")
        assertTrue(hits < Config.METEOR_PERIOD / 4 / 2, "$hits: but only as it hits, never while it falls or lies quiet")
        // Exactly, in a real game: a runner standing in its cell is hurt on its impact ticks and on no others,
        // whichever tick of its beat he is there on (a fresh game each, so no hurt's blink hides the next).
        var impacts = -1
        for (start in 0 until Config.METEOR_PERIOD) {
            val (g, e, impact) = meteorTick(start, Motion.meteorX(moonMeteor()) + (Config.METEOR_W - Config.PLAYER_W) / 2)
            assertEquals(impact, GameEvent.HURT in g.events, "beat ${Motion.meteorBeat(e, g.tick)}")
            if (impact && impacts < 0) impacts = start
        }
        assertTrue(impacts >= 0)
        // Its edge is the hazards' inset in from the cell's impact: a front just short of it is spared, just past it hurt.
        val mid = impacts + Config.METEOR_IMPACT_TICKS / 2
        val edge = Motion.meteorX(moonMeteor()) + Config.HAZARD_INSET
        val short = meteorTick(mid, edge - 0.5f - Config.PLAYER_W)
        assertTrue(short.third)
        assertFalse(GameEvent.HURT in short.first.events, "hurt short of its edge")
        val past = meteorTick(mid, edge + 0.5f - Config.PLAYER_W)
        assertTrue(GameEvent.HURT in past.first.events, "not hurt past its edge")
        // A held jump clears the impact.
        assertTrue(Config.METEOR_HEIGHT < 2 * t)
    }

    @Test
    fun `the autopilot clears a meteor shower and a rover at every arrival, without throwing`() {
        for (start in 0 until Config.METEOR_PERIOD step 10) {
            val g = moon(120, ".".repeat(30) + "???" + ".".repeat(25) + "-" + ".".repeat(20) + "??", startTick = start)
            val bot = Autopilot(allowThrow = false)
            var n = 0
            while (g.phase == Phase.READY || (g.phase == Phase.RUNNING && g.player.x < 110 * t && n++ < 4000)) g.step(bot.decide(g))
            assertEquals(0, g.heartsLost, "arriving at $start")
        }
    }

    // ------------------------------------------------------------------ rovers

    @Test
    fun `a rover drives back and forth along the ground, pausing at each end`() {
        assertEquals(EntityKind.ROVER, EntityKind.of('-'))
        assertTrue(EntityKind.ROVER.enemy && EntityKind.ROVER.defeatable)
        val g = moon(40, ".".repeat(20) + "-")
        val e = g.level.entities.single { it.kind == EntityKind.ROVER }
        val xs = (0 until Config.ROVER_PERIOD).map { Motion.roverX(e, it) }
        val centre = e.x + (t - Config.ROVER_W) / 2
        assertEquals(centre - Config.ROVER_RANGE, xs.min(), 0.01f)
        assertEquals(centre + Config.ROVER_RANGE, xs.max(), 0.01f)
        // It never jumps: no step bigger than a slow drive.
        for (k in 1 until xs.size) assertTrue(kotlin.math.abs(xs[k] - xs[k - 1]) < 2f, "tick $k")
        // It waits at each end a while.
        assertTrue(xs.count { it == xs.max() } >= Config.ROVER_PERIOD / 6)
        assertTrue(xs.count { it == xs.min() } >= Config.ROVER_PERIOD / 6)
        // On the ground, low: a seed thrown standing hits it.
        val box = Motion.enemyBox(e, 0, null)
        assertEquals(2 * t, box.y)
        assertTrue(box.top > GROUND_TOP + 10f)
    }

    @Test
    fun `a rover hurts a runner who does nothing, and a seed beats it`() {
        val g = moon(80, ".".repeat(30) + "-").started()
        g.until(800) { heartsLost > 0 || player.x > 40 * t }
        assertEquals(1, g.heartsLost)
        val s = moon(80, ".".repeat(30) + "-").started()
        s.until { player.x > 22 * t }
        s.step(Input.THROW)
        s.until(200) { enemiesDefeated > 0 }
        assertTrue(s.isDefeated(s.level.entities.single { it.kind == EntityKind.ROVER }))
    }
}
