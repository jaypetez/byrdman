package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Bonus
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.EntityKind
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotNull
import com.jaypetez.byrdman.testing.assertTrue
import com.jaypetez.byrdman.testing.format
import kotlin.test.Test
import kotlinx.datetime.LocalDate

/**
 * The coin economy (polish P4, #88 and #89), measured through the same calls the game makes
 * (`Menu.finishedRun`, then `Goals.record`, as `GameView` does each tick), with the autopilot
 * playing:
 * - a player who finishes the game (a first clear of every stage, with the clear rewards and
 *   first-clear bonuses, the missions and badges finished on the way, and each bonus stage's
 *   first full pay) buys about 60% of the shop taking 60% of the coins, and about 70% taking all;
 * - replaying a bonus stage the same day pays at most about 1.5× the coins a minute of replaying
 *   a world stage (both with every coin taken).
 */
class EconomyTest {
    private val content = Content.default
    private var date = LocalDate(2026, 11, 28)

    private fun menu(p: Progress) = Menu(content, p, Settings(tutorialDone = true)) { date }
        .also { it.setFullFlight(true, Entitlement.OWNED) }

    /** Plays stage [id] with the autopilot as the app does: the menus see the finish, then the goals record the tick. */
    private fun play(id: String, m: Menu): Game {
        val game = Game.stage(id)
        val bot = Autopilot()
        var t = 0
        while (game.phase != Phase.FINISHED && t++ < 60 * 600) {
            game.step(bot.decide(game))
            if (GameEvent.FINISHED in game.events) m.finishedRun(game)
            m.progress.goals.record(game.events, game, m.progress)
        }
        assertNotNull("$id finished", game.result)
        return game
    }

    /** Every coin in the shop: the birds, every power-up level, and the skins and hats on sale. */
    private fun shopTotal(): Int =
        Birds.CARDS.sumOf { it.price } + Upgrade.entries.size * Upgrades.PRICES.sum() +
            (ShopKind.SKIN.items + ShopKind.HAT.items).filter { it.price > 0 && !it.supporter }.sumOf { it.price }

    /** Every coin and big coin in stage [id], as [Goals.runCoins] pays them. */
    private fun maxRunCoins(id: String): Int {
        val level = content.levelFor(content.stages.first { it.id == id })
        return Goals.runCoins(level.entities.count { it.kind == EntityKind.COIN }, level.entities.count { it.kind == EntityKind.BIG_COIN })
    }

    @Test
    fun `a player who finishes the game buys about 60 percent of the shop at 60 percent of the coins and about 70 at all of them`() {
        // The autopilot plays every stage once through the real calls: its wallet holds the clear
        // rewards, the first-clear bonuses and the missions and badges finished on the way.
        val p = Progress()
        val m = menu(p)
        var autopilotCoins = 0
        for (s in content.stages) {
            val r = play(s.id, m).result!!
            autopilotCoins += Goals.runCoins(r.coins, r.bigCoins)
        }
        val shop = shopTotal()
        assertTrue("the shop is about 18,850 coins (12,250, batch 37's reef skin and hat, batch 38's Moon ones and batch 39's Clockwork ones): $shop", shop in 17_800..19_800)
        val rewards = p.goals.wallet - autopilotCoins
        val stageCoins = content.stages.sumOf { maxRunCoins(it.id) }
        val creditsCoins = content.levelFor(content.credits!!).let { l -> Goals.runCoins(l.entities.count { it.kind == EntityKind.COIN }, l.entities.count { it.kind == EntityKind.BIG_COIN }) }
        assertTrue("the credits flight pays a finisher once: $creditsCoins", creditsCoins in 50..200)
        println("economy: autopilot first clear (info) = ${p.goals.wallet} of $shop, ${"%.1f".format(100.0 * p.goals.wallet / shop)}% (missions ${p.goals[Stat.MISSIONS]})")
        // The modelled player: the same rewards, a share of every stage's coins, and each bonus
        // stage's first full pay (a finisher has opened them), at the same share of its coins.
        for ((taken, target) in listOf(0.6 to 0.60, 1.0 to 0.70)) {
            val bonus = content.bonus.mapNotNull { Bonus.worldOf(it.id) }.sumOf { BonusRecord.pay((p.bonus.total(it) * taken).toInt(), full = true) }
            // The credits flight (batch 40) pays its coins once, on its first completion: a finisher flies it.
            val credits = (creditsCoins * taken).toInt()
            val earned = rewards + (stageCoins * taken).toInt() + bonus + credits
            val share = earned.toDouble() / shop
            println("economy: player taking ${(taken * 100).toInt()}% of the coins = $earned of $shop, ${"%.1f".format(share * 100)}%")
            assertEquals(
                "taking ${(taken * 100).toInt()}% of the coins, finishing the game earns $earned (${"%.1f".format(share * 100)}% of $shop)",
                target, share, 0.03,
            )
        }
    }

