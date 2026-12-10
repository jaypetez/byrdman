package com.jaypetez.byrdman.ui

import com.jaypetez.byrdman.billing.Entitlement
import com.jaypetez.byrdman.core.Autopilot
import com.jaypetez.byrdman.core.Bonus
import com.jaypetez.byrdman.core.Content
import com.jaypetez.byrdman.core.Game
import com.jaypetez.byrdman.core.Phase
import com.jaypetez.byrdman.core.StageResult
import com.jaypetez.byrdman.testing.assertEquals
import com.jaypetez.byrdman.testing.assertFalse
import com.jaypetez.byrdman.testing.assertNotNull
import com.jaypetez.byrdman.testing.assertNull
import com.jaypetez.byrdman.testing.assertTrue
import com.jaypetez.byrdman.testing.format
import kotlin.test.Test
import kotlinx.datetime.LocalDate

/**
 * The secret bonus stages in the menus and the save (batch 28): each world's opens with its
 * tier-1 feathers, Full Flight gates World 3 and up's (a free player never sees them), the card fits
 * every screen and reads clearly, and a run records its coin best (save version 11), pays its
 * coins and moves no mission, star, ghost or badge.
 */
class BonusStagesTest {
    private val content = Content.default
    private val w = 1920f
    private val h = 1080f

    private fun worldStages(world: Int) = content.stages.filter { Progress.worldOf(it.id) == world }

    /** Every tier-1 feather of [world] found, except in the stages listed in [except]. */
    private fun Progress.feathersOf(world: Int, except: Set<String> = emptySet()) = apply {
        for (s in worldStages(world)) if (s.id !in except) feathers.grantForTests(s.id, 1)
    }

    /** Every stage of worlds 1 to 7 cleared with 3 stars (so every world is open, with Iron and practice buttons). */
    private fun allCleared() = Progress().apply {
        for (s in content.stages) record(StageResult(s.id, 100, 0, 3, 3, 0, 0, 0))
    }

    private fun menu(p: Progress, owned: Boolean = true) =
        Menu(content, p, Settings(tutorialDone = true)) { LocalDate(2026, 11, 28) }
            .also { it.setFullFlight(owned, if (owned) Entitlement.OWNED else Entitlement.NONE) }

    private fun Menu.toWorld(world: Int, width: Float = w, height: Float = h) {
        press("back")
        press("play")
        while ((screen as Screen.WorldMap).world > world) press("prevWorld")
        while ((screen as Screen.WorldMap).world < world) press("nextWorld")
        assertEquals(Screen.WorldMap(world), screen)
        buttons(width, height)
    }

    private fun Menu.bonusButton(world: Int, width: Float = w, height: Float = h) = buttons(width, height).singleOrNull { it.id == "bonus:$world" }

    private fun bonusResult(world: Int, coins: Int) = StageResult(Bonus.id(world), 1500, coins, 0, 0, 0, 0, coins * 10)

    @Test
    fun `a world's bonus stage opens once every tier-1 feather of that world is found`() {
        val last = worldStages(1).last().id
        val p = allCleared().feathersOf(1, except = setOf(last))
        val m = menu(p)
        m.toWorld(1)
        val locked = m.bonusButton(1)
        assertNotNull("World 1 shows its bonus card", locked)
        assertFalse("locked until the last stage's feathers are found", locked!!.enabled)
        assertFalse(p.feathers.tier1CompleteForWorld(1))
        // Tapping a locked card does nothing.
        assertNull(m.tap((locked.left + locked.right) / 2, (locked.top + locked.bottom) / 2, w, h))
        m.press("bonus:1")
        assertEquals(Screen.WorldMap(1), m.screen)
        // A tier 2 feather elsewhere doesn't count; the last stage's tier 1 does.
        p.feathers.grantForTests(last, 1)
        assertTrue(p.feathers.tier1CompleteForWorld(1))
        val open = m.bonusButton(1)!!
        assertTrue(open.enabled)
        assertEquals("bonus:1", m.tap((open.left + open.right) / 2, (open.top + open.bottom) / 2, w, h))
        assertEquals(Screen.Playing("1-B"), m.screen)
        // Opening one world's doesn't open another's.
        assertFalse(m.bonusOpen(2))
    }

