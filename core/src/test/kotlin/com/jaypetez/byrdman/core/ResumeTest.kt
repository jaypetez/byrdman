package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** #246: a paused stage run kept as a [ResumePoint] and played on from its last checkpoint. */
class ResumeTest {
    /** Plays [g] with the autopilot until [cond] holds (or it stops running). */
    private fun playUntil(g: Game, limit: Int = 20_000, cond: (Game) -> Boolean) {
        val bot = Autopilot()
        var n = 0
        while (!cond(g) && g.phase != Phase.FINISHED && g.phase != Phase.GAME_OVER) {
            g.step(bot.decide(g))
            check(n++ < limit) { "never got there" }
        }
    }

    private fun checkpoints(g: Game) = g.level.entities.filter { it.kind == EntityKind.CHECKPOINT }.sortedBy { it.x }

    /** A 1-1 run past its first checkpoint, with some coins, held there. */
    private fun pastFirstCheckpoint(): Game {
        val g = Game.stage("1-1")
        val first = checkpoints(g).first()
        playUntil(g) { it.player.x > first.x + 3 * Config.TILE && it.coinsCollected > 0 }
        assertEquals(Phase.RUNNING, g.phase)
        return g
    }

    @Test
    fun `a run past a checkpoint keeps that checkpoint and what it earned`() {
        val g = pastFirstCheckpoint()
        val p = assertNotNull(g.resumePoint())
        assertEquals("1-1", p.stageId)
        assertEquals(1, p.start)
        assertEquals(g.coinsCollected, p.coins)
        assertEquals(g.bigCoinsCollected, p.bigCoins)
        assertEquals(g.level.entities.size, p.entities)
        assertTrue(checkpoints(g).first().id in p.taken)
    }

    @Test
    fun `the resumed run waits at the checkpoint with its coins, and plays on to a finish that counts`() {
        val g = pastFirstCheckpoint()
        val p = assertNotNull(g.resumePoint())
        val r = assertNotNull(Game.resume(p))
        assertTrue(r.resumed)
        assertEquals(Phase.READY, r.phase)
        assertEquals(g.checkpointX, r.checkpointX)
        assertEquals(g.checkpointX, r.player.x)
        assertEquals(p.coins, r.coinsCollected)
        assertEquals(p.bigCoins, r.bigCoinsCollected)
        assertEquals(g.score, r.score, "the score comes back with the coins")
        assertTrue(r.events.isEmpty(), "waiting is no event of the run")
        // Kept again while it waits (killed twice before a tap): the same point.
        assertEquals(p.copy(taken = r.resumePoint()!!.taken), r.resumePoint())
        playUntil(r) { false }
        val result = assertNotNull(r.result)
        assertTrue(result.resumed)
        assertTrue(result.coins >= p.coins, "the coins before the kill count")
        assertTrue(result.bigCoins <= result.totalBigCoins, "no big coin is caught twice")
        assertTrue(result.stars >= 1)
    }

    @Test
    fun `a resumed run earns no time star and no Iron badge, however fast its clock says it was`() {
        val g = pastFirstCheckpoint()
        val r = assertNotNull(Game.resume(g.resumePoint()!!))
        playUntil(r) { false }
        val result = assertNotNull(r.result)
        assertTrue(result.ticks <= result.targetTicks, "the broken clock is under the target: ${result.ticks} / ${result.targetTicks}")
        assertFalse(result.beatTarget, "no time star")
        assertTrue(result.copy(resumed = false).beatTarget, "only because it was resumed")
        assertFalse(result.copy(iron = true).ironClear, "no Iron badge")
        assertTrue(result.copy(iron = true, resumed = false).ironClear)
    }

    @Test
    fun `stars still count on a resumed run, and a heart lost before the kill keeps the no-damage star lost`() {
        val clean = StageResult("1-1", 100, 10, 3, 3, 0, 0, 0, resumed = true)
        assertEquals(3, clean.stars)
        val g = pastFirstCheckpoint()
        val hurt = g.resumePoint()!!.copy(heartsLost = 1)
        val r = assertNotNull(Game.resume(hurt))
        assertEquals(1, r.heartsLost)
        playUntil(r) { false }
        assertFalse(r.result!!.flawless)
    }

