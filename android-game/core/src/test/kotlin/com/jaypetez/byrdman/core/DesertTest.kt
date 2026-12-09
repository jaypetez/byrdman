package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.GROUND_TOP
import com.jaypetez.byrdman.core.TestLevels.flat
import com.jaypetez.byrdman.core.TestLevels.playOut
import com.jaypetez.byrdman.core.TestLevels.run
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** World 4's desert: quicksand, cacti, scorpions and tumbleweeds. */
class DesertTest {
    private val t = Config.TILE

    /** Flat ground [width] wide whose top row is quicksand from column [from] to [to] (exclusive). */
    private fun sandLevel(from: Int, to: Int, width: Int = 300): Game {
        val top = (0 until width).joinToString("") { if (it in from until to) "s" else "#" }
        return Game.fromRows(".".repeat(width - 5) + "F....", top, "#".repeat(width))
    }

    /** From a running start on the ground: how high a full held jump rises. */
    private fun jumpHeight(g: Game): Float {
        g.until { player.onGround }
        val y0 = g.player.y
        var top = y0
        g.step(Input.JUMP)
        repeat(60) {
            g.step(Input.JUMP)
            top = maxOf(top, g.player.y)
        }
        return top - y0
    }

    // ------------------------------------------------------------------ quicksand

    @Test
    fun `quicksand slows the run and lowers the jump, and plain ground is untouched`() {
        val sand = sandLevel(4, 200).started()
        val plain = flat(300).started()
        sand.run(60)
        plain.run(60)
        assertEquals(-Config.QUICKSAND_SLOW, sand.player.drift)
        assertEquals(0f, plain.player.drift)
        assertTrue(sand.distance < plain.distance - 30f, "sand ${sand.distance} vs plain ${plain.distance}")
        val sandJump = jumpHeight(sandLevel(4, 200).started().apply { run(10) })
        val plainJump = jumpHeight(flat(300).started().apply { run(10) })
        assertTrue(sandJump < plainJump * 0.75f, "a jump from sand rises $sandJump, from ground $plainJump")
        assertTrue(sandJump > 2 * t, "but still clears a cactus: $sandJump")
    }

    @Test
    fun `standing on quicksand too long swallows you, even through a shield or a blink`() {
        val g = sandLevel(4, 250, width = 300).started()
        g.until { player.sink > 0 }
        val sunk = g.tick
        g.until(limit = 300) { phase == Phase.RESPAWNING }
        assertEquals(DeathCause.SUNK, g.deathCause)
        assertEquals(Config.QUICKSAND_SINK_TICKS, g.tick - sunk + 1)
        assertEquals(Config.MAX_HEARTS, g.hearts + 0, "no heart is lost: it swallows you whole")
        g.until { phase == Phase.RUNNING }
        assertEquals(0, g.player.sink, "a respawn climbs out")
        // A shield doesn't save you.
        val shielded = Game.fromRows("....P" + ".".repeat(295), "#".repeat(10) + "s".repeat(240) + "#".repeat(50), "#".repeat(300)).started()
        shielded.until { shield }
        shielded.until(limit = 400) { phase == Phase.RESPAWNING }
        assertEquals(DeathCause.SUNK, shielded.deathCause)
    }

    @Test
    fun `off the sand you climb back out, so hops carry you across a long bed`() {
        val g = sandLevel(4, 40).started()
        g.until { player.sink >= 30 }
        g.step(Input.JUMP)
        g.step(Input.JUMP)
        g.until { player.sink == 0 || player.onGround }
        assertTrue(g.player.sink < 30, "climbing out in the air: ${g.player.sink}")
        // The autopilot hops a bed far too long to wade, with no hit and no death.
        val bed = sandLevel(4, 60, width = 120)
        val walk = bed.copy().started().apply { until(limit = 400) { phase != Phase.RUNNING } }
        assertEquals(DeathCause.SUNK, walk.deathCause, "wading it is death")
        playOut(bed, limit = 60 * 60)
        val r = assertNotNull(bed.result, "hopped across: ${bed.phase}\n${AsciiRenderer.render(bed)}")
        assertTrue(r.flawless)
    }