    @Test
    fun `the locked card's hint counts the world's Sky feathers found`() {
        val p = Progress()
        val stages = worldStages(1).map { it.id }
        assertEquals("Find every Sky feather in Buttercup Meadows: 0/25", BonusRules.hint(1, "Buttercup Meadows", p))
        p.feathers.grantForTests(stages[0], 1)
        p.feathers.grantForTests(stages[1], 1)
        assertEquals("Find every Sky feather in Buttercup Meadows: 10/25", BonusRules.hint(1, "Buttercup Meadows", p))
        // Tier 2 feathers don't count towards the bonus stage.
        p.feathers.grantForTests(stages[0], 2)
        assertEquals("Find every Sky feather in Buttercup Meadows: 10/25", BonusRules.hint(1, "Buttercup Meadows", p))
        assertEquals(10 to 25, p.feathers.foundInWorld(1, 1))
    }

    @Test
    fun `without Full Flight worlds 3 to 10 show no bonus card and none can be started even with every feather found`() {
        val p = allCleared()
        for (world in 1..7) p.feathersOf(world)
        val free = menu(p, owned = false)
        for (world in 3..7) {
            assertTrue(FullFlightRules.needsFullFlight(FullFlightRules.WorldContent.BONUS, world))
            assertFalse(free.bonusShown(world))
            assertFalse(free.bonusOpen(world))
            assertFalse("3-7 bonus stages can't launch without Full Flight", BonusRules.startable(Bonus.id(world), content, p, false))
            assertFalse(FullFlightRules.playable(Bonus.id(world), false))
            free.toWorld(world)
            // No card at all: no lock only money opens, no hint to a locked world's feathers, no paywall to tap into.
            assertNull(free.bonusButton(world))
            free.press("bonus:$world")
            assertEquals(Screen.WorldMap(world), free.screen)
        }
        // Worlds 1 and 2's are free, and open (#130).
        free.toWorld(2)
        assertTrue(free.bonusButton(2)!!.enabled)
        assertTrue(BonusRules.startable("2-B", content, p, false))
        free.toWorld(1)
        assertTrue(free.bonusButton(1)!!.enabled)
        assertTrue(BonusRules.startable("1-B", content, p, false))
        // With Full Flight every world's is there.
        val owner = menu(p, owned = true)
        for (world in 1..7) {
            owner.toWorld(world)
            assertTrue("$world-B", owner.bonusButton(world)!!.enabled)
        }
        // Training has none.
        assertFalse(owner.bonusShown(0))
    }

    @Test
    fun `a bonus stage can't be started past its lock and ordinary stages are not affected`() {
        val p = Progress()
        assertFalse(BonusRules.startable("1-B", content, p, true))
        assertTrue(BonusRules.startable("1-1", content, p, true))
        assertTrue(BonusRules.startable("2-3", content, p, true))
        p.feathersOf(1)
        assertTrue(BonusRules.startable("1-B", content, p, true))
    }

    @Test
    fun `the bonus card fits 4 to 3 and 16 to 9 screens inside the screen and clear of every other button`() {
        val p = allCleared()
        for (world in 1..7) p.feathersOf(world)
        // Every card with its Iron button and target time and its PRACTICE button: the fullest map.
        for ((width, height) in listOf(1440f to 1080f, 1024f to 768f, 1920f to 1080f, 2400f to 1080f, 1280f to 720f) + PlatformLayoutTest.TABLETS) {
            val m = menu(p)
            for (world in 1..7) {
                m.toWorld(world, width, height)
                val all = m.buttons(width, height)
                val card = all.single { it.id == "bonus:$world" }
                val where = "${width}x$height world $world: $card"
                assertTrue(where, card.left >= 0f && card.right <= width && card.top >= 0f && card.bottom <= height)
                // A side margin, and room for its hint.
                assertTrue(where, card.left >= 4 * height / 100f && card.right - card.left >= 60 * height / 100f)
                for (b in all) {
                    if (b === card) continue
                    val overlaps = b.left < card.right && card.left < b.right && b.top < card.bottom && card.top < b.bottom
                    assertFalse("$where overlaps $b", overlaps)
                }
                // Below the lowest PRACTICE button with its target time, never under it.
                assertTrue(where, all.filter { it.id.startsWith("practice:") }.all { it.bottom <= card.top })
            }
        }
    }

    @Test
    fun `the card's text reads at least 45 to 1 on its panel locked and open`() {
        for ((fg, bg) in BonusRules.TEXT_PAIRS) {
            val ratio = PowerRings.contrast(fg, bg)
            assertTrue("%08x on %08x: %.2f".format(fg, bg, ratio), ratio >= 4.5)
        }
        // And the colours really are opaque (a see-through panel would show the sky through it).
        for ((fg, bg) in BonusRules.TEXT_PAIRS) assertTrue(fg ushr 24 == 0xFF && bg ushr 24 == 0xFF)
    }

