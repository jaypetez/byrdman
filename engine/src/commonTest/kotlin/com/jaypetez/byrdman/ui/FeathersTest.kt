package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.art.Cosmetics
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Feathers
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.GameEvent
import com.jaypetez.byrdman.core.Input
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import kotlin.math.pow
import kotlin.test.Test

/** Batch 27: the feathers found, their save (version 9), missions, badges, hats and menus. */
class FeathersTest {
    private val content = Content.default
    private val all = Feathers.full()

    /** A finished run of [id] that looked for [tier], found [found] new and had [had]. */
    private fun result(id: String, tier: Int, found: Int, had: Int = 0, practice: Boolean = false, iron: Boolean = false) =
        StageResult(
            id, 3000, 10, 0, 3, 0, 0, 100, practice = practice, iron = iron,
            featherTier = tier, feathers = found, feathersHad = had, totalFeathers = 5,
        )

    private fun worldIds(world: Int) = content.stages.filter { Progress.worldOf(it.id) == world }.map { it.id }

    /** Completes [tier] (and every tier before it) on every stage of [world]. */
    private fun completeWorld(p: Progress, world: Int, tier: Int) {
        for (id in worldIds(world)) for (t in 1..tier) p.record(result(id, t, all))
    }

    @Test
    fun `feathers add up over runs a complete tier moves the stage on and practice and Iron bring none`() {
        val p = Progress()
        assertEquals(1, p.feathers.tierFor("1-1"))
        assertEquals(0, p.feathers.tierFor("0-1"))
        assertTrue(p.record(result("1-1", 1, 0b00011)))
        assertFalse("nothing new", p.record(result("1-1", 1, 0b00001, had = 0b00011)))
        assertEquals(2, p.feathers.count("1-1", 1))
        assertEquals(1, p.feathers.tierFor("1-1"))
        assertFalse(p.record(result("1-1", 1, 0b11100, practice = true)))
        assertFalse(p.record(result("1-1", 1, 0b11100, iron = true)))
        p.record(result("1-1", 1, 0b11100, had = 0b00011))
        assertTrue(p.feathers.complete("1-1", 1))
        assertEquals(2, p.feathers.tierFor("1-1"))
        // A stale tier 1 run can't add to tier 2, nor tier 3 before tier 2 is done.
        assertFalse(p.record(result("1-1", 3, all)))
        p.record(result("1-1", 2, all))
        p.record(result("1-1", 3, all))
        assertEquals(3, p.feathers.tiersDone("1-1"))
        assertEquals("all done: tier 3 shows, all found", 3, p.feathers.tierFor("1-1"))
        assertEquals(15, p.feathers.totalFound())
    }

    @Test
    fun `tier1CompleteForWorld - the bonus stage's key - needs tier 1 on every stage of the world`() {
        val p = Progress()
        for (w in 1..7) assertFalse(p.feathers.tier1CompleteForWorld(w))
        val ids = worldIds(2)
        assertEquals(5, ids.size)
        for (id in ids.dropLast(1)) p.record(result(id, 1, all))
        assertFalse(p.feathers.tier1CompleteForWorld(2))
        p.record(result(ids.last(), 1, 0b01111))
        assertFalse(p.feathers.tier1CompleteForWorld(2))
        p.record(result(ids.last(), 1, 0b10000, had = 0b01111))
        assertTrue(p.feathers.tier1CompleteForWorld(2))
        assertFalse(p.feathers.tier1CompleteForWorld(1))
        assertFalse("Training hides none", p.feathers.tier1CompleteForWorld(0))
        assertFalse(p.feathers.tierCompleteForWorld(2, 2))
    }