    @Test
    fun `quicksand is ground, it stops seeds, and a level without it never sinks`() {
        assertTrue(Tile.QUICKSAND.solid && Tile.QUICKSAND.standable)
        assertEquals(Tile.QUICKSAND, Tile.of('s'))
        val g = sandLevel(4, 200).started()
        g.run(20)
        assertEquals(GROUND_TOP, g.player.y)
        val wall = Game.fromRows("......s.......", "......s.......", "##############", "##############").started()
        wall.step(Input.THROW)
        wall.run(30)
        assertTrue(wall.seedsInFlight.isEmpty(), "the seed stopped at the sand")
        val plain = Game.stage("1-1")
        var n = 0
        while (plain.phase != Phase.FINISHED && n++ < 60 * 120) {
            plain.step(if (n % 50 < 10) Input.JUMP else Input.NONE)
            assertEquals(0, plain.player.sink)
        }
        assertFalse(",sk=" in plain.fingerprint())
    }

    // ------------------------------------------------------------------ cacti

    @Test
    fun `a cactus hurts like a tall spike, stacked ones all the way up, and a hop clears one`() {
        assertEquals(Tile.CACTUS, Tile.of('|'))
        assertFalse(Tile.CACTUS.solid || Tile.CACTUS.standable)
        val g = flat(60, ".".repeat(20) + "|").started()
        g.until { GameEvent.HURT in events }
        assertEquals(Config.MAX_HEARTS - 1, g.hearts)
        // Jumping at a stacked pair: a hop that clears one tile of cactus still hits the second.
        val tall = flat(60, ".".repeat(20) + "|", ".".repeat(20) + "|").started()
        tall.until { player.x + Config.PLAYER_W > 18 * t }
        tall.step(Input.JUMP); tall.step(Input.JUMP); tall.step(Input.NONE)
        tall.until(limit = 120) { GameEvent.HURT in events || player.x > 22 * t }
        assertTrue(tall.heartsLost == 1, "the upper cactus hurts too")
        // A held jump clears a single cactus.
        val hop = flat(60, ".".repeat(20) + "|").started()
        hop.until { player.x + Config.PLAYER_W > 17 * t }
        repeat(12) { hop.step(Input.JUMP) }
        hop.until(limit = 200) { player.x > 25 * t }
        assertEquals(0, hop.heartsLost)
    }

    // ------------------------------------------------------------------ scorpions

    @Test
    fun `a scorpion paces back and forth on the ground, hurts, and a seed or a hop deals with it`() {
        assertTrue(EntityKind.SCORPION.enemy && EntityKind.SCORPION.defeatable)
        val g = flat(120, ".".repeat(40) + "k").started()
        val k = g.level.entities.single { it.kind == EntityKind.SCORPION }
        val xs = (0 until Config.SCORPION_PERIOD).map { Motion.scorpionX(k, it) }
        val mid = k.x + (t - Config.SCORPION_W) / 2
        assertEquals(mid + Config.SCORPION_RANGE, xs.max(), 0.5f)
        assertEquals(mid - Config.SCORPION_RANGE, xs.min(), 0.5f)
        assertTrue(Motion.scorpionFacing(k, 0) != Motion.scorpionFacing(k, Config.SCORPION_PERIOD / 2))
        // Over 300 real ticks of the game it stays on the ground and paces both ways along it.
        val seen = HashSet<Float>()
        repeat(300) {
            g.step(Input.NONE)
            val b = g.enemyBox(k)
            assertEquals(k.y, b.y, "on the ground at tick ${g.tick}")
            assertEquals(Motion.scorpionX(k, g.tick), b.x)
            seen += b.x
        }
        assertTrue(seen.max() - seen.min() > 2 * Config.SCORPION_RANGE - 1f, "it paced its whole range: ${seen.min()}..${seen.max()}")
        assertEquals(1, g.heartsLost, "and ran into the runner who did nothing")
        // A seed defeats it.
        val shot = flat(120, ".".repeat(40) + "k").started()
        shot.until { player.x > 30 * t }
        shot.step(Input.THROW)
        shot.until(limit = 120) { GameEvent.DEFEAT in events }
        assertTrue(shot.isDefeated(k))
        // The dodging autopilot hops it with no seed.
        val hop = flat(120, ".".repeat(40) + "k").started()
        val bot = Autopilot(allowThrow = false)
        while (hop.player.x < 60 * t && hop.phase == Phase.RUNNING) hop.step(bot.decide(hop))
        assertEquals(0, hop.heartsLost)
        assertFalse(hop.isDefeated(hop.level.entities.single { it.kind == EntityKind.SCORPION }))
    }