    @Test
    fun `a finished bonus run keeps the coin best no stars and its results say so`() {
        val p = allCleared().feathersOf(1)
        val m = menu(p)
        m.toWorld(1)
        m.press("bonus:1")
        val starsBefore = p.stars.toMap()
        m.finished(bonusResult(1, 100))
        val first = (m.screen as Screen.Results).bonus!!
        assertEquals(BonusOutcome(1, 100, p.bonus.total(1), null, true, full = true, paid = 100), first)
        assertEquals(100, p.bonus.best(1))
        assertEquals("no stars for a bonus stage", starsBefore, p.stars)
        assertFalse(p.record(bonusResult(1, 120)))
        assertFalse("1-B" in p.stars)
        // Fewer coins: the best stays.
        m.press("again")
        assertEquals(Screen.Playing("1-B"), m.screen)
        m.finished(bonusResult(1, 90))
        val second = (m.screen as Screen.Results).bonus!!
        assertFalse(second.newBest)
        assertFalse("the same day: the repeat rate", second.full)
        assertEquals(90 / 4, second.paid)
        assertEquals(100, second.best)
        assertEquals(100, p.bonus.best(1))
        assertEquals("Best 100 / ${p.bonus.total(1)} coins", BonusRules.bestLine(1, p))
        // Continue goes back to the world's map.
        m.press("continue")
        assertEquals(Screen.WorldMap(1), m.screen)
        // A demo run (the autopilot) keeps nothing.
        m.press("bonus:1")
        m.finished(bonusResult(1, 140), demo = true)
        assertEquals(100, p.bonus.best(1))
        assertFalse((m.screen as Screen.Results).improved)
    }

    @Test
    fun `again from a bonus stage's results goes back to the map when it has closed never to the paywall`() {
        val p = allCleared().feathersOf(3)
        val m = menu(p, owned = true)
        m.toWorld(3)
        m.press("bonus:3")
        assertEquals(Screen.Playing("3-B"), m.screen)
        m.finished(bonusResult(3, 50))
        // Full Flight lapses (a refund) on the results screen.
        m.setFullFlight(false, Entitlement.NONE)
        m.press("again")
        assertEquals(Screen.WorldMap(3), m.screen)
    }

    @Test
    fun `save version 12 keeps the bonus bests and pay days and older or junk keys are dropped`() {
        val p = Progress().feathersOf(1)
        p.bonus.record(bonusResult(1, 100), LocalDate(2026, 11, 28).epochDay)
        p.bonus.record(bonusResult(3, 7), LocalDate(2026, 11, 28).epochDay)
        val line = p.encode()
        assertTrue(Progress.VERSION >= 13)
        val day = LocalDate(2026, 11, 28).epochDay
        assertTrue(line, line.startsWith("v=${Progress.VERSION};") && ";bn.1=100;bn.3=7;bd.1=$day/$day;bd.3=$day/$day" in line)
        val q = Progress.decode(line)
        assertEquals(line, q.encode())
        assertEquals(100, q.bonus.best(1))
        assertEquals(day, q.bonus.lastFullDay(3))
        // The unlock is never saved: it comes back from the feathers alone.
        assertFalse(line.contains("bonus") || line.contains("1-B"))
        assertTrue(q.feathers.tier1CompleteForWorld(1))
        // Junk: a world with no bonus stage, a best over the stage's coins, a negative or bad value.
        val r = Progress.decode("v=12;bn.12=5;bn.2=99999;bn.4=-3;bn.x=4;bn.5=abc;bd.12=20000/20000;bd.6=-1;bd.7=x/y;bd.x=5/5;bd.2=99/20001,20000")
        assertNull(r.bonus.best(12))
        assertEquals(r.bonus.total(2), r.bonus.best(2))
        assertNull(r.bonus.best(4))
        assertNull(r.bonus.best(5))
        assertNull(r.bonus.lastFullDay(12))
        assertNull(r.bonus.lastFullDay(6))
        assertNull(r.bonus.lastFullDay(7))
        // A last day that isn't among the days paid reads as none (as after a wrong clock); the days are kept.
        assertNull(r.bonus.lastFullDay(2))
        assertEquals(setOf(20000L, 20001L), r.bonus.paidDays(2))
        // Saves from before version 11 had no bonus keys: one there is junk (an edited save).
        assertNull(Progress.decode("v=9;bn.1=50").bonus.best(1))
        assertNull(Progress.decode("v=10;bn.1=50").bonus.best(1))
        // Pay days came in version 12: one in an older save is junk, and the bonus pays in full.
        assertNull(Progress.decode("v=11;bn.1=50;bd.1=20000/20000").bonus.lastFullDay(1))
        assertEquals(50, Progress.decode("v=11;bn.1=50;bd.1=20000/20000").bonus.best(1))
        // A version 9 save reads as before, written back as 11.
        val v9 = Progress.decode("v=9;endless=5;1-1=3;fe.1-1=31,0,0")
        assertEquals(3, v9.starsFor("1-1"))
        assertTrue(v9.encode().startsWith("v=${Progress.VERSION};"))
        // Reset forgets them.
        q.clear()
        assertNull(q.bonus.best(1))
        assertNull(q.bonus.lastFullDay(3))
    }