    @Test
    fun `replaying a bonus stage the same day pays at most about 1_5x a world stage's coins a minute`() {
        // A world stage replayed: every coin and big coin, and whatever a repeat finish pays on top.
        val p = Progress()
        for (s in content.stages) p.record(com.jaypetez.byrdman.core.StageResult(s.id, 100, 0, 0, 3, 0, 0, 0))
        val m = menu(p)
        var stageCoins = 0L
        var stageTicks = 0L
        for (s in content.stages.filter { Progress.worldOf(it.id) >= 1 }) {
            val level = content.levelFor(s)
            val coins = level.entities.count { it.kind == EntityKind.COIN }
            val big = level.entities.count { it.kind == EntityKind.BIG_COIN }
            val ticks = Game.stage(s.id).also { g -> val bot = Autopilot(); var t = 0; while (g.phase != Phase.FINISHED && t++ < 60 * 600) g.step(bot.decide(g)) }.result!!.ticks
            val before = p.goals.wallet
            m.finished(com.jaypetez.byrdman.core.StageResult(s.id, ticks, 0, 0, big, 0, 0, 0))
            stageCoins += Goals.runCoins(coins, big) + (p.goals.wallet - before)
            stageTicks += ticks
        }
        val stagePerMin = stageCoins * 3600.0 / stageTicks
        println("economy: world stages replayed, every coin = ${"%.1f".format(stagePerMin)} coins/min")
        for (world in content.bonus.mapNotNull { Bonus.worldOf(it.id) }) {
            val id = Bonus.id(world)
            play(id, m) // the day's first finish
            val before = p.goals.wallet
            val game = play(id, m) // a replay, the same day
            val paid = p.goals.wallet - before
            val r = game.result!!
            val total = p.bonus.total(world)
            // As if every coin were taken: the pay goes with the coins.
            val everyCoin = paid.toDouble() * total / r.coins
            val perMin = everyCoin * 3600.0 / r.ticks
            println("economy: $id replayed, every coin = ${"%.1f".format(perMin)} coins/min")
            assertTrue(
                "$id replayed pays ${"%.0f".format(perMin)} coins/min, world stages ${"%.0f".format(stagePerMin)} (max 1.5x)",
                perMin <= 1.5 * stagePerMin,
            )
        }
    }

