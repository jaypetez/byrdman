package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Config
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Launch batch 13 (#156): a pool of about 60 missions, a seeded shuffled deal, and one free reroll a day. */
class MissionDealTest {
    private val n = Goals.POOL.size

    private fun idle() = Game.fromRows(".".repeat(40), ".".repeat(40), "#".repeat(40), "#".repeat(40))

    @Test
    fun `the deal is the same for the same seed, different for another, and starts with the three starters`() {
        val a = Goals().also { it.seedDeal(20_000) }
        val b = Goals().also { it.seedDeal(20_000) }
        val c = Goals().also { it.seedDeal(20_001) }
        val deal = { g: Goals -> (0 until 3 * n).map { g.dealtAt(it) } }
        assertEquals(deal(a), deal(b))
        assertNotEquals(deal(a), deal(c))
        assertEquals("a new player's first three", listOf(0, 1, 2), (0 until Goals.STARTERS).map { a.dealtAt(it) })
        assertEquals(listOf(0, 1, 2), Goals().missions.map { it.seq })
        // Shuffled, not the pool's order.
        assertNotEquals((Goals.STARTERS until n).toList(), (Goals.STARTERS until n).map { a.dealtAt(it) })
        assertNotEquals((n until 2 * n).toList(), (n until 2 * n).map { a.dealtAt(it) })
    }

    @Test
    fun `each lap deals every pool mission exactly once, on that lap, so nothing repeats until the pool laps`() {
        val g = Goals().also { it.seedDeal(12345) }
        for (lap in 0 until 4) {
            val dealt = (lap * n until (lap + 1) * n).map { g.dealtAt(it) }
            assertEquals("lap $lap", (lap * n until (lap + 1) * n).toSet(), dealt.toSet())
        }
    }

    @Test
    fun `playing through a whole lap hands out no mission twice`() {
        val p = Progress()
        p.goals.seedDeal(777)
        val handed = ArrayList<Int>()
        handed += p.goals.missions.map { it.seq }
        val day = LocalDate.of(2027, 3, 1).toEpochDay()
        // Rerolls deal the next mission just as finishing one does: a whole lap of them, a day each.
        for (k in 0 until n - 3) {
            assertTrue(p.goals.reroll(k % 3, day + k))
            handed += p.goals.missions[k % 3].seq
        }
        assertEquals("every mission of lap 0 once", (0 until n).toSet(), handed.toSet())
        assertEquals(n, handed.size)
        // The next one is from lap 2.
        p.goals.reroll(0, day + n)
        assertEquals(1, p.goals.missions[0].lap)
    }

    @Test
    fun `missions of a world that needs Full Flight are dealt only to owners, and leave a slot when it lapses`() {
        val free = Progress().also { it.goals.seedDeal(99) }
        val m = Menu(Content.default, free) { LocalDate.of(2027, 3, 1) }
        m.setFullFlight(false, Entitlement.NONE)
        val day = LocalDate.of(2027, 3, 1).toEpochDay()
        val dealt = HashSet<Int>()
        for (k in 0 until 3 * n) {
            free.goals.reroll(k % 3, day + k)
            dealt += free.goals.missions.map { it.seq % n }
        }
        val paid = Goals.POOL.indices.filter { Goals.POOL[it].needsFullFlight }.toSet()
        assertEquals("one for each of Worlds 3 to 10", 8, paid.size)
        assertTrue("a free player is never dealt one: ${dealt intersect paid}", (dealt intersect paid).isEmpty())
        assertEquals("but every other one", Goals.POOL.indices.toSet() - paid, dealt)
        // An owner is dealt them.
        m.setFullFlight(true, Entitlement.OWNED)
        val owned = HashSet<Int>()
        for (k in 0 until 3 * n) {
            free.goals.reroll(k % 3, day + 1000 + k)
            owned += free.goals.missions.map { it.seq % n }
        }
        assertTrue(owned.containsAll(paid))
        // A lapsed Full Flight retires a paid world's mission from its slot.
        val lapsed = Progress.decode("v=14;pool=$n;m0=${paid.first()};mp0=1;m1=0;m2=1;mseq=3")
        val lm = Menu(Content.default, lapsed) { LocalDate.of(2027, 3, 1) }
        lm.setFullFlight(true, Entitlement.OWNED)
        assertFalse(lapsed.goals.retireStuck())
        assertTrue(lapsed.goals.missions[0].def.needsFullFlight)
        lm.setFullFlight(false, Entitlement.NONE)
        lapsed.goals.retireStuck()
        assertTrue(lapsed.goals.missions.none { it.def.needsFullFlight })
    }

    @Test
    fun `most of the pool is finishable with free content, across every kind of play`() {
        val free = Goals.POOL.filter { !it.needsFullFlight }
        assertTrue("about 50 free missions: ${free.size}", free.size >= 45)
        // Every free counter mission moves in free play (Training, Worlds 1 and 2, Endless, the daily, Zen).
        for (m in free) {
            if (m.kind.stat == null && m.kind.event == null && m.kind != MissionKind.ZEN_DISTANCE) continue
            assertTrue("${m.text(m.goal)}: ${m.kind} moves in free play", m.kind in FreeContent.reached)
        }
        // The pool covers every world, power-ups, bosses, feathers, Zen, Endless, the daily, stomps and throws.
        val kinds = Goals.POOL.map { it.kind }.toSet()
        for (k in listOf(MissionKind.POWER_UPS, MissionKind.BOSSES, MissionKind.FEATHERS, MissionKind.ZEN_DISTANCE, MissionKind.ENDLESS_SCORE, MissionKind.DAILIES, MissionKind.DEFEATS, MissionKind.THROWS)) {
            assertTrue("$k", k in kinds)
        }
        assertEquals((1..10).toSet(), Goals.POOL.filter { it.kind == MissionKind.WORLD_STAGES }.map { it.world }.toSet())
        // Texts are whole and different.
        assertEquals(n, Goals.POOL.map { it.text(it.goal) }.distinct().size)
    }

    @Test
    fun `one free reroll a day - a new mission from nothing, saved, and never twice the same date`() {
        val p = Progress()
        p.goals.seedDeal(5)
        val day = LocalDate.of(2027, 3, 1).toEpochDay()
        assertTrue(p.goals.canReroll(day))
        p.goals.record(List(30) { GameEvent.JUMP }, idle(), p)
        assertEquals(30, p.goals.missions[1].progress)
        val before = p.goals.missions.map { it.seq }
        val wallet = p.goals.wallet
        assertTrue(p.goals.reroll(1, day))
        assertNotEquals(before[1], p.goals.missions[1].seq)
        assertEquals("from nothing", 0, p.goals.missions[1].progress)
        assertEquals("the others stay", listOf(before[0], before[2]), listOf(p.goals.missions[0].seq, p.goals.missions[2].seq))
        assertEquals("a reroll pays nothing", wallet, p.goals.wallet)
        assertFalse("once a day", p.goals.canReroll(day))
        assertFalse(p.goals.reroll(0, day))
        // Saved: still used after a reload.
        val back = Progress.decode(p.encode())
        assertFalse(back.goals.canReroll(day))
        assertEquals(p.goals.missions, back.goals.missions)
        assertEquals(p.goals.dealSeed, back.goals.dealSeed)
        // The next day opens it again; a wrong clock (a day back) never locks it away.
        assertTrue(back.goals.canReroll(day + 1))
        assertTrue(back.goals.canReroll(day - 1))
        assertFalse(back.goals.reroll(3, day + 1))
        // Reset progress opens it again.
        back.clear()
        assertTrue(back.goals.canReroll(day))
    }

    @Test
    fun `the missions tab shows a SWAP button by each mission until the day's reroll is used`() {
        var today = LocalDate.of(2027, 3, 1)
        val p = Progress()
        val m = Menu(Content.default, p) { today }
        m.press("goals")
        val sizes = listOf(1920f to 1080f, 1440f to 1080f, 2400f to 1080f, 1024f to 768f) + PlatformLayoutTest.TABLETS
        for ((w, h) in sizes) {
            val bs = m.buttons(w, h)
            val swaps = bs.filter { it.id.startsWith(GoalsLayout.REROLL) }
            assertEquals(3, swaps.size)
            val all = bs + GoalsLayout.cells("missions", w, h)
            for (b in all) assertTrue("${b.id} on screen at ${w}x$h", b.left >= 0 && b.top >= 0 && b.right <= w && b.bottom <= h)
            for (i in all.indices) for (j in i + 1 until all.size) {
                val a = all[i]
                val o = all[j]
                assertFalse("${a.id} overlaps ${o.id} at ${w}x$h", a.left < o.right && o.left < a.right && a.top < o.bottom && o.top < a.bottom)
            }
            // Big enough to tap: at least 8% of the height each way.
            for (b in swaps) assertTrue(b.right - b.left >= 0.08f * h && b.bottom - b.top >= 0.08f * h)
        }
        assertTrue(GoalsLayout.REROLL_LABEL.length <= 6)
        val before = p.goals.missions[2].seq
        m.press("${GoalsLayout.REROLL}2")
        assertEquals(Screen.Goals("missions"), m.screen)
        assertNotEquals(before, p.goals.missions[2].seq)
        assertTrue("used: no more buttons today", m.buttons(1920f, 1080f).none { it.id.startsWith(GoalsLayout.REROLL) })
        val after = p.goals.missions.map { it.seq }
        m.press("${GoalsLayout.REROLL}0")
        assertEquals(after, p.goals.missions.map { it.seq })
        // Not on the other tabs.
        m.press("goals:event")
        today = today.plusDays(1)
        assertTrue(m.buttons(1920f, 1080f).none { it.id.startsWith(GoalsLayout.REROLL) })
        m.press("goals:missions")
        assertEquals(3, m.buttons(1920f, 1080f).count { it.id.startsWith(GoalsLayout.REROLL) })
    }

    @Test
    fun `a stage mission of one world counts only that world's stages`() {
        val p = Progress()
        val meadow = Goals.POOL.indexOfFirst { it.kind == MissionKind.WORLD_STAGES && it.world == 1 }
        val g = Progress.decode("v=14;pool=$n;m0=$meadow;m1=0;m2=1;mseq=3").goals
        fun clear(id: String) {
            val game = Game.stage(id)
            val bot = com.jaypetez.byrdman.core.Autopilot()
            var t = 0
            while (game.phase != Phase.FINISHED && t++ < 60 * 600) {
                game.step(bot.decide(game))
                g.record(game.events, game, p)
            }
        }
        clear("2-1")
        assertEquals("a Forest stage", 0, g.missions[0].progress)
        clear("1-1")
        assertEquals("a Meadow stage", 1, g.missions[0].progress)
    }

    @Test
    fun `a Zen mission counts Zen's ground, and Zen still earns no stat, coin or badge`() {
        val zen = Goals.POOL.indexOfFirst { it.kind == MissionKind.ZEN_DISTANCE }
        val p = Progress.decode("v=14;pool=$n;m0=$zen;m1=0;m2=1;mseq=3")
        val g = Game.zen(4L)
        var t = 0
        while (t++ < 60 * 20) {
            g.step(if (t % 40 == 1) Input.JUMP else Input.NONE)
            p.goals.record(g.events, g, p)
        }
        val run = p.goals.missions[0].progress
        assertTrue("Zen's metres count: $run", run > 0)
        assertTrue(run <= ((g.player.x) / Config.TILE).toInt() + 1)
        for (s in Stat.entries) assertEquals("$s", 0L, p.goals[s])
        assertEquals(0, p.goals.wallet)
        assertEquals("only the Zen mission moved", listOf(0, 0), p.goals.missions.drop(1).map { it.progress })
    }

    @Test
    fun `a swap is saved at once, like a shop or bird purchase, so a killed app keeps it`() {
        for (slot in 0..2) assertTrue("reroll $slot", Menu.savesAtOnce("${GoalsLayout.REROLL}$slot"))
        assertTrue(Menu.savesAtOnce("shopAction"))
        assertTrue(Menu.savesAtOnce("birdAction"))
        // Everything else waits for the next pause.
        for (id in listOf("play", "quit", "restart", "back", "mission:0", "eventMission:1")) assertFalse(id, Menu.savesAtOnce(id))
    }

    /**
     * Rerolls (a day each) until the deal leaves lap [lap]: the missions it dealt on that lap, in
     * order. With the missions in slots when it started, they must make up the whole lap.
     */
    private fun dealRestOfLap(p: Progress, lap: Int): List<Int> {
        val dealt = ArrayList<Int>()
        val day = LocalDate.of(2027, 3, 1).toEpochDay()
        for (k in 0 until 2 * n) {
            assertTrue(p.goals.reroll(k % 3, day + k))
            val seq = p.goals.missions[k % 3].seq
            if (seq / n != lap) return dealt
            dealt += seq
        }
        error("the deal never left lap $lap")
    }

    @Test
    fun `seeding a save whose reading already dealt a mission skips no mission of the lap`() {
        // A version 13 save with the same mission in two slots: reading it deals the second slot a
        // mission from the unseeded order (seed 0), before the Menu seeds the deal.
        val p = Progress.decode("v=13;pool=22;m0=23;m1=23;m2=29;mseq=30")
        val held = p.goals.missions.map { it.seq }
        assertEquals("dealt on lap 2", 1, held[1] / n)
        p.goals.seedDeal(4242)
        // The seeded order's first place holds no slot's mission (else this would prove nothing).
        assertTrue(p.goals.dealtAt(n) !in held)
        val dealt = dealRestOfLap(p, 1)
        assertEquals("no place dealt twice: $dealt", dealt.size, dealt.distinct().size)
        assertEquals("with the slots, every mission of lap 2", (n until 2 * n).toSet(), dealt.toSet() + held)
    }

    @Test
    fun `a version 14 save from a smaller pool starts its deal again at the start of its lap`() {
        // A later batch appends a mission: a save from the build before has `pool=` one smaller and
        // its deal part way through lap 2 of that pool's shuffle.
        val old = n - 1
        val p = Progress.decode("v=14;pool=$old;mseed=31;m0=${old + 2};m1=${old + 5};m2=${old + 9};mseq=${old + 10}")
        val held = p.goals.missions.map { it.seq }
        assertEquals(listOf(n + 2, n + 5, n + 9), held)
        // The shuffle of the longer pool is a different order: the deal starts lap 2 again.
        val line = p.encode()
        assertTrue(line, ";mseq=$n;pool=$n;" in line)
        val dealt = dealRestOfLap(p, 1)
        assertEquals("no place dealt twice: $dealt", dealt.size, dealt.distinct().size)
        assertEquals("with the slots, every mission of lap 2", (n until 2 * n).toSet(), dealt.toSet() + held)
    }

    @Test
    fun `a version 13 save keeps its missions and progress, and its deal starts again shuffled`() {
        // Written by the version 13 encoder: missions on lap 2 of the 22-mission pool, part done.
        val v13 = "v=13;endless=0;endless.pu=0;wallet=300;ach=0;mseq=30;pool=22;m0=23;mp0=40;m1=27;mp1=3;m2=29;mp2=1"
        val old = listOf(23, 27, 29).map { Goals.POOL[it % 22] }
        val p = Progress.decode(v13)
        assertEquals("the same missions", old.map { it.text(it.goal) }, p.goals.missions.map { it.def.text(it.def.goal) })
        assertEquals("on the same lap (lap 2)", listOf(1, 1, 1), p.goals.missions.map { it.lap })
        assertEquals("and the same progress", listOf(40, 3, 1), p.goals.missions.map { it.progress })
        assertEquals(listOf(n + 1, n + 5, n + 7), p.goals.missions.map { it.seq })
        assertTrue(p.goals.canReroll(0))
        // Its deal goes on from lap 2's shuffled start: the next missions dealt are lap 2's.
        val line = p.encode()
        assertTrue(line, line.startsWith("v=${Progress.VERSION};") && ";mseq=$n;pool=$n;" in line)
        assertTrue(Progress.VERSION >= Progress.DEAL_VERSION)
        // Read again: unchanged (no second migration).
        assertEquals(line, Progress.decode(line).encode())
        // A seed or reroll day in a version 13 save is junk (an edit): dropped.
        val junk = Progress.decode("$v13;mseed=5;mroll=20000")
        assertEquals(0L, junk.goals.dealSeed)
        assertTrue(junk.goals.canReroll(20000))
        // A Menu seeds the deal once, from the phone's date; a save's seed is never changed.
        val m = Menu(Content.default, p) { LocalDate.of(2027, 1, 2) }
        assertEquals(LocalDate.of(2027, 1, 2).toEpochDay(), p.goals.dealSeed)
        Menu(Content.default, p) { LocalDate.of(2030, 1, 2) }
        assertEquals(LocalDate.of(2027, 1, 2).toEpochDay(), Progress.decode(p.encode()).goals.dealSeed)
        assertTrue(m.progress === p)
    }

    @Test
    fun `seeding a save whose slot holds the pool's last mission keeps the deal on that lap`() {
        // Review round 2: a slot with pool index n-1 (seq = lap*n + n-1) is still on its own lap.
        val p = Progress.decode("v=14;pool=$n;m0=${n - 1};m1=0;m2=1;mseq=10")
        p.goals.seedDeal(5)
        val day = LocalDate.of(2027, 3, 1).toEpochDay()
        assertTrue(p.goals.reroll(1, day))
        assertEquals("the next mission is still lap 1's, not lap 2's", 0, p.goals.missions[1].lap)
    }
}