    @Test
    fun `version 9 saves the feathers and junk or skipped tiers are dropped on reading`() {
        val p = Progress()
        p.record(result("1-1", 1, all))
        p.record(result("1-1", 2, 0b00101))
        p.record(result("3-2", 1, 0b00010))
        val line = p.encode()
        assertTrue(line, line.startsWith("v=${Progress.VERSION};") && Progress.VERSION >= 9)
        assertTrue(line, "fe.1-1=31,5,0" in line && "fe.3-2=2,0,0" in line)
        val q = Progress.decode(line)
        assertEquals(line, q.encode())
        assertEquals(0b00101, q.feathers.mask("1-1", 2))
        // A tier 2 without tier 1 done, bits past the fifth, junk ids and values: dropped.
        val r = Progress.decode("v=9;fe.2-1=3,31,31;fe.2-2=99,x;fe.nope=31;fe.4-4=-5,1")
        assertEquals(3, r.feathers.mask("2-1", 1))
        assertEquals(0, r.feathers.mask("2-1", 2))
        assertEquals(0, r.feathers.mask("2-1", 3))
        assertEquals(99 and 31, r.feathers.mask("2-2", 1))
        assertEquals(0, r.feathers.mask("4-4", 1))
        p.clear()
        assertEquals(0, p.feathers.totalFound())
        assertFalse("fe." in p.encode())
    }

    @Test
    fun `a version 8 save moves its missions to the longer pool and keeps each one and its progress`() {
        // Version 8 (and older) numbered missions in a pool of 20: 25 was lap 2's sixth (THROWS), 39 lap 2's last.
        val old = Progress.decode("v=8;wallet=50;m0=25;mp0=12;m1=39;mp1=3;m2=7;mp2=2;mseq=40;1-1=2")
        val before = listOf(25, 39, 7).map { Goals.POOL[it % Goals.POOL_BEFORE_FEATHERS].kind }
        assertEquals(before, old.goals.missions.map { it.def.kind })
        assertEquals(listOf(1, 1, 0), old.goals.missions.map { it.lap })
        assertEquals(listOf(12, 3, 2), old.goals.missions.map { it.progress })
        // Saved again as version 9, it reads back unchanged (no second move).
        val again = Progress.decode(old.encode())
        assertEquals(old.goals.missions, again.goals.missions)
        assertEquals(old.encode(), again.encode())
        assertEquals(2, again.starsFor("1-1"))
        assertEquals(50, again.goals.wallet)
    }

    @Test
    fun `finding feathers counts for the stat the missions and the badges`() {
        val p = Progress()
        // Three of 1-1's tier 1 feathers found in an earlier run.
        p.record(result("1-1", 1, 0b00111))
        // The two feather missions in slots, as a version 9 save holds them (pool 20 and 21).
        val goals = Progress.decode("v=9;m0=20;m1=21;m2=0;mseq=22").goals
        assertEquals(MissionKind.FEATHERS, goals.missions[0].def.kind)
        assertEquals(MissionKind.FEATHER_SET, goals.missions[1].def.kind)
        // A run of 1-1 looking for tier 1 with three found already: the autopilot hunts the other two.
        val g = Game.stage("1-1", featherTier = 1, feathersHad = 0b00111)
        val bot = com.jaypetez.byrdman.core.Autopilot(hunt = true)
        var picked = 0
        var n = 0
        while (n++ < 60 * 240 && g.phase != Phase.FINISHED) {
            g.step(bot.decide(g))
            picked += g.events.count { it == GameEvent.FEATHER }
            goals.record(g.events, g, p)
        }
        assertEquals(2, picked)
        assertEquals(2L, goals[Stat.FEATHERS])
        assertEquals(2, goals.missions[0].progress)
        // The set mission was done (and replaced) by the run that completed the tier.
        assertTrue(goals.lastRun.completed.toString(), goals.lastRun.completed.any { "every feather of one colour" in it })
        // In the app the menus record the finish first, then the goals see its FINISHED tick: badges then.
        assertFalse("not before the feathers are recorded", goals.unlocked("feather1"))
        p.record(g.result!!)
        goals.record(listOf(GameEvent.FINISHED), g, p)
        assertTrue(goals.unlocked("feather1"))
        assertFalse(goals.unlocked("feather3"))
        assertFalse(goals.unlocked("featherWorld"))
    }