    @Test
    fun `a bonus stage pays in full on its first finish each day then a quarter and in full again the next day`() {
        val p = Progress()
        val m = menu(p)
        val first = play("1-B", m).result!!
        assertEquals(first.coins, p.goals.wallet)
        assertEquals(BonusRecord.FULL_LINE, p.goals.lastRun.completed.last())
        assertEquals("+${first.coins} coins  •  wallet ${p.goals.wallet}", p.goals.lastRun.header(p.goals.wallet))
        assertTrue((m.screen as Screen.Results).bonus!!.full)
        var before = p.goals.wallet
        val again = play("1-B", m).result!!
        assertEquals("a replay the same day pays a quarter", again.coins / 4, p.goals.wallet - before)
        assertEquals(again.coins / 4, p.goals.lastRun.banked)
        assertEquals(BonusRecord.REPEAT_LINE, p.goals.lastRun.completed.last())
        // Another world's bonus stage has its own day.
        before = p.goals.wallet
        val other = play("2-B", m).result!!
        assertEquals(other.coins, p.goals.wallet - before)
        // The next day pays in full again.
        date = date.plusDays(1)
        before = p.goals.wallet
        val tomorrow = play("1-B", m).result!!
        assertEquals(tomorrow.coins, p.goals.wallet - before)
        // Coins earned (the badges' stat) never counts bonus pay.
        assertEquals(0L, p.goals[Stat.COINS_EARNED])
    }

    @Test
    fun `a wrong clock never locks the full pay away - the daily's clock rules`() {
        val p = Progress()
        val m = menu(p)
        val today = date
        // Played with the phone's clock a year ahead: paid in full, that day kept.
        date = LocalDate(today.year + 1, today.monthValue, today.day)
        play("1-B", m)
        assertEquals(date.epochDay, p.bonus.lastFullDay(1))
        // The clock put right: that future day was a wrong clock, so today pays in full again.
        date = today
        var before = p.goals.wallet
        val r = play("1-B", m).result!!
        assertEquals(r.coins, p.goals.wallet - before)
        assertEquals(today.epochDay, p.bonus.lastFullDay(1))
        // A trip west (one day behind, a time zone) is the same clock: the repeat rate.
        date = today.plusDays(-1)
        before = p.goals.wallet
        val west = play("1-B", m).result!!
        assertEquals(west.coins / 4, p.goals.wallet - before)
    }

    @Test
    fun `switching the phone's date back and forth pays each date in full only once`() {
        val p = Progress()
        val m = menu(p)
        val d = date
        val day = d.epochDay
        fun finish(on: LocalDate): Boolean {
            date = on
            m.finished(com.jaypetez.byrdman.core.StageResult("1-B", 1500, 100, 0, 0, 0, 0, 0))
            return (m.screen as Screen.Results).bonus!!.full
        }
        assertTrue("D: the day's first", finish(d))
        assertTrue("D+2: a new date", finish(d.plusDays(2)))
        // Back to D (its last day looks like a wrong clock) and on to D+2 again: both already paid.
        for (i in 0 until 5) {
            val before = p.goals.wallet
            assertFalse("D again, round $i", finish(d))
            assertFalse("D+2 again, round $i", finish(d.plusDays(2)))
            assertEquals("two quarters", 2 * 25, p.goals.wallet - before)
        }
        // A day never paid still pays in full once, even after all that (no lockout).
        assertTrue("D+3", finish(d.plusDays(3)))
        assertFalse(finish(d.plusDays(3)))
        assertEquals(setOf(day, day + 2, day + 3), p.bonus.paidDays(1))
        // The paid days survive the save.
        val q = Progress.decode(p.encode())
        assertEquals(setOf(day, day + 2, day + 3), q.bonus.paidDays(1))
        assertFalse(q.bonus.fullPayOn(1, day))
        assertFalse(q.bonus.fullPayOn(1, day + 2))
        assertTrue(q.bonus.fullPayOn(1, day + 4))
    }

