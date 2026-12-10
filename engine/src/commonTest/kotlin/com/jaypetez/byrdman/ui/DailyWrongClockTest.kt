package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Daily
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import kotlin.test.Test

/** Issue #91: a day first played (and paid) under a clock set ahead, played again on the real date. */
class DailyWrongClockTest {
    private fun run(score: Int) = StageResult(Daily.STAGE_ID, 3000, 10, 0, 0, 0, 0, score)

    @Test
    fun `a day first played under a wrong clock keeps its best and the streak once the real date reaches it`() {
        val f = DailyRecord.FIRST_DAY + 100 // the day the clock was wrongly set to
        val p = Progress()
        p.daily.record(f, run(500)) // clock set 5 days ahead: day F is played and paid
        // The clock is put right: the real days F-5..F-1 are played, one a day.
        for (d in f - 5 until f) p.daily.record(d, run(100))
        assertEquals(5, p.daily.streakOn(f - 1))
        // The real day F arrives: played again, a better score, and no second reward.
        val outcome = p.daily.record(f, run(900))
        assertEquals("paid once only", 0, outcome.reward)
        assertEquals("the streak moves on", 6, outcome.streak)
        assertEquals(900, p.daily.bestOn(f))
        // Saved and loaded (the app restarts):
        val back = Progress.decode(p.encode())
        assertEquals("today's best survives a reload", 900, back.daily.bestOn(f))
        assertEquals("tomorrow continues the streak", DailyRecord.REWARD + 5 * DailyRecord.STREAK_STEP, back.daily.rewardOn(f + 1))
    }

    @Test
    fun `a paid day reached after a gap starts the streak again keeps its best and pays nothing`() {
        val f = DailyRecord.FIRST_DAY + 100
        val p = Progress()
        p.daily.record(f, run(500)) // clock set ahead: F paid
        p.daily.record(f - 3, run(100)) // clock put right; F-2 and F-1 are missed
        val outcome = p.daily.record(f, run(700))
        assertEquals("paid once only", 0, outcome.reward)
        assertEquals("the last day played is today", f, p.daily.lastDay)
        assertEquals("a missed day: the streak starts again", 1, outcome.streak)
        val back = Progress.decode(p.encode())
        assertEquals("today's best survives a reload", 700, back.daily.bestOn(f))
        assertEquals("tomorrow continues from today", DailyRecord.REWARD + DailyRecord.STREAK_STEP, back.daily.rewardOn(f + 1))
    }

    @Test
    fun `the daily card says a day paid under a wrong clock still counts for the streak`() {
        val f = DailyRecord.FIRST_DAY + 100
        val d = DailyRecord()
        d.record(f, run(500))
        for (day in f - 2 until f) d.record(day, run(100))
        assertEquals(DailyRecord.STREAK_ONLY, d.rewardLine(f))
        d.record(f, run(100))
        assertEquals("Reward claimed", d.rewardLine(f))
        assertEquals("Reward +${DailyRecord.reward(4)}", d.rewardLine(f + 1))
    }
}
