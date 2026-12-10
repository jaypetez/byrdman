package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.GameEvent.BIG_COIN
import com.jaypetez.byrdman.core.GameEvent.BOSS_DEFEATED
import com.jaypetez.byrdman.core.GameEvent.CHECKPOINT
import com.jaypetez.byrdman.core.GameEvent.COIN
import com.jaypetez.byrdman.core.GameEvent.DEFEAT
import com.jaypetez.byrdman.core.GameEvent.DIED
import com.jaypetez.byrdman.core.GameEvent.DOUBLE_JUMP
import com.jaypetez.byrdman.core.GameEvent.FINISHED
import com.jaypetez.byrdman.core.GameEvent.JUMP
import com.jaypetez.byrdman.core.GameEvent.SHIELD
import com.jaypetez.byrdman.core.GameEvent.SLIDE
import com.jaypetez.byrdman.core.GameEvent.STARTED
import com.jaypetez.byrdman.core.GameEvent.THROW
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Mode
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.test.Test

class GoalsTest {
    /** A flat custom stage: [above] is the row just over the ground, then the finish. */
    private fun flatStage(above: String) = Game.fromRows(
        ".".repeat(60),
        (above + "F").padEnd(60, '.'),
        "#".repeat(60),
        "#".repeat(60),
    )

    /** The place in [goals]' deal (lap 0) where pool mission [index] is dealt (#156: the deal is shuffled). */
    private fun dealPlace(goals: Goals, index: Int) = (Goals.STARTERS until Goals.POOL.size).first { goals.dealtAt(it) == index }

    private fun idle() = Game.fromRows(".".repeat(40), ".".repeat(40), "#".repeat(40), "#".repeat(40))

    /** Plays [g] with no input (one press to start) through [goals], until [done] or [limit]. */
    private fun play(g: Game, goals: Goals, p: Progress, limit: Int = 60 * 60, bot: Autopilot? = null, done: (Game) -> Boolean): List<GameEvent> {
        val all = ArrayList<GameEvent>()
        var first = true
        repeat(limit) {
            if (done(g)) return all
            g.step(bot?.decide(g) ?: if (first) Input.JUMP else Input.NONE)
            first = false
            all += g.events
            goals.record(g.events, g, p)
        }
        return all
    }

    @Test
    fun `stats count each event once`() {
        val goals = Goals()
        val p = Progress()
        val g = idle()
        goals.record(listOf(STARTED, JUMP, JUMP, DOUBLE_JUMP, SLIDE, THROW, THROW, COIN, BIG_COIN, DEFEAT, CHECKPOINT, SHIELD, GameEvent.HEART), g, p)
        goals.record(listOf(DIED, BOSS_DEFEATED, GameEvent.HURT, GameEvent.LANDED), g, p)
        val want = mapOf(
            Stat.RUNS to 1L, Stat.JUMPS to 2L, Stat.DOUBLE_JUMPS to 1L, Stat.SLIDES to 1L, Stat.THROWS to 2L,
            Stat.COINS to 1L, Stat.BIG_COINS to 1L, Stat.DEFEATS to 1L, Stat.CHECKPOINTS to 1L, Stat.POWER_UPS to 2L,
            Stat.DEATHS to 1L, Stat.BOSSES to 1L, Stat.STAGES to 0L,
        )
        for ((s, n) in want) assertEquals(s.name, n, goals[s])
        // The jump mission (pool 1) moved on by the two jumps.
        assertEquals(2, goals.missions.single { it.def.kind == MissionKind.JUMPS }.progress)
    }

    @Test
    fun `a real stage played by the autopilot - stats match its events the wallet gets its coins`() {
        val goals = Goals()
        val p = Progress()
        val g = Game.stage("0-1")
        val events = play(g, goals, p, 60 * 60 * 5, Autopilot()) { it.phase == Phase.FINISHED }
        val r = g.result!!
        assertEquals(events.count { it == JUMP }.toLong(), goals[Stat.JUMPS])
        assertEquals(events.count { it == COIN }.toLong(), goals[Stat.COINS])
        assertEquals(r.coins.toLong(), goals[Stat.COINS])
        assertEquals(1L, goals[Stat.STAGES])
        assertEquals(1L, goals[Stat.RUNS])
        assertTrue("time played", goals[Stat.TICKS] >= r.ticks)
        assertTrue("distance run: ${goals[Stat.DISTANCE]} m", goals[Stat.DISTANCE] > 100)
        assertEquals(Goals.runCoins(r.coins, r.bigCoins), goals.lastRun.banked)
        // The wallet holds the run's coins plus whatever missions and badges paid.
        assertEquals(goals[Stat.COINS_EARNED], goals.wallet.toLong())
        assertTrue(goals.wallet >= goals.lastRun.banked)
        assertTrue("first clear", goals.unlocked("first"))
    }

    @Test
    fun `a mission completes pays and the next pool mission takes its slot`() {
        val goals = Goals()
        val p = Progress()
        val g = idle()
        assertEquals(listOf(0, 1, 2), goals.missions.map { it.seq })
        assertEquals(MissionKind.COINS, goals.missions[0].def.kind)
        assertEquals(50, goals.missions[0].goal)
        repeat(49) { goals.record(listOf(COIN), g, p) }
        assertEquals(49, goals.missions[0].progress)
        assertEquals(0, goals.wallet)
        assertTrue("completing saves at once", goals.record(listOf(COIN), g, p))
        assertEquals(20, goals.wallet)
        assertEquals(1L, goals[Stat.MISSIONS])
        // The next one dealt (#156: the shuffled deal's 4th place, after the three starters).
        assertEquals(listOf(goals.dealtAt(3), 1, 2), goals.missions.map { it.seq })
        assertTrue(goals.dealtAt(3) in Goals.STARTERS until Goals.POOL.size)
        assertEquals(0, goals.missions[0].progress)
        assertTrue(goals.lastRun.completed.single().contains("Collect 50 coins"))
        assertTrue(goals.toast!!.startsWith("Mission done"))
        // More coins don't pay again (the coin mission is gone from the slots).
        goals.record(listOf(COIN), g, p)
        assertEquals(20, goals.wallet)
    }