    @Test
    fun `the results keep the run's missions in sight and count the clear reward in the coins line`() {
        // Two missions a whisker from done (collect 50 coins, jump 100 times): both finish in the run.
        val p = Progress.decode("v=12;mp0=49;mp1=99")
        val m = menu(p)
        val r = play("1-1", m).result!!
        val run = p.goals.lastRun
        val shown = run.completed.take(2)
        assertTrue("both missions are in the two lines drawn: $shown", shown.size == 2 && shown.all { it.startsWith("Mission:") })
        assertTrue("no clear line takes a slot: ${run.completed}", run.completed.none { "clear" in it.lowercase() })
        val clear = Goals.clearReward(1) + Goals.firstClearBonus(1)
        assertEquals("the coins line counts the clear reward", Goals.runCoins(r.coins, r.bigCoins) + clear, run.banked)
        assertEquals("+${run.banked} coins (first clear bonus!)  •  wallet ${p.goals.wallet}", run.header(p.goals.wallet))
        // A replay says so too.
        play("1-1", m)
        assertTrue(p.goals.lastRun.header(p.goals.wallet).contains("(clear bonus)"))
    }

    @Test
    fun `the bonus pay lines are plain words - no decimals not the daily and the first says the full pay is used`() {
        val lines = listOf(BonusRecord.FULL_LINE, BonusRecord.REPEAT_LINE)
        for (line in lines) {
            assertFalse(line, line.contains("daily", ignoreCase = true))
            assertFalse(line, Regex("[0-9][.][0-9]").containsMatchIn(line))
            assertTrue("short enough for the results line: $line", line.length <= 60)
        }
        assertTrue("the first play says later plays pay less", BonusRecord.FULL_LINE.contains("1 in 4"))
        assertTrue(BonusRecord.REPEAT_LINE.contains("1 in 4") && BonusRecord.REPEAT_LINE.contains("tomorrow"))
        // The toast says the same words.
        val p = Progress()
        val m = menu(p)
        play("1-B", m)
        play("1-B", m)
        val toasts = p.goals.toasts.toList()
        assertTrue(toasts.toString(), toasts.any { BonusRecord.FULL_LINE in it } && toasts.any { BonusRecord.REPEAT_LINE in it })
        assertTrue(toasts.toString(), toasts.none { it.contains("x0.") || it.contains("daily", ignoreCase = true) })
    }

    @Test
    fun `a remix the daily a bonus stage a void run and an Iron re-finish pay no clear reward or second first-clear bonus`() {
        val p = Progress()
        val m = menu(p)
        fun delta(block: () -> Unit): Int {
            val before = p.goals.wallet
            block()
            return p.goals.wallet - before
        }
        // A remix: no clear reward (its coins come from Goals.record, not here).
        val course = com.jaypetez.byrdman.core.Remix.Course(482913, 5, listOf(1, 2))
        assertEquals("remix", 0, delta { m.finished(com.jaypetez.byrdman.core.StageResult(com.jaypetez.byrdman.core.Remix.STAGE_ID, 3000, 3, 0, 0, 0, 0, 100), course = course) })
        // The daily: only its own reward.
        assertEquals("daily", DailyRecord.reward(1), delta { m.finished(com.jaypetez.byrdman.core.StageResult(com.jaypetez.byrdman.core.Daily.STAGE_ID, 3000, 20, 1, 2, 0, 0, 100)) })
        // A bonus stage: only its coins.
        assertEquals("bonus", 100, delta { m.finished(com.jaypetez.byrdman.core.StageResult("1-B", 1500, 100, 0, 0, 0, 0, 0)) })
        // A void run (progress reset during it) pays nothing, first clear or not.
        val game = Game.stage("1-1")
        val bot = Autopilot()
        game.step(bot.decide(game))
        p.goals.record(game.events, game, p)
        p.clear()
        while (game.phase != Phase.FINISHED) {
            game.step(bot.decide(game))
            if (GameEvent.FINISHED in game.events) assertEquals("void", 0, delta { m.finishedRun(game) })
            p.goals.record(game.events, game, p)
        }
        assertEquals("still no first clear", 0, p.starsFor("1-1"))
        // An Iron re-finish of a cleared stage: the clear reward, never a second first-clear bonus.
        val clear = com.jaypetez.byrdman.core.StageResult("2-3", 5000, 0, 0, 3, 0, 0, 0)
        assertEquals("first clear", Goals.clearReward(2) + Goals.firstClearBonus(2), delta { m.finished(clear) })
        assertEquals("iron", Goals.clearReward(2), delta { m.finished(clear.copy(iron = true)) })
        assertEquals("again", Goals.clearReward(2), delta { m.finished(clear) })
    }

