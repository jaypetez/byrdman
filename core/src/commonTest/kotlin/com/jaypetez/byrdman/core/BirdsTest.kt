package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.GROUND_TOP
import com.jaypetez.byrdman.core.TestLevels.playOut
import com.jaypetez.byrdman.core.TestLevels.run
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Batch 32: birds with abilities, where they may play, and how they meet power-ups and rides. */
class BirdsTest {
    private val t = Config.TILE
    private val abilities = Bird.entries - Bird.STANDARD

    /** [rows] (top first) over two rows of ground [width] wide; `-` in [ground] is a pit column. */
    private fun level(width: Int, vararg rows: String, ground: String = ""): Level {
        val g = ground.padEnd(width, '#').map { if (it == '-') '.' else '#' }.joinToString("")
        return Level.fromRows(*(rows.map { it.padEnd(width, '.') } + g + g).toTypedArray())
    }

    private fun game(bird: Bird, level: Level = level(400), zen: Boolean = false, iron: Boolean = false) =
        Game.custom(level, bird = bird, zen = zen, iron = iron)

    /**
     * How high a jump from flat ground rises (the top of its arc, over the ground): held for
     * [hold] ticks, then with a double jump pressed [double] ticks after that (0: none) and held.
     */
    private fun jumpHeight(bird: Bird, hold: Int = 1000, double: Int = 0): Float {
        val g = game(bird).started()
        g.until { player.onGround }
        var top = 0f
        var i = 0
        g.step(Input.JUMP)
        while (!g.player.onGround) {
            top = maxOf(top, g.player.y - GROUND_TOP)
            i++
            val held = i < hold || (double > 0 && i >= hold + double)
            g.step(if (held) Input.JUMP else Input.NONE)
        }
        return top
    }

    /**
     * The same paths, to within float rounding: the birds start them at different places along
     * the run (the tough bird is slower getting there), so distances along differ in the last bits.
     */
    private fun assertClose(want: List<Any>, got: List<Any>, what: String) {
        fun nums(x: Any): List<Float> = when (x) {
            is Pair<*, *> -> listOf(x.first as Float, x.second as Float)
            is Triple<*, *, *> -> listOf(x.first as Float, x.second as Float, x.third as Float)
            else -> error("$x")
        }
        assertEquals(want.size, got.size, "$what: length")
        for (i in want.indices) {
            val a = nums(want[i])
            val b = nums(got[i])
            for (k in a.indices) assertEquals(a[k], b[k], 0.01f, "$what: tick $i: ${want[i]} vs ${got[i]}")
        }
    }

    // ------------------------------------------------------------------ the abilities

    @Test
    fun `the high jumper jumps higher its double jump too`() {
        val std = jumpHeight(Bird.STANDARD)
        val hop = jumpHeight(Bird.HOPPER)
        assertTrue(hop > std * 1.2f, "hopper $hop vs standard $std")
        for (bird in Bird.entries - Bird.HOPPER) assertEquals(std, jumpHeight(bird), 0.001f, "$bird jumps as the standard bird does")

        // A held double jump too.
        val stdDouble = jumpHeight(Bird.STANDARD, hold = 15, double = 3)
        assertTrue(jumpHeight(Bird.HOPPER, hold = 15, double = 3) > stdDouble * 1.15f)
        // A tap is still a hop: within a few percent of the standard bird's.
        val stdHop = jumpHeight(Bird.STANDARD, hold = 2)
        assertEquals(stdHop, jumpHeight(Bird.HOPPER, hold = 2), stdHop * 0.05f)
        // Lighter gravity only while held on the way up.
        val g = game(Bird.HOPPER).started()
        g.until { player.onGround }
        g.step(Input.JUMP)
        assertEquals(Config.JUMP_VELOCITY - Config.GRAVITY * Config.HOPPER_RISE, g.player.vy, 0.001f)
        g.run(3, Input.JUMP)
        val v = g.player.vy
        g.step(Input.NONE)
        assertEquals(v * Config.JUMP_CUT - Config.GRAVITY, g.player.vy, 0.001f, "let go, the usual cut and gravity")
    }

