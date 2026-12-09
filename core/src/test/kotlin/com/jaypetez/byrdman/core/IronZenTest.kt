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
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Iron stages (one heart, one life) and Zen (no damage, no score, no game over). */
class IronZenTest {
    private fun ironFlat(width: Int, vararg above: String, assist: Assist = Assist.NONE): Game {
        val pad = above.map { it.padEnd(width, '.') }
        return Game.custom(Level.fromRows(*(pad + "#".repeat(width) + "#".repeat(width)).toTypedArray()), assist = assist, iron = true)
    }

    // ------------------------------------------------------------------ Iron

    @Test
    fun `Iron has one heart, even with the extra-hearts assist`() {
        assertEquals(1, ironFlat(40).maxHearts)
        assertEquals(1, ironFlat(40).hearts)
        val assisted = ironFlat(40, assist = Assist(extraHearts = 2))
        assertEquals(1, assisted.maxHearts)
        assertEquals(1, assisted.hearts)
        assertEquals(3, Game.stage("1-1").maxHearts)
        assertEquals(1, Game.stage("1-1", iron = true).maxHearts)
    }

    @Test
    fun `one hit in Iron ends the run, it does not respawn at a checkpoint`() {
        val g = ironFlat(120, ".....K" + ".".repeat(10) + "^").started()
        g.until { GameEvent.CHECKPOINT in events }
        g.until { GameEvent.DIED in events }
        assertEquals(Phase.GAME_OVER, g.phase)
        assertEquals(DeathCause.HEARTS, g.deathCause)
        assertEquals(0, g.hearts)
        assertEquals(1, g.deaths)
        g.run(200)
        assertEquals(Phase.GAME_OVER, g.phase, "no respawn on its own")
    }

    @Test
    fun `a tap after Iron's game over restarts the same stage from the very start`() {
        val g = Game.stage("1-1", iron = true)
        val level = g.level
        val startX = g.player.x
        g.started()
        g.until(5000) { GameEvent.DIED in events }
        assertEquals(Phase.GAME_OVER, g.phase)
        g.step(Input.JUMP) // too soon: ignored
        g.step(Input.NONE)
        assertEquals(Phase.GAME_OVER, g.phase)
        g.run(Config.RESTART_DELAY_TICKS)
        g.step(Input.JUMP)
        assertEquals(Phase.RUNNING, g.phase)
        assertTrue(level === g.level, "the same stage, not a new level")
        assertEquals(1, g.runIndex)
        assertEquals(0, g.tick)
        assertEquals(1, g.hearts)
        assertEquals(0, g.deaths)
        assertTrue(g.player.x - startX < 3f, "back at the start: ${g.player.x} vs $startX")
    }

    @Test
    fun `heart pickups are left alone in Iron`() {
        val g = ironFlat(60, "......H").started()
        g.until { player.x > 9 * Config.TILE }
        assertFalse(GameEvent.HEART in g.events)
        assertEquals(1, g.hearts)
        assertTrue(g.level.entities.none { it.kind == EntityKind.HEART && g.isTaken(it) })
    }

    @Test
    fun `an Iron clear is marked iron, and only an unassisted one is an Iron clear`() {
        val g = Game.stage("0-1", iron = true)
        playOut(g)
        val r = g.result!!
        assertTrue(r.iron)
        assertTrue(r.ironClear)
        assertEquals(0, r.heartsLost)
        assertFalse(r.copy(assisted = true).ironClear)
        assertFalse(Game.stage("0-1").also { playOut(it) }.result!!.iron)
        val slowed = Game.stage("0-1", iron = true).also { it.markSlowed() }
        playOut(slowed)
        assertFalse(slowed.result!!.ironClear, "a slowed Iron run is assisted")
    }

    @Test
    fun `extra hearts are dropped in Iron, so an Iron clear with them set still counts, a slowed one does not`() {
        val g = Game.stage("0-1", assist = Assist(extraHearts = 2), iron = true)
        assertEquals(Assist.NONE, g.assist)
        playOut(g)
        val r = g.result!!
        assertFalse(r.assisted)
        assertTrue(r.ironClear)
        // A replay recorded with extra hearts plays the same unassisted Iron game.
        val back = Replay(Mode.STAGE, 0, "0-1", emptyList(), Assist(2, false), iron = true).start()
        assertEquals(Assist.NONE, back.assist)
        assertEquals(Assist(0, true), Game.stage("0-1", assist = Assist(2, true), iron = true).assist)
    }

    @Test
    fun `shields are left alone in Iron, so one hit still ends the run`() {
        val g = ironFlat(80, "....P" + ".".repeat(8) + "^").started()
        g.until(500) { GameEvent.DIED in events || phase != Phase.RUNNING }
        assertFalse(g.shield)
        assertTrue(g.level.entities.none { it.kind == EntityKind.SHIELD && g.isTaken(it) })
        assertEquals(Phase.GAME_OVER, g.phase)
        // Outside Iron the same shield is taken and soaks the hit.
        val plain = Game.custom(Level.fromRows(*(listOf(("....P" + ".".repeat(8) + "^").padEnd(80, '.')) + "#".repeat(80) + "#".repeat(80)).toTypedArray())).started()
        plain.until { GameEvent.SHIELD_BREAK in events }
        assertEquals(Config.MAX_HEARTS, plain.hearts)
    }