    @Test
    fun `the pool comes round again harder and never puts one mission in two slots`() {
        val lap = ActiveMission(Goals.POOL.size + 1, 0)
        assertEquals(MissionKind.JUMPS, lap.def.kind)
        assertEquals("lap 2 asks double", 200, lap.goal)
        assertEquals(Goals.POOL[1].reward + 10, lap.reward)
        assertEquals("a yes-or-no mission stays 1", 1, ActiveMission(Goals.POOL.size + 8, 0).goal)

        // A version 14 save whose deal is at the start of lap 2. The jump mission finishes: its slot
        // gets lap 2's first mission dealt that isn't in a slot (pools 0, 1 and 19 are), doubled.
        val n = Goals.POOL.size
        val goals = Progress.decode("v=14;pool=$n;m0=0;m1=1;m2=19;mseq=$n").goals
        val expected = (n until 2 * n).map { goals.dealtAt(it) }.first { it % n !in setOf(0, 1, 19) }
        repeat(100) { goals.record(listOf(JUMP), idle(), Progress()) }
        assertEquals(listOf(0, expected, 19), goals.missions.map { it.seq })
        assertEquals("lap 2", 1, goals.missions[1].lap)
        val def = goals.missions[1].def
        if (!def.kind.yesNo) assertEquals(def.goal * 2, goals.missions[1].goal)
    }

    @Test
    fun `one-run missions - a flawless stage and every big coin in one run`() {
        val p = Progress()
        // Put the two stage missions in slots, as a save would.
        val goals = Progress.decode("v=2;m0=8;m1=10;m2=0;mseq=11").goals
        assertEquals(MissionKind.FLAWLESS_STAGE, goals.missions[0].def.kind)
        assertEquals(MissionKind.ALL_BIG_COINS_STAGE, goals.missions[1].def.kind)
        val g = flatStage("....o.o.C.......")
        play(g, goals, p) { it.phase == Phase.FINISHED }
        assertTrue(g.result!!.flawless && g.result!!.allBigCoins)
        // Both missions paid (60 each) and were replaced, plus the first-clear badge (20) and the run's coins.
        assertEquals(60 + 60 + 20, goals.wallet - Goals.runCoins(2, 1))
        // Both replaced, in slot order, by the next two places of the deal (the version 2 save's deal
        // starts again after the starters) that hold none of the three missions in slots.
        val n = Goals.POOL.size
        val next = (Goals.STARTERS until n).map { goals.dealtAt(it) }.filter { it % n !in setOf(8, 10, 0) }.take(2)
        assertEquals(listOf(next[0], next[1], 0), goals.missions.map { it.seq })
    }

    @Test
    fun `an assisted flawless clear does not finish the no-damage mission but still earns coins`() {
        val goals = Progress.decode("v=2;m0=8;m1=0;m2=1;mseq=9").goals
        val p = Progress()
        val g = Game.custom(flatStage("..o.o.o").level, assist = com.jaypetez.byrdman.core.Assist(extraHearts = 1))
        play(g, goals, p) { it.phase == Phase.FINISHED }
        assertTrue(g.result!!.assisted)
        assertEquals(8, goals.missions[0].seq)
        assertEquals(0, goals.missions[0].progress)
        assertEquals(3, goals.lastRun.banked)
    }

    @Test
    fun `endless pays its coins when the run ends and only once`() {
        val goals = Goals()
        val p = Progress()
        val g = Game.endless(3)
        play(g, goals, p, 60 * 60 * 10) { GameEvent.DIED in it.events }
        assertEquals(Mode.ENDLESS, g.mode)
        assertEquals(Phase.GAME_OVER, g.phase)
        val coins = Goals.runCoins(g.coinsCollected, g.bigCoinsCollected)
        assertEquals(coins, goals.lastRun.banked)
        assertFalse("quitting after game over pays nothing more", goals.leftRun(g))
        assertEquals(coins, goals.lastRun.banked)
    }

    @Test
    fun `quitting endless mid-run banks it quitting a stage keeps nothing`() {
        val goals = Goals()
        val p = Progress()
        val stage = flatStage("..o.o.o.o.o.o.o")
        play(stage, goals, p) { it.coinsCollected >= 3 }
        assertFalse(goals.leftRun(stage))
        assertEquals(0, goals.wallet)
        assertEquals("the coins still count in the stats", 3L, goals[Stat.COINS])

        val endless = Game.endless(9)
        play(endless, goals, p, 60 * 20, Autopilot()) { it.tick > 60 * 10 }
        assertEquals(Phase.RUNNING, endless.phase)
        assertTrue(goals.leftRun(endless))
        assertEquals(Goals.runCoins(endless.coinsCollected, endless.bigCoinsCollected), goals.lastRun.banked)
    }