    @Test
    fun `the quick dasher's slide is a dash and it runs at the usual pace otherwise`() {
        for (bird in Bird.entries) {
            val g = game(bird).started()
            g.until { player.onGround }
            val x0 = g.player.x
            g.run(10)
            val walk = g.player.x - x0
            g.step(Input.SLIDE)
            val x1 = g.player.x
            g.run(10)
            val slide = g.player.x - x1
            val pace = if (bird == Bird.TOUGH) Config.TOUGH_PACE else 1f
            assertEquals(10 * Config.RUN_SPEED * pace, walk, 0.01f, "$bird walking")
            val dash = if (bird == Bird.DASHER) Config.DASH_FACTOR else pace
            assertEquals(10 * Config.RUN_SPEED * dash, slide, 0.01f, "$bird sliding")
        }
    }

    @Test
    fun `the glider glides while jump is held on the way down and falls as usual when let go`() {
        fun fallSpeeds(bird: Bird, held: Boolean): List<Float> {
            val g = game(bird).started()
            g.until { player.onGround }
            g.step(Input.JUMP)
            g.until { player.vy < 0f }
            val out = ArrayList<Float>()
            while (!g.player.onGround) {
                g.step(if (held) Input.JUMP else Input.NONE)
                out += g.player.vy
            }
            return out
        }
        val glide = fallSpeeds(Bird.GLIDER, held = true)
        assertTrue(glide.all { it >= -Config.GLIDE_FALL - 0.001f }, "never faster than the glide: $glide")
        assertTrue(glide.count { it == -Config.GLIDE_FALL } > 10, "a long glide")
        assertTrue(fallSpeeds(Bird.GLIDER, held = false).any { it < -Config.GLIDE_FALL - 1f }, "let go, it falls")
        assertTrue(fallSpeeds(Bird.STANDARD, held = true).any { it < -Config.GLIDE_FALL - 1f }, "the standard bird can't glide")
    }

    @Test
    fun `the glider crosses a gap a held standard jump falls into`() {
        // A 14-tile pit: a held jump with the double jump falls short for the standard bird.
        val pit = level(120, ground = "#".repeat(20) + "-".repeat(14))
        fun cross(bird: Bird): Game {
            val g = game(bird, pit).started()
            g.until { player.x + Config.PLAYER_W >= 20 * t - 1f }
            g.step(Input.JUMP)
            g.run(20, Input.JUMP)
            g.step(Input.NONE)
            g.step(Input.JUMP)
            g.run(120, Input.JUMP)
            return g
        }
        assertEquals(1, cross(Bird.STANDARD).deaths)
        val glider = cross(Bird.GLIDER)
        assertEquals(0, glider.deaths)
        assertTrue(glider.player.x > 34 * t)
    }

    @Test
    fun `the tough bird has an extra heart and is slower`() {
        val tough = game(Bird.TOUGH)
        assertEquals(Config.MAX_HEARTS + 1, tough.maxHearts)
        assertEquals(Config.MAX_HEARTS + 1, tough.hearts)
        for (bird in Bird.entries - Bird.TOUGH) assertEquals(Config.MAX_HEARTS, game(bird).hearts, "$bird")
        // With the assist's extra hearts too.
        assertEquals(Config.MAX_HEARTS + 3, Game.custom(level(40), assist = Assist(extraHearts = 2), bird = Bird.TOUGH).hearts)
        // Three spikes, each one a hit: the third kills the standard bird, the tough one lives on one heart.
        val spikes = level(300, ".".repeat(20) + "^" + ".".repeat(40) + "^" + ".".repeat(40) + "^")
        for ((bird, dies) in listOf(Bird.STANDARD to 1, Bird.TOUGH to 0)) {
            val g = game(bird, spikes).started()
            g.until(4000) { player.x > 130 * t || deaths > 0 }
            assertEquals(dies, g.deaths, "$bird")
            if (bird == Bird.TOUGH) assertEquals(1, g.hearts)
        }
    }