    @Test
    fun `a stage pays its clear reward every finish and its first-clear bonus once`() {
        val p = Progress()
        val m = menu(p)
        val result = com.jaypetez.byrdman.core.StageResult("3-2", 5000, 0, 0, 3, 0, 0, 0)
        m.finished(result)
        assertEquals(Goals.clearReward(3) + Goals.firstClearBonus(3), p.goals.wallet)
        m.finished(result)
        assertEquals(2 * Goals.clearReward(3) + Goals.firstClearBonus(3), p.goals.wallet)
        // Later worlds pay more for a clear, and practice and demo runs pay nothing.
        assertTrue((1..7).all { Goals.clearReward(it) > Goals.clearReward(it - 1) && Goals.firstClearBonus(it) > Goals.firstClearBonus(it - 1) })
        val before = p.goals.wallet
        m.finished(result, demo = true)
        m.finished(result.copy(practice = true))
        assertEquals(before, p.goals.wallet)
    }

    @Test
    fun `a year of events and a day's reroll keep the band - events pay a small share of the shop - issue 154 issue 156`() {
        // Eight events, each 100 coins a year (30 + 30 + 40), now free to everyone (#155).
        val year = SeasonEvent.entries.sumOf { e -> e.missions.sumOf { it.reward } }
        assertEquals(800, year)
        for (e in SeasonEvent.entries) assertEquals("${e.id} pays like the first four", 100, e.missions.sumOf { it.reward })
        assertTrue("a year of events is at most 5% of the shop: $year of ${shopTotal()}", year <= shopTotal() / 20)
        // The pool's rewards stay in the old missions' range (20 to 100 coins, x lap), so a reroll
        // (which pays nothing) only swaps one reward for a like one.
        assertTrue(Goals.POOL.all { it.reward in 20..100 })
    }

    @Test
    fun `a free player - Worlds 1 and 2 issue 130 - earns a fair start in the shop not most of it`() {
        // The autopilot first-clears every free stage (Training, Worlds 1 and 2) without Full Flight.
        val p = Progress()
        val m = Menu(content, p, Settings(tutorialDone = true)) { date }.also { it.setFullFlight(false, Entitlement.NONE) }
        val free = content.stages.filter { FullFlightRules.playable(it.id, fullFlight = false) }
        // Plus World 3's free first stage (#277).
        assertEquals(setOf(0, 1, 2, 3), free.map { Progress.worldOf(it.id) }.toSet())
        assertEquals(listOf(FullFlightRules.FREE_TASTE_STAGE), free.filter { Progress.worldOf(it.id) == 3 }.map { it.id })
        var worldOne = 0
        for (s in free) {
            play(s.id, m)
            if (Progress.worldOf(s.id) <= 1) worldOne = p.goals.wallet
        }
        val shop = shopTotal()
        val wallet = p.goals.wallet
        println("economy: free player, first clears of Worlds 0-1 = $worldOne, Worlds 0-2 = $wallet of $shop (${"%.1f".format(100.0 * wallet / shop)}%)")
        assertTrue("World 2 adds to a free player's coins: $worldOne -> $wallet", wallet > worldOne)
        // Enough for a first bird or a few cosmetics, far from the whole shop (it is earn-only; Full Flight sells worlds, not coins).
        val cheapest = (Birds.CARDS.map { it.price } + (ShopKind.SKIN.items + ShopKind.HAT.items).filter { it.price > 0 && !it.supporter }.map { it.price }).filter { it > 0 }.min()
        assertTrue("affords something: $wallet >= $cheapest", wallet >= cheapest)
        assertTrue("well under a third of the shop: $wallet of $shop", wallet < shop / 3)
    }
}