    @Test
    fun `big coins and coins taken before the kill stay taken`() {
        // Big coins before and past the checkpoint (both caught before the kill), and one still ahead.
        val row = "......o.C...K...C.............C...................F"
        fun level() = Level.fromRows(row, "#".repeat(row.length), "#".repeat(row.length))
        val g = Game.custom(level()).started()
        g.until { player.x > 20 * Config.TILE }
        assertEquals(2, g.bigCoinsCollected)
        val p = assertNotNull(g.resumePoint())
        assertEquals(1, p.start)
        val r = assertNotNull(Game.resumeCustom(level(), p)).started()
        assertEquals(2, r.bigCoinsCollected)
        r.until(limit = 5000) { phase == Phase.FINISHED }
        // The one past the checkpoint isn't caught again: exactly the stage's three, so the star counts.
        assertEquals(3, r.result!!.bigCoins)
        assertTrue(r.result!!.allBigCoins)
        assertEquals(1, r.result!!.coins)
        assertTrue(r.result!!.resumed)
    }

    @Test
    fun `a slowed run stays assisted when it is played on`() {
        val g = pastFirstCheckpoint()
        g.markSlowed()
        val r = assertNotNull(Game.resume(g.resumePoint()!!))
        assertTrue(r.assist.slowed)
    }

    @Test
    fun `only a started, unfinished plain stage run is kept`() {
        assertNull(Game.stage("1-1").resumePoint(), "not started yet: nothing to keep")
        val iron = Game.stage("1-1", iron = true)
        iron.step(Input.JUMP)
        assertNull(iron.resumePoint(), "Iron has no checkpoints")
        val practice = Game.practice("1-1", 1)
        practice.step(Input.JUMP)
        assertNull(practice.resumePoint(), "practice records nothing")
        val endless = Game.endless(1L)
        endless.step(Input.JUMP)
        assertNull(endless.resumePoint())
        val done = Game.stage("1-1")
        playUntil(done) { false }
        assertEquals(Phase.FINISHED, done.phase)
        assertNull(done.resumePoint())
        val started = Game.stage("1-1")
        started.step(Input.JUMP)
        assertEquals(0, assertNotNull(started.resumePoint()).start, "before the first checkpoint: the stage's start")
    }

    @Test
    fun `a point that doesn't fit the stage is dropped, never played on wrongly`() {
        val p = assertNotNull(pastFirstCheckpoint().resumePoint())
        assertNull(Game.resume(p.copy(stageId = "99-1")), "no such stage")
        assertNull(Game.resume(p.copy(entities = p.entities + 1)), "another level")
        assertNull(Game.resume(p.copy(start = 99)), "no such checkpoint")
        assertNull(Game.resume(p.copy(taken = p.taken + 99_999)), "no such entity")
        assertNull(Game.resume(p.copy(stageId = Bonus.id(1))), "a bonus stage is never resumed")
    }

    @Test
    fun `a resumed run is deterministic, and its copies play out the same`() {
        val p = assertNotNull(pastFirstCheckpoint().resumePoint())
        val a = assertNotNull(Game.resume(p))
        val b = assertNotNull(Game.resume(p))
        assertEquals(a.fingerprint(), b.fingerprint())
        assertTrue(a.fingerprint().endsWith(" resumed"))
        val c = a.copy()
        playUntil(a) { false }
        playUntil(c) { false }
        assertEquals(a.fingerprint(), c.fingerprint())
        assertTrue(c.result!!.resumed)
    }

