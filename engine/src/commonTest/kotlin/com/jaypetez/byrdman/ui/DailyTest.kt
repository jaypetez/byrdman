package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Assist
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Daily
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotEquals
import com.jaypetez.byrdman.testing.assertNotNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalDate

class DailyTest {
    private val nov26 = LocalDate(2026, 11, 26)
    private val day = nov26.epochDay

    private fun run(score: Int, assisted: Boolean = false) =
        StageResult(Daily.STAGE_ID, 3000, 20, 1, 2, 0, 0, score, assisted)

    /** A menu whose calendar says [date] (change it through the returned holder). */
    private class Calendar(var date: LocalDate)

    private fun menu(cal: Calendar, progress: Progress = Progress(), tutorialDone: Boolean = true) =
        Menu(Content.default, progress, Settings(tutorialDone = tutorialDone)) { cal.date }

    // ------------------------------------------------------------------ the seed

    @Test
    fun `the seed comes from the date's digits the same every time and differs day to day`() {
        assertEquals(Daily.seed(20261126), DailyRecord.seedFor(nov26))
        assertEquals(DailyRecord.seedFor(LocalDate(2026, 11, 26)), DailyRecord.seedFor(nov26))
        val seeds = (0L until 400L).map { DailyRecord.seedFor(nov26.plusDays(it)) }
        assertEquals(400, seeds.toSet().size)
        assertEquals("THU 26 NOV 2026", DailyRecord.label(nov26))
    }

    // ------------------------------------------------------------------ best, streak, reward

    @Test
    fun `the first finish of a day pays a replay the same day doesn't and the best is kept`() {
        val d = DailyRecord()
        assertEquals(0, d.streakOn(day))
        assertFalse(d.claimed(day))
        assertEquals(50, d.rewardOn(day))

        val first = d.record(day, run(800))
        assertEquals(50, first.reward)
        assertEquals(1, first.streak)
        assertTrue(first.newBest)
        assertEquals(800, d.bestOn(day))
        assertTrue(d.claimed(day))
        assertEquals(0, d.rewardOn(day))

        val worse = d.record(day, run(500))
        assertEquals("no second reward the same day", 0, worse.reward)
        assertFalse(worse.newBest)
        assertEquals(800, worse.best)
        assertEquals(1, worse.streak)

        val better = d.record(day, run(1200))
        assertEquals(0, better.reward)
        assertTrue(better.newBest)
        assertEquals(1200, d.bestOn(day))
        assertEquals(1, d.streak)
        // Tomorrow, today's best is not tomorrow's.
        assertEquals(0, d.bestOn(day + 1))
    }

    @Test
    fun `days in a row grow the streak and the reward a missed day starts it again`() {
        val d = DailyRecord()
        val paid = (0L until 8L).map { d.record(day + it, run(100)).reward }
        assertEquals(listOf(50, 60, 70, 80, 90, 100, 100, 100), paid)
        assertEquals(8, d.streak)
        assertEquals(8, d.streakOn(day + 7))
        assertEquals("tomorrow the streak still stands", 8, d.streakOn(day + 8))
        assertEquals(100, d.rewardOn(day + 8))
        // Skip a day: shown as broken, and the next finish starts at 1.
        assertEquals(0, d.streakOn(day + 9))
        assertEquals(50, d.rewardOn(day + 9))
        val after = d.record(day + 9, run(100))
        assertEquals(1, after.streak)
        assertEquals(50, after.reward)
        assertEquals(8, d.longest)
    }

    @Test
    fun `a date just behind the last day played can be played for a best but pays nothing and keeps the streak`() {
        val d = DailyRecord()
        d.record(day, run(300))
        d.record(day + 1, run(400))
        assertEquals(2, d.streak)
        // A trip west: the phone says yesterday. Playable, its best is kept, nothing is paid.
        assertTrue(d.claimed(day))
        assertEquals(2, d.streakOn(day))
        val o = d.record(day, run(9999))
        assertEquals(0, o.reward)
        assertTrue("a best for that date", o.newBest)
        assertEquals(9999, d.bestOn(day))
        assertEquals(2, d.streak)
        assertEquals(day + 1, d.lastDay)
        // Forward again: the streak carries on as if nothing happened.
        assertEquals(70, d.record(day + 2, run(1)).reward)
        assertEquals(3, d.streak)
    }

    @Test
    fun `a last day far in the future - a wrong clock - heals instead of blocking real dates`() {
        val d = DailyRecord()
        // The clock was a year ahead for one finish.
        d.record(day + 365, run(500))
        assertEquals(day + 365, d.lastDay)
        // Back on the real date: not claimed, pays as a fresh start, and the days after count.
        assertFalse(d.claimed(day))
        assertEquals(0, d.streakOn(day))
        assertEquals(50, d.rewardOn(day))
        val o = d.record(day, run(200))
        assertEquals(50, o.reward)
        assertEquals(1, o.streak)
        assertEquals(200, d.bestOn(day))
        assertEquals(60, d.record(day + 1, run(1)).reward)
        assertEquals(2, d.streak)
    }