    @Test
    fun `endless score mission needs one unassisted run`() {
        val goals = Progress.decode("v=2;m0=12;m1=0;m2=1;mseq=13").goals
        assertEquals(MissionKind.ENDLESS_SCORE, goals.missions[0].def.kind)
        val g = Game.endless(4, assist = com.jaypetez.byrdman.core.Assist(extraHearts = 2))
        play(g, goals, Progress(), 60 * 60) { it.score > 50 }
        assertEquals("assisted: no progress", 0, goals.missions[0].progress)
        val fair = Game.endless(4)
        play(fair, goals, Progress(), 60 * 60) { it.score > 50 }
        assertTrue(goals.missions[0].progress > 50)
    }

    @Test
    fun `achievements unlock once and pay once`() {
        val goals = Goals()
        val p = Progress()
        val g = idle()
        goals.record(listOf(FINISHED), g, p)
        assertTrue(goals.unlocked("first"))
        val after = goals.wallet
        assertEquals(20, after)
        repeat(5) { goals.record(listOf(FINISHED), g, p) }
        assertEquals("no second payment", 20, goals.wallet)
        assertEquals(1, goals.lastRun.completed.count { it.contains("First Flight") })
        assertEquals(1, goals.unlockedCount)
        repeat(500) { goals.record(listOf(JUMP), g, p) }
        assertTrue(goals.unlocked("jumps500"))
    }

    @Test
    fun `star achievements read the saved stars`() {
        val goals = Goals()
        val stars = Content.default.stages.filter { Progress.worldOf(it.id) == 0 }.associate { it.id to 3 }
        val p = Progress(stars)
        goals.record(emptyList(), idle(), p)
        assertTrue(goals.unlocked("training3"))
        assertFalse(goals.unlocked("meadow3"))
    }

    @Test
    fun `the crow the owl the hawk the vulture and the phoenix are beaten in their own stages`() {
        for ((id, badge) in listOf("1-5" to "crow", "2-5" to "owl", "3-5" to "hawk", "4-5" to "vulture", "5-5" to "phoenix", "6-5" to "eagle", "7-5" to "bat", "8-5" to "crab", "9-5" to "ufo", "10-5" to "crowking")) {
            val goals = Goals()
            val g = Game.stage(id)
            play(g, goals, Progress(), 60 * 60 * 5, Autopilot()) { it.phase == Phase.FINISHED }
            assertTrue("$id: $badge", goals.unlocked(badge))
            assertEquals(1L, goals[Stat.BOSSES])
        }
    }

    @Test
    fun `every badge keeps its save bit and the desert's and the volcano's two each are added at the end`() {
        // A badge is saved as bit i of `ach`, i its place in the list: none may ever move.
        assertEquals(
            listOf(
                "first", "training3", "meadow3", "forest3", "crow", "owl", "bossFlawless", "coins1000", "jumps500",
                "endless2000", "defeats100", "throws200", "missions10", "distance10k", "stars30", "allBig",
                "peak3", "hawk", "iron", "time10", "dune4", "vulture", "volcano5", "phoenix", "sky6", "eagle",
            ),
            Goals.ACHIEVEMENTS.take(26).map { it.id },
        )
        // The sky castle's two are bits 24 and 25; the night city's are 26 and 27.
        assertEquals(26, Goals.ACHIEVEMENTS.indexOfFirst { it.id == "night7" })
        assertEquals(27, Goals.ACHIEVEMENTS.indexOfFirst { it.id == "bat" })
        // The feathers' three (batch 27) are bits 28 to 30.
        assertEquals(listOf("feather1", "feather3", "featherWorld"), Goals.ACHIEVEMENTS.drop(28).take(3).map { it.id })
        // The coral reef's two (batch 37) are bits 31 and 32, after them.
        assertEquals(listOf("reef8", "crab"), Goals.ACHIEVEMENTS.drop(31).take(2).map { it.id })
        // The Moon's two (batch 38) are bits 33 and 34, appended after them.
        assertEquals(listOf("moon9", "ufo"), Goals.ACHIEVEMENTS.drop(33).take(2).map { it.id })
        // The Clockwork Tower's two (batch 39) are bits 35 and 36, appended after them.
        assertEquals(listOf("clock10", "crowking"), Goals.ACHIEVEMENTS.drop(35).take(2).map { it.id })
        // The true ending's Golden Byrd (batch 40) is bit 37, appended after them.
        assertEquals(listOf("golden"), Goals.ACHIEVEMENTS.drop(37).map { it.id })
        assertEquals(38, Goals.ACHIEVEMENTS.size)
        // A save from before the tower (bits 0..34 all set) reads back with exactly those, the tower's two off.
        val beforeTower = Progress.decode("v=12;ach=${(1L shl 35) - 1}")
        for (i in 0 until 35) assertTrue(beforeTower.goals.unlocked(Goals.ACHIEVEMENTS[i].id))
        assertFalse(beforeTower.goals.unlocked("clock10"))
        assertFalse(beforeTower.goals.unlocked("crowking"))
        // A save from before the Moon (bits 0..32 all set) reads back with exactly those, the Moon's two off.
        val beforeMoon = Progress.decode("v=12;ach=${(1L shl 33) - 1}")
        for (i in 0 until 33) assertTrue(beforeMoon.goals.unlocked(Goals.ACHIEVEMENTS[i].id))
        assertFalse(beforeMoon.goals.unlocked("moon9"))
        assertFalse(beforeMoon.goals.unlocked("ufo"))
        // A save from before the reef (bits 0..30 all set) reads back with exactly those, the reef's two off.
        val beforeReef = Progress.decode("v=12;ach=${(1L shl 31) - 1}")
        for (i in 0 until 31) assertTrue(beforeReef.goals.unlocked(Goals.ACHIEVEMENTS[i].id))
        assertFalse(beforeReef.goals.unlocked("reef8"))
        assertFalse(beforeReef.goals.unlocked("crab"))
        // A save from before the desert (bits 0..19 all set) reads back with exactly those, and the new ones off.
        val old = Progress.decode("v=5;ach=${(1L shl 20) - 1}")
        for (i in 0 until 20) assertTrue(old.goals.unlocked(Goals.ACHIEVEMENTS[i].id))
        assertFalse(old.goals.unlocked("dune4"))
        assertFalse(old.goals.unlocked("vulture"))
        // And one from before the volcano (bits 0..21 set): the volcano's two are off, the rest on.
        val desert = Progress.decode("v=5;ach=${(1L shl 22) - 1}")
        for (i in 0 until 22) assertTrue(desert.goals.unlocked(Goals.ACHIEVEMENTS[i].id))
        assertFalse(desert.goals.unlocked("volcano5"))
        assertFalse(desert.goals.unlocked("phoenix"))
        assertEquals(22, Goals.ACHIEVEMENTS.indexOfFirst { it.id == "volcano5" })
        assertEquals(23, Goals.ACHIEVEMENTS.indexOfFirst { it.id == "phoenix" })
        // And one from before the sky castle (bits 0..23 set): the sky's two are off, the rest on.
        val volcano = Progress.decode("v=5;ach=${(1L shl 24) - 1}")
        for (i in 0 until 24) assertTrue(volcano.goals.unlocked(Goals.ACHIEVEMENTS[i].id))
        assertFalse(volcano.goals.unlocked("sky6"))
        assertFalse(volcano.goals.unlocked("eagle"))
        assertEquals(24, Goals.ACHIEVEMENTS.indexOfFirst { it.id == "sky6" })
        assertEquals(25, Goals.ACHIEVEMENTS.indexOfFirst { it.id == "eagle" })
    }

