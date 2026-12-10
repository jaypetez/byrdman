package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.playOut
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DailyTest {
    private val content = Content.default

    /** [n] consecutive dates from [from], as yyyymmdd. */
    private fun dates(from: LocalDate, n: Int) =
        (0 until n).map { from.plusDays(it.toLong()).format(DateTimeFormatter.BASIC_ISO_DATE).toInt() }

    @Test
    fun `the seed of a date never changes and differs from day to day`() {
        // Pinned: every phone, every version, the same course for the same date.
        assertEquals(Daily.seed(20261126), Daily.seed(20261126))
        assertEquals(PINNED_20261126, Daily.seed(20261126))
        val year = dates(LocalDate.of(2026, 1, 1), 3 * 366)
        assertEquals(year.size, year.map(Daily::seed).toSet().size, "every date has its own seed")
        // Neighbouring dates don't give neighbouring seeds (the course isn't just shifted).
        assertTrue(kotlin.math.abs(Daily.seed(20261127) - Daily.seed(20261126)) > 1_000_000)
    }

    @Test
    fun `the course depends only on the seed, and next day's is different`() {
        val days = dates(LocalDate.of(2026, 11, 1), 60)
        val courses = days.map { content.dailyChunks(Daily.seed(it)).map(Chunk::name) }
        assertEquals(courses, days.map { content.dailyChunks(Daily.seed(it)).map(Chunk::name) })
        assertEquals(courses.size, courses.toSet().size, "60 dates, 60 different courses")
        for (c in courses) {
            assertEquals("start", c.first())
            assertEquals("finish", c.last())
            assertEquals(Daily.CHUNKS / Daily.CHECKPOINT_EVERY - 1, c.count { it == "checkpoint" })
            val body = c.filter { it !in setOf("start", "finish", "checkpoint") }
            assertEquals(Daily.CHUNKS, body.size)
            assertTrue(body.all { name -> content.endlessPool.any { it.name == name } })
            assertTrue(body.zipWithNext().none { (a, b) -> a == b }, "no chunk twice in a row: $body")
        }
    }

    @Test
    fun `every daily of 60 dates in a row can be finished without dying`() {
        val days = dates(LocalDate.of(2026, 11, 26), 60)
        val failures = days.parallelStream().map { day ->
            val game = Game.daily(Daily.seed(day))
            val rec = playOut(game, limit = 60 * 60 * 4)
            val r = game.result
            when {
                r == null -> "$day: not finished (${game.phase}, x=${game.player.x})\n${AsciiRenderer.render(game)}\n${rec.replay().encode().take(200)}"
                r.deaths > 0 -> "$day: ${r.deaths} deaths"
                else -> null
            }
        }.toList().filterNotNull()
        assertTrue(failures.isEmpty(), "${failures.size} of ${days.size} dailies failed:\n" + failures.joinToString("\n"))
    }

    @Test
    fun `a daily run lasts about a minute, speeds up and scores like Endless`() {
        val game = Game.daily(Daily.seed(20261126))
        playOut(game)
        val r = assertNotNull(game.result)
        assertEquals(Daily.STAGE_ID, r.stageId)
        assertEquals(Mode.DAILY, game.mode)
        assertTrue(r.ticks in 40 * 60..150 * 60, "${r.ticks} ticks")
        assertTrue(game.speed > Config.RUN_SPEED, "speeds up: ${game.speed}")
        val earned = r.coins * Config.COIN_VALUE + r.bigCoins * Config.BIG_COIN_VALUE + game.enemiesDefeated * Config.ENEMY_VALUE
        assertEquals(earned + (game.distance / Config.UNITS_PER_POINT).toInt(), r.score)
        assertTrue(r.score > earned, "distance counts")
        assertEquals(r.score, game.best)
    }

    @Test
    fun `a death in the daily goes back to a checkpoint and costs points`() {
        val game = Game.daily(Daily.seed(20261126))
        game.step(Input.JUMP)
        // Run with no input until something kills him (a pit or spikes come soon enough).
        var t = 0
        while (game.deaths == 0 && t++ < 60 * 60) game.step(Input.NONE)
        assertEquals(1, game.deaths, "died once (${game.phase})")
        assertTrue(game.phase == Phase.RESPAWNING || game.phase == Phase.RUNNING)
        while (game.phase == Phase.RESPAWNING) game.step(Input.NONE)
        assertEquals(Phase.RUNNING, game.phase)
        val earned = game.coinsCollected * Config.COIN_VALUE + game.bigCoinsCollected * Config.BIG_COIN_VALUE + game.enemiesDefeated * Config.ENEMY_VALUE
        game.step(Input.NONE)
        assertEquals(maxOf(0, earned + (game.distance / Config.UNITS_PER_POINT).toInt() - Daily.DEATH_COST), game.score)
    }

    @Test
    fun `an assisted daily sets no best`() {
        val game = Game.daily(Daily.seed(20261126), assist = Assist(extraHearts = 1))
        game.best = 5
        playOut(game)
        assertTrue(assertNotNull(game.result).assisted)
        assertEquals(5, game.best)
        assertEquals(5, game.recordScore)
    }

    @Test
    fun `a daily replay plays back exactly, and copies stay in step`() {
        val seed = Daily.seed(20261201)
        val rec = playOut(Game.daily(seed), limit = 1500)
        val text = rec.replay().encode()
        assertTrue(text.startsWith("byrdman2:daily:$seed:"), text.take(60))
        val back = Replay.decode(text)
        assertEquals(Mode.DAILY, back.mode)
        assertEquals(rec.game.fingerprint(), back.play().fingerprint())
        val copy = rec.game.copy()
        val bot = Autopilot()
        repeat(300) { val i = bot.decide(rec.game); rec.game.step(i); copy.step(i) }
        assertEquals(rec.game.fingerprint(), copy.fingerprint())
        assertNotEquals(Game.daily(seed).level.chunkStarts, Game.daily(Daily.seed(20261202)).level.chunkStarts)
    }

    @Test
    fun `a whole daily with a death and a respawn replays exactly, and a copy after the respawn stays in step`() {
        val seed = Daily.seed(20261126)
        val rec = Recorder(Game.daily(seed))
        rec.step(Input.JUMP)
        // No input until he dies once (a pit or spikes come soon), then the autopilot finishes it.
        var t = 0
        while (rec.game.deaths == 0 && t++ < 60 * 60) rec.step(Input.NONE)
        assertEquals(1, rec.game.deaths)
        while (rec.game.phase == Phase.RESPAWNING) rec.step(Input.NONE)
        val copy = rec.game.copy()
        val bot = Autopilot()
        val inputs = ArrayList<Input>()
        t = 0
        while (rec.game.phase != Phase.FINISHED && t++ < 60 * 60 * 4) {
            val i = bot.decide(rec.game)
            inputs += i
            rec.step(i)
        }
        val r = assertNotNull(rec.game.result)
        assertTrue(r.deaths >= 1)
        val earned = r.coins * Config.COIN_VALUE + r.bigCoins * Config.BIG_COIN_VALUE + rec.game.enemiesDefeated * Config.ENEMY_VALUE
        assertEquals(maxOf(0, earned + (rec.game.distance / Config.UNITS_PER_POINT).toInt() - r.deaths * Daily.DEATH_COST), r.score)
        // The replay, played back from text, ends in exactly the same state.
        val back = Replay.decode(rec.replay().encode()).play()
        assertEquals(Phase.FINISHED, back.phase)
        assertEquals(rec.game.fingerprint(), back.fingerprint())
        // The copy taken after the respawn, fed the same inputs, too.
        for (i in inputs) copy.step(i)
        assertEquals(rec.game.fingerprint(), copy.fingerprint())
    }

    companion object {
        /** Daily.seed(20261126), written down: changing the hash would change everyone's course. */
        const val PINNED_20261126 = -9086812653924651633L
    }
}