    // ------------------------------------------------------------------ tumbleweeds

    @Test
    fun `a tumbleweed waits, then rolls at you bouncing when you come near, and hurts`() {
        val g = flat(200, ".".repeat(80) + "O").started()
        val w = g.level.entities.single { it.kind == EntityKind.TUMBLEWEED }
        assertNull(g.rollStart(w))
        val sitting = g.tumbleBox(w)
        g.run(30)
        assertEquals(sitting, g.tumbleBox(w), "it sits still until you are near")
        g.until { rollStart(w) != null }
        // At its lead, at the run speed.
        assertTrue(w.x - g.player.x <= Config.TUMBLE_LEAD_TICKS * Config.RUN_SPEED + 0.01f)
        assertTrue(w.x - g.player.x > Config.TUMBLE_LEAD_TICKS * Config.RUN_SPEED - Config.RUN_SPEED - 0.01f)
        val x0 = g.tumbleBox(w).x
        val heights = ArrayList<Float>()
        repeat(Config.TUMBLE_BOUNCE) {
            g.step(Input.NONE)
            heights += g.tumbleBox(w).y - w.y
        }
        assertEquals(x0 - Config.TUMBLE_SPEED * Config.TUMBLE_BOUNCE, g.tumbleBox(w).x, 0.01f)
        assertTrue(heights.max() > Config.TUMBLE_HOP * 0.9f && heights.min() < 1f, "it bounces: $heights")
        g.until(limit = 200) { GameEvent.HURT in events }
        assertEquals(1, g.heartsLost)
    }