    @Test
    fun `Cloud Walker needs three stars on every sky castle stage`() {
        val goals = Goals()
        val sky = (1..5).map { "6-$it" }
        goals.record(emptyList(), idle(), Progress(sky.drop(1).associateWith { 3 } + ("6-1" to 2)))
        assertFalse(goals.unlocked("sky6"))
        // Three stars on every volcano stage is the volcano's badge, not this one.
        goals.record(emptyList(), idle(), Progress((1..5).associate { "5-$it" to 3 }))
        assertFalse(goals.unlocked("sky6"))
        goals.record(emptyList(), idle(), Progress(sky.associateWith { 3 }))
        assertTrue(goals.unlocked("sky6"))
    }

    @Test
    fun `Dune Master needs three stars on every desert stage`() {
        val goals = Goals()
        val desert = (1..5).map { "4-$it" }
        val almost = Progress(desert.dropLast(1).associateWith { 3 } + ("4-5" to 2))
        goals.record(emptyList(), idle(), almost)
        assertFalse(goals.unlocked("dune4"))
        goals.record(emptyList(), idle(), Progress(desert.associateWith { 3 }))
        assertTrue(goals.unlocked("dune4"))
    }

    @Test
    fun `Fire Walker needs three stars on every volcano stage`() {
        val goals = Goals()
        val volcano = (1..5).map { "5-$it" }
        val almost = Progress(volcano.drop(1).associateWith { 3 } + ("5-1" to 2))
        goals.record(emptyList(), idle(), almost)
        assertFalse(goals.unlocked("volcano5"))
        // Three stars on every desert stage is the desert's badge, not this one.
        goals.record(emptyList(), idle(), Progress((1..5).associate { "4-$it" to 3 }))
        assertFalse(goals.unlocked("volcano5"))
        goals.record(emptyList(), idle(), Progress(volcano.associateWith { 3 }))
        assertTrue(goals.unlocked("volcano5"))
    }

    @Test
    fun `wallet missions badges and stats survive a save and load`() {
        val p = Progress(mapOf("1-1" to 3), endlessBest = 70)
        val goals = p.goals
        val g = idle()
        repeat(60) { goals.record(listOf(COIN, JUMP), g, p) }
        goals.record(listOf(FINISHED), g, p)
        val text = p.encode()
        assertTrue(text, text.startsWith("v=${Progress.VERSION};"))
        val back = Progress.decode(text)
        assertEquals(mapOf("1-1" to 3), back.stars)
        assertEquals(70, back.endlessBest)
        assertEquals(goals.wallet, back.goals.wallet)
        assertEquals(goals.achievements, back.goals.achievements)
        assertEquals(goals.missions, back.goals.missions)
        for (s in Stat.entries) assertEquals(s.name, goals[s], back.goals[s])
        assertEquals("encodes the same again", text, back.encode())
    }

    @Test
    fun `old saves load with an empty wallet and the first missions`() {
        for (old in listOf("v=1;endless=40;0-1=3;1-2=2", "endless=40;0-1=3;1-2=2")) {
            val p = Progress.decode(old)
            assertEquals(mapOf("0-1" to 3, "1-2" to 2), p.stars)
            assertEquals(40, p.endlessBest)
            assertEquals(0, p.goals.wallet)
            assertEquals(listOf(0, 1, 2), p.goals.missions.map { it.seq })
            assertEquals(0L, p.goals.achievements)
            for (s in Stat.entries) assertEquals(0L, p.goals[s])
        }
    }