    @Test
    fun `a quit run counts no feathers`() {
        val p = Progress()
        val goals = p.goals
        val g = Game.stage("1-1", featherTier = 1)
        val bot = com.jaypetez.byrdman.core.Autopilot(hunt = true)
        var n = 0
        while (n++ < 60 * 240 && g.feathersTaken == 0) {
            g.step(bot.decide(g))
            goals.record(g.events, g, p)
        }
        assertTrue(g.feathersTaken != 0)
        assertEquals(0L, goals[Stat.FEATHERS])
    }

    @Test
    fun `a tier across a whole world earns its feather hat on the feather shelf never sold or saved`() {
        val p = Progress()
        val m = Menu(content, p)
        val shelf = ShopKind.FEATHER.items
        assertEquals(listOf("quill", "plume", "crest"), shelf.map { it.id })
        assertTrue(shelf.all { !it.free && it.earned })
        assertTrue(shelf.none { p.wardrobe.owns(it) || p.wardrobe.canBuy(it, p.goals) })
        assertTrue(ShopKind.FEATHER.tab in m.shopTabs)
        assertEquals("SKY FEATHERS" to false, m.shopAction(Screen.Shop("feathers", "quill")))
        // World 1, all but one stage: no hat yet. Then the last stage through the menus: the hat and a toast.
        val ids = worldIds(1)
        for (id in ids.dropLast(1)) p.record(result(id, 1, all))
        assertFalse(p.feathers.hatEarned(1))
        m.finished(result(ids.last(), 1, all))
        assertTrue(p.feathers.hatEarned(1))
        assertTrue(p.wardrobe.owns(shelf[0]))
        assertFalse(p.wardrobe.owns(shelf[1]))
        assertTrue(p.goals.toasts.toString(), p.goals.toasts.any { "Sky Quill Cap" in it })
        assertTrue(p.wardrobe.equip(shelf[0]))
        assertEquals("quill", p.wardrobe.outfit.hat)
        // Saved: the hat on, but not as bought (it is owned while the feathers are).
        val line = p.encode()
        assertTrue(line, "hat=quill" in line && "hats=none;" in line)
        assertEquals("quill", Progress.decode(line).wardrobe.outfit.hat)
        // Without the feathers (an edited save), the hat falls off.
        assertEquals("none", Progress.decode(line.replace(Regex("fe\\.[^;]*;?"), "")).wardrobe.outfit.hat)
        // Tier 3 across World 1 (after tier 2): every hat, and Fully Fledged.
        completeWorld(p, 1, 3)
        assertTrue((1..3).all { p.feathers.hatEarned(it) })
        assertTrue(p.feathers.worldComplete(1))
        assertEquals(listOf("quill", "plume", "crest"), Cosmetics.FEATHER_HATS.map { it.id })
    }

    @Test
    fun `a run looks for the stage's tier except Iron practice and worlds behind Full Flight`() {
        val p = Progress()
        val m = Menu(content, p)
        p.record(result("1-2", 1, all))
        p.record(result("1-2", 2, 0b00010))
        assertEquals(2 to 0b00010, m.featherRun("1-2"))
        assertEquals(1 to 0, m.featherRun("1-1"))
        assertEquals(0 to 0, m.featherRun("1-2", iron = true))
        assertEquals(0 to 0, m.featherRun("1-2", practice = true))
        assertEquals(0 to 0, m.featherRun("0-1"))
        assertEquals(1 to 0, m.featherRun("3-2"))
        m.setFullFlight(false)
        assertEquals(0 to 0, m.featherRun("3-2"))
        assertEquals("3-1 is the free taste: its feathers count (#277)", 1 to 0, m.featherRun("3-1"))
        assertEquals(2 to 0b00010, m.featherRun("1-2"))
    }

    @Test
    fun `the results line says how the tier stands`() {
        assertNull(FeatherRecord.resultNote(result("1-1", 0, 0)))
        assertNull(FeatherRecord.resultNote(result("1-1", 1, 1, practice = true)))
        assertEquals("Sky feathers 3/5", FeatherRecord.resultNote(result("1-1", 1, 0b00110, had = 0b00001)))
        assertEquals("All Sky feathers! Rose feathers now hidden", FeatherRecord.resultNote(result("1-1", 1, 0b00110, had = 0b11001)))
        assertEquals("Every feather found!", FeatherRecord.resultNote(result("1-1", 3, 0b10000, had = 0b01111)))
        assertEquals("Violet feathers 5/5", FeatherRecord.resultNote(result("1-1", 3, 0, had = all)))
    }