    @Test
    fun `the dash is only on the ground so sliding off a ledge flies on at the run speed`() {
        // Flat ground to column 30, then a pit: slide just before the edge and run off it.
        val ledge = level(80, ground = "#".repeat(30) + "-".repeat(50))
        val g = game(Bird.DASHER, ledge).started()
        g.until { player.onGround && player.x > 26 * t }
        g.step(Input.SLIDE)
        g.until { !player.onGround }
        assertTrue(g.player.sliding, "still in the slide off the edge")
        repeat(10) {
            val x = g.player.x
            g.step(Input.NONE)
            assertEquals(Config.RUN_SPEED, g.player.x - x, 0.001f, "no dash in the air")
        }
        assertEquals(0, g.dashLeft)
    }

    @Test
    fun `holding slide dashes once for the dash's length and the next dash waits its cooldown`() {
        val g = game(Bird.DASHER).started()
        g.until { player.onGround }
        g.step(Input.SLIDE)
        val speeds = ArrayList<Float>()
        repeat(120) {
            val x = g.player.x
            g.step(Input.SLIDE) // held all the while
            speeds += g.player.x - x
        }
        val dashed = speeds.count { abs(it - Config.RUN_SPEED * Config.DASH_FACTOR) < 0.001f }
        assertTrue(dashed in Config.DASH_TICKS - 1..Config.DASH_TICKS, "dashed $dashed ticks")
        assertEquals(Config.RUN_SPEED, speeds.last(), 0.001f, "held on, it is a plain slide")
        // A slide again straight after a dash, inside its wait: a plain slide.
        val g2 = game(Bird.DASHER).started()
        g2.until { player.onGround }
        g2.step(Input.SLIDE)
        g2.run(Config.DASH_TICKS + 2)
        g2.until { !player.sliding }
        assertTrue(g2.dashWait > 0, "still waiting")
        g2.step(Input.SLIDE)
        var x = g2.player.x
        g2.step(Input.NONE)
        assertEquals(Config.RUN_SPEED, g2.player.x - x, 0.001f, "a slide in the wait is a plain slide")
        g2.until { !player.sliding }
        g2.until { dashWait == 0 }
        g2.step(Input.SLIDE)
        x = g2.player.x
        g2.step(Input.NONE)
        assertEquals(Config.RUN_SPEED * Config.DASH_FACTOR, g2.player.x - x, 0.001f, "after the wait, a dash again")
        // The dash is game state: a copy mid-dash plays on the same.
        val c = g2.copy()
        repeat(20) { g2.step(Input.NONE); c.step(Input.NONE) }
        assertEquals(g2.fingerprint(), c.fingerprint())
    }

    /**
     * How high [bird] goes from a launch by [tile] (a spring 'S', a cloud 'j' or an updraft 'w' at
     * column 30), with jump held all the way from a jump of its own early on: the button is still
     * down when he lands and runs onto the launcher, as a player holding on would have it.
     */
    private fun launchHeight(bird: Bird, tile: Char): Float {
        val lv = if (tile == 'w') {
            val row = ".".repeat(30) + "wwww"
            level(80, row, row, row, row)
        } else {
            Level.fromRows(".".repeat(80), "#".repeat(30) + tile + "#".repeat(49), "#".repeat(80))
        }
        val g = game(bird, lv).started()
        g.until { player.onGround }
        var top = 0f
        var launched = false
        repeat(400) {
            g.step(Input.JUMP)
            if (GameEvent.SPRING in g.events || g.player.x > 29 * t) launched = true
            if (launched) top = maxOf(top, g.player.y)
        }
        assertTrue(launched)
        return top
    }

    @Test
    fun `the high jumper's lighter gravity is for its own jumps only not a spring a cloud or an updraft`() {
        for (tile in listOf('S', 'j', 'w')) {
            val std = launchHeight(Bird.STANDARD, tile)
            assertTrue(std > GROUND_TOP + 2 * t, "'$tile' launches: $std")
            assertEquals(std, launchHeight(Bird.HOPPER, tile), 0.001f, "launched by '$tile'")
        }
        // Its own jump still goes higher, and the flag is game state (written while it rises).
        val g = game(Bird.HOPPER).started()
        g.until { player.onGround }
        g.step(Input.JUMP)
        assertTrue(g.ownJump)
        assertTrue(" hop" in g.fingerprint())
        assertEquals(g.fingerprint(), g.copy().fingerprint())
        // Held on (no new press, so no double jump) past the top of the arc.
        var n = 0
        while (g.player.vy > 0f && n++ < 200) g.step(Input.JUMP)
        g.step(Input.JUMP)
        assertFalse(g.ownJump, "over at the top of the jump")
    }