    @Test
    fun `damaged values are clamped or skipped never read as stars`() {
        val p = Progress.decode(
            "v=2;wallet=-5;ach=999999999999;m0=4;m1=4;m2=x;mp0=99999;mp1=-3;mseq=-1;s.jumps=abc;s.coins=-9;" +
                "s.slides=99999999999999;s.unknown=5;zzz=1;1-1=3;0-2=7",
        )
        assertEquals(mapOf("1-1" to 3), p.stars)
        val g = p.goals
        assertEquals(0, g.wallet)
        assertEquals("only real badges", 999999999999L and ((1L shl Goals.ACHIEVEMENTS.size) - 1), g.achievements)
        assertEquals(3, g.missions.map { it.seq % Goals.POOL.size }.distinct().size)
        assertEquals(4, g.missions[0].seq)
        assertEquals("progress clamped to the goal", g.missions[0].goal, g.missions[0].progress)
        assertTrue(g.missions.all { it.progress in 0..it.goal })
        assertEquals(0L, g[Stat.JUMPS])
        assertEquals(0L, g[Stat.COINS])
        assertEquals(1_000_000_000L, g[Stat.SLIDES])
        // The duplicate got the deal's next mission not in a slot (#156: the deal restarts for an old save).
        val deal = (Goals.STARTERS until Goals.POOL.size).map { g.dealtAt(it) }
        val first = deal.first { it !in setOf(4, 2) }
        assertEquals("the duplicate got a new mission from the deal", listOf(4, first, 2), g.missions.map { it.seq })
        val wallet = g.wallet
        g.record(emptyList(), idle(), p) // the clamped mission 0 is complete: it pays and is replaced
        assertEquals("the mission (First Flight is already in the damaged badge bits)", wallet + Goals.POOL[4].reward, g.wallet)
        val second = deal.drop(deal.indexOf(first) + 1).first { it !in setOf(4, first, 2) }
        assertEquals(listOf(second, first, 2), g.missions.map { it.seq })
    }

    @Test
    fun `reset progress clears the wallet missions badges and stats too`() {
        val p = Progress(mapOf("0-1" to 3))
        val g = idle()
        repeat(60) { p.goals.record(listOf(COIN, JUMP), g, p) }
        p.goals.record(listOf(FINISHED), g, p)
        assertTrue(p.goals.wallet > 0)
        val m = Menu(Content.default, p)
        val w = 1920f
        val h = 1080f
        fun tap(id: String) {
            val b = m.buttons(w, h).single { it.id == id }
            assertEquals(id, m.tap((b.left + b.right) / 2, (b.top + b.bottom) / 2, w, h))
        }
        tap("settings")
        tap("tab:data")
        tap("set:reset")
        m.answerGate()
        assertEquals(0, p.goals.wallet)
        assertEquals(0L, p.goals.achievements)
        assertEquals(listOf(0, 1, 2), p.goals.missions.map { it.seq })
        assertTrue(p.goals.missions.all { it.progress == 0 })
        for (s in Stat.entries) assertEquals(0L, p.goals[s])
        // A new save's, but for the deal's seed (#156): not progress, it is kept.
        assertEquals(Progress().also { it.goals.seedDeal(p.goals.dealSeed) }.encode(), p.encode())
    }

    @Test
    fun `the pool has about sixty missions and the badges about fifteen all named`() {
        assertTrue(Goals.POOL.size in 55..65)
        assertTrue(Goals.ACHIEVEMENTS.size in 14..40)
        assertTrue("fits in the save bits", Goals.ACHIEVEMENTS.size < 63)
        assertEquals(Goals.ACHIEVEMENTS.size, Goals.ACHIEVEMENTS.map { it.id }.distinct().size)
        assertEquals(Stat.entries.size, Stat.entries.map { it.key }.distinct().size)
        for (m in Goals.POOL) assertFalse(m.text(m.goal).contains("%"))
        // Every single-run mission says so.
        for (m in Goals.POOL.filter { it.kind.singleRun }) {
            val t = m.text(m.goal)
            assertTrue(t, "one run" in t || "a stage" in t)
        }
    }

    // ------------------------------------------------------------------ review fixes

    @Test
    fun `reset in the middle of a stage - that run pays nothing and moves nothing afterwards`() {
        val p = Progress()
        val goals = p.goals
        val g = flatStage("..o.o.o.o.o.o.o.o.o.o")
        play(g, goals, p) { it.coinsCollected >= 3 }
        p.clear()
        play(g, goals, p) { it.phase == Phase.FINISHED }
        assertEquals(10, g.coinsCollected)
        assertEquals("no coins banked into the fresh wallet", 0, goals.wallet)
        for (s in Stat.entries) assertEquals(s.name, 0L, goals[s])
        assertTrue(goals.missions.all { it.progress == 0 })
        assertEquals(Progress().encode(), p.encode())
        // The next run counts again.
        val next = flatStage("..o.o")
        play(next, goals, p) { it.phase == Phase.FINISHED }
        assertEquals(1L, goals[Stat.STAGES])
        assertTrue(goals.wallet > 0)
    }

    @Test
    fun `reset in the middle of an endless run - quitting it afterwards pays nothing`() {
        val p = Progress()
        val g = Game.endless(9)
        play(g, p.goals, p, 60 * 20, Autopilot()) { it.coinsCollected >= 2 }
        p.clear()
        assertFalse(p.goals.leftRun(g))
        assertEquals(0, p.goals.wallet)
    }

    @Test
    fun `a toast only ages while it can be seen`() {
        val goals = Goals()
        repeat(50) { goals.record(listOf(COIN), idle(), Progress()) }
        val toast = goals.toast
        assertTrue(toast != null)
        repeat(Goals.TOAST_TICKS * 3) { goals.tickToasts(shown = false) }
        assertEquals("still waiting while hidden", toast, goals.toast)
        repeat(Goals.TOAST_TICKS) { goals.tickToasts(shown = true) }
        assertFalse(goals.toast == toast)
    }