    @Test
    fun `a Zen replay of a hand-made level keeps its id and refuses to play as Endless`() {
        val level = Level.fromRows("." .repeat(60), "#".repeat(60), "#".repeat(60))
        val rec = Recorder(Game.custom(level, zen = true))
        repeat(30) { rec.step(Input.NONE) }
        val text = rec.replay().encode()
        assertTrue(text.startsWith("byrdman2:zen:custom:"), text)
        val back = Replay.decode(text)
        assertEquals(Game.CUSTOM, back.stageId)
        assertTrue(back.zen)
        assertFailsWith<IllegalArgumentException> { back.play() }
        assertEquals(rec.game.fingerprint(), back.playOn(Game.custom(level, zen = true)).fingerprint())
    }

    @Test
    fun `Iron is for stages and Zen for Endless only`() {
        assertFailsWith<IllegalArgumentException> { Replay(Mode.ENDLESS, 1, "endless", emptyList(), iron = true).start() }
        assertFailsWith<IllegalArgumentException> { Replay(Mode.STAGE, 0, "1-1", emptyList(), zen = true).start() }
    }

    // ------------------------------------------------------------------ Zen

    @Test
    fun `Zen never loses a heart, never scores and never ends, over a long run of clumsy hops`() {
        val g = Game.zen(7).started()
        var died = 0
        // A careless player: hops and throws on a fixed beat, whatever is ahead.
        repeat(60 * 60 * 3) { t ->
            g.step(Input(jumpHeld = t % 50 < 12, throwSeed = t % 50 == 30))
            assertFalse(GameEvent.HURT in g.events)
            if (GameEvent.DIED in g.events) died++
            assertNotEquals(Phase.GAME_OVER, g.phase)
            assertEquals(Config.MAX_HEARTS, g.hearts)
            assertEquals(0, g.score)
        }
        assertEquals(0, g.heartsLost)
        assertTrue(g.zenHits > 0, "it ran into things")
        assertTrue(died > 0, "it fell and came back")
        assertEquals(0, g.best)
        assertEquals(0, g.recordScore)
        assertTrue(g.distance > 100 * Config.TILE, "it keeps going: ${g.distance} deaths=${g.deaths} hits=${g.zenHits} cause=${g.deathCause}\n${AsciiRenderer.render(g)}")
    }

    @Test
    fun `a Zen hit does no damage, and a fall puts you back on firm ground just behind`() {
        // Spikes, then a wide pit.
        val width = 120
        val top = ".".repeat(width)
        val spikes = (".".repeat(10) + "^").padEnd(width, '.')
        val ground = "#".repeat(30) + ".".repeat(8) + "#".repeat(width - 38)
        val level = Level.fromRows(top, spikes, ground, ground)
        val g = Game.custom(level, zen = true).started()
        g.until { zenHits > 0 }
        assertEquals(Config.MAX_HEARTS, g.hearts)
        assertTrue(g.invincibleTicks > 0, "it blinks")
        g.until { GameEvent.DIED in events }
        assertEquals(Phase.RESPAWNING, g.phase)
        g.until { phase == Phase.RUNNING }
        assertTrue(g.player.x < 30 * Config.TILE - 3 * Config.TILE, "behind the edge with room to run: ${g.player.x}")
        assertTrue(g.player.x > 20 * Config.TILE, "just behind, not back at the start: ${g.player.x}")
        assertEquals(GROUND_TOP, g.player.y)
        assertTrue(g.player.onGround)
    }

    /**
     * The device test's clumsy player: hold 12 ticks of every 50, throw on the 30th, whatever is
     * ahead. A copy of `clumsyBeat` in the app's IronZenE2ETest (the modules can't share test
     * code): both copies check their 90 s of inputs against [BEAT_CHECKSUM], so changing either
     * one alone fails a test.
     */
    private fun clumsyBeat(t: Int) = Input(jumpHeld = t % 50 < 12, throwSeed = t % 50 == 30)

    /** A checksum of [inputs]' codes, in order (the same sum as in IronZenE2ETest). */
    private fun beatChecksum(inputs: List<Input>): Long = inputs.fold(17L) { h, i -> h * 31 + i.code }

    @Test
    fun `the clumsy beat is the one the device test plays`() {
        assertEquals(BEAT_CHECKSUM, beatChecksum(List(90 * 60) { clumsyBeat(it) }))
    }

    @Test
    fun `on the device test's pinned seed the clumsy beat takes hits, falls, and still gets far`() {
        // IronZenE2ETest plays this beat with real gestures on Zen seed 7 for 90 s (issue #53).
        val g = Game.zen(7)
        repeat(90 * 60) { t -> g.step(clumsyBeat(t)) }
        assertTrue(g.zenHits > 0, "hits ${g.zenHits}")
        assertTrue(g.deaths > 0, "falls ${g.deaths}")
        assertEquals(Config.MAX_HEARTS, g.hearts)
        assertTrue(g.distance > 100 * Config.TILE, "well past the device test's 50 tiles: ${g.distance}")
    }