    @Test
    fun `the point keeps how far the run got, and a resumed run starts from there, a respawn not taking it back (#283)`() {
        val g = pastFirstCheckpoint()
        assertEquals(g.player.x, g.reachedX)
        val p = assertNotNull(g.resumePoint())
        assertEquals(g.player.x.toInt(), p.reached)
        val r = assertNotNull(Game.resume(p))
        // Waiting back at the checkpoint, but it had already got further.
        assertTrue(r.player.x < p.reached, "${r.player.x} vs ${p.reached}")
        assertEquals(p.reached.toFloat(), r.reachedX)
        // Kept again before it moves, it still says how far it had got.
        assertEquals(p.reached, assertNotNull(r.resumePoint()).reached)
        // A point from before the field (0) starts from the checkpoint.
        val old = assertNotNull(Game.resume(p.copy(reached = 0)))
        assertEquals(old.player.x, old.reachedX)
        // A copy keeps it.
        assertEquals(g.reachedX, g.copy().reachedX)
    }

    @Test
    fun `a respawn doesn't take back how far the run got`() {
        // Ground for 20 tiles, then a pit: the runner falls and respawns at the start.
        val g = Game.fromRows(".".repeat(60), ".".repeat(60), "#".repeat(20) + ".".repeat(40), "#".repeat(20) + ".".repeat(40))
        g.step(Input.JUMP)
        var n = 0
        while (g.phase != Phase.RESPAWNING) { g.step(Input.NONE); check(n++ < 5_000) }
        val far = g.reachedX
        assertTrue(far > 19 * Config.TILE, "$far")
        while (g.phase == Phase.RESPAWNING) { g.step(Input.NONE); check(n++ < 5_000) }
        assertTrue(g.player.x < far)
        assertEquals(far, g.reachedX)
    }

    @Test
    fun `the point survives its text, and damaged text is dropped`() {
        val p = assertNotNull(pastFirstCheckpoint().resumePoint())
            .copy(slowed = true, featherTier = 2, feathers = 5, defeated = listOf(7, 30), paidRides = listOf(12, 40))
        assertEquals(p, ResumePoint.decode(p.encode()))
        assertTrue(p.reached > 0)
        assertTrue(p.encode().endsWith(",7.30,12.40,${p.reached}"), p.encode())
        val empty = ResumePoint("2-3", 0, 40, 0, 0, 0, 0, 0)
        assertEquals(empty, ResumePoint.decode(empty.encode()))
        // Text without the furthest x reached (kept before save version 16) reads it as unknown, 0.
        val noReached = p.encode().substringBeforeLast(',')
        assertEquals(p.copy(reached = 0), ResumePoint.decode(noReached))
        // Text without the paid rides field too reads as none paid.
        assertEquals(p.copy(paidRides = emptyList(), reached = 0), ResumePoint.decode(noReached.substringBeforeLast(',')))
        for (bad in listOf(
            null, "", "1-1", "x-1,0,1,0,0,0,0,0,0,0,0,,", "1-1,0,1,0,0,0,0,0,0,0,2,,", "1-1,-1,1,0,0,0,0,0,0,0,0,,",
            "1-1,0,1,0,0,0,0,0,9,0,0,,", "1-1,0,1,0,0,0,0,0,0,0,0,a.b,", "1-1,0,1,0,0,0,0,0,0,0,0,,,x", "1-1,0,1,0,0,0,0,0,0,0,0,,,-3",
            "1-1,0,1,0,0,0,0,0,0,0,0,,,,", "1-1,0,1,0,0,0,0,0,0,0,0,,,,-5", "1-1,0,1,0,0,0,0,0,0,0,0,,,,x", "1-1,0,1,0,0,0,0,0,0,0,0,,,,1,",
        )) {
            assertNull(ResumePoint.decode(bad), "$bad")
        }
    }

    @Test
    fun `a run resumed after its boss is beaten keeps the boss beaten and its gate open, and finishes`() {
        val g = Game.stage("1-5")
        playUntil(g, limit = 40_000) { it.bossesDefeated > 0 }
        assertEquals(Phase.RUNNING, g.phase, "the crow is beaten and the run goes on")
        assertTrue(g.gateOpen)
        val p = assertNotNull(g.resumePoint())
        val r = assertNotNull(Game.resume(p))
        assertEquals(1, r.bossesDefeated)
        assertTrue(r.gateOpen, "the gate stays open")
        assertEquals(g.score, r.score, "the boss's points come back")
        playUntil(r, limit = 40_000) { false }
        assertEquals(Phase.FINISHED, r.phase, "the bird gets past the gate")
        assertTrue(r.result!!.resumed)
    }