    @Test
    fun `every star badge can really be earned - each stage it needs has big coins for the second star`() {
        val stages = Content.default.stages.map { it.id }
        for ((badge, world) in listOf("training3" to 0, "meadow3" to 1, "forest3" to 2, "peak3" to 3)) {
            val need = stages.filter { Progress.worldOf(it) == world }
            assertTrue(badge, need.isNotEmpty())
            for (id in need) {
                // The second star needs every big coin: there are three, and core's ContentTest
                // ("every big coin in a stage can be reached") finds a way to each one.
                assertEquals("$badge needs 3 stars on $id: big coins", 3, Game.stage(id).totalBigCoins)
                // The third needs a clear without a hit: the autopilot gets one, no assists.
                val g = Game.stage(id)
                val bot = Autopilot()
                var ticks = 0
                while (g.phase != Phase.FINISHED && g.phase != Phase.GAME_OVER && ticks++ < 60 * 60 * 5) g.step(bot.decide(g))
                val r = g.result
                assertTrue("$badge: the autopilot finishes $id", g.phase == Phase.FINISHED && r != null)
                assertTrue("$badge: the autopilot clears $id flawless: $r", r!!.flawless)
            }
        }
    }

    @Test
    fun `first flight unlocks from an old save's finished stages`() {
        val p = Progress.decode("v=1;endless=0;0-1=1")
        assertEquals(0L, p.goals[Stat.STAGES])
        p.goals.record(emptyList(), idle(), p)
        assertTrue(p.goals.unlocked("first"))
    }

    @Test
    fun `distance counts only new ground not ground run again after a respawn`() {
        // Ground for 20 tiles, then a pit: the runner falls, respawns at the start, and runs it again.
        val g = Game.fromRows(".".repeat(60), ".".repeat(60), "#".repeat(20) + ".".repeat(40), "#".repeat(20) + ".".repeat(40))
        val goals = Goals()
        play(g, goals, Progress(), 60 * 30) { false }
        assertTrue("died a few times: ${goals[Stat.DEATHS]}", goals[Stat.DEATHS] >= 3)
        assertTrue("distance ${goals[Stat.DISTANCE]} m", goals[Stat.DISTANCE] in 15L..25L)
    }

    @Test
    fun `a one-run mission handed out mid-run counts only from the next run`() {
        // The coin mission is one coin from done; the next dealt is pool 16, "40 coins in one run".
        val place = dealPlace(Goals(), 16)
        val p = Progress.decode("v=14;pool=${Goals.POOL.size};m0=0;mp0=49;m1=1;m2=2;mseq=$place")
        val goals = p.goals
        val g = flatStage("..o.o.o.o.o.o.o.o")
        play(g, goals, p) { it.phase == Phase.FINISHED }
        val slot = goals.missions.indexOfFirst { it.seq == 16 }
        assertEquals(MissionKind.RUN_COINS, goals.missions[slot].def.kind)
        assertEquals("the run's coins from before don't count", 0, goals.missions[slot].progress)
        val next = flatStage("..o.o.o")
        play(next, goals, p) { it.phase == Phase.FINISHED }
        assertEquals(3, goals.missions[slot].progress)
    }

    @Test
    fun `a one-run mission handed out mid-run still counts only from the next run after a process-death resume`() {
        // As above: one coin from done, the next dealt is pool 16, "40 coins in one run".
        val place = dealPlace(Goals(), 16)
        val p = Progress.decode("v=16;pool=${Goals.POOL.size};m0=0;mp0=49;m1=1;m2=2;mseq=$place")
        val goals = p.goals
        // 8 coins, then a checkpoint, then the finish.
        fun level() = com.jaypetez.byrdman.core.Level.fromRows(
            ".".repeat(60),
            "..o.o.o.o.o.o.o.o...K....F".padEnd(60, '.'),
            "#".repeat(60),
            "#".repeat(60),
        )
        val g = Game.custom(level())
        play(g, goals, p) { CHECKPOINT in it.events }
        assertEquals(8, g.coinsCollected)
        val slot = goals.missions.indexOfFirst { it.seq == 16 }
        assertEquals(MissionKind.RUN_COINS, goals.missions[slot].def.kind)
        assertEquals("dealt mid-run: the run's coins don't count", 0, goals.missions[slot].progress)
        // Pause, the process is killed: the save holds the run on hold, a cold start reads it back.
        // (A custom stage has no save id: the point is saved under 1-1 and played on the same hand-made level.)
        p.resume = g.resumePoint()!!.copy(stageId = "1-1")
        val cold = Progress.decode(p.encode())
        val r = Game.resumeCustom(level(), cold.resume!!)!!
        assertEquals(8, r.coinsCollected)
        cold.goals.follow(r)
        play(r, cold.goals, cold) { it.phase == Phase.FINISHED }
        val s = cold.goals.missions.indexOfFirst { it.seq == 16 }
        assertEquals("the resumed run is the same run: its coins from before the mission was dealt don't count", 0, cold.goals.missions[s].progress)
    }