    @Test
    fun `a tumbleweed is hopped, blows away after its range or over a pit, and is back after a respawn`() {
        val bot = Autopilot(allowThrow = false)
        val hop = flat(200, ".".repeat(80) + "O").started()
        while (hop.player.x < 120 * t && hop.phase == Phase.RUNNING) hop.step(bot.decide(hop))
        assertEquals(0, hop.heartsLost)
        val w = hop.level.entities.single { it.kind == EntityKind.TUMBLEWEED }
        hop.until(limit = 2000) { tumbleGone(w) }
        assertTrue(Config.TUMBLE_SPEED * (hop.tick - hop.rollStart(w)!!) > Config.TUMBLE_RANGE - 2f)
        // Over a pit it is gone at once (it never floats), once it has rolled past the edge.
        val pit = Game.fromRows(".".repeat(40) + "O" + ".".repeat(59), "#".repeat(30) + "...." + "#".repeat(66), "#".repeat(30) + "...." + "#".repeat(66))
        pit.started()
        val pw = pit.level.entities.single { it.kind == EntityKind.TUMBLEWEED }
        pit.until { rollStart(pw) != null }
        assertFalse(pit.tumbleGone(pw))
        while (!pit.tumbleGone(pw)) pit.step(Input.JUMP.takeIf { pit.tick % 40 < 12 } ?: Input.NONE)
        assertTrue(pit.tumbleBox(pw).x + Config.TUMBLE_SIZE / 2 < 34 * t, "gone over the pit at ${pit.tumbleBox(pw).x}")
        // Into a step of higher ground it stops (it never rolls through rock), before it is inside it.
        // (The bird is held up by the step, so the weed meets the step, not him.)
        val step = Game.fromRows(".".repeat(30) + "#" + ".".repeat(5) + "O" + ".".repeat(63), "#".repeat(100), "#".repeat(100))
        step.started()
        val sw = step.level.entities.single { it.kind == EntityKind.TUMBLEWEED }
        step.until { rollStart(sw) != null }
        var n = 0
        while (!step.tumbleGone(sw)) {
            assertTrue(step.tumbleBox(sw).x > 31 * t - Config.TUMBLE_SPEED - 0.01f, "rolled into the step at ${step.tumbleBox(sw).x}")
            step.step(Input.NONE)
            assertTrue(n++ < 200, "never stopped")
        }
        // A respawn puts it back in its cell.
        val g = flat(200, "........K" + ".".repeat(71) + "O").started()
        val tw = g.level.entities.single { it.kind == EntityKind.TUMBLEWEED }
        g.until(limit = 3000) { phase == Phase.RESPAWNING }
        g.until { phase == Phase.RUNNING }
        assertNull(g.rollStart(tw))
        assertFalse("rolls=" in g.fingerprint())
    }

    // ------------------------------------------------------------------ determinism

    /** One level with every desert thing on it; you die in it with no input. */
    private fun desertLevel(): Game {
        val c = Content.default
        return Game.custom(Level.of(listOf("start", "quicksand_bed", "tumble_scorpion", "cactus_garden", "quicksand_cactus", "tumble_run", "finish").map(c::chunk)))
    }

    @Test
    fun `the desert replays exactly, and a copy plays out like the original, through a death and a respawn`() {
        val r = Random(23)
        var held = false
        val inputs = List(3000) { i ->
            if (r.nextInt(9) == 0) held = !held
            if (i in 40..500) Input.NONE else Input(held, slide = r.nextInt(50) == 0, throwSeed = r.nextInt(40) == 0)
        }
        val rec = Recorder(desertLevel())
        var copy: Game? = null
        var copyAt = -1
        var sawSink = false
        var sawRoll = false
        inputs.forEachIndexed { i, input ->
            rec.step(input)
            val g = rec.game
            sawSink = sawSink || g.player.sink > 0
            sawRoll = sawRoll || "rolls=" in g.fingerprint()
            if (copy == null && g.player.sink > 20) {
                copy = g.copy()
                copyAt = i
                assertEquals(g.fingerprint(), copy!!.fingerprint())
                assertTrue(",sk=" in g.fingerprint())
            }
        }
        assertTrue(sawSink && sawRoll, "sink $sawSink, roll $sawRoll")
        assertTrue(rec.game.deaths >= 1, "a death")
        val c = assertNotNull(copy)
        inputs.drop(copyAt + 1).forEach(c::step)
        assertEquals(rec.game.fingerprint(), c.fingerprint(), "copy diverged")
        assertEquals(rec.game.fingerprint(), Replay.decode(rec.replay().encode()).playOn(desertLevel()).fingerprint(), "replay diverged")
    }

    @Test
    fun `a copy mid-roll, mid-sink and next to a scorpion plays out exactly`() {
        val g = desertLevel().started()
        val bot = Autopilot()
        var n = 0
        while (n++ < 60 * 60 && !(g.fingerprint().contains("rolls=") && g.player.sink > 0)) g.step(bot.decide(g))
        val c = g.copy()
        assertEquals(g.fingerprint(), c.fingerprint())
        repeat(1200) { val i = bot.decide(g); g.step(i); c.step(i) }
        assertEquals(g.fingerprint(), c.fingerprint())
    }
}