    @Test
    fun `stepping the date around can't be farmed - no date pays twice a jump forward pays only the base`() {
        val d = DailyRecord()
        assertEquals(listOf(50, 60, 70), (0L..2L).map { d.record(day + it, run(1)).reward })
        // A jump forward of more than a day: the streak starts again, the base reward only.
        val jump = d.record(day + 10, run(1))
        assertEquals(50, jump.reward)
        assertEquals(1, jump.streak)
        // Back past the slack to dates already paid: the record heals but they never pay again.
        for (back in 0L..2L) {
            assertTrue(d.claimed(day + back))
            assertEquals(0, d.record(day + back, run(1)).reward)
        }
        // And forward to the jumped-to date again: paid already.
        assertEquals(0, d.record(day + 10, run(1)).reward)
        // Paid dates survive a save.
        val p = Progress().also { it.daily.record(day, run(5)) }
        val back = Progress.decode(p.encode())
        assertTrue(back.daily.claimed(day))
        assertEquals(0, back.daily.record(day, run(5)).reward)
    }

    @Test
    fun `an assisted daily pays the reward and keeps the streak but sets no best`() {
        val d = DailyRecord()
        val o = d.record(day, run(700, assisted = true))
        assertEquals(50, o.reward)
        assertEquals(1, o.streak)
        assertFalse(o.newBest)
        assertEquals(0, d.bestOn(day))
        val clean = d.record(day, run(200))
        assertTrue(clean.newBest)
        assertEquals(0, clean.reward)
        assertEquals(200, d.bestOn(day))
        assertFalse(d.record(day, run(900, assisted = true)).newBest)
        assertEquals(200, d.bestOn(day))
    }

    // ------------------------------------------------------------------ saves

    @Test
    fun `the daily record saves loads survives old saves and damage and reset clears it`() {
        val p = Progress()
        p.daily.record(day, run(100))
        p.daily.record(day + 1, run(2140))
        val text = p.encode()
        assertTrue(text, text.startsWith("v=${Progress.VERSION};"))
        assertTrue(text, "d.last=${day + 1};d.streak=2;d.top=2;d.bday=${day + 1};d.best=2140" in text)
        val back = Progress.decode(text)
        assertEquals(text, back.encode())
        assertEquals(2, back.daily.streakOn(day + 2))
        assertEquals(2140, back.daily.bestOn(day + 1))
        assertTrue(back.daily.claimed(day + 1))

        // A version-3 save (before the daily): nothing played, everything else kept.
        val old = Progress.decode("v=3;endless=50;1-1=2;wallet=70;skins=classic;hats=none;skin=classic;hat=none")
        assertEquals(DailyRecord.NONE, old.daily.lastDay)
        assertEquals(0, old.daily.streak)
        assertEquals(70, old.goals.wallet)
        assertEquals(2, old.starsFor("1-1"))

        // Damage: junk, negatives, a streak with no day, a best newer than the last day played.
        for (bad in listOf(
            "v=4;d.last=x;d.streak=5;d.top=-3;d.bday=zz;d.best=-9",
            "v=4;d.last=-4;d.streak=999999999999;d.bday=$day;d.best=500",
            "v=4;d.last=${day - 1};d.streak=1;d.bday=$day;d.best=500",
            "v=4;d.last=99999999999;d.streak=2",
        )) {
            val r = Progress.decode(bad).daily
            assertTrue(bad, r.streak >= 0 && r.longest >= r.streak && r.best >= 0)
            if (r.lastDay == DailyRecord.NONE) assertEquals(bad, 0, r.streak)
            assertEquals(bad, 0, r.bestOn(day))
            assertEquals(bad, "v=${Progress.VERSION}", Progress.decode(Progress.decode(bad).encode()).encode().substringBefore(';'))
        }
        // A streak saved as 0 with a day played reads as 1 (that day counts).
        assertEquals(1, Progress.decode("v=4;d.last=$day;d.streak=0").daily.streak)

        back.clear()
        assertEquals(DailyRecord.NONE, back.daily.lastDay)
        assertEquals(0, back.daily.streakOn(day + 2))
        assertEquals(0, back.daily.longest)
        assertEquals(0, back.daily.bestOn(day + 1))
        assertTrue("d.last=-1;d.streak=0;d.top=0;d.bday=-1;d.best=0" in back.encode())
    }

    // ------------------------------------------------------------------ the menus