    @Test
    fun `a one-run mission swapped in while a run is on hold still counts only from the next run after a process-death resume`() {
        // A SWAP (the free reroll) from the pause menu of a run on hold deals pool 16, "40 coins in one run".
        val place = dealPlace(Goals(), 16)
        val p = Progress.decode("v=${Progress.VERSION};pool=${Goals.POOL.size};m0=0;mp0=0;m1=1;m2=2;mseq=$place")
        fun level() = com.jaypetez.byrdman.core.Level.fromRows(
            ".".repeat(60),
            "..o.o.o.o.o.o.o.o...K....F".padEnd(60, '.'),
            "#".repeat(60),
            "#".repeat(60),
        )
        val g = Game.custom(level())
        play(g, p.goals, p) { CHECKPOINT in it.events }
        assertTrue(p.goals.reroll(0, day = 20_000))
        assertEquals(16, p.goals.missions[0].seq)
        p.resume = g.resumePoint()!!.copy(stageId = "1-1")
        val cold = Progress.decode(p.encode())
        val r = Game.resumeCustom(level(), cold.resume!!)!!
        cold.goals.follow(r)
        play(r, cold.goals, cold) { it.phase == Phase.FINISHED }
        assertEquals("swapped in during the run on hold: its coins don't count", 0, cold.goals.missions[0].progress)
    }

    @Test
    fun `migration - the missions dealt during a run on hold are read from version 17 junk before it or without a run - issue 292`() {
        assertEquals(17, Progress.RESUME_DEALT_VERSION)
        assertTrue(Progress.VERSION >= Progress.RESUME_DEALT_VERSION)
        val run = com.jaypetez.byrdman.core.ResumePoint("1-2", 1, 120, 14, 1, 0, 0, 2).encode()
        val base = Progress().also { it.resume = com.jaypetez.byrdman.core.ResumePoint.decode(run) }.encode()
        assertTrue(base, base.startsWith("v=${Progress.VERSION};"))
        assertFalse("nothing dealt in the run: no key", ";run.m=" in base)
        // Version 17 reads the slots back.
        assertEquals(5, Progress.decode("$base;run.m=5").goals.dealtOnHold)
        // Version 16 never wrote it: a key in such a save (edited) is junk, and the rest reads the same.
        val v16 = base.replaceFirst("v=${Progress.VERSION};", "v=16;")
        val old = Progress.decode("$v16;run.m=5")
        assertEquals(0, old.goals.dealtOnHold)
        assertEquals("only the version changes", base, Progress.decode(v16).encode())
        // Without a run on hold it means nothing; damaged or out-of-range values read as none.
        assertEquals(0, Progress.decode("v=${Progress.VERSION};run.m=5").goals.dealtOnHold)
        for (bad in listOf("8", "-1", "x", "")) assertEquals(bad, 0, Progress.decode("$base;run.m=$bad").goals.dealtOnHold)
    }

    @Test
    fun `goals double every lap - lap 3 asks four times as much`() {
        val jumps = Goals.POOL[1]
        assertEquals(jumps.goal, ActiveMission(1, 0).goal)
        assertEquals(jumps.goal * 2, ActiveMission(Goals.POOL.size + 1, 0).goal)
        assertEquals(jumps.goal * 4, ActiveMission(2 * Goals.POOL.size + 1, 0).goal)
        assertEquals(jumps.reward + 20, ActiveMission(2 * Goals.POOL.size + 1, 0).reward)
        assertEquals("capped, never overflows", 1_000_000_000, ActiveMission(60 * Goals.POOL.size + 17, 0).goal)
    }

    @Test
    fun `coins paid for landed flips count as coins collected once`() {
        // A snowboard ride off a high bank (batch 31): one landed flip pays its coins straight into
        // the run's coins, with no COIN event. The stat and the coin missions count them, once.
        val t = com.jaypetez.byrdman.core.Config.TILE
        val g = Game.fromRows(
            ".".repeat(200), ".".repeat(200), ".".repeat(200),
            (".....3" + ".".repeat(144) + "0").padEnd(200, '.'),
            "#".repeat(40) + ".".repeat(160), "#".repeat(40) + ".".repeat(160),
            "#".repeat(200), "#".repeat(200),
        )
        val goals = Goals()
        val p = Progress()
        val events = ArrayList<GameEvent>()
        fun step(i: Input) {
            g.step(i)
            events += g.events
            goals.record(g.events, g, p)
        }
        step(Input.JUMP)
        step(Input.NONE)
        var n = 0
        while (g.player.x <= 37 * t) { step(Input.NONE); check(n++ < 2000) }
        assertEquals(com.jaypetez.byrdman.core.RideKind.BOARD, g.ride)
        repeat(20) { step(Input.JUMP) }
        step(Input.NONE)
        step(Input.JUMP)
        assertTrue("a flip", GameEvent.FLIP in g.events)
        step(Input.NONE)
        while (!g.player.onGround) { step(Input.NONE); check(n++ < 4000) }
        repeat(5) { step(Input.NONE) }
        assertTrue("a trick was landed", GameEvent.TRICK in events)
        assertEquals("no coins picked up", 0, events.count { it == COIN })
        assertEquals(com.jaypetez.byrdman.core.Config.FLIP_COINS, g.coinsCollected)
        assertEquals(g.coinsCollected.toLong(), goals[Stat.COINS])
    }