    @Test
    fun `a flood rises in step with the tough bird's pace and a chasing wall gains on a ride's own speed`() {
        val flood = level(400, ".".repeat(10) + "%" + ".".repeat(369) + "!")
        for (bird in listOf(Bird.STANDARD, Bird.TOUGH)) {
            val g = game(bird, flood).started()
            g.until { floodTick >= 0 }
            g.run(50)
            val rate = if (bird == Bird.TOUGH) Config.FLOOD_RISE * Config.TOUGH_PACE else Config.FLOOD_RISE
            assertEquals(50 * rate, g.floodTop, 0.001f, "$bird")
        }
        // A chase with a mine cart in it: on the cart the wall gains on the ride's speed, on foot on his pace.
        val width = 220
        val chaseRow = (CharArray(width) { c -> if (c == 6) '&' else if (c == 200) '!' else '.' }).concatToString()
        val rideRow = (CharArray(width) { c -> if (c == 30) '2' else if (c == 150) '0' else '.' }).concatToString()
        val lv = Level.fromRows(chaseRow, ".".repeat(width), rideRow, "#".repeat(width), "#".repeat(width))
        val g = game(Bird.TOUGH, lv).started()
        g.until { chasing }
        var c = g.chaseX
        g.step(Input.NONE)
        assertEquals(Config.RUN_SPEED * Config.TOUGH_PACE + Config.CHASE_GAIN, g.chaseX - c, 0.001f, "on foot")
        g.until { ride != null }
        c = g.chaseX
        g.step(Input.NONE)
        assertEquals(Config.RUN_SPEED + Config.CHASE_GAIN, g.chaseX - c, 0.001f, "riding")
    }

    // ------------------------------------------------------------------ where a bird may play

    @Test
    fun `ranked runs use the standard bird whatever is asked for stages practice and Zen the chosen one`() {
        for (bird in abilities) {
            assertEquals(bird, Game.stage("1-1", bird = bird).bird)
            assertEquals(bird, Game.practice("1-1", 1, bird = bird).bird)
            assertEquals(bird, Game.zen(5, bird = bird).bird)
            assertEquals(bird, game(bird).bird)
            // Iron, in any form: one heart, the standard bird.
            assertEquals(Bird.STANDARD, Game.stage("1-1", iron = true, bird = bird).bird)
            assertEquals(Bird.STANDARD, Game.practice("1-1", iron = true, bird = bird).bird)
            val iron = game(bird, iron = true)
            assertEquals(Bird.STANDARD, iron.bird)
            assertEquals(1, iron.maxHearts)
        }
        // Endless, the daily and remixes take no bird at all, and play the standard one.
        assertEquals(Bird.STANDARD, Game.endless(5).bird)
        assertEquals(Bird.STANDARD, Game.daily(Daily.seed(20261128)).bird)
        assertEquals(Bird.STANDARD, Game.remix(Remix.Course.of(482913, 5, listOf(1))).bird)
        assertFalse(Game.endless(5).birdAllowed)
        assertFalse(Game.daily(Daily.seed(20261128)).birdAllowed)
    }