    // ------------------------------------------------------------------ review fixes (PR #76)

    /** Only World 1 open (a hand-made case for the mission rules; the real rule is [FullFlightRules]). */
    private val freeWorlds: (Int) -> Boolean = { it <= 1 }

    @Test
    fun `a free player with every World 1 and 2 feather found is never handed and never keeps a feather mission`() {
        val p = Progress.decode("v=9;pool=22;m0=20;mp0=1;m1=21;m2=0;mseq=20")
        completeWorld(p, 1, 3)
        completeWorld(p, 2, 3)
        assertEquals(listOf(MissionKind.FEATHERS, MissionKind.FEATHER_SET), p.goals.missions.take(2).map { it.def.kind })
        // With Full Flight every other world's feathers are still there: both missions can be done.
        assertFalse(p.goals.retireStuck())
        // A free player: nothing left to find. Both slots get other missions (not the next feather one).
        p.goals.worldOpen = { !FullFlightRules.needsFullFlight(it) }
        assertTrue(p.goals.retireStuck())
        val kinds = p.goals.missions.map { it.def.kind }
        assertTrue(kinds.toString(), kinds.none { it == MissionKind.FEATHERS || it == MissionKind.FEATHER_SET })
        assertEquals(3, kinds.toSet().size)
        // Menus: a free player's goals know which worlds are open.
        val m = Menu(content, p)
        m.setFullFlight(false)
        assertFalse(p.goals.worldOpen(3))
        assertTrue("World 2 is free (#130)", p.goals.worldOpen(2))
        assertTrue(p.goals.worldOpen(1))
    }

    @Test
    fun `a feather mission bigger than what is left to find is skipped a smaller one kept`() {
        val p = Progress()
        // World 1 all but 3 feathers found (1-1 tier 3 has 2 found of 5).
        completeWorld(p, 1, 2)
        for (id in worldIds(1).drop(1)) p.record(result(id, 3, all))
        p.record(result("1-1", 3, 0b00011))
        p.goals.worldOpen = freeWorlds
        assertEquals(3, p.feathers.left(freeWorlds))
        // "Find 5" (lap 0) with 1 already counted needs 4 more: only 3 left, so it goes.
        val five = Progress.decode(p.encode().replace(Regex("m0=\\d+;mp0=\\d+"), "m0=20;mp0=1")).goals
        five.worldOpen = freeWorlds
        assertEquals(MissionKind.FEATHERS, five.missions[0].def.kind)
        assertTrue(five.retireStuck())
        assertTrue(five.missions[0].def.kind != MissionKind.FEATHERS)
        // With 3 counted it needs 2: kept. The tier set mission is kept too (1-1 tier 3 is still open).
        val kept = Progress.decode(p.encode().replace(Regex("m0=\\d+;mp0=\\d+"), "m0=20;mp0=3").replace(Regex("m1=\\d+"), "m1=21")).goals
        kept.worldOpen = freeWorlds
        assertFalse(kept.retireStuck())
        assertEquals(listOf(MissionKind.FEATHERS, MissionKind.FEATHER_SET), kept.missions.take(2).map { it.def.kind })
    }

