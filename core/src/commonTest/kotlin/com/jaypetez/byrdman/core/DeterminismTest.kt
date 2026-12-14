package com.jaypetez.byrdman.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Same start + same inputs = same game. Replays and the autopilot rely on it. */
class DeterminismTest {
    private fun randomInputs(n: Int, seed: Int): List<Input> {
        val r = Random(seed)
        var held = false
        return List(n) {
            if (r.nextInt(12) == 0) held = !held
            Input(held, slide = r.nextInt(40) == 0, throwSeed = r.nextInt(50) == 0)
        }
    }

    private fun games() = listOf({ Game.endless(99) }, { Game.stage("0-1") })

    @Test
    fun `same start and inputs give identical games`() {
        val inputs = randomInputs(4000, 7)
        for (make in games()) {
            val a = make()
            val b = make()
            inputs.forEachIndexed { i, input ->
                a.step(input)
                b.step(input)
                if (i % 100 == 0) assertEquals(a.fingerprint(), b.fingerprint(), "diverged at tick $i")
            }
            assertEquals(a.fingerprint(), b.fingerprint())
        }
    }

    @Test
    fun `a copy plays out exactly like the original`() {
        val inputs = randomInputs(3000, 3)
        for (make in games()) {
            val g = make()
            inputs.take(700).forEach(g::step)
            val c = g.copy()
            assertEquals(g.fingerprint(), c.fingerprint())
            inputs.drop(700).forEach {
                g.step(it)
                c.step(it)
            }
            assertEquals(g.fingerprint(), c.fingerprint())
        }
    }

    @Test
    fun `playing a copy does not touch the original`() {
        val g = Game.stage("0-1")
        randomInputs(400, 5).forEach(g::step)
        val before = g.fingerprint()
        val c = g.copy()
        randomInputs(800, 6).forEach(c::step)
        assertEquals(before, g.fingerprint())
    }

    @Test
    fun `replay text round-trips and reproduces the run`() {
        for (make in games()) {
            val rec = Recorder(make())
            randomInputs(2500, 11).forEach(rec::step)
            val text = rec.replay().encode()
            val decoded = Replay.decode(text)
            assertEquals(rec.replay(), decoded)
            assertEquals(rec.game.fingerprint(), decoded.play().fingerprint())
        }
    }

    @Test
    fun `a damaged replay is rejected not played as a different run`() {
        for (bad in listOf(
            "byrdman2:endless:42:a120X14a30", "byrdman2:endless:42:a120 b14", "byrdman2:endless:42:b99999999",
            "byrdman2:endless:x:a1", "byrdman2:moon:1:a1", "byrdman1:42:F1", "nope",
        )) {
            assertFailsWith<IllegalArgumentException>(bad) { Replay.decode(bad) }
        }
        assertEquals(Replay(Mode.ENDLESS, 42, "endless", listOf(0, 1, 1, 6)), Replay.decode("byrdman2:endless:42:a1b2g1"))
        assertEquals(Replay(Mode.STAGE, 0, "0-1", emptyList()), Replay.decode("byrdman2:stage:0-1:"))
    }

    @Test
    fun `a replay longer than the cap is refused before it is expanded`() {
        // A saved ghost is read with a tick cap (Ghosts.MAX_TICKS): the runs are summed, so many short
        // runs over the cap are refused as surely as one huge count.
        assertEquals(1000, Replay.decode("byrdman2:endless:42:a400b600", maxInputs = 1000).inputs.size, "exactly the cap is fine")
        for (bad in listOf("byrdman2:endless:42:a400b601", "byrdman2:endless:42:a9999999", "byrdman2:endless:42:" + "a9".repeat(112))) {
            val e = assertFailsWith<IllegalArgumentException>(bad) { Replay.decode(bad, maxInputs = 1000) }
            assertTrue(e.message!!.startsWith("Replay too long"), "$bad: ${e.message}")
        }
        // A letter with no count is damaged, not an empty run.
        assertFailsWith<IllegalArgumentException> { Replay.decode("byrdman2:endless:42:a5b") }
    }

    @Test
    fun `a custom-level replay plays onto a game built the same way`() {
        val make = { TestLevels.flat(100, ".......^....^....B") }
        val rec = Recorder(make())
        randomInputs(600, 4).forEach(rec::step)
        val replay = Replay.decode(rec.replay().encode())
        assertFailsWith<IllegalArgumentException> { replay.play() }
        assertEquals(rec.game.fingerprint(), replay.playOn(make()).fingerprint())
    }

    @Test
    fun `the entities in a stretch are the same in the same order when read into a reused list`() {
        // Issue #65: the renderer refills one list every frame. Against the old list-building walk.
        fun walk(level: Level, from: Float, to: Float): List<Entity> {
            val out = ArrayList<Entity>()
            var i = level.indexAt(from)
            while (i < level.entities.size && level.entities[i].x < to) out += level.entities[i++]
            return out
        }
        val reused = ArrayList<Entity>()
        val r = Random(1)
        for (level in listOf(Game.stage("1-5").level, Game.stage("4-5").level, Game.endless(99).level.also { it.buildTo(6000f) })) {
            val end = level.widthTiles * Config.TILE
            repeat(500) {
                val from = r.nextFloat() * end - 200f
                val to = from + r.nextFloat() * 900f - 100f // sometimes behind [from]: empty
                val want = walk(level, from, to)
                assertEquals(want, level.entitiesIn(from, to, reused))
                assertEquals(want, level.entitiesIn(from, to))
            }
        }
        // With the boss in its fight, far from where it was placed: it comes last, once.
        val g = Game.stage("1-5")
        val bot = Autopilot()
        var n = 0
        while (g.boss == null && n++ < 60 * 300) g.step(bot.decide(g))
        val boss = g.boss!!
        repeat(300) {
            g.step(bot.decide(g))
            val camX = g.player.x - 90f
            val from = camX - 8 * Config.TILE - g.level.widestEntity
            val to = camX + 480f + 8 * Config.TILE
            val placed = walk(g.level, from, to)
            val want = if (g.boss == null || boss in placed) placed else placed + boss
            assertEquals(want, g.entitiesToDraw(from, to, reused))
            assertEquals(want, g.entitiesToDraw(from, to))
        }
    }

    @Test
    fun `input codes round-trip`() {
        for (code in 0..7) assertEquals(code, Input.fromCode(code).code)
    }
}