    @Test
    fun `a replay says which bird played and a ranked replay saying another is refused`() {
        for (bird in abilities) {
            val game = Game.stage("1-1", bird = bird)
            val rec = playOut(game, limit = 900)
            val replay = rec.replay()
            assertEquals(bird, replay.bird)
            val text = replay.encode()
            assertTrue(text.endsWith(":${bird.code}"), text.takeLast(30))
            val back = Replay.decode(text)
            assertEquals(replay, back)
            assertEquals(game.fingerprint(), back.play().fingerprint())
            // Played as the standard bird, the same inputs make a different run.
            assertNotEquals(game.fingerprint(), back.copy(bird = Bird.STANDARD).play().fingerprint())
        }
        // Every part together, in order: assist, power-ups, bird.
        val all = Replay(Mode.STAGE, 0, "1-1", listOf(0, 1), Assist(1, true), powerUps = PowerUps(true, 1, 2, 3), bird = Bird.GLIDER)
        assertTrue(all.encode().endsWith(":a1b1:h1s:p123:bglider"), all.encode())
        assertEquals(all, Replay.decode(all.encode()))
        val zen = Replay(Mode.ENDLESS, 7, "endless", listOf(0), zen = true, bird = Bird.TOUGH)
        assertEquals(zen, Replay.decode(zen.encode()))
        assertEquals(Bird.TOUGH, zen.start().bird)
        // A replay from before birds reads as the standard bird.
        assertEquals(Bird.STANDARD, Replay.decode("byrdman2:stage:1-1:a5b3:p000").bird)
        // Damaged, out of order, or a bird where none may play.
        for (bad in listOf(
            "byrdman2:stage:1-1:a5:bnope", "byrdman2:stage:1-1:a5:bstandard", "byrdman2:stage:1-1:a5:bhopper:p000",
            "byrdman2:stage:1-1:a5:bhopper:bglider", "byrdman2:iron:1-1:a5:bhopper", "byrdman2:endless:3:a5:bhopper",
            "byrdman2:daily:3:a5:btough", "byrdman2:remix:5_1_482913:a5:bdasher",
        )) assertFailsWith<IllegalArgumentException>(bad) { Replay.decode(bad) }
    }

    @Test
    fun `a copy and a practice flag keep the bird and play out exactly like the original`() {
        for (bird in abilities) {
            val g = game(bird).started()
            g.run(30)
            val copy = g.copy()
            assertEquals(bird, copy.bird)
            assertEquals(g.fingerprint(), copy.fingerprint())
            val inputs = listOf(Input.JUMP, Input.JUMP, Input.NONE, Input.SLIDE, Input.NONE, Input.JUMP)
            repeat(60) { i -> inputs[i % inputs.size].let { g.step(it); copy.step(it) } }
            assertEquals(g.fingerprint(), copy.fingerprint())

            val practice = Practice(Game.practice("1-1", bird = bird))
            val run = practice.retry()
            run.step(Input.JUMP)
            run.until { player.onGround && tick > 40 }
            assertTrue(practice.drop(run))
            val back = practice.retry()
            assertEquals(bird, back.bird)
            assertEquals(run.fingerprint(), back.fingerprint())
            assertTrue(" bird=${bird.id}" in back.fingerprint())
        }
    }

    @Test
    fun `the standard bird writes nothing new a stage result records the bird only the standard bird earns a time star`() {
        val std = Game.stage("1-1")
        playOut(std)
        assertFalse("bird" in std.fingerprint())
        assertFalse("bird" in std.result.toString())
        assertEquals(Bird.STANDARD, std.result!!.bird)
        val hop = Game.stage("1-1", bird = Bird.HOPPER)
        playOut(hop)
        val r = hop.result!!
        assertEquals(Bird.HOPPER, r.bird)
        assertTrue("bird=hopper" in r.toString())
        // Within the target: the standard bird earns it, another bird never does.
        val fast = StageResult("1-1", 100, 0, 0, 3, 0, 0, 0, targetTicks = 200)
        assertTrue(fast.beatTarget)
        for (bird in abilities) assertFalse(fast.copy(bird = bird).beatTarget, "$bird")
    }

    // ------------------------------------------------------------------ power-ups