    @Test
    fun `Zen's safe respawn never traps a player who looks ahead`() {
        // Issue #53: a blind beat can fall into the same pit again and again from the same respawn
        // spot (seed 3625458313400 is the one seen on a device). A player who looks at what is ahead
        // (the autopilot) gets past from that very spot, with no fall, every time.
        for (seed in listOf(3625458313400L, 2L, 34L, 39L, 53L)) {
            val g = Game.zen(seed)
            var falls = 0
            var fellAt = 0f
            var t = 0
            // Capped, so a level or respawn change that stops the falls fails here instead of hanging.
            while (!(falls >= 3 && g.phase == Phase.RUNNING) && t < 60 * 600) {
                g.step(clumsyBeat(t++))
                if (GameEvent.DIED in g.events) { falls++; fellAt = g.player.x }
            }
            assertTrue(falls >= 3 && g.phase == Phase.RUNNING, "seed $seed: the beat fell only $falls times in $t ticks (phase ${g.phase})")
            // The beat really is stuck here: three more tries, three more falls at the same spot.
            val blind = g.copy()
            var again = 0
            repeat(3 * 50 * 6) { blind.step(clumsyBeat(t + it)); if (GameEvent.DIED in blind.events) again++ }
            assertTrue(again >= 3 && blind.player.x < fellAt + 4 * Config.TILE, "seed $seed: the beat is stuck ($again falls)")
            val bot = Autopilot()
            repeat(600) {
                g.step(bot.decide(g))
                assertFalse(GameEvent.DIED in g.events, "seed $seed: fell from the respawn at ${g.player.x}")
            }
            assertTrue(g.player.x > fellAt + 20 * Config.TILE, "seed $seed: got past the pit at $fellAt (${g.player.x})")
        }
    }

    @Test
    fun `Zen runs at the start speed, Endless speeds up`() {
        val zen = Game.zen(3).started()
        val endless = Game.endless(3).started()
        zen.run(3000)
        endless.run(3000)
        assertEquals(Config.RUN_SPEED, zen.speed)
        assertTrue(endless.speed > Config.RUN_SPEED || endless.phase == Phase.GAME_OVER)
    }

    // ------------------------------------------------------------------ copies and replays

    @Test
    fun `copy and fingerprint keep Iron and Zen`() {
        val iron = Game.stage("1-1", iron = true).started()
        iron.run(400)
        val ironCopy = iron.copy()
        assertTrue(ironCopy.iron)
        assertEquals(iron.fingerprint(), ironCopy.fingerprint())
        assertNotEquals(Game.stage("1-1").fingerprint(), Game.stage("1-1", iron = true).fingerprint())

        val zen = Game.zen(5).started()
        zen.run(2000)
        val zenCopy = zen.copy()
        assertTrue(zenCopy.zen)
        assertEquals(zen.fingerprint(), zenCopy.fingerprint())
        repeat(1500) { zen.step(Input.NONE); zenCopy.step(Input.NONE) }
        assertEquals(zen.fingerprint(), zenCopy.fingerprint())
        assertNotEquals(Game.endless(5).fingerprint(), Game.zen(5).fingerprint())
    }

    @Test
    fun `Iron and Zen replays round-trip through text and play back exactly`() {
        val iron = Recorder(Game.stage("0-2", iron = true))
        val bot = Autopilot()
        repeat(1500) { iron.step(bot.decide(iron.game)) }
        val ironText = iron.replay().encode()
        assertTrue(ironText.startsWith("byrdman2:iron:0-2:"), ironText.take(30))
        val ironBack = Replay.decode(ironText)
        assertTrue(ironBack.iron && !ironBack.zen)
        assertEquals(iron.game.fingerprint(), ironBack.play().fingerprint())

        val zen = Recorder(Game.zen(11))
        val bot2 = Autopilot()
        repeat(2500) { zen.step(bot2.decide(zen.game)) }
        val zenText = zen.replay().encode()
        assertTrue(zenText.startsWith("byrdman2:zen:11:"), zenText.take(30))
        val zenBack = Replay.decode(zenText)
        assertTrue(zenBack.zen && !zenBack.iron)
        assertEquals(zen.game.fingerprint(), zenBack.play().fingerprint())

        // Assisted variants keep both parts.
        val assisted = Replay(Mode.STAGE, 0, "1-1", listOf(1, 0), Assist(1, true), iron = true)
        assertEquals(assisted, Replay.decode(assisted.encode()))
        // Plain replays read as before.
        assertEquals(Replay(Mode.STAGE, 0, "1-1", listOf(0, 0)), Replay.decode("byrdman2:stage:1-1:a2"))
    }

    private companion object {
        /** 90 s of the clumsy beat; IronZenE2ETest.BEAT_CHECKSUM must be the same number. */
        const val BEAT_CHECKSUM = -6884526606583123871L
    }
}