    @Test
    fun `a real version 10 save - the birds' - reads into version 12 with every key kept then holds bonus bests`() {
        // Written by the version 10 encoder (batch 32's): no bonus keys yet.
        val v10 = "v=10;endless=0;endless.pu=0;1-1=3;1-2=1;iron=;time=;wallet=200;ach=0;mseq=3;pool=22;m0=0;mp0=0;m1=1;mp1=0;" +
            "m2=2;mp2=0;s.earned=500;s.runs=0;s.stages=0;s.jumps=0;s.doubles=0;s.slides=0;s.throws=0;s.coins=0;s.big=0;s.defeats=0;" +
            "s.bosses=0;s.deaths=0;s.checkpoints=0;s.powerups=0;s.dist=0;s.ticks=0;s.missions=0;s.dailies=0;s.feathers=0;" +
            "skins=classic;hats=none;skin=classic;hat=none;d.last=-1;d.streak=0;d.top=0;d.bday=-1;d.best=0;d.paid=;ev.hats=;" +
            "up.magnet=0;up.mega=0;up.rocket=0;fe.1-1=31,0,0@d9212503;birds=standard,hopper;bird=hopper"
        val p = Progress.decode(v10)
        assertEquals(3, p.starsFor("1-1"))
        assertEquals(200, p.goals.wallet)
        assertEquals(com.jaypetez.byrdman.core.Bird.HOPPER, p.birds.chosen)
        assertTrue(p.birds.owns(com.jaypetez.byrdman.core.Bird.HOPPER))
        assertTrue(p.feathers.complete("1-1", 1))
        assertNull(p.bonus.best(1))
        // Written back as 12: the same keys, only the version moved.
        assertEquals(v10.replaceFirst("v=10;", "v=${Progress.VERSION};").replace("pool=22;", "pool=${Goals.POOL.size};"), p.encode())
        p.bonus.record(bonusResult(1, 60), LocalDate(2026, 11, 28).epochDay)
        val v12 = p.encode()
        assertTrue(v12, v12.endsWith(";birds=standard,hopper;bird=hopper;bn.1=60;bd.1=${LocalDate(2026, 11, 28).let { "${it.epochDay}/${it.epochDay}" }}"))
        val q = Progress.decode(v12)
        assertEquals(60, q.bonus.best(1))
        assertEquals(com.jaypetez.byrdman.core.Bird.HOPPER, q.birds.chosen)
        assertEquals(v12, q.encode())
    }