    /** Checks [bird]'s ability acts on [g] now (on flat ground, nothing in the way): what each does, measured. */
    private fun assertAbilityActs(bird: Bird, g: Game, what: String) {
        g.until { player.onGround }
        when (bird) {
            Bird.STANDARD -> Unit
            Bird.HOPPER -> {
                g.step(Input.JUMP)
                assertEquals(Config.JUMP_VELOCITY - Config.GRAVITY * Config.HOPPER_RISE, g.player.vy, 0.001f, what)
            }
            Bird.DASHER -> {
                g.step(Input.SLIDE)
                val x = g.player.x
                g.step(Input.NONE)
                assertEquals(g.speed * Config.DASH_FACTOR, g.player.x - x, 0.001f, what)
            }
            Bird.GLIDER -> {
                g.step(Input.JUMP)
                g.run(60, Input.JUMP)
                assertEquals(-Config.GLIDE_FALL, g.player.vy, 0.001f, what)
            }
            Bird.TOUGH -> {
                val x = g.player.x
                g.step(Input.NONE)
                assertEquals(g.speed * Config.TOUGH_PACE, g.player.x - x, 0.001f, what)
                assertEquals(Config.MAX_HEARTS + 1, g.maxHearts, what)
            }
        }
    }

    @Test
    fun `every bird keeps its ability with a magnet or mega running and they last as long as for the standard bird`() {
        for (bird in Bird.entries) for ((kind, ch) in listOf(EntityKind.MAGNET to 'G', EntityKind.MEGA to 'g')) {
            val g = game(bird, level(200, "...$ch")).started()
            g.until { kind == EntityKind.MAGNET && GameEvent.MAGNET in events || kind == EntityKind.MEGA && GameEvent.MEGA in events }
            val ticks = if (kind == EntityKind.MAGNET) g.magnetTicks else g.megaTicks
            assertEquals(if (kind == EntityKind.MAGNET) PowerUps.NONE.magnetTicks else PowerUps.NONE.megaTicks, ticks, "$bird $kind")
            assertAbilityActs(bird, g, "$bird with $kind")
            assertTrue(if (kind == EntityKind.MAGNET) g.magnetTicks > 0 else g.megaTicks > 0, "$bird: still running")
        }
    }

    @Test
    fun `a rocket flies itself the same for every bird at the standard pace taking no jumps dashes or glides`() {
        val inputs = listOf(Input.JUMP, Input.JUMP, Input.SLIDE, Input.NONE, Input.JUMP, Input.NONE)
        fun flight(bird: Bird): List<Pair<Float, Float>> {
            val g = game(bird, level(300, "...y")).started()
            g.until { GameEvent.ROCKET in events }
            val x0 = g.player.x
            val out = ArrayList<Pair<Float, Float>>()
            var i = 0
            while (g.rocketTicks > 0) {
                g.step(inputs[i++ % inputs.size])
                assertTrue(GameEvent.JUMP !in g.events && GameEvent.DOUBLE_JUMP !in g.events && !g.player.sliding, "$bird")
                out += (g.player.x - x0) to g.player.y
            }
            assertEquals(Config.ROCKET_TICKS, i, "$bird: the rocket lasts its usual time")
            return out
        }
        val std = flight(Bird.STANDARD)
        assertEquals(Config.RUN_SPEED * Config.ROCKET_FACTOR * 10, std[9].first, 0.01f)
        for (bird in abilities) assertClose(std.dropLast(1), flight(bird).dropLast(1), "$bird's rocket flight (its last tick lands at his own pace)")
        // And once it ends, the ability is back.
        for (bird in abilities) {
            val g = game(bird, level(300, "...y")).started()
            g.until { GameEvent.ROCKET in events }
            g.until { rocketTicks == 0 }
            assertAbilityActs(bird, g, "$bird after a rocket")
        }
    }

    @Test
    fun `the tough bird's extra heart is filled by a heart pickup and no further`() {
        val g = game(Bird.TOUGH, level(200, ".".repeat(12) + "^" + ".".repeat(20) + "H" + ".".repeat(20) + "H")).started()
        g.until { heartsLost > 0 }
        assertEquals(Config.MAX_HEARTS, g.hearts)
        g.until { GameEvent.HEART in events }
        assertEquals(Config.MAX_HEARTS + 1, g.hearts)
        g.until { player.x > 60 * t }
        assertEquals(Config.MAX_HEARTS + 1, g.hearts, "full: the second heart is left")
    }