    @Test
    fun `found pips read 3 to 1 against hollow ones on the stage card`() {
        for (t in 1..3) {
            val pip = com.jaypetez.byrdman.art.FeatherArt.colors(t).pip
            val card = com.jaypetez.byrdman.art.FeatherArt.CARD
            fun lum(c: Int): Double {
                fun ch(v: Int) = (v / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
                return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
            }
            val ratio = (maxOf(lum(pip), lum(card)) + 0.05) / (minOf(lum(pip), lum(card)) + 0.05)
            assertTrue("tier $t: $ratio", ratio >= 3.0)
        }
    }

    @Test
    fun `saved feather bits carry a stamp of their cells and a regenerated stage keeps the counts`() {
        val stamp = FeatherRecord.stampOf(content.feathers.getValue("1-1"))
        val p = Progress()
        p.record(result("1-1", 1, 0b01011))
        assertTrue(p.encode(), "fe.1-1=11,0,0@$stamp" in p.encode())
        // Read back with the same cells: the same bits.
        assertEquals(0b01011, Progress.decode(p.encode()).feathers.mask("1-1", 1))
        // Saved against other cells (feathers.txt regenerated since): 3 found, now as the first 3.
        val moved = Progress.decode("v=9;fe.1-1=11,0,0@deadbeef;fe.1-2=31,9,0@0")
        assertEquals(0b00111, moved.feathers.mask("1-1", 1))
        assertEquals("a complete tier stays complete", all, moved.feathers.mask("1-2", 1))
        assertEquals(0b00011, moved.feathers.mask("1-2", 2))
        assertTrue(moved.encode(), "fe.1-1=7,0,0@$stamp" in moved.encode())
    }

    @Test
    fun `a worse run that only finds a new feather says New feather not New best`() {
        val p = Progress.decode("v=9;1-1=3")
        val m = Menu(content, p)
        m.finished(result("1-1", 1, 0b00001).copy(heartsLost = 2))
        val s = m.screen as Screen.Results
        assertFalse("no new best", s.improved)
        assertTrue(s.newFeather)
        assertEquals(1, p.feathers.count("1-1", 1))
        // A run with nothing new: neither.
        m.finished(result("1-1", 1, 0, had = 0b00001).copy(heartsLost = 2))
        assertFalse((m.screen as Screen.Results).newFeather)
    }

    @Test
    fun `missions are numbered against the saved pool size so reading twice never moves them twice`() {
        val p = Progress.decode("v=9;pool=20;m0=25;mp0=12;m1=39;mp1=3;m2=7;mp2=2;mseq=40")
        val kinds = listOf(25, 39, 7).map { Goals.POOL[it % 20].kind }
        assertEquals(kinds, p.goals.missions.map { it.def.kind })
        val line = p.encode()
        assertTrue(line, "pool=${Goals.POOL.size};" in line)
        // Read again (and again): the same missions, the same numbers.
        val q = Progress.decode(Progress.decode(line).encode())
        assertEquals(p.goals.missions, q.goals.missions)
        // An older build that kept the key and wrote v=8: its numbers are today's pool's, not moved.
        val down = Progress.decode(line.replace("v=${Progress.VERSION};", "v=8;"))
        assertEquals(p.goals.missions, down.goals.missions)
        // A pool that grows again (21 then) moves them by the saved size.
        assertEquals(Goals.POOL.size, Progress.decode("v=9;pool=21;m0=21;m1=1;m2=2;mseq=22").goals.missions[0].seq)
    }

    @Test
    fun `the feather badges and hats cost nothing on a tick that finishes nothing`() {
        val p = Progress()
        val goals = p.goals
        val g = Game.stage("1-1")
        g.step(Input.JUMP)
        val before = p.feathers.lookups
        repeat(300) {
            g.step(Input.NONE)
            goals.record(g.events, g, p)
        }
        assertEquals("no feather look-ups while running", before, p.feathers.lookups)
        // The shop asks for every hat every frame: worked out once until the feathers change.
        p.feathers.hatEarned(1)
        val once = p.feathers.lookups
        repeat(100) { for (t in 1..3) p.feathers.hatEarned(t) }
        assertEquals(once, p.feathers.lookups)
        p.record(result("1-1", 1, 0b1))
        p.feathers.hatEarned(1)
        assertTrue("worked out again after a change", p.feathers.lookups > once)
    }

    @Test
    fun `reset progress forgets the feathers`() {
        val p = Progress()
        completeWorld(p, 1, 1)
        p.clear()
        assertEquals(0, p.feathers.totalFound())
        assertFalse(p.feathers.hatEarned(1))
        assertEquals(1, p.feathers.tierFor("1-1"))
        // Not a feather run at all: nothing to look for.
        assertEquals(0, Game.stage("1-1").featherTier)
        Game.stage("1-1").step(Input.NONE)
    }
}