    @Test
    fun `daily opens once the tutorial is done from the title for today's date`() {
        val cal = Calendar(nov26)
        val locked = menu(cal, tutorialDone = false)
        assertFalse(locked.buttons(1920f, 1080f).single { it.id == "daily" }.enabled)
        assertFalse(locked.dailyUnlocked)
        val b = locked.buttons(1920f, 1080f).single { it.id == "daily" }
        assertEquals("only says how to open it (#230)", Menu.HINT + "daily", locked.tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, 1920f, 1080f))
        assertEquals(Screen.Title, locked.screen)

        val m = menu(cal)
        assertTrue(m.buttons(1920f, 1080f).single { it.id == "daily" }.enabled)
        val d = m.buttons(1920f, 1080f).single { it.id == "daily" }
        assertEquals("daily", m.tap((d.left + d.right) / 2, (d.top + d.bottom) / 2, 1920f, 1080f))
        assertEquals(Screen.Playing(Daily.STAGE_ID), m.screen)
        assertTrue((m.screen as Screen.Playing).daily)
        assertEquals(nov26, m.dailyDate)
        // Pause, quit: back to the title (not a world map).
        m.press("pause")
        m.press("quit")
        assertEquals(Screen.Title, m.screen)
    }

    @Test
    fun `finishing the daily shows its results and pays once replaying doesn't pay again`() {
        val cal = Calendar(nov26)
        val m = menu(cal)
        m.press("daily")
        m.finished(run(900))
        val s = m.screen as Screen.Results
        val outcome = assertNotNull(s.daily).let { s.daily!! }
        assertEquals(50, outcome.reward)
        assertTrue(s.improved)
        assertEquals(50, m.progress.goals.wallet)
        assertTrue(m.progress.goals.lastRun.completed.any { "Daily reward" in it })
        assertTrue("the daily is no stage: no stars", m.progress.stars.isEmpty())

        m.press("again")
        assertEquals(Screen.Playing(Daily.STAGE_ID), m.screen)
        m.finished(run(1000))
        assertEquals(0, (m.screen as Screen.Results).daily!!.reward)
        assertEquals(50, m.progress.goals.wallet)
        m.press("continue")
        assertEquals(Screen.Title, m.screen)

        // A run started before midnight and finished after counts for the day it started.
        m.press("daily")
        cal.date = nov26.plusDays(1)
        m.finished(run(10))
        assertEquals(0, (m.screen as Screen.Results).daily!!.reward)
        assertEquals(nov26, (m.screen as Screen.Results).daily!!.date)
        m.back()
        assertEquals(Screen.Title, m.screen)
        // The next one is tomorrow's: streak 2, 60 coins.
        m.press("daily")
        assertEquals(nov26.plusDays(1), m.dailyDate)
        m.finished(run(10))
        val next = (m.screen as Screen.Results).daily!!
        assertEquals(2, next.streak)
        assertEquals(60, next.reward)
        assertEquals(110, m.progress.goals.wallet)
    }

    @Test
    fun `a demo daily - the autopilot playing - shows results but records and pays nothing`() {
        val m = menu(Calendar(nov26))
        m.press("daily")
        m.finished(run(900), demo = true)
        val o = (m.screen as Screen.Results).daily!!
        assertEquals(0, o.reward)
        assertFalse(o.newBest)
        assertEquals(0, m.progress.goals.wallet)
        assertFalse(m.progress.daily.claimed(day))
        assertEquals(0, m.progress.daily.bestOn(day))
    }

    @Test
    fun `a played daily counts for stats and missions like Endless and its coins bank once`() {
        val cal = Calendar(nov26)
        val m = menu(cal)
        m.press("daily")
        val goals = m.progress.goals
        val game = Game.daily(DailyRecord.seedFor(nov26))
        val bot = Autopilot()
        var t = 0
        while (game.phase != Phase.FINISHED && t++ < 60 * 60 * 3) {
            game.step(bot.decide(game))
            // As the view does it: results first, then the goals.
            val r = game.result
            if (GameEvent.FINISHED in game.events && r != null) m.finished(r)
            goals.record(game.events, game, m.progress)
        }
        val r = assertNotNull(game.result).let { game.result!! }
        val runCoins = Goals.runCoins(r.coins, r.bigCoins)
        assertTrue(runCoins > 0)
        assertEquals(runCoins, goals.lastRun.banked)
        // The wallet holds the run's coins, the daily reward and whatever missions and badges paid.
        val missionsAndBadges = goals[Stat.COINS_EARNED] - runCoins - 50
        assertEquals(goals[Stat.COINS_EARNED], goals.wallet.toLong())
        assertTrue(missionsAndBadges >= 0)
        assertEquals(1L, goals[Stat.DAILIES])
        assertEquals("a daily is not a stage cleared", 0L, goals[Stat.STAGES])
        assertEquals(1L, goals[Stat.RUNS])
        assertTrue(goals[Stat.JUMPS] > 0 && goals[Stat.DISTANCE] > 0 && goals[Stat.COINS] > 0)
        // More ticks on the finished game bank nothing more.
        val wallet = goals.wallet
        repeat(30) { game.step(com.jaypetez.byrdman.core.Input.NONE); goals.record(game.events, game, m.progress) }
        assertEquals(wallet, goals.wallet)
        assertFalse(goals.unlocked("first"))
    }

    @Test
    fun `the daily button and card fit on the title at 16 by 9 and 4 by 3`() {
        for ((w, h) in listOf(1920f to 1080f, 1440f to 1080f, 2400f to 1080f, 1024f to 768f, 2960f to 1440f, 1280f to 720f) + PlatformLayoutTest.TABLETS) {
            val m = menu(Calendar(nov26))
            val all = m.buttons(w, h) + DailyLayout.card(h)
            for (b in all) assertTrue("${b.id} on screen at ${w}x$h", b.top >= 0 && b.bottom <= h && b.left >= 0 && b.right <= w)
            for (i in all.indices) for (j in i + 1 until all.size) {
                val b = all[i]
                val o = all[j]
                assertFalse("${b.id} overlaps ${o.id} at ${w}x$h", b.left < o.right && o.left < b.right && b.top < o.bottom && o.top < b.bottom)
            }
            // Clear of the wallet and the footer line along the bottom.
            assertTrue(all.single { it.id == "daily" }.bottom < 90 * h / 100)
        }
    }

    @Test
    fun `a daily game shows today's best and uses today's course`() {
        val cal = Calendar(nov26)
        val m = menu(cal)
        m.progress.daily.record(day, run(1234))
        m.press("daily")
        val a = m.dailyGame(Assist(extraHearts = 1))
        assertEquals(DailyRecord.seedFor(nov26), a.seed)
        assertEquals(1234, a.best)
        assertEquals(1, a.assist.extraHearts)
        m.press("pause")
        m.press("quit")
        cal.date = nov26.plusDays(1)
        m.press("daily")
        val b = m.dailyGame()
        assertEquals(DailyRecord.seedFor(nov26.plusDays(1)), b.seed)
        assertEquals("a new day has no best yet", 0, b.best)
        assertNotEquals(a.level.chunkStarts, b.level.chunkStarts)
    }

    @Test
    fun `replaying the tutorial doesn't lock the daily again`() {
        val played = Progress().also { it.daily.record(day, run(10)) }
        assertTrue(menu(Calendar(nov26), played, tutorialDone = false).dailyUnlocked)
        val stars = Progress.decode("v=4;0-1=1")
        assertTrue(menu(Calendar(nov26), stars, tutorialDone = false).dailyUnlocked)
        assertTrue(menu(Calendar(nov26), stars, tutorialDone = false).buttons(1920f, 1080f).single { it.id == "daily" }.enabled)
        assertFalse(menu(Calendar(nov26), Progress(), tutorialDone = false).dailyUnlocked)
    }

    @Test
    fun `a daily in progress when progress is reset records and pays nothing at its finish`() {
        val m = menu(Calendar(nov26))
        m.press("daily")
        val game = m.dailyGame()
        val bot = Autopilot()
        repeat(60) { game.step(bot.decide(game)); m.progress.goals.record(game.events, game, m.progress) }
        m.progress.clear() // reset progress mid-run: Goals voids this run
        while (game.phase != Phase.FINISHED) game.step(bot.decide(game))
        m.finishedRun(game)
        val o = (m.screen as Screen.Results).daily!!
        assertEquals(0, o.reward)
        assertEquals(0, m.progress.goals.wallet)
        assertFalse(m.progress.daily.claimed(day))
        assertEquals(0, m.progress.daily.bestOn(day))
        // A run started after the reset counts.
        m.press("again")
        val next = m.dailyGame()
        while (next.phase != Phase.FINISHED) next.step(bot.decide(next))
        m.finishedRun(next)
        assertEquals(50, (m.screen as Screen.Results).daily!!.reward)
    }

    @Test
    fun `a damaged save can't keep a streak longer than the daily has existed`() {
        val last = DailyRecord.FIRST_DAY + 4
        val r = Progress.decode("v=4;d.last=$last;d.streak=999999;d.top=999999").daily
        assertEquals(5, r.streak)
        assertEquals(5, r.longest)
        assertEquals(1, Progress.decode("v=4;d.last=${DailyRecord.FIRST_DAY - 30};d.streak=40;d.top=40").daily.streak)
        val longer = Progress.decode("v=4;d.last=$last;d.streak=2;d.top=1").daily
        assertEquals("longest at least the streak", 2, longer.longest)
    }
}