    // ------------------------------------------------------------------ rides

    /** Flat ground with a ride from column 10 to 180. */
    private fun rideLevel(marker: Char): Level {
        val width = 220
        val row2 = CharArray(width) { c -> if (c == 10) marker else if (c == 180) '0' else '.' }
        val ground = "#".repeat(width)
        return Level.fromRows((row2).concatToString(), ground, ground)
    }

    @Test
    fun `while riding no bird's ability acts every ride moving each bird exactly as the standard one`() {
        val pattern = listOf(Input.JUMP, Input.JUMP, Input.JUMP, Input.NONE, Input.SLIDE, Input.NONE, Input.NONE, Input.JUMP, Input.NONE)
        for (kind in RideKind.entries) {
            val marker = when (kind) {
                RideKind.GLIDER -> '1'
                RideKind.CART -> '2'
                RideKind.BOARD -> '3'
                RideKind.BUBBLE -> '4'
            }
            fun ride(bird: Bird): List<Triple<Float, Float, Float>> {
                val g = game(bird, rideLevel(marker)).started()
                g.until { ride != null }
                val x0 = g.player.x
                val out = ArrayList<Triple<Float, Float, Float>>()
                for (i in 0 until 200) {
                    g.step(pattern[i % pattern.size])
                    assertEquals(kind, g.ride, "$bird on $kind at $i")
                    out += Triple(g.player.x - x0, g.player.y, g.player.vy)
                }
                if (bird == Bird.TOUGH) assertEquals(Config.MAX_HEARTS + 1, g.maxHearts, "the extra heart stays on a ride")
                return out
            }
            val std = ride(Bird.STANDARD)
            for (bird in abilities) assertClose(std, ride(bird), "$bird on a $kind")
        }
    }

    @Test
    fun `a dash running into a ride ends there and the dasher dashes again once off it`() {
        val g = game(Bird.DASHER, rideLevel('2')).started()
        g.until { player.onGround && player.x > 8 * t }
        g.step(Input.SLIDE)
        g.until { ride != null }
        assertFalse(g.player.sliding)
        g.until(4000) { ride == null && player.onGround }
        assertAbilityActs(Bird.DASHER, g, "after the ride")
    }

    // ------------------------------------------------------------------ feathers (batch 27)

    @Test
    fun `every bird collects feathers on a feather run and its result records both`() {
        // Tier-1 feathers in the run's path (row 2) at columns 8 and 30, one at a held jump's height at 50, and the flag.
        val top = ".".repeat(50) + "5" + ".".repeat(29)
        val path = "........5.....................5................................F........."
        val lvl = Level.fromRows(top.padEnd(80, '.'), ".".repeat(80), ".".repeat(80), path.padEnd(80, '.'), "#".repeat(80), "#".repeat(80))
        for (bird in Bird.entries) {
            val g = Game.custom(lvl, featherTier = 1, bird = bird).started()
            assertEquals(3, g.feathers.size)
            g.until { player.x > 40 * t }
            assertEquals(0b011, g.feathersTaken, "$bird runs through the two low ones")
            // The high one: the feather-hunting autopilot jumps for it, with this bird's own moves.
            val bot = Autopilot(hunt = true)
            var n = 0
            while (n++ < 3000 && g.phase != Phase.FINISHED) g.step(bot.decide(g))
            val r = g.result!!
            assertEquals(0b111, r.feathers, "$bird got the high one too")
            assertEquals(bird, r.bird)
            assertEquals(1, r.featherTier)
            assertTrue(r.featherTierComplete)
        }
    }

    // ------------------------------------------------------------------ content

    @JvmOnly
    @Test
    fun `the autopilot finishes every world stage with every bird`() {
        val stages = Content.default.stages.filter { !it.id.startsWith("0-") }
        val failures = abilities.flatMap { b -> stages.map { b to it.id } }.parMap { (bird, id) ->
            val g = Game.stage(id, bird = bird)
            playOut(g)
            if (g.result == null) "$bird on $id: ${g.phase} at x=${g.player.x}" else null
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }
}