    @Test
    fun `a real version 11 save - the bonus bests' - reads into version 12 with every key kept then holds pay days`() {
        // Written by the version 11 encoder (batch 28's, on main before polish P4): bests, no pay days.
        val v11 = "v=11;endless=0;endless.pu=0;1-1=3;1-2=1;iron=;time=;wallet=200;ach=0;mseq=3;pool=22;m0=0;mp0=0;m1=1;mp1=0;" +
            "m2=2;mp2=0;s.earned=500;s.runs=0;s.stages=0;s.jumps=0;s.doubles=0;s.slides=0;s.throws=0;s.coins=0;s.big=0;s.defeats=0;" +
            "s.bosses=0;s.deaths=0;s.checkpoints=0;s.powerups=0;s.dist=0;s.ticks=0;s.missions=0;s.dailies=0;s.feathers=0;" +
            "skins=classic;hats=none;skin=classic;hat=none;d.last=-1;d.streak=0;d.top=0;d.bday=-1;d.best=0;d.paid=;ev.hats=;" +
            "up.magnet=0;up.mega=0;up.rocket=0;fe.1-1=31,0,0@d9212503;birds=standard,hopper;bird=hopper;bn.1=60;bn.3=7"
        val p = Progress.decode(v11)
        assertEquals(200, p.goals.wallet)
        assertEquals(60, p.bonus.best(1))
        assertEquals(7, p.bonus.best(3))
        assertNull("no pay day yet: the next finish pays in full", p.bonus.lastFullDay(1))
        val day = LocalDate(2026, 11, 28).epochDay
        assertTrue(p.bonus.fullPayOn(1, day))
        // Written back as 12: the same keys, only the version moved.
        assertEquals(v11.replaceFirst("v=11;", "v=${Progress.VERSION};").replace("pool=22;", "pool=${Goals.POOL.size};"), p.encode())
        val first = p.bonus.record(bonusResult(1, 80), day)!!
        assertTrue(first.full)
        assertEquals(80, first.paid)
        val v12 = p.encode()
        assertTrue(v12, v12.endsWith(";bn.1=80;bn.3=7;bd.1=$day/$day"))
        val q = Progress.decode(v12)
        assertEquals(day, q.bonus.lastFullDay(1))
        assertEquals(v12, q.encode())
        // Read back, the same day pays the repeat rate.
        val again = q.bonus.record(bonusResult(1, 80), day)!!
        assertFalse(again.full)
        assertEquals(20, again.paid)
    }

    @Test
    fun `a bonus stage plays the standard bird whichever is chosen`() {
        val p = allCleared().feathersOf(1)
        val m = menu(p)
        m.toWorld(1)
        m.press("bonus:1")
        assertEquals(Screen.Playing("1-B"), m.screen)
        for (b in com.jaypetez.byrdman.core.Bird.entries) {
            val g = Game.stage("1-B", bird = b)
            assertEquals(com.jaypetez.byrdman.core.Bird.STANDARD, g.bird)
            assertFalse(g.birdAllowed)
        }
    }

    /** Plays [game] with the autopilot through [p]'s goals until it finishes. */
    private fun playThrough(game: Game, p: Progress) {
        val bot = Autopilot()
        var t = 0
        while (game.phase != Phase.FINISHED && t++ < 60 * 120) {
            game.step(bot.decide(game))
            p.goals.record(game.events, game, p)
        }
        assertNotNull("${game.stageId} finished", game.result)
    }

    @Test
    fun `a bonus run pays its coins into the wallet and that is all - no stat mission stage count or badge and no ghost`() {
        val p = Progress()
        val missions = p.goals.missions.toList()
        val stats = Stat.entries.map { p.goals[it] }
        val game = Game.stage("1-B")
        playThrough(game, p)
        val r = game.result!!
        assertTrue("a bonus run is coin-rich: ${r.coins}", r.coins >= 80)
        // The menus pay it (in full: the first finish today), as GameView calls them on the finish.
        assertEquals("the goals alone bank nothing for a bonus run", 0, p.goals.wallet)
        menu(p).finishedRun(game)
        assertEquals(Goals.runCoins(r.coins, r.bigCoins), p.goals.wallet)
        assertEquals("no lifetime stat moved (the threshold badges read them)", stats, Stat.entries.map { p.goals[it] })
        assertEquals("no mission moved", missions, p.goals.missions)
        assertEquals("no badge", 0, p.goals.achievements.countOneBits())
        assertNull(GhostStore.keyFor(game, LocalDate(2026, 11, 28)))
        // The same play on a world stage does move them (the check above means something).
        val q = Progress()
        playThrough(Game.stage("1-1"), q)
        assertEquals(1L, q.goals[Stat.STAGES])
        assertTrue(q.goals[Stat.COINS_EARNED] > 0 && q.goals[Stat.JUMPS] > 0)
    }

    @Test
    fun `farming a bonus stage past a badge threshold earns no badge on the next ordinary run`() {
        // Just under Nest Egg (1000 coins earned) by less than one bonus run takes: it would cross if it counted.
        val coins = Game.stage("1-B").also { playThrough(it, Progress()) }.result!!.coins
        val p = Progress.decode("v=11;s.earned=${1000 - coins}")
        assertEquals(1000L - coins, p.goals[Stat.COINS_EARNED])
        playThrough(Game.stage("1-B"), p)
        assertEquals(1000L - coins, p.goals[Stat.COINS_EARNED])
        // Then an ordinary run, which with its rewards earns fewer than the bonus run took: still no Nest Egg.
        playThrough(Game.stage("1-1"), p)
        assertTrue("1-1 alone can't cross: ${p.goals[Stat.COINS_EARNED]}", p.goals[Stat.COINS_EARNED] < 1000)
        assertFalse("Nest Egg from bonus coins", p.goals.unlocked("coins1000"))
        assertTrue("the ordinary run still earns its own badge", p.goals.unlocked("first"))
    }

