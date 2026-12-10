package com.jaypetez.byrdman.core

import com.jaypetez.byrdman.core.TestLevels.playOut
import com.jaypetez.byrdman.core.TestLevels.started
import com.jaypetez.byrdman.core.TestLevels.until
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Assists from Settings: extra hearts and a slower game. They help, and they cost the no-damage star. */
class AssistTest {
    private fun spikes(assist: Assist, spikesAt: List<Int>): Game {
        val rows = Array(15) { CharArray(300) { '.' } }
        for (c in 0 until 300) { rows[0][c] = '#'; rows[1][c] = '#' }
        for (c in spikesAt) rows[2][c] = '^'
        rows[2][290] = 'F'
        return Game.custom(Level.fromRows(*(14 downTo 0).map { (rows[it]).concatToString() }.toTypedArray()), assist = assist)
    }

    @Test
    fun `extra hearts start full cap pickups and come back on a respawn`() {
        val g = Game.stage("0-1", assist = Assist(extraHearts = 2))
        assertEquals(Config.MAX_HEARTS + 2, g.maxHearts)
        assertEquals(Config.MAX_HEARTS + 2, g.hearts)
        assertEquals(Config.MAX_HEARTS, Game.stage("0-1").hearts)
    }

    @Test
    fun `an extra heart means one more hit before a respawn`() {
        // Five spikes, each far enough apart that invincibility has ended before the next.
        val at = listOf(20, 50, 80, 110, 140)
        val plain = spikes(Assist.NONE, at).started()
        plain.until(3000) { phase == Phase.RESPAWNING }
        assertEquals(Config.MAX_HEARTS, plain.heartsLost)

        val helped = spikes(Assist(extraHearts = 1), at).started()
        helped.until(3000) { phase == Phase.RESPAWNING }
        assertEquals(Config.MAX_HEARTS + 1, helped.heartsLost)
        helped.until(300) { phase == Phase.RUNNING }
        assertEquals(Config.MAX_HEARTS + 1, helped.hearts, "respawn refills the extra heart too")
    }

    @Test
    fun `an assisted flawless clear gets no no-damage star`() {
        val plain = Game.stage("0-1")
        playOut(plain)
        val p = plain.result!!
        assertTrue(p.flawless && !p.assisted, "the autopilot clears 0-1 without a hit")

        for (assist in listOf(Assist(extraHearts = 1), Assist(slowed = true))) {
            val g = Game.stage("0-1", assist = assist)
            playOut(g)
            val r = g.result!!
            assertTrue(r.assisted, "$assist")
            assertFalse(r.flawless, "$assist")
            assertEquals(p.stars - 1, r.stars, "$assist: the same run, one star fewer")
        }
    }

    @Test
    fun `slowing the game mid-stage marks the run and copies keep it`() {
        val g = Game.stage("0-1").started()
        assertFalse(g.assist.any)
        g.markSlowed()
        assertTrue(g.assist.slowed)
        assertEquals(g.fingerprint(), g.copy().fingerprint())
        assertTrue(g.copy().assist.slowed)
        assertTrue(Game.stage("0-1").copy().fingerprint() != g.copy().fingerprint())
    }

    @Test
    fun `a heart pickup refills up to the extra hearts not just three`() {
        // A spike, then a heart to pick up.
        val rows = Array(15) { CharArray(200) { '.' } }
        for (c in 0 until 200) { rows[0][c] = '#'; rows[1][c] = '#' }
        rows[2][20] = '^'
        rows[2][60] = 'H'
        rows[2][190] = 'F'
        val g = Game.custom(Level.fromRows(*(14 downTo 0).map { (rows[it]).concatToString() }.toTypedArray()), assist = Assist(extraHearts = 1)).started()
        g.until { heartsLost == 1 }
        assertEquals(Config.MAX_HEARTS, g.hearts, "4 hearts, one lost")
        g.until { GameEvent.HEART in events }
        assertEquals(Config.MAX_HEARTS + 1, g.hearts, "the pickup fills the fourth heart")
    }

    @Test
    fun `slowing down mid-stage costs the no-damage star at the finish`() {
        val plain = Game.stage("0-1")
        playOut(plain)
        val g = Game.stage("0-1")
        val bot = Autopilot()
        repeat(300) { g.step(bot.decide(g)) }
        g.markSlowed()
        while (g.phase != Phase.FINISHED) g.step(bot.decide(g))
        assertTrue(g.result!!.assisted)
        assertEquals(plain.result!!.stars - 1, g.result!!.stars)
    }

    @Test
    fun `an assisted Endless run sets no record`() {
        fun endOf(assist: Assist): Game {
            val g = Game.endless(3, assist = assist).started()
            g.until(60 * 120) { phase == Phase.GAME_OVER }
            return g
        }
        val plain = endOf(Assist.NONE)
        assertTrue(plain.best > 0 && plain.recordScore == plain.best)
        val helped = endOf(Assist(slowed = true))
        assertTrue(helped.score > 0)
        assertEquals(0, helped.best, "no record from an assisted run")
        assertEquals(0, helped.recordScore)
    }

    @Test
    fun `a run slowed partway replays tick by tick with the same fingerprints`() {
        val g = Game.stage("0-2")
        val rec = Recorder(g)
        val bot = Autopilot()
        val prints = ArrayList<String>()
        var t = 0
        while (g.phase != Phase.FINISHED && t++ < 60 * 120) {
            if (t == 400) g.markSlowed()
            rec.step(bot.decide(g))
            prints += g.fingerprint()
        }
        val replay = Replay.decode(rec.replay().encode())
        assertTrue(replay.assist.slowed)
        val r = replay.start()
        for ((i, code) in replay.inputs.withIndex()) {
            r.step(Input.fromCode(code))
            assertEquals(prints[i], r.fingerprint(), "tick $i")
        }
        assertEquals(g.result, r.result)
    }

    @Test
    fun `a replay can't ask for more extra hearts than the settings allow`() {
        val ok = Replay.decode("byrdman2:stage:0-1:a10:h2")
        assertEquals(2, ok.assist.extraHearts)
        assertFailsWith<IllegalArgumentException> { Replay.decode("byrdman2:stage:0-1:a10:h9") }
    }

    @Test
    fun `an assisted replay records its assist and plays back exactly`() {
        val g = Game.stage("0-2", assist = Assist(extraHearts = 2, slowed = true))
        val rec = playOut(g)
        val text = rec.replay().encode()
        assertTrue(text.endsWith(":h2s"), text.takeLast(20))
        val back = Replay.decode(text)
        assertEquals(Assist(2, true), back.assist)
        assertEquals(g.fingerprint(), back.play().fingerprint())

        // A plain replay has no fifth part, so older replays read the same.
        val plain = playOut(Game.stage("0-1")).replay().encode()
        assertEquals(4, plain.split(':').size)
        assertEquals(Assist.NONE, Replay.decode(plain).assist)
    }
}