    @Test
    fun `Clockwork Climber needs three stars on every Clockwork Tower stage and the tower's badges take bits 35 and 36`() {
        val goals = Goals()
        val tower = (1..5).map { "10-$it" }
        goals.record(emptyList(), idle(), Progress(tower.drop(1).associateWith { 3 } + ("10-1" to 2)))
        assertFalse(goals.unlocked("clock10"))
        // Three stars on every World 1 stage ("1-1" is no prefix of "10-1") is not this one.
        goals.record(emptyList(), idle(), Progress((1..5).associate { "1-$it" to 3 }))
        assertFalse(goals.unlocked("clock10"))
        goals.record(emptyList(), idle(), Progress(tower.associateWith { 3 }))
        assertTrue(goals.unlocked("clock10"))
        assertTrue(goals.unlocked(35))
        assertEquals(36, Goals.ACHIEVEMENTS.indexOfFirst { it.id == "crowking" })
        assertEquals("Clockwork Climber", Goals.ACHIEVEMENTS[35].name)
        assertEquals("Crow King Toppled", Goals.ACHIEVEMENTS[36].name)
        val saved = Progress.decode(Progress(tower.associateWith { 3 }).also { it.goals.record(emptyList(), idle(), it) }.encode())
        assertTrue(saved.goals.unlocked("clock10"))
    }

    @Test
    fun `Moonwalker needs three stars on every Moon stage and the Moon's badges take bits 33 and 34`() {
        val goals = Goals()
        val moon = (1..5).map { "9-$it" }
        goals.record(emptyList(), idle(), Progress(moon.drop(1).associateWith { 3 } + ("9-1" to 2)))
        assertFalse(goals.unlocked("moon9"))
        // Three stars on every reef stage is the reef's badge, not this one.
        goals.record(emptyList(), idle(), Progress((1..5).associate { "8-$it" to 3 }))
        assertFalse(goals.unlocked("moon9"))
        goals.record(emptyList(), idle(), Progress(moon.associateWith { 3 }))
        assertTrue(goals.unlocked("moon9"))
        assertTrue(goals.unlocked(33))
        assertEquals(34, Goals.ACHIEVEMENTS.indexOfFirst { it.id == "ufo" })
        assertEquals("Moonwalker", Goals.ACHIEVEMENTS[33].name)
        assertEquals("Close Encounter", Goals.ACHIEVEMENTS[34].name)
        // And the bits survive a save and a load.
        val saved = Progress.decode(Progress(moon.associateWith { 3 }).also { it.goals.record(emptyList(), idle(), it) }.encode())
        assertTrue(saved.goals.unlocked("moon9"))
    }

    @Test
    fun `Reef Diver needs three stars on every coral reef stage and the reef's badges take bits 31 and 32`() {
        val goals = Goals()
        val reef = (1..5).map { "8-$it" }
        goals.record(emptyList(), idle(), Progress(reef.drop(1).associateWith { 3 } + ("8-1" to 2)))
        assertFalse(goals.unlocked("reef8"))
        // Three stars on every night stage is the night city's badge, not this one.
        goals.record(emptyList(), idle(), Progress((1..5).associate { "7-$it" to 3 }))
        assertFalse(goals.unlocked("reef8"))
        goals.record(emptyList(), idle(), Progress(reef.associateWith { 3 }))
        assertTrue(goals.unlocked("reef8"))
        assertTrue(goals.unlocked(31))
        assertEquals(32, Goals.ACHIEVEMENTS.indexOfFirst { it.id == "crab" })
        assertEquals("Reef Diver", Goals.ACHIEVEMENTS[31].name)
    }

    @Test
    fun `Rooftop Runner needs three stars on every night stage and the night city's badges keep bits 26 and 27`() {
        val goals = Goals()
        val night = (1..5).map { "7-$it" }
        goals.record(emptyList(), idle(), Progress(night.drop(1).associateWith { 3 } + ("7-1" to 2)))
        assertFalse(goals.unlocked("night7"))
        // Three stars on every volcano stage is the volcano's badge, not this one.
        goals.record(emptyList(), idle(), Progress((1..5).associate { "5-$it" to 3 }))
        assertFalse(goals.unlocked("night7"))
        goals.record(emptyList(), idle(), Progress(night.associateWith { 3 }))
        assertTrue(goals.unlocked("night7"))
        assertTrue(goals.unlocked(26))
        // A save from before the night city (bits 0..23 set) reads back with its badges and neither new one.
        val volcano = Progress.decode("v=5;ach=${(1L shl 24) - 1}")
        for (i in 0 until 24) assertTrue(volcano.goals.unlocked(Goals.ACHIEVEMENTS[i].id))
        assertFalse(volcano.goals.unlocked("night7"))
        assertFalse(volcano.goals.unlocked("bat"))
        // And the bits survive a save and a load.
        val saved = Progress.decode(Progress(night.associateWith { 3 }).also { it.goals.record(emptyList(), idle(), it) }.encode())
        assertTrue(saved.goals.unlocked("night7"))
    }

    @Test
    fun `every feather of the newest world alone earns Fully Fledged`() {
        // Follows the content: when a world is added this test moves to it, so a hard-coded range that
        // stops short of the newest world (e.g. `1..9` once World 10 ships) fails here.
        val newest = Content.default.stages.maxOf { Progress.worldOf(it.id) }
        assertTrue("World 9 or later", newest >= 9)
        val p = Progress()
        val stages = Content.default.stages.map { it.id }.filter { Progress.worldOf(it) == newest }
        assertTrue(stages.isNotEmpty())
        for (id in stages) p.feathers.grantForTests(id, 3)
        assertTrue(p.feathers.worldComplete(newest))
        for (w in 1 until newest) assertFalse("world $w", p.feathers.worldComplete(w))
        val goals = p.goals
        assertFalse(goals.unlocked("featherWorld"))
        val g = flatStage("..........")
        play(g, goals, p) { it.phase == Phase.FINISHED }
        assertEquals(Phase.FINISHED, g.phase)
        assertTrue("World $newest's feathers alone earn it", goals.unlocked("featherWorld"))
    }
}