    /** Checkpoint at 10; a coin and an enemy before it, and a pouch, a shield, a cuckoo and an enemy past it. */
    private val keptRow = "....o..b..K....a...P...<...b..........F"
    private fun keptLevel() = Level.fromRows(keptRow, "#".repeat(keptRow.length), "#".repeat(keptRow.length))
    private fun id(level: Level, ch: Char, nth: Int = 0) =
        level.entities.filter { it.kind == EntityKind.entries.single { k -> k.ch == ch } }.sortedBy { it.x }[nth].id

    @Test
    fun `what the run earned comes back - its deaths, hearts, enemies, and the coins and enemies it took`() {
        val level = keptLevel()
        val coin = id(level, 'o')
        val enemy = id(level, 'b')
        val enemyPast = id(level, 'b', 1)
        val p = ResumePoint(
            Game.CUSTOM, 1, level.entities.size, coins = 1, bigCoins = 0, heartsLost = 1, deaths = 2, enemies = 2,
            taken = listOf(coin), defeated = listOf(enemy, enemyPast),
        )
        val r = assertNotNull(Game.resumeCustom(keptLevel(), p))
        assertEquals(2, r.deaths)
        assertEquals(1, r.heartsLost)
        assertEquals(2, r.enemiesDefeated)
        assertEquals(Config.COIN_VALUE + 2 * Config.ENEMY_VALUE, r.score)
        assertTrue(r.isTaken(r.level.entities[coin]))
        assertTrue(r.isDefeated(r.level.entities[enemy]), "beaten before the checkpoint")
        assertTrue(r.isDefeated(r.level.entities[enemyPast]), "beaten past it: it stays beaten, as after a respawn")
    }

    @Test
    fun `pouches, power-ups and cuckoos past the checkpoint are back, as a respawn brings them back`() {
        val level = keptLevel()
        val seeds = id(level, 'a')
        val shield = id(level, 'P')
        val cuckoo = id(level, '<')
        val p = ResumePoint(
            Game.CUSTOM, 1, level.entities.size, 0, 0, 0, 0, 0, taken = listOf(seeds, shield), defeated = listOf(cuckoo),
        )
        val r = assertNotNull(Game.resumeCustom(keptLevel(), p))
        assertFalse(r.isTaken(r.level.entities[seeds]))
        assertFalse(r.isTaken(r.level.entities[shield]))
        assertFalse(r.isDefeated(r.level.entities[cuckoo]))
    }

    @Test
    fun `feathers come back only for the tier the run looks for, and only ones not already had`() {
        fun level() = keptLevel().also {
            it.addFeather(1, 12, 4)
            it.addFeather(1, 20, 4)
        }
        val p = ResumePoint(Game.CUSTOM, 1, keptLevel().entities.size, 0, 0, 0, 0, 0, featherTier = 1, feathers = 0b111)
        // Bit 2 is no feather of this level, and the first is had already.
        assertEquals(0b10, assertNotNull(Game.resumeCustom(level(), p, featherTier = 1, feathersHad = 0b01)).feathersTaken)
        assertEquals(0b11, assertNotNull(Game.resumeCustom(level(), p, featherTier = 1)).feathersTaken)
        assertEquals(0, assertNotNull(Game.resumeCustom(level(), p.copy(featherTier = 2), featherTier = 1)).feathersTaken, "another tier's feathers")
    }

    @Test
    fun `a paid ride that is no board marker doesn't fit the level`() {
        val level = keptLevel()
        val p = ResumePoint(Game.CUSTOM, 1, level.entities.size, 0, 0, 0, 0, 0, paidRides = listOf(id(level, 'o')))
        assertNull(Game.resumeCustom(keptLevel(), p))
        assertNull(Game.resumeCustom(keptLevel(), p.copy(paidRides = listOf(level.entities.size))))
    }
}