    @Test
    fun `a bonus run during an event moves none of the event's missions`() {
        val k = EventKey(SeasonEvent.HALLOWEEN, 2026)
        val p = Progress()
        p.goals.eventSource = { k.also { p.events.observe(it) } }
        val game = Game.stage("1-B")
        playThrough(game, p)
        assertTrue("its coins would count for the coin mission: ${game.result!!.coins}", game.result!!.coins > 0)
        for (i in k.event.missions.indices) assertEquals("event mission $i", 0, p.events.progress(k, i))
        // The control: the same play on a world stage moves them.
        playThrough(Game.stage("1-1"), p)
        assertTrue(p.events.progress(k, 0) > 0)
        assertEquals(1, p.events.progress(k, 2))
    }

    @Test
    fun `restart on a bonus stage that has closed mid-run does nothing and its button is off`() {
        val p = allCleared().feathersOf(1)
        val m = menu(p)
        m.toWorld(1)
        m.press("bonus:1")
        m.press("pause")
        val paused = m.screen
        assertEquals(Screen.Playing("1-B", paused = true), paused)
        assertTrue("open: restart works", m.buttons(w, h).single { it.id == "restart" }.enabled)
        // Progress reset mid-run: the feathers are gone, so the stage is closed.
        p.clear()
        assertFalse(m.bonusOpen(1))
        assertFalse("restart is off", m.buttons(w, h).single { it.id == "restart" }.enabled)
        m.press("restart")
        assertEquals(paused, m.screen)
        // Quit still leaves, to the map.
        m.press("quit")
        assertEquals(Screen.WorldMap(1), m.screen)
    }

    @Test
    fun `quitting a bonus run after a Full Flight refund goes to the map never to the paywall`() {
        val p = allCleared().feathersOf(3)
        val m = menu(p, owned = true)
        m.toWorld(3)
        m.press("bonus:3")
        assertEquals(Screen.Playing("3-B"), m.screen)
        m.press("pause")
        m.setFullFlight(false, Entitlement.NONE)
        assertFalse(m.bonusOpen(3))
        assertFalse("restart is off", m.buttons(w, h).single { it.id == "restart" }.enabled)
        m.press("restart")
        assertEquals(Screen.Playing("3-B", paused = true), m.screen)
        m.press("quit")
        assertEquals(Screen.WorldMap(3), m.screen)
    }

    @Test
    fun `the results' coin icon and count never overlap centred as one group`() {
        val measure: (String) -> Float = { it.length * 0.62f }
        for ((sw, sh) in listOf(1920f to 1080f, 2400f to 1080f, 1280f to 960f, 854f to 480f) + PlatformLayoutTest.TABLETS) {
            val u = sh / 100f
            for (label in listOf("0 / 108", "151 / 151", "999 / 999")) {
                val (iconLeft, textLeft, textWidth) = BonusRules.coinLine(sw, u, label, measure).toList()
                val iconRight = iconLeft + BonusRules.COIN_ICON * u
                assertTrue("$sw x $sh '$label': icon ends at $iconRight, text starts at $textLeft", iconRight < textLeft)
                assertEquals("centred", sw / 2, (iconLeft + textLeft + textWidth) / 2, 0.01f)
                assertTrue("on screen", iconLeft > 0 && textLeft + textWidth < sw)
            }
        }
    }

    @Test
    fun `a bonus stage has no practice Iron or feathers in the menus`() {
        val p = allCleared().feathersOf(1)
        val m = menu(p)
        assertEquals(0 to 0, m.featherRun("1-B"))
        m.toWorld(1)
        m.press("practice:1-B")
        assertEquals(Screen.WorldMap(1), m.screen)
        m.press("iron:1-B")
        assertEquals(Screen.WorldMap(1), m.screen)
        assertFalse(m.buttons(w, h).any { it.id == "practice:1-B" || it.id == "iron:1-B" || it.id == "stage:1-B" })
    }
}
